package com.androidharness.app.agent

import com.androidharness.app.AppContainer
import com.androidharness.app.core.JstTimeUtils
import com.androidharness.app.data.ErrorClass
import com.androidharness.app.data.ErrorRecordRepository
import com.androidharness.app.data.ErrorStage
import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.WorkTaskEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 再開処理が依存する最小限の操作。
 *
 * 実際の AppContainer を直接 constructor に取ると単体テストが書けないため、
 * 状態操作だけをこのインターフェースに切り出す。本番は [ContainerDeps]、
 * テストはフェイク実装を使う。
 *
 * 実行権（Lease）の取得・延長・解放と「実行中」マーカーは [RunManager] だけが扱う（T1-3）。
 * このクラスは「どのタスクを始めるか」を決めて開始を依頼するだけで、実行中の状態には触れない。
 */
interface WorkResumptionDeps {
    /** プロセス終了で残った "進行中" を "中断" に戻す。 */
    suspend fun resetStaleInProgress()
    /** プロセス終了で残った実行中マーカーを解除する。 */
    suspend fun resetStaleRunning()
    /** 再開候補のタスク（未完了・依存解決済み）。 */
    suspend fun runnableTasks(): List<WorkTaskEntity>
    /** 未完了（未着手・進行中・中断）の子タスクを持つ親タスクの ID。子が終わるまで親は再開しない。 */
    suspend fun parentsWithActiveChildren(): Set<String>
    /** 再試行可能時刻を記録する。 */
    suspend fun setRetryAfter(taskId: String, retryAfter: Long)
    /** 通算再試行回数を永続化する。 */
    suspend fun saveRetryCount(taskId: String, count: Int)
    /** 進捗状態を更新する。 */
    suspend fun updateProgress(taskId: String, state: String)
    /** 再開試行回数を取得する。 */
    suspend fun getResumptionAttemptCount(taskId: String): Int
    /** 再開試行回数を永続化する。 */
    suspend fun saveResumptionAttemptCount(taskId: String, count: Int)
    /** サーキットブレーカー状態を永続化する。 */
    suspend fun saveCircuitBreaker(taskId: String, state: String?)
    /** 期限切れ Lease を回収する（実行中の Run は [RunManager] が延長し続けるため対象にならない）。 */
    suspend fun reclaimExpiredLeases(): Int
    /** すべての Lease を回収する。プロセス起動直後（実行中の Run が存在しない時点）にだけ呼ぶ。 */
    suspend fun reclaimAllLeases(): Int
    /** プロセス終了後で残った再開処理中フラグをリセットする。 */
    suspend fun resetStaleResumptionInProgress(): Int
    /**
     * 実行が終わったのに「進行中」のまま残ったタスク（[WorkResumptionManager.isOrphanedInProgress]）を
     * 「中断」に戻し、その ID を返す（T8B）。
     */
    suspend fun recoverOrphanedInProgress(now: Long): List<String> = emptyList()
    /**
     * 作業用チャットが削除されたために止まったタスク（利用者の停止扱い）を、再開の対象に戻し、その ID を返す。
     * チャットの削除は「この会話は要らない」であって「タスクをやめる」ではないため（12/12 T9B）。
     */
    suspend fun recoverDeletedSessionStops(): List<String> = emptyList()
}

/** [WorkResumptionManager] が依頼した開始の結果。 */
enum class ResumeOutcome {
    /** Run を開始した。結果（完了・中断・失敗）は Run の終了時に [RunManager] が記録する。 */
    STARTED,
    /** 既に別の実行が実行権を持っていた。試行回数は消費しない。 */
    ALREADY_RUNNING,
    /** 開始できなかった（再試行回数を消費する）。 */
    FAILED,
    /** 向くモデルが空くまで先送りした（試行回数は消費しない。課題 MT4）。 */
    DEFERRED,
}

/** 実行権を持つ別の実行があるため開始しなかったことを表す。 */
class TaskAlreadyRunningException(message: String) : IllegalStateException(message)

/**
 * 未完了の [WorkTaskEntity] を検出し、保存済み状態から AI 作業の開始を [RunManager] に依頼する。
 *
 * 役割の分担（T1-3 / T1-5）:
 * - このクラス: 再開対象の選択、待機時間・試行回数・上限の管理、開始の依頼。
 * - [RunManager]: Lease の取得・延長・解放、実行中マーカー、Run 終了時の進捗記録。
 *
 * 二重開始の防止:
 * 1. プロセス内: [lock] 直列化 + [resuming] セット
 * 2. DB: 対象を「未着手」「中断」に限定し、[RunManager] の Lease 取得（原子的 UPDATE）で最終判定する
 */
class WorkResumptionManager(
    private val deps: WorkResumptionDeps,
    private val classify: suspend (WorkTaskEntity) -> InterruptionReason,
    private val resumeTask: suspend (WorkTaskEntity, InterruptionReason) -> ResumeOutcome,
    /**
     * 障害記録。null の場合は記録を行わず従来どおり動作する。
     */
    private val errorRecorder: ErrorRecordRepository? = null,
    /** 指定ミリ秒後に再開判定を予約する（待機中のタスクを時刻どおりに再開するため）。 */
    private val scheduleWake: (Long) -> Unit = {},
    /**
     * 12/24：同時に動かす作業の上限（端末の負荷次第。充電中 20 など）。これまでは「作業探しが用意する件数の上限」が
     * 実質の同時実行の上限だった。目標を最初に全部の作業へ分けるようにしたので、同時に動かす数はここで絞る。
     */
    private val runLimit: () -> Int = { Int.MAX_VALUE },
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val resuming = mutableSetOf<String>()
    private val recovered = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * アプリ起動時に呼ぶ。プロセス状態の復旧を終えてから初回の再開を行う。
     * 復旧と再開を並行させると、開始した Run の状態を復旧処理が消してしまうため順に実行する。
     */
    fun onAppStart() {
        scope.launch {
            runCatching { recoverProcessState() }
            runCatching { detectAndResume() }
        }
    }

    /**
     * プロセス再起動を跨いで残った実行中状態を初期状態に戻す。
     * プロセスごとに 1 回だけ実行する（2 回目以降の呼び出しは何もしない）。
     * 実行中の Run がある状態で呼ぶと、その Run の状態を消してしまうため。
     */
    suspend fun recoverProcessState() {
        if (!recovered.compareAndSet(false, true)) return
        deps.resetStaleInProgress()
        deps.resetStaleRunning()
        // プロセス起動直後は実行中の Run が存在しないため、残った Lease はすべて回収してよい。
        deps.reclaimAllLeases()
        deps.resetStaleResumptionInProgress()
    }

    suspend fun detectAndResume(): List<String> {
        PassStats.requestedAt = System.currentTimeMillis()
        return lock.withLock {
            val judgeStart = System.currentTimeMillis()
            PassStats.startedAt = judgeStart
            try { detectAndResumeLocked() } finally {
                PassStats.endedAt = System.currentTimeMillis()
                com.androidharness.app.automation.FeatureUsage.time(com.androidharness.app.automation.FeatureUsage.RESUME_JUDGE_TIME, System.currentTimeMillis() - judgeStart)
            }
        }
    }

    private suspend fun detectAndResumeLocked(): List<String> {
        // 実行中の Run は Lease を延長し続ける。期限切れは所有者が消えた Lease だけ。
        runCatching { deps.reclaimExpiredLeases() }
        val now = JstTimeUtils.nowEpochMillis()
        // 作業用チャットの削除で止まったタスクを再開の対象に戻す（新しいチャットで再開する）。
        runCatching { deps.recoverDeletedSessionStops() }
        // 実行が終わったのに「進行中」で残ったタスクを中断に戻して拾い直す（T8B）。
        runCatching { deps.recoverOrphanedInProgress(now) }.getOrDefault(emptyList()).forEach { id ->
            runCatching {
                errorRecorder?.recordFailure(
                    stage = ErrorStage.RUN,
                    errorClass = ErrorClass.EXCEPTION,
                    message = "実行が終わったのに「進行中」のまま残っていたため、中断に戻しました",
                    taskId = id,
                    dedupKey = "orphan-in-progress|$id|${now / ORPHAN_GRACE_MS}",
                )
            }
        }
        val waitingParents = deps.parentsWithActiveChildren()
        val all = deps.runnableTasks()
        // 12/22 利用者：同じファイルを直す作業を同時に渡していた（同時編集の拒否で記録）。作業が作る・直すファイル
        // （完了の確認の対象と題名のファイル名）が、動いている作業と重なるなら、今回は始めない（終われば次の回で始まる）。
        val busyFiles = all.filter { it.progressState == WorkTimelineRepository.TASK_STATE_IN_PROGRESS }.flatMap { TaskFiles.of(it) }.toMutableSet()
        val tasks = all
            .filter { it.phase != null }
            .filter { it.progressState in RESUMABLE_STATES }
            .filter { it.retryAfter == null || it.retryAfter <= now }
            .filter { it.id !in waitingParents }
        val started = mutableListOf<String>()
        val running = all.count { it.progressState == WorkTimelineRepository.TASK_STATE_IN_PROGRESS }
        val limit = runCatching { runLimit() }.getOrDefault(Int.MAX_VALUE)
        PassStats.candidates = tasks.size; PassStats.running = running; PassStats.started = 0
        for (task in tasks) {
            if (running + started.size >= limit) { com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.RESUME_LIMIT_REACHED); break }
            val files = TaskFiles.of(task)
            if (files.any { it in busyFiles }) { com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.RESUME_SKIP_FILE_BUSY); continue }
            if (!resuming.add(task.id)) continue
            // 1 件のタスクで例外が起きても、残りの再開対象は処理を続ける。
            try {
                val reason = classify(task)
                if (reason == InterruptionReason.USER_PAUSED) { com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.RESUME_SKIP_USER_PAUSED); continue }

                // 試行回数は DB を唯一の正とし、プロセス再起動でリセットされない。
                // 開始のたびに 1 消費し、完了時に RunManager が 0 に戻す。
                val attempts = deps.getResumptionAttemptCount(task.id)
                if (attempts >= MAX_RETRY) {
                    deps.saveCircuitBreaker(task.id, CIRCUIT_BREAKER_OPEN)
                    deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_FAILED)
                    runCatching {
                        errorRecorder?.recordFailure(
                            stage = ErrorStage.RUN,
                            errorClass = interruptionReasonToErrorClass(reason),
                            message = CircuitCause.message(attempts, reason.label, task.interruptionReason),
                            taskId = task.id,
                            dedupKey = "resume-circuit-open|${task.id}",
                        )
                    }
                    continue
                }

                val outcome = try {
                    resumeTask(task, reason)
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    // 12/23：理由が残らず「モデル・Providerエラー」とだけ出ていた。例外の中身を残す。
                    runCatching { errorRecorder?.recordFailure(stage = ErrorStage.RUN, errorClass = interruptionReasonToErrorClass(reason),
                        message = "再開の開始で例外: ${e.javaClass.simpleName}: ${e.message.orEmpty().take(200)}", taskId = task.id, dedupKey = "resume-exc|${task.id}|${e.javaClass.simpleName}") }
                    ResumeOutcome.FAILED
                }

                com.androidharness.app.automation.FeatureUsage.hit(when (outcome) {
                    ResumeOutcome.STARTED -> com.androidharness.app.automation.FeatureUsage.RESUME_STARTED
                    ResumeOutcome.ALREADY_RUNNING -> com.androidharness.app.automation.FeatureUsage.RESUME_ALREADY_RUNNING
                    ResumeOutcome.DEFERRED -> com.androidharness.app.automation.FeatureUsage.RESUME_DEFERRED
                    ResumeOutcome.FAILED -> com.androidharness.app.automation.FeatureUsage.RESUME_START_FAILED
                })
                when (outcome) {
                    ResumeOutcome.STARTED -> {
                        deps.saveResumptionAttemptCount(task.id, attempts + 1)
                        started.add(task.id)
                        PassStats.started = started.size
                        busyFiles += files
                    }
                    ResumeOutcome.ALREADY_RUNNING, ResumeOutcome.DEFERRED -> Unit
                    ResumeOutcome.FAILED -> {
                        val nextAttempts = attempts + 1
                        deps.saveResumptionAttemptCount(task.id, nextAttempts)
                        deps.saveRetryCount(task.id, nextAttempts)
                        if (nextAttempts >= MAX_RETRY) {
                            deps.saveCircuitBreaker(task.id, CIRCUIT_BREAKER_OPEN)
                            deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_FAILED)
                        } else {
                            deps.setRetryAfter(task.id, JstTimeUtils.nowEpochMillis() + waitMillisFor(reason))
                            deps.updateProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                        }
                        runCatching {
                            errorRecorder?.recordFailure(
                                stage = ErrorStage.RUN,
                                errorClass = interruptionReasonToErrorClass(reason),
                                message = "タスク再開を開始できませんでした: ${reason.label}（${nextAttempts} 回目）",
                                taskId = task.id,
                                dedupKey = "resume-failed|${task.id}|$nextAttempts",
                            )
                        }
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                // 想定外の例外でも 1 件でバッチ全体を止めない。
            } finally {
                resuming.remove(task.id)
            }
        }
        // 待機中（再開可能時刻が未来）のタスクがあれば、その時刻に次の判定を予約する。
        runCatching { nextWakeDelay(deps.runnableTasks(), JstTimeUtils.nowEpochMillis()) }
            .getOrNull()?.let { runCatching { scheduleWake(it) } }
        return started
    }

    suspend fun trigger(): List<String> = detectAndResume()

    /**
     * 12/27 定期点検：始められる作業が平均 9.9 件あるのに空きが平均 6.8 枠（同時平均 7.1・上限 20）。再開の判定は平均 2 分前に
     * 動いているのに始めていない。判定がロック待ち・途中で長く止まっているのか、候補を見て始めなかったのかを分けるための記録（動作は変えない）。
     * 見回りの空きの記録（SelfDiagnosis.recordSlots）が読む。プロセスが変わると 0 に戻る。
     */
    object PassStats {
        @Volatile var requestedAt = 0L
        @Volatile var startedAt = 0L
        @Volatile var endedAt = 0L
        @Volatile var candidates = 0
        @Volatile var running = 0
        @Volatile var started = 0
    }

    companion object {
        /**
         * 待機中のタスクのうち最も早い再開可能時刻までのミリ秒。無ければ null。
         * ユーザー停止（再開可能時刻が無期限）は対象外。
         */
        fun nextWakeDelay(tasks: List<WorkTaskEntity>, now: Long): Long? = tasks
            .asSequence()
            .filter { it.phase != null && it.progressState in RESUMABLE_STATES }
            .mapNotNull { it.retryAfter }
            .filter { it > now && it != Long.MAX_VALUE }
            .minOrNull()
            ?.let { it - now }

        /** 自動再開の上限。DB に保存された通算回数と比較する。 */
        const val MAX_RETRY = 3

        /** サーキットブレーカー状態。 */
        const val CIRCUIT_BREAKER_OPEN = "open"
        const val CIRCUIT_BREAKER_CLOSED = "closed"

        /** 親タスクの再開を待たせる子タスクの状態（失敗した子は親の判断に戻すため含めない）。 */
        val ACTIVE_CHILD_STATES = setOf(
            WorkTimelineRepository.TASK_STATE_NOT_STARTED,
            WorkTimelineRepository.TASK_STATE_IN_PROGRESS,
            WorkTimelineRepository.TASK_STATE_PAUSED,
            WorkTimelineRepository.TASK_STATE_AWAITING_APPROVAL,
        )

        /**
         * 1 回の自動実行で使えるトークン数と時間の上限（T7-1）。12/13 の実測で、試験タスク 19 件の最大は
         * 30.8 万トークン・20 分（待ち時間込み）だったため、その約 5 倍・3 倍とする。超えたら利用者の判断を待つ。
         * 12/24：24h の実測で、完了した 1 回の実行は p99 112.5 万トークン（815 回中 100 万超は 16 回）、上限（150 万）で
         * 止まった 46 作業のうち後で完了したのは 6 件だけ（上限で止まった回は 52 回・587 分・7900 万トークン）。
         * 完了する回をほぼ切らない 120 万に下げ、見込みの薄い回を早く止めて別のモデル・分割に回す。
         */
        const val TASK_TOKEN_LIMIT = 1_200_000L
        const val TASK_MINUTE_LIMIT = 60L

        /** 「進行中」で Lease が外れてから、取り残しとみなすまでの猶予（後処理の途中を誤検知しない）。 */
        const val ORPHAN_GRACE_MS = 2 * 60 * 1000L

        /**
         * 実行が終わったのに「進行中」のまま残ったタスクか（T8B）。
         * 実行中は必ず Lease を持ち延長し続けるため、Lease も実行中マーカーも無い「進行中」は取り残し。
         * 期限切れの Lease は [WorkResumptionDeps.reclaimExpiredLeases] が中断に戻すので、ここでは扱わない。
         */
        fun isOrphanedInProgress(task: WorkTaskEntity, now: Long): Boolean =
            task.progressState == WorkTimelineRepository.TASK_STATE_IN_PROGRESS &&
                task.leaseOwnerId == null &&
                task.runState != "running" &&
                now - task.updatedAt >= ORPHAN_GRACE_MS

        /** 自動再開の対象になる進捗状態。 */
        val RESUMABLE_STATES = setOf(
            WorkTimelineRepository.TASK_STATE_NOT_STARTED,
            WorkTimelineRepository.TASK_STATE_PAUSED,
        )

        /** API 利用制限（クォータ/レート制限）時の待機時間。 */
        const val QUOTA_WAIT_MS = 5 * 60 * 1000L

        /** 一時的な失敗（通信・コンテキスト上限など）時の待機時間。 */
        const val TRANSIENT_WAIT_MS = 60 * 1000L

        /** 分類結果に対応する待機時間。USER_PAUSED は自動再開しないため 0。 */
        fun waitMillisFor(reason: InterruptionReason): Long = when (reason) {
            InterruptionReason.API_QUOTA -> QUOTA_WAIT_MS
            InterruptionReason.CONTEXT_LIMIT,
            InterruptionReason.NETWORK_ERROR,
            InterruptionReason.MODEL_PROVIDER_ERROR,
            InterruptionReason.PROCESS_DEATH,
            InterruptionReason.UNEXPECTED_FAILURE -> TRANSIENT_WAIT_MS
            InterruptionReason.USER_PAUSED -> 0L
        }

        /** AppContainer から本番用の依存を組み立てる。 */
        fun fromContainer(c: AppContainer): WorkResumptionManager = WorkResumptionManager(
            deps = ContainerDeps(c),
            classify = { task -> classifyInterruptionText(interruptionText(c, task)) },
            resumeTask = { task, reason -> resumeTaskWithContainer(c, task, reason) },
            errorRecorder = c.errorRecordRepository,
            scheduleWake = { delay -> com.androidharness.app.automation.ResumptionWorker.scheduleWake(c.appContext, delay) },
            runLimit = { com.androidharness.app.automation.Discovery.limitFor(c.appContext) },
        )

        /** 中断理由の判定に使うテキストを組み立てる。 */
        /**
         * 12/21 利用者：モデルを増やせば回るなら、同時に動かす作業を増やすべき。同時に動く作業がみな同じ提供元から始めると、
         * その提供元の毎分の上限にまとめて当たる。そこで、他の動いている作業がまだ使っていない提供元のモデルから始める
         * （選ばれているモデル→切り替え先の順。休み中・キーの無いものは飛ばす）。どれも使われていれば選ばれているモデル。
         * 始めのモデルが変わるだけで、切り替え先の許可（選ばれているモデル＋切り替え先）の範囲は変えない。
         */
        private suspend fun spreadAcrossProviders(c: AppContainer, task: WorkTaskEntity, primary: com.androidharness.app.llm.ProviderConfig,
                                                  configs: List<com.androidharness.app.llm.ProviderConfig>,
                                                  settings: com.androidharness.app.data.AppSettings): com.androidharness.app.llm.ProviderConfig? = runCatching {
            val runningCfgs = c.workTimeline.getRunnableWorkTasks().filter { it.id != task.id && it.progressState == WorkTimelineRepository.TASK_STATE_IN_PROGRESS }
                .mapNotNull { t -> t.sessionId?.let { sid -> c.runManager.controls.flow(sid).value.provider } }
            val busy = runningCfgs.map { it.id }.toSet()
            val runningByModel = runningCfgs.groupingBy { it.id + "|" + it.model }.eachCount()
            val configured = (listOf(primary) + settings.fallbackPolicy.targets.mapNotNull { t ->
                configs.firstOrNull { it.id == t.providerId && it.enabled }?.copy(model = t.model) }).distinctBy { it.id + "|" + it.model }
            // 12/25：定期評価の多モデルの回は、決めたモデルで始める（休み中なら始めずに待つ）。
            com.androidharness.app.automation.Bench.forcedModel(c.appContext, task)?.let { (fp, fm) ->
                val cfg = configured.firstOrNull { it.id == fp && it.model == fm } ?: configs.firstOrNull { it.id == fp && it.enabled }?.copy(model = fm)
                if (cfg != null) return@runCatching if (com.androidharness.app.llm.ModelCooldown.isCooling(fp, fm)) null else cfg
            }
            val avoided = ModelAvoid.avoided(c.appContext, task.id)
            // 作業の種類ごとの成績で強さを測る（種類の記録が少なければ全体の強さに寄る）。
            val strength = runCatching { c.modelScout.strengthFor(com.androidharness.app.automation.ExperienceRecorder.categorize(task, emptySet())) }.getOrNull()
            val weak = runCatching { c.modelScout.weakModels() }.getOrDefault(emptySet())
            val loopy = runCatching { c.modelScout.loopProneModels() }.getOrDefault(emptySet())
            val verifyBad = runCatching { c.modelScout.verifyProneModels() }.getOrDefault(emptySet())
            // 12/26：途中の切り替え先でも同じモデルを後回しにする（FallbackDefer）。
            com.androidharness.app.llm.FallbackDefer.models = loopy + verifyBad
            val cands = configured.map { cfg ->
                ModelAssignment.Candidate(cfg.id, cfg.model, strength?.invoke(cfg.model) ?: 0.5,
                    available = ModelAvoid.key(cfg.id, cfg.model) !in avoided &&
                        !com.androidharness.app.llm.ModelCooldown.isCooling(cfg.id, cfg.model) &&
                        (cfg.id == com.androidharness.app.llm.HarnessProvider.ID || !c.providers.apiKey(cfg.id).isNullOrBlank()),
                    busy = cfg.id in busy, weak = cfg.model in weak, loopProne = cfg.model in loopy,
                    verifyProne = cfg.model in verifyBad, running = runningByModel[cfg.id + "|" + cfg.model] ?: 0)
            }
            // 難しい作業：前の回で失敗・中断した（やり直し・再開の回数がある）。
            val hard = task.retryCount > 0 || runCatching { c.workTimeline.getResumptionAttemptCount(task.id) }.getOrDefault(0) > 0
            val dp = c.appContext.getSharedPreferences("model_assign", android.content.Context.MODE_PRIVATE)
            val defers = dp.getInt(task.id, 0)
            val wouldLoopy = ModelAssignment.wouldPickLoopProne(cands, hard, defers)
            val wouldVerifyBad = ModelAssignment.wouldPickVerifyProne(cands, hard, defers)
            val picked = when (val ch = ModelAssignment.choose(cands, hard, defers)) {
                is ModelAssignment.Choice.Pick -> { dp.edit().remove(task.id).apply(); configured.first { it.id == ch.c.providerId && it.model == ch.c.model } }
                ModelAssignment.Choice.Defer -> { dp.edit().putInt(task.id, dp.getInt(task.id, 0) + 1).apply(); null }
                ModelAssignment.Choice.None -> primary
            }
            // 12/25：打ち切りの多いモデルを後回しにして別のモデルで始めた回・それでも使った回（候補が他に無い）を数える。
            if (wouldLoopy && picked != null) com.androidharness.app.automation.FeatureUsage.hit(
                if (picked.model in loopy) com.androidharness.app.automation.FeatureUsage.MODEL_LOOP_PRONE_KEPT
                else com.androidharness.app.automation.FeatureUsage.MODEL_LOOP_PRONE_SKIPPED)
            // 12/26：検証の不合格が多いモデルを後回しにして別のモデルで始めた回・それでも使った回。
            if (wouldVerifyBad && picked != null) com.androidharness.app.automation.FeatureUsage.hit(
                if (picked.model in verifyBad) com.androidharness.app.automation.FeatureUsage.MODEL_VERIFY_PRONE_KEPT
                else com.androidharness.app.automation.FeatureUsage.MODEL_VERIFY_PRONE_SKIPPED)
            // 12/24 20:30 定期点検：返答の繰り返しで打ち切った作業の次の回が同じモデルだったのが 28/77。避けるモデルを覚えているのに
            // どの道で同じモデルに戻るのか（別の提供元の同じモデル・候補が無く選ばれているモデルに戻る・自動の振り分け）を見分ける記録。動作は変えない。
            if (avoided.isNotEmpty() && picked != null) com.androidharness.app.automation.FeatureUsage.hit(
                ModelAvoid.startKind(avoided, picked.id, picked.model, picked === primary,
                    picked.id == com.androidharness.app.llm.HarnessProvider.ID))
            picked
        }.getOrElse {
            if (ModelAvoid.avoided(c.appContext, task.id).isNotEmpty())
                com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.MODEL_AVOID_ERROR)
            primary
        }

        private suspend fun interruptionText(c: AppContainer, task: WorkTaskEntity): String = buildString {
            task.sessionId?.let { sid ->
                val state = c.workTimeline.getWorkState(sid)
                state?.pauseReason?.let { append(it); append(" | ") }
                val rec = c.runManager.controls.flow(sid).value
                append("status=${rec.status} reason=${rec.reason ?: "-"} autoContinue=${rec.autoContinue}")
            }
        }

        /**
         * タスクの Run を開始する（本番用）。開始を確認したら戻り、終了は待たない。
         * Lease・実行中マーカー・終了時の進捗記録は [RunManager] が行う。
         */
        private suspend fun resumeTaskWithContainer(
            c: AppContainer,
            task: WorkTaskEntity,
            reason: InterruptionReason,
        ): ResumeOutcome {
            // コンテキスト上限では既存セッションを再利用すると同じ上限に再到達するため、
            // 新規セッションを作成して必要な状態のみを復元する。
            // 利用者が作業用のチャットを削除していたら、消えたセッションでは再開できないので新しく作る（T9B）。
            val sessionGone = task.sessionId?.let { runCatching { c.sessions.session(it) == null }.getOrDefault(false) } ?: false
            // 次の課題 A：作業を始める前に結果を予測して保存する（最初の 1 回だけ。後から書き換えない）。
            runCatching { com.androidharness.app.automation.Predictor.predict(c.dao, task) }
            // 案A：実行用アプリが入っていれば、作業タスクは必ず隔離作業場所（実行用アプリの中）で行う。
            // 既存のチャットが別の作業場所なら、新しいチャットを隔離作業場所に作って続ける。
            // タスクごとの隔離作業場所：最上位のタスク（マスタープランの直下）ごとに 1 つ。子タスクは親と同じ場所。
            val root = runCatching {
                var cur = task
                var depth = 0
                while (depth++ < 10) {
                    val parent = cur.parentId?.let { c.workTimeline.getWorkTask(it) } ?: break
                    if (parent.parentId == null) break // parent はマスタープラン
                    cur = parent
                }
                cur
            }.getOrDefault(task)
            val isolated = runCatching { c.workspace.ensureExecutorTaskProject(root.id, root.title) }.getOrNull()
            val wrongPlace = isolated != null && !sessionGone && task.sessionId != null &&
                runCatching { c.sessions.session(task.sessionId)?.projectId != isolated.id }.getOrDefault(false)
            // 12/23 定期点検：返答の繰り返しで打ち切った作業を同じチャットで再開すると、再開は同じ turnId を引き継ぐため、
            // 別のモデルでも最初の返答が前の回の返答と比べられ、1 つも返さないうちにまた打ち切られていた（AI返答0・ターン0 が 3 件、
            // 3 回の再開すべてで失敗）。この場合は新しいチャットで始め直す（繰り返しの判定そのものは変えない）。
            val loopStopped = !sessionGone && task.sessionId != null && runCatching {
                LoopStopSummary.containsLoopStop(c.runManager.controls.flow(task.sessionId).value.reason)
            }.getOrDefault(false)
            val forceNewSession = (reason == InterruptionReason.CONTEXT_LIMIT) || (task.sessionId == null) || sessionGone || wrongPlace || loopStopped
            val sid: String = try {
                if (forceNewSession) {
                    val newSid = c.sessions.createSession(task.title, projectId = isolated?.id ?: c.workspace.currentProjectOnce().id)
                    c.workTimeline.associateWorkTaskSession(task.id, newSid)
                    newSid
                } else {
                    task.sessionId!!
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                return ResumeOutcome.FAILED
            }

            // ユーザーが同じセッションで作業中なら割り込まない。
            if (c.runManager.isRunning(sid)) return ResumeOutcome.ALREADY_RUNNING

            // セッションが再開可能か（TaskControlStore）を確認し、resume フラグを決定する。
            val resume = !forceNewSession && task.sessionId != null &&
                c.runManager.controls.flow(sid).value.resumable

            val configs = c.providers.providers.first()
            val settings = c.settings.settings.first()
            // 選ばれているモデル（自動選択の結果を含む）で動かす。以前は一覧の先頭のサービスを使っていたため、
            // 自動で選んだモデルではなく既定の無料モデルで動いていた（12/17 使用量の記録で判明）。
            val active = configs.firstOrNull { it.id == settings.activeProviderId && it.enabled }
                ?.let { cfg -> settings.activeModel?.takeIf { it.isNotBlank() }?.let { cfg.copy(model = it) } ?: cfg }
            val config = spreadAcrossProviders(c, task, active ?: configs.firstOrNull() ?: return ResumeOutcome.FAILED, configs, settings)
                ?: run {
                    // MT4：難しい作業に向くモデルが今は空いていない。試行回数を使わずに少し待ち、その間は他の作業を回す。
                    c.workTimeline.setWorkTaskRetryAfter(task.id, JstTimeUtils.nowEpochMillis() + ModelAssignment.DEFER_MS)
                    c.workTimeline.setWorkTaskInterruptionReason(task.id, "難しい作業のため、強いモデルが空くまで先送り（他の作業を先に回す）")
                    return ResumeOutcome.DEFERRED
                }
            val apiKey = if (config.id == com.androidharness.app.llm.HarnessProvider.ID) c.providers.harnessApiKey(listOf(config))
                else c.providers.apiKey(config.id).orEmpty().ifBlank { c.providers.harnessApiKey(listOf(config)) }

            // 12/20 定期点検：再開の間にモデルの選び直しで選ばれたモデルが変わると、前の回の fallbackPrimary が残り、
            // 新しいモデルが「許された切り替え先の外」として回復できない停止→失敗になっていた。利用者の再開（#118）と同じく、
            // 選ばれたモデルが前の回のものと違えば、それを新しい起点にする（切り替え先の許可の決まり自体は変えない）。
            if (resume) runCatching {
                val saved = c.runManager.controls.flow(sid).value
                val resolved = runCatching { c.providers.resolveHarnessConfig(config).model }.getOrNull()
                if (!com.androidharness.app.ui.chat.ResumeSelection.matches(config, resolved, saved.provider) &&
                    !com.androidharness.app.ui.chat.ResumeSelection.matches(config, resolved, saved.fallbackPrimary)) {
                    c.runManager.controls.update(sid) { it.copy(provider = config, fallbackPrimary = null) }
                }
            }
            // 1 回の自動実行で使える量の上限（T7-1）。続きの再開でも、この回の分として改めて上限を与える。
            runCatching {
                c.runManager.controls.update(sid) {
                    it.copy(limits = com.androidharness.app.agent.TaskLimits(
                        tokens = (if (resume) it.usedTokens else 0L) + TASK_TOKEN_LIMIT,
                        minutes = (if (resume) it.elapsedMs / 60_000 else 0L) + TASK_MINUTE_LIMIT,
                    ))
                }
            }
            return try {
                c.runManager.startRun(
                    sessionId = sid,
                    text = buildResumptionPrompt(task, reason, Blackboard.read(c.appContext, task.parentId),
                        run { val t0 = System.currentTimeMillis()
                            runCatching { com.androidharness.app.automation.Advisor.adviceFor(c.appContext, c, task, task.interruptionReason) }.getOrNull()
                                .also { val ms = System.currentTimeMillis() - t0; if (ms >= 1_000L) com.androidharness.app.automation.FeatureUsage.time(com.androidharness.app.automation.FeatureUsage.RESUME_ADVISOR_WAIT, ms) } },
                        task.sessionId?.let { sid -> runCatching { Handoff.build(c.dao.messages(sid).map { m ->
                            Handoff.Msg(m.role, m.text, m.toolCallsJson, m.toolCallId, m.toolName, m.isError) }) }.getOrNull() }
                            ?.also { if (it.isNotBlank()) com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.HANDOFF_RESUME) }),
                    imageRefs = emptyList(),
                    config = config,
                    apiKey = apiKey,
                    permissionMode = settings.permissionMode,
                    mode = AgentMode.ACT,
                    maxOutputTokens = settings.maxOutputTokens,
                    maxContextTokens = settings.maxContextTokens,
                    thinking = settings.thinkingLevel,
                    maxIterations = settings.maxIterations,
                    resume = resume,
                    notifyOnFinish = false,
                    taskId = task.id,
                )
                ResumeOutcome.STARTED
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: TaskAlreadyRunningException) {
                ResumeOutcome.ALREADY_RUNNING
            } catch (e: Exception) {
                ResumeOutcome.FAILED
            }
        }

        private fun buildResumptionPrompt(task: WorkTaskEntity, reason: InterruptionReason, board: List<String> = emptyList(), advice: String? = null, handoff: String? = null): String {
            val firstStart = task.progressState == WorkTimelineRepository.TASK_STATE_NOT_STARTED
            val spec = CompletionVerifier.parse(task.verificationMethod)
            val sb = StringBuilder()
            sb.append(if (firstStart) "【自律作業開始】\n" else "【自律作業再開】\n")
            sb.append("タスク: ").append(task.title).append("\n")
            task.purpose?.let { sb.append("目的: ").append(it).append("\n") }
            task.completionCondition?.let { sb.append("完了条件: ").append(it).append("\n") }
            if (spec != null) {
                sb.append("完了の判定（作業終了後にプログラムが確認します）:\n").append(CompletionVerifier.describe(spec)).append("\n")
            }
            if (!firstStart) sb.append("中断理由: ").append(reason.label).append("\n")
            task.interruptionReason?.let { sb.append("前回の結果: ").append(it).append("\n") }
            sb.append(Blackboard.section(board))
            // 12/23 引き継ぎ：前回までの記録から作った、書き換えたファイル・読んだファイル・失敗したコマンド。
            if (!firstStart && !handoff.isNullOrBlank()) sb.append(handoff)
            // 12/23 相談役：やり直しのとき、別の強いモデルが前回の失敗を見て書いた方針（参考。判定には使わない）。
            if (!advice.isNullOrBlank()) sb.append("相談役（別のモデル）の方針：\n").append(advice).append("\n")
            if (!firstStart) sb.append("保存済みの判断・イベント・状態を参照し、残りの作業を完了させてください。\n")
            // 12/27 利用者の決定（docs/autonomy/CODE_LAYOUT.md）：エージェントが探しやすい形にする。長いファイルは grep・読み込みが重く、作業同士がぶつかる。
            sb.append("作るコードは 1 ファイル 400 行までに分け、ファイルの先頭に役割を 1 行書いてください（長いファイルは探しにくく、他の作業とぶつかります）。\n")
            sb.append("完了条件を満たしたら作業を終了してください。")
            return sb.toString()
        }
    }
}

/** AppContainer を [WorkResumptionDeps] に適配する本番実装。 */
private class ContainerDeps(private val c: AppContainer) : WorkResumptionDeps {
    override suspend fun resetStaleInProgress() {
        // 12/23 13:51 事故：アプリの更新（インストール）でプロセスが終わるたびに、動いていた作業の再開の試行が 1 回ずつ消費され、
        // 更新が 3 回続いた作業が「再開が 3 回完了しなかった」として失敗になった（作業の中身や作業役の問題ではない）。
        // 起動時に「進行中」のまま残っていた作業（前のプロセスが途中で終わったもの）は、その回の試行を返す。
        runCatching {
            c.workTimeline.getUnfinishedWorkTasks().filter { it.progressState == WorkTimelineRepository.TASK_STATE_IN_PROGRESS && it.phase != null }
                .forEach { t ->
                    val n = c.workTimeline.getResumptionAttemptCount(t.id)
                    if (n > 0) c.workTimeline.saveResumptionAttemptCount(t.id, n - 1)
                }
        }
        // 同じ事故で失敗にされた作業（12/23 13:00 以降に「再開が N 回完了しなかった」で止めたもの）を 1 回だけ戻す。
        val p = c.appContext.getSharedPreferences("resume_fix", android.content.Context.MODE_PRIVATE)
        if (!p.getBoolean("revive_1223", false)) runCatching {
            val since = 1797998400000L // 2026-12-23 13:00 JST
            val stopped = c.dao.errorRecordsSince(since).filter { it.message.startsWith("再開が ") && it.taskId != null }.mapNotNull { it.taskId }.toSet()
            for (id in stopped) {
                val t = c.workTimeline.getWorkTask(id) ?: continue
                if (t.progressState != WorkTimelineRepository.TASK_STATE_FAILED) continue
                c.workTimeline.saveResumptionAttemptCount(id, 0)
                c.dao.insertWorkTask(t.copy(progressState = WorkTimelineRepository.TASK_STATE_PAUSED, retryCount = 0, resumptionAttemptCount = 0,
                    resumptionCircuitBreaker = null, retryAfter = null, completedAt = null, updatedAt = System.currentTimeMillis()))
            }
            p.edit().putBoolean("revive_1223", true).apply()
        }
        c.workTimeline.resetStaleInProgress()
    }
    override suspend fun resetStaleRunning() {
        c.workTimeline.resetStaleRunning()
        // 12/22 auto-ef0591da：前のプロセスで RUNNING のまま残ったコマンドの記録が「同じコマンドが既に実行中」で
        // 同じ作業のそのコマンドを止め続けた。起動時の戻し（定義はあったが呼ばれていなかった）をここで行う。
        // 結果未確定（EXIT_UNKNOWN）として扱うので、確かめずに繰り返さない決まりはそのまま。
        c.workTimeline.resetStaleTaskExecutions()
    }
    override suspend fun runnableTasks(): List<WorkTaskEntity> = c.workTimeline.getRunnableWorkTasks()
    override suspend fun recoverDeletedSessionStops(): List<String> =
        c.workTimeline.getUnfinishedWorkTasks()
            .filter { UserDecisionGate.isStoppedByUser(it) && it.sessionId != null && c.sessions.session(it.sessionId) == null }
            .onEach { t ->
                c.workTimeline.setWorkTaskInterruptionReason(t.id, "作業用チャットが削除されたため、新しいチャットで再開する")
                c.workTimeline.setWorkTaskRetryAfter(t.id, 0L)
            }
            .map { it.id }

    override suspend fun recoverOrphanedInProgress(now: Long): List<String> =
        c.workTimeline.getUnfinishedWorkTasks()
            .filter { WorkResumptionManager.isOrphanedInProgress(it, now) }
            .onEach { t ->
                c.workTimeline.setWorkTaskInterruptionReason(t.id, "実行が終わったのに「進行中」のまま残っていたため中断に戻した")
                c.workTimeline.updateWorkTaskProgress(t.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                // 状態の書き残しは作業の失敗ではないので、その回の再開の回数を返す（同じ作業で上限あり）。
                runCatching {
                    val n = c.workTimeline.getResumptionAttemptCount(t.id)
                    if (n > 0 && TransientRefund.takeOrphan(c.appContext, t.id)) c.workTimeline.saveResumptionAttemptCount(t.id, n - 1)
                }
            }
            .map { it.id }
    override suspend fun parentsWithActiveChildren(): Set<String> = c.workTimeline.getUnfinishedWorkTasks()
        .filter { it.progressState in WorkResumptionManager.ACTIVE_CHILD_STATES }
        .mapNotNull { it.parentId }
        .toSet()
    override suspend fun setRetryAfter(taskId: String, retryAfter: Long) =
        c.workTimeline.setWorkTaskRetryAfter(taskId, retryAfter)
    override suspend fun saveRetryCount(taskId: String, count: Int) =
        c.workTimeline.saveWorkTaskRetryCount(taskId, count)
    override suspend fun updateProgress(taskId: String, state: String) =
        c.workTimeline.updateWorkTaskProgress(taskId, state)
    override suspend fun getResumptionAttemptCount(taskId: String): Int =
        c.workTimeline.getResumptionAttemptCount(taskId)
    override suspend fun saveResumptionAttemptCount(taskId: String, count: Int) =
        c.workTimeline.saveResumptionAttemptCount(taskId, count)
    override suspend fun saveCircuitBreaker(taskId: String, state: String?) =
        c.workTimeline.saveResumptionCircuitBreaker(taskId, state)
    override suspend fun reclaimExpiredLeases(): Int = c.workTimeline.reclaimExpiredLeases()
    override suspend fun reclaimAllLeases(): Int = c.workTimeline.reclaimAllLeases()
    override suspend fun resetStaleResumptionInProgress(): Int =
        c.workTimeline.resetStaleResumptionInProgress()
}

/**
 * 中断理由の判定。
 *
 * 順序が重要:
 * - USER_PAUSED は最も具体的な語だけで判定する（"pause" の部分一致は誤判定が多い）。
 * - API_QUOTA は CONTEXT_LIMIT より先に判定する。"rate limit" は "limit" を含むため、
 *   CONTEXT_LIMIT を先に評価すると API_QUOTA に到達せず、5 分の待機が 1 分になる。
 */
internal fun classifyInterruptionText(rawText: String): InterruptionReason {
    val lower = rawText.lowercase()
    return when {
        lower.contains("ユーザー") || lower.contains("user paused") || lower.contains("user stopped") ||
            lower.contains("ユーザーによる一時停止") -> InterruptionReason.USER_PAUSED
        lower.contains("クォータ") || lower.contains("quota") || lower.contains("レート") ||
            lower.contains("rate limit") || lower.contains("rate_limit") || lower.contains("429") ||
            lower.contains("too many requests") || lower.contains("利用制限") ||
            StreamRetrier.isRateLimitMessage(rawText) -> InterruptionReason.API_QUOTA
        lower.contains("コンテキスト") || lower.contains("context") || lower.contains("上限") ->
            InterruptionReason.CONTEXT_LIMIT
        lower.contains("通信") || lower.contains("network") || lower.contains("接続") || lower.contains("connection") ||
            lower.contains("timeout") ||
            // 12/24 03:13 定期点検 auto-d4ed8156・auto-00c41906・auto-57dbd5a0：同時に動く作業が増え、実行用アプリが前の命令で
            // 塞がっている間のファイル操作が待ちを超えて「実行用アプリが応答しません（stat …）」となり、どの種類にも当たらず
            // 「回復できない停止」で即失敗になった。実行用アプリが一時的に塞がっていただけなので待って続ける。
            lower.contains("実行用アプリが応答しません") ||
            // 12/26 16:32 定期点検：「stream was reset: CANCEL」（提供元が HTTP/2 の流れを途中で打ち切った。OkHttp の StreamResetException）が
            // どの種類にも当たらず「回復できない停止」で 1 回目から失敗になった（24 時間で 2 作業・91 分）。通信が切れただけなので待って続ける。
            lower.contains("stream was reset") ||
            // 12/26 21:32 定期点検：「Nvidia: Unable to resolve host "integrate.api.nvidia.com": No address associated with hostname」
            // （端末の DNS が一時的に引けない。Java の UnknownHostException）がどの種類にも当たらず「回復できない停止」で
            // 1 回目から失敗になった（24 時間で 5 作業・146 分）。通信が一時的に切れただけなので待って続ける。
            lower.contains("unable to resolve host") || lower.contains("no address associated with hostname") ||
            // 12/22 定期点検 auto-64ab61ba ほか 4 件：「Stream stalled - no data received for 90s (timed out)」が
            // どの種類にも当たらず「回復できない停止」で即失敗になった。応答が途切れただけなので待って続ける。
            StreamRetrier.isStallFailure(rawText) -> InterruptionReason.NETWORK_ERROR
        lower.contains("モデル") || lower.contains("provider") || lower.contains("プロバイダ") || lower.contains("llm") ||
            lower.contains("not enabled for this request") ||
            // 12/21 auto-03944d67：モデルが無い道具（repo_browser.print_tree）を呼び、提供元が 400 で返した。モデル側の誤り。
            lower.contains("tool call validation failed") ||
            // 12/22 定期点検 auto-b4857894：動いている間にモデルの選び直しが切り替え先の一覧を入れ替え、使っていた切り替え先が
            // 一覧から外れて「Fallback routing changed」で失敗になった。許可の判定はそのまま（その送信は断る）で、
            // 作業は待ってから新しく選ばれたモデルを起点に続ける。許可外の切り替え先（outside …）は従来どおり失敗。
            lower.contains("fallback routing changed") ||
            // 12/23 12:35 定期点検 auto-0f596bde：12:27:36 のモデルの選び直しで切り替え先の一覧が入れ替わり、17 秒後の次のターンで
            // 使っていたモデル（Nvidia）が「outside this chat's allowed fallback routes」となって回復できない停止→失敗になった
            // （上の「Fallback routing changed」と同じ原因で、文言の出る場所だけが違う）。その送信は従来どおり断り、作業は待ってから
            // 再開する（再開時は新しく選ばれたモデルを起点にする。再開の回数は自動再開の上限で数える）。許可の判定は変えない。
            lower.contains("outside this chat's allowed fallback routes") ||
            // 12/23 17:35 定期点検 auto-69a750dd：「This model is currently experiencing high demand. … Please try again later.」が
            // どの種類にも当たらず「回復できない停止」で即失敗になった。提供元の一時的な混雑なので待って続ける。
            lower.contains("experiencing high demand") || lower.contains("model is overloaded") ||
            // 12/23 18:35 定期点検 auto-38d62925：「Model returned no output at all: the model may be down, rate-limited, or incompatible.」
            // （AgentEngine の空の返答の理由）がどの種類にも当たらず「回復できない停止」で即失敗になった。提供元側の空の返答なので待って続ける。
            lower.contains("returned no output at all") ||
            // 12/23 20:35 定期点検 auto-b1651492：「Model stopped after reasoning without producing an answer.」（同じく AgentEngine の
            // 空の返答の理由。考えただけで答えを出さなかった）がどの種類にも当たらず「回復できない停止」で即失敗になった。上と同じく待って続ける。
            lower.contains("stopped after reasoning without producing an answer") ||
            // 12/26 19:32 定期点検：「Model hit the token limit before producing output.」（AgentEngine の空の返答の理由。考えも答えも出さずに
            // 出力の上限で止まった）がどの種類にも当たらず「回復できない停止」で 1 回目から失敗になった（24 時間で 1 作業）。上と同じく待って続ける。
            lower.contains("token limit before producing output") ||
            lower.contains("upstream server error") || lower.contains("output limit while reasoning") || Regex("http 4\\d\\d|http 5\\d\\d").containsMatchIn(lower) ->
            InterruptionReason.MODEL_PROVIDER_ERROR
        lower.contains("interrupted") || lower.contains("プロセス終了") || lower.contains("process death") ->
            InterruptionReason.PROCESS_DEATH
        else -> InterruptionReason.UNEXPECTED_FAILURE
    }
}

enum class InterruptionReason(
    val label: String,
    val autoReopen: Boolean,
    val permanent: Boolean,
) {
    CONTEXT_LIMIT("コンテキスト上限", autoReopen = true, permanent = false),
    API_QUOTA("API利用制限・クォータ超過", autoReopen = true, permanent = false),
    NETWORK_ERROR("通信エラー", autoReopen = true, permanent = false),
    MODEL_PROVIDER_ERROR("モデル・Providerエラー", autoReopen = true, permanent = false),
    PROCESS_DEATH("アプリプロセス終了", autoReopen = true, permanent = false),
    USER_PAUSED("ユーザーによる一時停止", autoReopen = false, permanent = false),
    UNEXPECTED_FAILURE("実行中の予期しない失敗", autoReopen = true, permanent = false),
}
