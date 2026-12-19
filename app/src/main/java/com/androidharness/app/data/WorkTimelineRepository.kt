package com.androidharness.app.data

import com.androidharness.app.data.db.HarnessDao
import com.androidharness.app.data.db.WorkEventEntity
import com.androidharness.app.data.db.WorkSessionEntity
import com.androidharness.app.data.db.WorkStateEntity
import com.androidharness.app.data.db.WorkTaskEntity
import com.androidharness.app.data.db.WorkTaskPermissionEntity
import com.androidharness.app.data.db.TaskExecutionEntity
import com.androidharness.app.data.db.ExecutionEventEntity
import com.androidharness.app.data.db.JudgmentEntity
import com.androidharness.app.core.JstTimeUtils
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * 作業タイムラインの CRUD リポジトリ。
 *
 * 作業イベント、作業セッション、作業状態、判断履歴を保存・取得する。
 * 発生日時と記録日時を明確に区別し、取得できない日時は null または不明として扱う。
 *
 * システムプロンプト用のフォーマット済みテキストをキャッシュし、同一セッション内の
 * 更新時に自動的に無効化する。これにより毎ラウンドのDBクエリを削減する。
 *
 * キャッシュは LRU 方式で上限（50エントリ）を維持し、
 * DB更新との競合を防止するため更新世代番号を管理する。
 */
open class WorkTimelineRepository(private val dao: HarnessDao) {

    companion object {
        /** 基本ルールの ID の接頭辞（D-2）。 */
        const val BASIC_RULE_ID_PREFIX = "basic-rule-"

        /** 基本ルールの行か。ルールは完了状態で登録され、ID の接頭辞で作業タスクと区別する。 */
        fun isBasicRule(task: WorkTaskEntity): Boolean =
            task.id.startsWith(BASIC_RULE_ID_PREFIX) && task.progressState == TASK_STATE_COMPLETED

        /** Lease の既定有効期限（ミリ秒）。30 秒。 */
        /**
         * Lease の有効期限。実行中の Run は [LEASE_HEARTBEAT_MS] ごとに延長する。
         * 端末のスリープ等で延長が数回遅れても失効しない長さにする。
         */
        const val LEASE_DEFAULT_TTL_MS = 120_000L
        /** 実行中の Run が Lease を延長する間隔。 */
        const val LEASE_HEARTBEAT_MS = 20_000L

        /** サーキットブレーカーのクールダウン時間（ミリ秒）。open → half-open 移行までの待機時間。 */
        const val CIRCUIT_BREAKER_COOLDOWN_MS = 5 * 60 * 1000L

        private const val MAX_CACHE_SIZE = 50

        /** 進捗状態の定数。 */
        const val TASK_STATE_NOT_STARTED = "未着手"
        const val TASK_STATE_IN_PROGRESS = "進行中"
        const val TASK_STATE_COMPLETED = "完了"
        const val TASK_STATE_PAUSED = "中断"
        const val TASK_STATE_FAILED = "失敗"
        /** 計画の承認待ち（PlanApproval）。自動では動かず、親も再開しない。 */
        const val TASK_STATE_AWAITING_APPROVAL = "計画の承認待ち"
        /** 利用者が計画を却下した子タスク。親は計画を立て直す。 */
        const val TASK_STATE_REJECTED = "却下"
        /** 利用者が直接渡した目標の「確認の内容」の承認待ち（GoalIntake）。承認されるまで動かない。 */
        const val TASK_STATE_AWAITING_CHECK_APPROVAL = "確認の承認待ち"

        /**
         * API リクエスト 1 試行の結果文字列。
         *
         * attempt/success/failure_429/failure_other の 4 値だけを返す。
         * 判定ロジックを 1 か所に集約し、呼び出し箇所ごとに表記が揺れないようにする。
         */
        fun apiRequestResult(success: Boolean, rateLimit: Boolean): String = when {
            success -> "success"
            rateLimit -> "failure_429"
            else -> "failure_other"
        }
    }

    /** キャッシュの内部状態（テスト・診断用）。 */
    data class CacheStats(val entries: Int, val generations: Int, val readers: Int)

    /**
     * タイムラインキャッシュ本体。
     *
     * エントリ本体（LRU順序付きLinkedHashMap）と、更新世代番号・読み取り中カウンタを
     * 一つのクラスが単一のロックで管理する。これにより以下を保証する。
     *
     * - 上限超過による追い出し時は世代番号も必ず削除される（管理情報が残らない）
     * - 「世代を進める」→「キャッシュを消す」が不可分で、順序が逆にならない
     * - 削除と登録が並行しても、世代番号とLRU順序が壊れない
     * - 読み取り中のキーの世代は、読み取りが終わるまで保持される
     */
    private inner class TimelineCache {

        private val entries = object : LinkedHashMap<String, String>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
                if (size <= MAX_CACHE_SIZE) return false
                // 読み取り中のキーは、取得開始時の世代との比較に使うため世代を残す。
                val key = eldest?.key
                if (key != null && (readers[key] ?: 0) == 0) generations.remove(key)
                return true
            }
        }

        /** 更新世代番号。DB更新のたびに進む。 */
        private val generations = HashMap<String, Long>()

        /** 取得中の読み手数。0 でなければ世代番号を保持する。 */
        private val readers = HashMap<String, Int>()

        fun get(chatSessionId: String): String? = synchronized(this) { entries[chatSessionId] }

        /**
         * 取得開始。開始時点の世代番号を返す。
         * 読み手数を増やすので、必ず [endRead] と対で呼ぶこと。
         */
        fun beginRead(chatSessionId: String): Long = synchronized(this) {
            readers[chatSessionId] = (readers[chatSessionId] ?: 0) + 1
            generations[chatSessionId] ?: 0L
        }

        /**
         * 取得終了。開始時と世代が一致した場合のみ登録する。
         * 空文字列（DB取得失敗・データなし）は絶対に登録しない。
         */
        fun endRead(chatSessionId: String, text: String, expectedGeneration: Long): Unit = synchronized(this) {
            if (text.isNotEmpty() && (generations[chatSessionId] ?: 0L) == expectedGeneration) {
                entries[chatSessionId] = text
            }
            val remaining = (readers[chatSessionId] ?: 1) - 1
            if (remaining <= 0) {
                readers.remove(chatSessionId)
                // 読み手が去り、キャッシュ本体も無いなら世代情報も破棄する（無限増加の防止）。
                if (entries[chatSessionId] == null) generations.remove(chatSessionId)
            } else {
                readers[chatSessionId] = remaining
            }
        }

        /**
         * 世代を進めてからキャッシュを無効化する（不可分）。
         *
         * 世代を先に進めるのは、DB取得中の読み手が古い結果を
         * キャッシュへ登録してしまうのを防ぐため。
         * 読み手が残っている間は世代番号を保持し、読み手が去った時点で破棄する。
         */
        fun invalidateAndBump(chatSessionId: String?): Unit = synchronized(this) {
            if (chatSessionId == null) return
            generations[chatSessionId] = (generations[chatSessionId] ?: 0L) + 1
            entries.remove(chatSessionId)
            if ((readers[chatSessionId] ?: 0) == 0) generations.remove(chatSessionId)
        }

        fun stats(): CacheStats = synchronized(this) {
            CacheStats(
                entries = entries.size,
                generations = generations.size,
                readers = readers.values.sum(),
            )
        }
    }

    private val cache = TimelineCache()

    /**
     * work_session.id → chatSessionId の解決結果。
     *
     * chatSessionId はセッション作成後に変更されないため、一度解決した値は再利用する。
     * これにより書き込み処理のたびに行っていた「無効化のためだけのDB参照」が不要になる。
     */
    private val sessionIdToChatId = ConcurrentHashMap<String, String>()

    private fun rememberChatSessionId(sessionId: String, chatSessionId: String?) {
        if (chatSessionId != null) sessionIdToChatId[sessionId] = chatSessionId
    }

    /**
     * work_session.id から chatSessionId を解決する。
     * ローカル解決表を優先し、無い場合のみDBを1回だけ引いて記録する。
     */
    private suspend fun resolveChatSessionId(sessionId: String): String? {
        sessionIdToChatId[sessionId]?.let { return it }
        val chatSessionId = dao.getWorkSession(sessionId)?.chatSessionId
        rememberChatSessionId(sessionId, chatSessionId)
        return chatSessionId
    }

    // テスト・診断用（本番コードの動作には影響しない）。
    internal fun cachedTimelineForTest(chatSessionId: String): String? = cache.get(chatSessionId)

    internal fun cacheStatsForTest(): CacheStats = cache.stats()

    // ========================================================================
    // 作業イベント
    // ========================================================================

    /**
     * 作業イベントを記録する。同一イベントの重複登録を防ぐため、dedupKey による重複チェックを行う。
     *
     * @param sessionId 関連する作業セッション ID
     * @param eventType イベントタイプ（例: "started", "planned", "executed", "paused", "resumed", "finished", "error", "verified"）
     * @param description イベントの説明
     * @param eventTimestamp イベント発生時刻（UTC エポックミリ秒）。null の場合は現在時刻を使用。
     *                       取得できない場合は、recordTimestamp と同じ値を使用する。
     * @param relatedMessageId 関連するメッセージ ID（オプション）
     * @param metadata 追加メタデータ JSON（オプション）
     * @return 生成されたイベント ID（重複時は既存イベントの ID を返す）
     */
    suspend fun recordWorkEvent(
        sessionId: String,
        eventType: String,
        description: String,
        eventTimestamp: Long? = null,
        relatedMessageId: String? = null,
        metadata: String? = null,
        dedupKey: String? = null,
    ): String {
        val now = JstTimeUtils.nowEpochMillis()
        // 発生日時が取得できない場合も、記録日時を発生日時として扱わない。
        // 両者は別々に保存する。eventTimestamp が null の場合は now を使用（不明として記録）。
        val ts = eventTimestamp ?: now

        // 重複判定用のキー。明示的に指定された場合はそれを使用し、否则は自動生成。
        val key = dedupKey ?: generateDedupKey(sessionId, eventType, description, ts)

        return run {
            // 既存イベントを確認
            val existing = dao.getWorkEventByDedupKey(key)
            if (existing != null) {
                return@run existing.id
            }

            val id = java.util.UUID.randomUUID().toString()
            dao.insertWorkEvent(
                WorkEventEntity(
                    id = id,
                    sessionId = sessionId,
                    eventType = eventType,
                    eventTimestamp = ts,
                    recordTimestamp = now,
                    description = description,
                    relatedMessageId = relatedMessageId,
                    metadata = metadata,
                    dedupKey = key,
                )
            )
            // DB更新 → 世代を進めてからキャッシュを無効化（無効化のためだけの追加DB参照なし）
            cache.invalidateAndBump(resolveChatSessionId(sessionId))
            id
        }
    }

    /**
     * 重複判定用のキーを生成する。
     * 同一セッション・同一タイプ・同一説明・同一発生日時の組み合わせから決定的なハッシュを作成する。
     */
    private fun generateDedupKey(
        sessionId: String,
        eventType: String,
        description: String,
        eventTimestamp: Long
    ): String {
        val input = "$sessionId|$eventType|$description|$eventTimestamp"
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    suspend fun getWorkEvents(sessionId: String): List<WorkEventEntity> =
        dao.getWorkEvents(sessionId)

    suspend fun getWorkEventsByTimeRange(fromTs: Long, toTs: Long): List<WorkEventEntity> =
        dao.getWorkEventsByTimeRange(fromTs, toTs)

    /**
     * 未完了の作業セッションを取得する。
     * 完了済み (finished) 以外のセッションを対象とする。
     *
     * @param chatSessionId チャットセッション ID（指定時はそのチャットに絞る、null 時は全チャット対象）
     * @return 未完了セッションのリスト（開始日時降順）
     */
    suspend fun getUnfinishedSessions(chatSessionId: String? = null): List<WorkSessionEntity> =
        dao.getUnfinishedSessions(chatSessionId)

    /**
     * キャッシュ付きで作業タイムラインのフォーマット済みテキストを取得する。
     * 同一セッションの更新が発生しない場合はキャッシュを返す。
     * DB取得に失敗した場合は空文字列を返し、古い内容を最新情報として登録しない。
     *
     * @param chatSessionId チャットセッション ID
     * @return フォーマット済みの作業タイムラインテキスト（取得失敗またはデータなしの場合は空文字列）
     */
    suspend fun getTimelineTextCached(chatSessionId: String): String {
        // キャッシュヒット
        cache.get(chatSessionId)?.let { return it }

        // 取得開始時に世代番号を記録（並行更新検出用）
        val startGeneration = cache.beginRead(chatSessionId)
        try {
            val text = buildTimelineText(chatSessionId)
            // 取得中に更新が発生した場合は古い結果をキャッシュへ登録しない
            cache.endRead(chatSessionId, text, startGeneration)
            return text
        } catch (e: kotlinx.coroutines.CancellationException) {
            cache.endRead(chatSessionId, "", startGeneration)
            throw e
        } catch (e: Exception) {
            // DB取得失敗時は空文字列を返し、古いキャッシュを正常な最新情報として扱わない
            cache.endRead(chatSessionId, "", startGeneration)
            return ""
        }
    }

    /**
     * 指定チャットセッションの作業コンテキストを復元する。
     * 過去の作業タイムライン（WorkTimeline）に加え、マスタープランの進捗状況
     * （未完了タスク一覧）を統合したテキストを返す。
     * 新しいチャットで作業を再開する際に、AgentEngine のシステムプロンプトに
     * 注入してコンテキストを復元するために使用する。
     */
    suspend fun restoreContext(chatSessionId: String): String {
        val sb = StringBuilder()
        val timeline = getTimelineTextCached(chatSessionId)
        if (timeline.isNotEmpty()) {
            sb.append(timeline)
        }

        // マスタープラン進捗状況を追加
        val masterPlanId = "24ede8920430421295c2f6d20fde6c40"
        val masterPlan = getWorkTask(masterPlanId)
        if (masterPlan != null) {
            sb.append("\n\n# マスタープラン進捗状況\n")
            sb.append("親タスク: ").append(masterPlan.title).append("（状態: ").append(masterPlan.progressState).append("）\n")
            val unfinished = getUnfinishedWorkTasks()
                .filter { it.parentId == masterPlanId }
            if (unfinished.isNotEmpty()) {
                sb.append("未完了子タスク（").append(unfinished.size).append("件）:\n")
                unfinished.forEach { task ->
                    sb.append("- ").append(task.title).append("（フェーズ: ").append(task.phase ?: "未設定").append(", 状態: ").append(task.progressState).append("）\n")
                }
                sb.append("次のアクション: 未完了タスクのうち、依存が完了したものから順に実行してください。\n")
            } else {
                sb.append("未完了子タスクはありません。マスタープランが完了しています。\n")
            }
        }

        return sb.toString().trimEnd()
    }

    /**
     * 作業タイムラインのテキストをDBから取得してフォーマットする。
     * DBクエリが発生するが、getTimelineTextCached() のみがこのメソッドを呼び出す。
     */
    private suspend fun buildTimelineText(chatSessionId: String): String {
        val sb = StringBuilder()
        val sessions = dao.getWorkSessionsByChat(chatSessionId)
        if (sessions.isEmpty()) return ""

        val session = sessions.first()
        val sessionId = session.id
        val state = dao.getWorkState(sessionId)
        val events = dao.getWorkEvents(sessionId).takeLast(20)
        val judgments = dao.getJudgments(sessionId).takeLast(10)

        sb.append("\n\n# 作業タイムライン（Work Timeline）\n")
        sb.append("## 現在の状態\n")
        if (state != null) {
            sb.append("- フェーズ: ").append(state.currentPhase ?: "不明").append('\n')
            sb.append("- ステータス: ").append(state.currentStatus ?: "不明").append('\n')
            sb.append("- 最終判断: ").append(state.lastJudgment ?: "なし").append('\n')
            sb.append("- 更新日時: ").append(JstTimeUtils.toJstString(state.updatedAt)).append(" (JST)").append('\n')
        } else {
            sb.append("- 作業状態は未記録です。\n")
        }

        sb.append("\n## 作業セッション\n")
        sb.append("- ID: ").append(sessionId).append('\n')
        sb.append("- 状態: ").append(session.status).append('\n')
        session.startedAt?.let { sb.append("- 開始日時: ").append(JstTimeUtils.toJstString(it)).append(" (JST)").append('\n') }
        session.pausedAt?.let { sb.append("- 中断日時: ").append(JstTimeUtils.toJstString(it)).append(" (JST)").append('\n') }
        session.resumedAt?.let { sb.append("- 再開日時: ").append(JstTimeUtils.toJstString(it)).append(" (JST)").append('\n') }
        session.finishedAt?.let { sb.append("- 完了日時: ").append(JstTimeUtils.toJstString(it)).append(" (JST)").append('\n') }
        session.description?.let { sb.append("- 説明: ").append(it).append('\n') }

        sb.append("\n## 過去の作業イベント（直近 20 件）\n")
        if (events.isEmpty()) {
            sb.append("- 作業イベントは記録されていません。\n")
        } else {
            events.forEach { event ->
                sb.append("- [").append(JstTimeUtils.toJstString(event.eventTimestamp)).append(" JST] ")
                    .append(event.eventType).append(": ").append(event.description).append('\n')
            }
        }

        sb.append("\n## 判断履歴（直近 10 件）\n")
        if (judgments.isEmpty()) {
            sb.append("- 判断履歴は記録されていません。\n")
        } else {
            judgments.forEach { judgment ->
                sb.append("- [").append(JstTimeUtils.toJstString(judgment.judgmentAt)).append(" JST] ")
                    .append(judgment.judgmentText).append('\n')
            }
        }

        sb.append("\n---\n")
        sb.append("注: 上記の日時はすべて JST（日本標準時）です。発生日時が不明な情報には推測の日時を付与していません。\n")
        return sb.toString()
    }

    // ========================================================================
    // 作業セッション
    // ========================================================================

    /**
     * 作業セッションを開始する。
     * 中断・完了済みのセッションを再開する場合は、[resumeWorkSession] を使用すること。
     */
    suspend fun startWorkSession(chatSessionId: String?, description: String? = null): String {
        val id = java.util.UUID.randomUUID().toString()
        val now = JstTimeUtils.nowEpochMillis()
        return run {
            dao.insertWorkSession(
                WorkSessionEntity(
                    id = id,
                    chatSessionId = chatSessionId,
                    status = "started",
                    startedAt = now,
                    pausedAt = null,
                    resumedAt = null,
                    finishedAt = null,
                    description = description,
                )
            )
            dao.insertWorkState(
                WorkStateEntity(
                    sessionId = id,
                    currentPhase = "started",
                    lastJudgment = null,
                    currentStatus = "作業開始",
                    latestResult = null,
                    updatedAt = now,
                )
            )
            // 以後の無効化でDBを引かなくて済むように解決結果を記録する
            rememberChatSessionId(id, chatSessionId)
            cache.invalidateAndBump(chatSessionId)
            id
        }
    }

    /**
     * 作業セッションを中断する。
     * 完了済みのセッションは中断できない。
     *
     * @param sessionId 作業セッション ID
     * @param pauseReason 中断理由（オプション）。指定された場合は作業状態に保存される。
     */
    suspend fun pauseWorkSession(sessionId: String, pauseReason: String? = null) {
        val now = JstTimeUtils.nowEpochMillis()
        run {
            val current = dao.getWorkSession(sessionId) ?: return
            // 完了済みは中断不可
            if (current.status == "finished") return
            dao.insertWorkSession(
                current.copy(
                    status = "paused",
                    pausedAt = now,
                    // 開始時刻は上書きしない
                )
            )
            dao.insertWorkState(
                WorkStateEntity(
                    sessionId = sessionId,
                    currentPhase = "paused",
                    currentStatus = "作業中断",
                    updatedAt = now,
                    pauseReason = pauseReason,
                )
            )
            rememberChatSessionId(sessionId, current.chatSessionId)
            cache.invalidateAndBump(current.chatSessionId)
        }
    }

    /**
     * 作業セッションを再開する。
     * 開始時刻は上書きしない。完了済みのセッションは再開できない。
     */
    suspend fun resumeWorkSession(sessionId: String) {
        val now = JstTimeUtils.nowEpochMillis()
        run {
            val current = dao.getWorkSession(sessionId) ?: return
            // 完了済みは再開不可
            if (current.status == "finished") return
            dao.insertWorkSession(
                current.copy(
                    status = "resumed",
                    resumedAt = now,
                    // 開始時刻は上書きしない
                )
            )
            dao.insertWorkState(
                WorkStateEntity(
                    sessionId = sessionId,
                    currentPhase = "resumed",
                    currentStatus = "作業再開",
                    updatedAt = now,
                )
            )
            rememberChatSessionId(sessionId, current.chatSessionId)
            cache.invalidateAndBump(current.chatSessionId)
        }
    }

    /**
     * 作業セッションを完了する。
     * 既に完了済みの場合は何もしない。
     */
    suspend fun finishWorkSession(sessionId: String) {
        val now = JstTimeUtils.nowEpochMillis()
        run {
            val current = dao.getWorkSession(sessionId) ?: return
            if (current.status == "finished") return
            dao.insertWorkSession(
                current.copy(
                    status = "finished",
                    finishedAt = now,
                )
            )
            dao.insertWorkState(
                WorkStateEntity(
                    sessionId = sessionId,
                    currentPhase = "finished",
                    currentStatus = "作業完了",
                    updatedAt = now,
                )
            )
            rememberChatSessionId(sessionId, current.chatSessionId)
            cache.invalidateAndBump(current.chatSessionId)
        }
    }

    suspend fun getWorkSession(id: String): WorkSessionEntity? =
        dao.getWorkSession(id)

    suspend fun getWorkSessionsByChat(chatSessionId: String): List<WorkSessionEntity> =
        dao.getWorkSessionsByChat(chatSessionId)

    // ========================================================================
    // 作業状態
    // ========================================================================

    /**
     * 作業状態を更新する。指定されていないフィールドは既存値を保持する。
     */
    suspend fun updateWorkState(
        sessionId: String,
        currentPhase: String? = null,
        lastJudgment: String? = null,
        currentStatus: String? = null,
        latestResult: String? = null,
    ) {
        val now = JstTimeUtils.nowEpochMillis()
        run {
            val current = dao.getWorkState(sessionId)
            val chatSessionId = resolveChatSessionId(sessionId)
            dao.insertWorkState(
                WorkStateEntity(
                    sessionId = sessionId,
                    currentPhase = currentPhase ?: current?.currentPhase,
                    lastJudgment = lastJudgment ?: current?.lastJudgment,
                    currentStatus = currentStatus ?: current?.currentStatus,
                    latestResult = latestResult ?: current?.latestResult,
                    updatedAt = now,
                )
            )
            cache.invalidateAndBump(chatSessionId)
        }
    }

    suspend fun getWorkState(sessionId: String): WorkStateEntity? =
        dao.getWorkState(sessionId)

    // ========================================================================
    // 判断履歴
    // ========================================================================

    /**
     * 判断履歴を記録する。
     *
     * @param sessionId 関連する作業セッション ID
     * @param judgmentText 判断内容
     * @param judgmentAt 判断時刻（UTC エポックミリ秒）。null の場合は現在時刻を使用。
     * @return 生成された判断 ID
     */
    suspend fun recordJudgment(
        sessionId: String,
        judgmentText: String,
        judgmentAt: Long? = null,
    ): String {
        val id = java.util.UUID.randomUUID().toString()
        val now = JstTimeUtils.nowEpochMillis()
        val ts = judgmentAt ?: now

        return run {
            dao.insertJudgment(
                JudgmentEntity(
                    id = id,
                    sessionId = sessionId,
                    judgmentText = judgmentText,
                    judgmentAt = ts,
                    recordTimestamp = now,
                )
            )
            cache.invalidateAndBump(resolveChatSessionId(sessionId))
            id
        }
    }

    suspend fun getJudgments(sessionId: String): List<JudgmentEntity> =
        dao.getJudgments(sessionId)

    suspend fun getJudgmentsByTimeRange(fromTs: Long, toTs: Long): List<JudgmentEntity> =
        dao.getJudgmentsByTimeRange(fromTs, toTs)

    // ========================================================================
    // 時系列統合検索
    // ========================================================================

    /**
     * 指定時間範囲内のメッセージ・作業イベント・判断を時刻順に統合して取得する。
     */
    suspend fun getTimeline(fromTs: Long, toTs: Long): List<HarnessDao.TimelineEntry> =
        dao.getTimelineByTimeRange(fromTs, toTs)

    // ========================================================================
    // 作業タスク
    // ========================================================================

    /**
     * 作業タスクを登録（更新）する。
     * 同一 ID が既に存在する場合は内容を置き換える。
     */
    suspend fun insertWorkTask(
        id: String,
        parentId: String? = null,
        phase: Int? = null,
        title: String,
        purpose: String? = null,
        completionCondition: String? = null,
        verificationMethod: String? = null,
        progressState: String = TASK_STATE_NOT_STARTED,
        dependsOn: String? = null,
        sessionId: String? = null,
    ): String {
        val now = JstTimeUtils.nowEpochMillis()
        dao.insertWorkTask(
            WorkTaskEntity(
                id = id,
                parentId = parentId,
                phase = phase,
                title = title,
                purpose = purpose,
                completionCondition = completionCondition,
                verificationMethod = verificationMethod,
                progressState = progressState,
                dependsOn = dependsOn,
                sessionId = sessionId,
                createdAt = now,
                updatedAt = now,
            )
        )
        return id
    }

    /**
     * 作業タスクを「存在しない場合だけ」登録する（アプリ起動時の定義登録用）。
     *
     * 既存行の進捗・再試行回数・Lease・セッション紐付け・完了日時は一切変更しない。
     * [insertWorkTask]（REPLACE）は既存行を削除してから挿入するため、親行に使うと
     * 外部キーの ON DELETE CASCADE により子タスクがすべて削除される。起動時の登録には使わないこと。
     *
     * @return true = 新規に登録した、false = 既に存在したため何もしなかった
     */
    suspend fun seedWorkTask(
        id: String,
        parentId: String? = null,
        phase: Int? = null,
        title: String,
        purpose: String? = null,
        completionCondition: String? = null,
        verificationMethod: String? = null,
        progressState: String = TASK_STATE_NOT_STARTED,
        dependsOn: String? = null,
        sessionId: String? = null,
    ): Boolean {
        val now = JstTimeUtils.nowEpochMillis()
        val rowId = dao.insertWorkTaskIfAbsent(
            WorkTaskEntity(
                id = id,
                parentId = parentId,
                phase = phase,
                title = title,
                purpose = purpose,
                completionCondition = completionCondition,
                verificationMethod = verificationMethod,
                progressState = progressState,
                dependsOn = dependsOn,
                sessionId = sessionId,
                createdAt = now,
                updatedAt = now,
            )
        )
        return rowId != -1L
    }

    /**
     * 基本ルールを「存在しない場合だけ」登録する（アプリ起動時用）。既存行は変更しない。
     * 登録内容は [insertBasicRule] と同じ（マスタープラン直下・完了状態）。
     */
    suspend fun seedBasicRule(
        id: String,
        title: String,
        content: String,
        phase: Int? = null,
    ): Boolean = seedWorkTask(
        id = id,
        parentId = "24ede8920430421295c2f6d20fde6c40",
        phase = phase,
        title = title,
        purpose = content,
        progressState = TASK_STATE_COMPLETED,
        dependsOn = null,
        sessionId = null,
    )

    /**
     * 大きな作業を複数の小さなタスクに分解して登録する。
     *
     * 各サブタスクは独立して実行・検証可能な粒度に分解されることを前提とする。
     * 同一 ID のサブタスクが既に存在する場合は内容を置き換える。
     *
     * @param parentId 親タスク ID（分解対象の大きな作業の ID）
     * @param title 大きな作業のタイトル（ログ・表示用）
     * @param purpose 大きな作業の目的（ログ・表示用）
     * @param phase フェーズ番号
     * @param subtasks 分解後のサブタスク定義リスト
     * @return 登録されたサブタスク ID のリスト
     */
    suspend fun decomposeTask(
        parentId: String,
        title: String,
        purpose: String?,
        phase: Int?,
        subtasks: List<SubtaskDefinition>,
    ): List<String> {
        val now = JstTimeUtils.nowEpochMillis()
        return subtasks.map { subtask ->
            dao.insertWorkTask(
                WorkTaskEntity(
                    id = subtask.id,
                    parentId = parentId,
                    phase = phase,
                    title = subtask.title,
                    purpose = subtask.purpose,
                    completionCondition = subtask.completionCondition,
                    verificationMethod = subtask.verificationMethod,
                    progressState = TASK_STATE_NOT_STARTED,
                    dependsOn = subtask.dependsOn,
                    sessionId = null,
                    createdAt = now,
                    updatedAt = now,
                )
            )
            subtask.id
        }
    }

    /** タスク分解用のサブタスク定義。 */
    data class SubtaskDefinition(
        val id: String,
        val title: String,
        val purpose: String?,
        val completionCondition: String?,
        val verificationMethod: String? = null,
        val dependsOn: String? = null,
    )

    open suspend fun getWorkTask(id: String): WorkTaskEntity? = dao.getWorkTask(id)

    /** この会話が、自動で動く作業タスク（phase を持つ）の会話か。 */
    open suspend fun isBackgroundTaskSession(sessionId: String): Boolean =
        dao.getAllWorkTasks().any { it.sessionId == sessionId && it.phase != null }

    /** セッションID に紐付く最新の作業タスクを取得する。 */
    open suspend fun getWorkTaskBySessionId(sessionId: String): WorkTaskEntity? =
        dao.getWorkTaskBySessionId(sessionId)

    suspend fun getWorkTasks(parentId: String? = null): List<WorkTaskEntity> =
        dao.getWorkTasks(parentId)

    suspend fun getUnfinishedWorkTasks(): List<WorkTaskEntity> =
        dao.getUnfinishedWorkTasks()

    suspend fun getWorkTasksByPhase(phase: Int): List<WorkTaskEntity> =
        dao.getWorkTasksByPhase(phase)

    /**
     * 依存するタスクがすべて完了しており、自身も未完了のタスクを返す（実行可能な次タスク）。
     */
    suspend fun getRunnableWorkTasks(): List<WorkTaskEntity> {
        val all = dao.getAllWorkTasks()
        val byId = all.associateBy { it.id }
        val completedIds = all.filter { it.progressState == TASK_STATE_COMPLETED }.map { it.id }.toSet()
        // 次世代 E：優先順位の式（value・urgency・目標への寄与・cost・risk）の高い順に並べる（task_meta が無いものは 0.5）。
        // 実行中のタスクは止めない。次に動かすものを選ぶときだけ効く。
        val goalIds = all.filter { it.phase == null }.map { it.id }.toSet()
        val runnable = all.filter { it.progressState != TASK_STATE_COMPLETED }
            .filter { task ->
                val deps = (task.dependsOn ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }
                deps.all { it in completedIds }
            }
        val scores = runnable.associate { t -> t.id to com.androidharness.app.automation.Discovery.score(
            runCatching { dao.taskMeta(t.id) }.getOrNull(), t.parentId in goalIds) }
        return runnable.sortedByDescending { scores[it.id] ?: 0.5 }
    }

    /**
     * タスクの進捗状態を更新する。完了時に completedAt を記録する。
     */
    suspend fun updateWorkTaskProgress(
        id: String,
        progressState: String,
        completedAt: Long? = null,
    ) {
        val now = JstTimeUtils.nowEpochMillis()
        dao.updateWorkTaskProgress(id, progressState, now, completedAt)
    }

    /** タスクと作業セッションを関連付け、再開時に同セッションを再利用できるようにする。 */
    suspend fun associateWorkTaskSession(taskId: String, sessionId: String) {
        val now = JstTimeUtils.nowEpochMillis()
        dao.associateWorkTaskSession(taskId, sessionId, now)
    }

    /** 原子的に実行権を取得する。true = 取得成功（実行可能）、false = 既に実行中/完了/待機中。 */
    suspend fun claimWorkTask(taskId: String): Boolean {
        val now = JstTimeUtils.nowEpochMillis()
        return dao.claimWorkTask(taskId, now) > 0
    }

    /** API制限等で待機が必要な場合、再試行可能時刻を記録する。 */
    suspend fun setWorkTaskRetryAfter(taskId: String, retryAfter: Long) {
        val now = JstTimeUtils.nowEpochMillis()
        dao.setWorkTaskRetryAfter(taskId, retryAfter, now)
    }

    /** 前回の実行結果（検証の失敗理由など）を記録する。null で消去する。 */
    suspend fun setWorkTaskInterruptionReason(taskId: String, reason: String?) {
        dao.setWorkTaskInterruptionReason(taskId, reason, JstTimeUtils.nowEpochMillis())
    }

    /** プロセス終了後に残った "進行中" タスクを "中断" に戻す（復旧用）。 */
    suspend fun resetStaleInProgress() {
        val now = JstTimeUtils.nowEpochMillis()
        dao.resetStaleInProgress(now)
    }

    /**
     * プロセス終了で残った実行中マーカーを解除する。
     * 実行中マーカー（runState）は同一タスクの二重再開を防ぐためだけに使うため、
     * 起動時には必ず落として孤児化を防ぐ。
     */
    suspend fun resetStaleRunning() {
        val now = JstTimeUtils.nowEpochMillis()
        dao.resetStaleRunning(now)
    }

    // ========================================================================
    // 基本ルール（絶対条件・判断基準）の永続保存
    // ========================================================================

    /**
     * 基本ルールを作業タスクとして登録（更新）する。
     * 同一 ID が既に存在する場合は内容を置き換える。
     * チャットをまたいでも失われないよう、Work Timeline（work_tasks テーブル）に保存する。
     *
     * @param id ルールID。一意である必要がある。
     * @param title ルール名。
     * @param content ルール本文（絶対条件・判断基準）。
     * @param phase フェーズ番号。null の場合はフェーズ未設定。
     */
    suspend fun insertBasicRule(
        id: String,
        title: String,
        content: String,
        phase: Int? = null,
    ): String {
        return insertWorkTask(
            id = id,
            parentId = "24ede8920430421295c2f6d20fde6c40",
            phase = phase,
            title = title,
            purpose = content,
            progressState = TASK_STATE_COMPLETED,
            dependsOn = null,
            sessionId = null,
        )
    }

    /**
     * 登録済みの全基本ルールを取得する。
     * ID が [BASIC_RULE_ID_PREFIX] で始まる行だけを返す（完了した子タスクを混ぜない。D-2）。
     */
    suspend fun getBasicRules(): List<WorkTaskEntity> =
        getWorkTasks(parentId = "24ede8920430421295c2f6d20fde6c40")
            .filter { isBasicRule(it) }
            .sortedBy { it.id }

    /**
     * 指定 ID の基本ルールを取得する。
     */
    suspend fun getBasicRule(id: String): WorkTaskEntity? = getWorkTask(id)

    // ========================================================================
    // タスク実行状態（TaskExecution / ExecutionEvent）
    // ========================================================================

    /** タスク実行の状態。WorkTask の進捗とは別に、個別コマンド・ツール実行の状態を表す。 */
    object TaskExecutionState {
        const val NOT_STARTED = "NOT_STARTED"
        const val RUNNING = "RUNNING"
        const val FINISHED = "FINISHED"
        const val FAILED = "FAILED"
        const val EXIT_UNKNOWN = "EXIT_UNKNOWN"
        const val PROCESS_UNKNOWN = "PROCESS_UNKNOWN"
        const val BLOCKED = "BLOCKED"
    }

    /** 終了コード取得元。 */
    object ExitCodeSource {
        const val ACTUAL = "ACTUAL"
        const val DEFAULT = "DEFAULT"
        const val UNKNOWN = "UNKNOWN"
    }

    /** 実行イベントタイプ。 */
    object ExecutionEventType {
        const val START = "START"
        const val OUTPUT = "OUTPUT"
        const val END = "END"
        const val FAILURE = "FAILURE"
        const val RETRY = "RETRY"
        const val BLOCK = "BLOCK"
    }

    /**
     * 構造化されたタスク実行状態。AI へのコンテキスト提示に使用する。
     *
     * 実行状態と終了結果を分離し、exitCode=null（未取得）と exitCode=0（成功）を明確に区別する。
     */
    data class TaskExecutionStateInfo(
        val id: String,
        val workTaskId: String,
        val commandFingerprint: String,
        val workContextFingerprint: String,
        val executionState: String,
        val exitCode: Int?,
        val exitCodeSource: String,
        val startedAt: Long?,
        val lastOutputAt: Long?,
        val finishedAt: Long?,
        val elapsedTimeMs: Long,
        val silentDurationMs: Long,
        val timeoutAtMs: Long?,
        val lastResult: String?,
        val lastFailureReason: String?,
        val retryReason: String?,
        val nextAction: String?,
        val blockedReason: String?,
        val executionCount: Int,
        val retryCount: Int,
        val updatedAt: Long,
    )

    /** ループ検知の結果。 */
    data class LoopDetectionResult(
        /** ループが検知されたか。 */
        val isLoop: Boolean,
        /** ブロック理由（isLoop=true の場合に設定）。 */
        val blockedReason: String?,
        /** 次に必要な処理（isLoop=true の場合に設定）。 */
        val nextAction: String?,
        /** 直近の同一フィンガープリント実行履歴。 */
        val recentExecutions: List<TaskExecutionEntity>,
    )

    /** 再実行判定の結果。 */
    data class ReexecutionDecision(
        /** 再実行を許可するか。 */
        val allowed: Boolean,
        /** 拒否理由（allowed=false の場合に設定）。 */
        val blockedReason: String?,
        /** 再実行を許可する場合の次アクション。 */
        val nextAction: String?,
    )

    /**
     * 個別のコマンド・ツール実行を記録する。
     * プロセス起動直前に呼ばれ、RUNNING 状態の TaskExecution を作成する。
     */
    suspend fun createTaskExecution(
        id: String,
        workTaskId: String,
        commandFingerprint: String,
        workContextFingerprint: String,
        timeoutAtMs: Long? = null,
    ): String {
        val now = JstTimeUtils.nowEpochMillis()
        dao.insertTaskExecution(
            TaskExecutionEntity(
                id = id,
                workTaskId = workTaskId,
                commandFingerprint = commandFingerprint,
                workContextFingerprint = workContextFingerprint,
                executionState = TaskExecutionState.RUNNING,
                startedAt = now,
                lastOutputAt = null,
                finishedAt = null,
                elapsedTimeMs = 0,
                silentDurationMs = 0,
                timeoutAtMs = timeoutAtMs,
                executionCount = 1,
                updatedAt = now,
            )
        )
        dao.insertExecutionEvent(
            ExecutionEventEntity(
                id = java.util.UUID.randomUUID().toString(),
                taskExecutionId = id,
                eventType = ExecutionEventType.START,
                eventTimestamp = now,
                monotonicElapsedMs = 0,
                detail = "コマンド実行を開始: $commandFingerprint",
                createdAt = now,
            )
        )
        return id
    }

    /**
     * TaskExecution の状態を更新する。
     * 指定しないフィールドは既存値を保持する。
     */
    suspend fun updateTaskExecutionState(
        id: String,
        executionState: String? = null,
        exitCode: Int? = null,
        exitCodeSource: String? = null,
        lastOutputAt: Long? = null,
        finishedAt: Long? = null,
        elapsedTimeMs: Long? = null,
        silentDurationMs: Long? = null,
        lastResult: String? = null,
        lastFailureReason: String? = null,
        retryReason: String? = null,
        nextAction: String? = null,
        blockedReason: String? = null,
        executionCount: Int? = null,
        retryCount: Int? = null,
    ) {
        val now = JstTimeUtils.nowEpochMillis()
        val current = dao.getTaskExecution(id) ?: return
        dao.updateTaskExecution(
            id = id,
            executionState = executionState ?: current.executionState,
            exitCode = exitCode ?: current.exitCode,
            exitCodeSource = exitCodeSource ?: current.exitCodeSource,
            startedAt = current.startedAt,
            lastOutputAt = lastOutputAt ?: current.lastOutputAt,
            finishedAt = finishedAt ?: current.finishedAt,
            elapsedTimeMs = elapsedTimeMs ?: current.elapsedTimeMs,
            silentDurationMs = silentDurationMs ?: current.silentDurationMs,
            timeoutAtMs = current.timeoutAtMs,
            lastResult = lastResult ?: current.lastResult,
            lastFailureReason = lastFailureReason ?: current.lastFailureReason,
            retryReason = retryReason ?: current.retryReason,
            nextAction = nextAction ?: current.nextAction,
            blockedReason = blockedReason ?: current.blockedReason,
            executionCount = executionCount ?: current.executionCount,
            retryCount = retryCount ?: current.retryCount,
            updatedAt = now,
        )
    }

    /**
     * 指定した ID の TaskExecution を構造化情報で取得する。
     */
    suspend fun getTaskExecutionState(id: String): TaskExecutionStateInfo? =
        dao.getTaskExecution(id)?.let { e ->
            TaskExecutionStateInfo(
                id = e.id,
                workTaskId = e.workTaskId,
                commandFingerprint = e.commandFingerprint,
                workContextFingerprint = e.workContextFingerprint,
                executionState = e.executionState,
                exitCode = e.exitCode,
                exitCodeSource = e.exitCodeSource,
                startedAt = e.startedAt,
                lastOutputAt = e.lastOutputAt,
                finishedAt = e.finishedAt,
                elapsedTimeMs = e.elapsedTimeMs,
                silentDurationMs = e.silentDurationMs,
                timeoutAtMs = e.timeoutAtMs,
                lastResult = e.lastResult,
                lastFailureReason = e.lastFailureReason,
                retryReason = e.retryReason,
                nextAction = e.nextAction,
                blockedReason = e.blockedReason,
                executionCount = e.executionCount,
                retryCount = e.retryCount,
                updatedAt = e.updatedAt,
            )
        }

    /**
     * 指定した workTaskId に属する、最新の TaskExecution を取得する。
     */
    suspend fun getLatestTaskExecutionByWorkTask(workTaskId: String): TaskExecutionEntity? =
        dao.getTaskExecutionsByWorkTask(workTaskId).firstOrNull()

    /**
     * 指定した workTaskId に属する、実行中（RUNNING）の TaskExecution を取得する。
     */
    suspend fun getRunningTaskExecutionByWorkTask(workTaskId: String): TaskExecutionEntity? =
        dao.getRunningTaskExecutionByWorkTask(workTaskId)

    /**
     * 同一 commandFingerprint と workContextFingerprint の最新 TaskExecution を取得する。
     * ソース変更後など workContextFingerprint が異なる場合は、別の実行として扱う。
     */
    suspend fun getLatestTaskExecutionByFingerprintAndContext(
        commandFingerprint: String,
        workContextFingerprint: String,
    ): TaskExecutionEntity? =
        dao.getLatestTaskExecutionByFingerprintAndContext(commandFingerprint, workContextFingerprint)

    /**
     * 同一 commandFingerprint の最新 TaskExecution を取得する（workContextFingerprint 不問）。
     */
    suspend fun getLatestTaskExecutionByFingerprint(commandFingerprint: String): TaskExecutionEntity? =
        dao.getLatestTaskExecutionByFingerprint(commandFingerprint)

    /**
     * 実行イベントを記録する。
     */
    suspend fun recordExecutionEvent(
        taskExecutionId: String,
        eventType: String,
        detail: String? = null,
        outputRef: String? = null,
        monotonicElapsedMs: Long = 0,
    ) {
        val now = JstTimeUtils.nowEpochMillis()
        dao.insertExecutionEvent(
            ExecutionEventEntity(
                id = java.util.UUID.randomUUID().toString(),
                taskExecutionId = taskExecutionId,
                eventType = eventType,
                eventTimestamp = now,
                monotonicElapsedMs = monotonicElapsedMs,
                detail = detail,
                outputRef = outputRef,
                createdAt = now,
            )
        )
    }

    /**
     * ループを検知する。
     *
     * 以下を検知する：
     * - 同一コマンドの連続実行（同一 commandFingerprint で executionCount が増加）
     * - 同じ失敗に対する同じ操作（同一 lastFailureReason の繰り返し）
     * - 結果未確定のままの再実行（EXIT_UNKNOWN の状態で再実行を試行）
     * - 調査結果を無視した再調査（前回の失敗理由と今回のコマンドが同一で retryReason が空）
     * - 進捗がないままの作業継続（silentDurationMs が長く、executionState が変化しない）
     * - コマンドを変更して同じ失敗を繰り返す（commandFingerprint は異なるが lastFailureReason が同一）
     *
     * 正当な再実行（workContextFingerprint が変化、retryReason が記録済みなど）はループとみなさない。
     */
    suspend fun detectLoop(
        commandFingerprint: String,
        workContextFingerprint: String,
        currentFailureReason: String? = null,
    ): LoopDetectionResult {
        val recent = dao.getTaskExecutionsByFingerprint(commandFingerprint)
            .takeLast(10)
        if (recent.isEmpty()) {
            return LoopDetectionResult(false, null, null, emptyList())
        }

        val latest = recent.last()
        val sameContext = latest.workContextFingerprint == workContextFingerprint
        val failureReason = currentFailureReason ?: latest.lastFailureReason
        val sameFailure = failureReason != null && failureReason == latest.lastFailureReason

        // 同じ作業環境で同じ失敗が連続している → ループ
        // retryReason が schema に無いため、履歴上の連続失敗回数で判定する（2回失敗済みなら3回目を止める）
        if (sameContext && sameFailure && latest.executionState == TaskExecutionState.FAILED) {
            val consecutiveFailures = recent.asReversed()
                .takeWhile {
                    it.workContextFingerprint == workContextFingerprint &&
                        it.executionState == TaskExecutionState.FAILED &&
                        it.lastFailureReason == failureReason
                }
                .size
            if (consecutiveFailures >= 2) {
                return LoopDetectionResult(
                    isLoop = true,
                    blockedReason = "同じ失敗（$failureReason）が ${consecutiveFailures} 回連続しています。同じ操作の再実行を停止します。",
                    nextAction = "ソース修正・設定変更・コマンド変更など、条件を変えてから再実行してください。",
                    recentExecutions = recent,
                )
            }
        }

        // 結果未確定（EXIT_UNKNOWN）の状態で再実行を試行 → ブロック
        if (latest.executionState == TaskExecutionState.EXIT_UNKNOWN && sameContext) {
            return LoopDetectionResult(
                isLoop = true,
                blockedReason = "前回の実行結果が未確定（終了コード未取得）です。結果を確認するまで再実行できません。",
                nextAction = "ビルド成果物の存在を確認するか、終了コードを取得できる状態で再実行してください。",
                recentExecutions = recent,
            )
        }

        // 実行中（RUNNING）の状態で重複起動を試行 → ブロック
        if (latest.executionState == TaskExecutionState.RUNNING && sameContext) {
            return LoopDetectionResult(
                isLoop = true,
                blockedReason = "同じコマンドが既に実行中です。重複起動は許可されません。",
                nextAction = "現在のプロセスが終了するまで待ち、出力を確認してください。",
                recentExecutions = recent,
            )
        }

        return LoopDetectionResult(false, null, null, recent)
    }

    /**
     * 再実行を許可するか判定する。
     *
     * retryReason が存在するだけでは不十分で、以下を検証する：
     * - 前回から実際に条件が変化したか（workContextFingerprint の変化）
     * - 新しい調査結果があるか
     * - ソース変更や設定変更があるか
     * - 前回の失敗を解決する合理的な根拠があるか
     * - 既存プロセスが実行中ではないか
     * - 前回の実行結果が未確定ではないか
     */
    suspend fun decideReexecution(
        commandFingerprint: String,
        workContextFingerprint: String,
        retryReason: String?,
    ): ReexecutionDecision {
        val latest = dao.getLatestTaskExecutionByFingerprintAndContext(commandFingerprint, workContextFingerprint)

        // 実行中のプロセスがある場合は重複起動防止
        if (latest != null && latest.executionState == TaskExecutionState.RUNNING) {
            return ReexecutionDecision(
                allowed = false,
                blockedReason = "同じコマンドが既に実行中です。",
                nextAction = "現在のプロセスが終了するまで待ってください。",
            )
        }

        // 結果未確定の場合は再実行不可
        if (latest != null && latest.executionState == TaskExecutionState.EXIT_UNKNOWN) {
            return ReexecutionDecision(
                allowed = false,
                blockedReason = "前回の実行結果が未確定です。",
                nextAction = "結果を確認するまで再実行できません。",
            )
        }

        // 初回実行（履歴なし）は許可
        if (latest == null) {
            return ReexecutionDecision(
                allowed = true,
                blockedReason = null,
                nextAction = "初回実行を許可します。",
            )
        }

        // 成功済みコマンドの再実行は許可する（ソース修正後の再ビルド等は正常な作業）
        // 同一失敗の連続は detectLoop が止める。ツール schema に retryReason が無いため、
        // ここで retryReason 必須にすると正当な再実行がすべて止まる。
        if (latest.executionState == TaskExecutionState.FINISHED) {
            return ReexecutionDecision(
                allowed = true,
                blockedReason = null,
                nextAction = "前回成功済み。再実行を許可します。",
            )
        }

        // 失敗済みの再実行も一旦許可する（連続同一失敗は detectLoop 側で停止）
        if (latest.executionState == TaskExecutionState.FAILED ||
            latest.executionState == TaskExecutionState.BLOCKED
        ) {
            return ReexecutionDecision(
                allowed = true,
                blockedReason = null,
                nextAction = "再実行を許可します（連続同一失敗はループ検知で停止します）。",
            )
        }

        // その他の状態で retryReason があり条件が変わっている場合のみ許可
        if (!retryReason.isNullOrBlank() && latest.workContextFingerprint != workContextFingerprint) {
            return ReexecutionDecision(
                allowed = true,
                blockedReason = null,
                nextAction = "再実行を許可します。",
            )
        }

        return ReexecutionDecision(
            allowed = false,
            blockedReason = "再実行条件を満たしていません。",
            nextAction = "コマンドや作業条件を変えるか、前回結果を確認してください。",
        )
    }

    /**
     * 実行中（RUNNING）の TaskExecution を、アプリ再起動後に EXIT_UNKNOWN にリセットする。
     * プロセスは生きていない可能性が高いため、結果未確定として扱う。
     */
    suspend fun resetStaleTaskExecutions() {
        val now = JstTimeUtils.nowEpochMillis()
        dao.resetStaleTaskExecutions(now)
    }

    /**
     * 実行中マーカーを立てる。true = 取得成功（実行を開始してよい）。
     * false の場合は既に別の実行が進行中。
     */
    suspend fun markWorkTaskRunning(taskId: String): Boolean {
        val now = JstTimeUtils.nowEpochMillis()
        return dao.markWorkTaskRunning(taskId, now) > 0
    }

    /** 実行中マーカーを解除する。 */
    suspend fun clearWorkTaskRunning(taskId: String) {
        val now = JstTimeUtils.nowEpochMillis()
        dao.clearWorkTaskRunning(taskId, now)
    }

    /** 通算再試行回数を永続化する（プロセス再起動を跨いで上限を維持する）。 */
    open suspend fun saveWorkTaskRetryCount(taskId: String, retryCount: Int) {
        val now = JstTimeUtils.nowEpochMillis()
        dao.setWorkTaskRetryCount(taskId, retryCount, now)
    }

    /**
     * 通算再試行回数を条件付きで永続化する。
     * 現在の値が expectedCount と一致する場合のみ newCount に更新し、二重加算を防止する。
     *
     * @return true = 更新成功、false = 期待値と不一致（他のスレッドで更新済み）
     */
    open suspend fun saveWorkTaskRetryCountIfExpected(taskId: String, expectedCount: Int, newCount: Int): Boolean {
        val now = JstTimeUtils.nowEpochMillis()
        return dao.setWorkTaskRetryCountIfExpected(taskId, expectedCount, newCount, now) > 0
    }

    /** 再開試行回数を取得する。 */
    suspend fun getResumptionAttemptCount(taskId: String): Int =
        getWorkTask(taskId)?.resumptionAttemptCount ?: 0

    /** 再開試行回数を永続化する。 */
    suspend fun saveResumptionAttemptCount(taskId: String, count: Int) {
        val now = JstTimeUtils.nowEpochMillis()
        dao.setWorkTaskResumptionAttemptCount(taskId, count, now)
    }

    /** サーキットブレーカー状態を取得する。 */
    suspend fun getResumptionCircuitBreaker(taskId: String): String? =
        getWorkTask(taskId)?.resumptionCircuitBreaker

    /** サーキットブレーカー状態を永続化する。 */
    suspend fun saveResumptionCircuitBreaker(taskId: String, state: String?) {
        val now = JstTimeUtils.nowEpochMillis()
        dao.setWorkTaskResumptionCircuitBreaker(taskId, state, now)
    }

    /**
     * サーキットブレーカーが open 状態から half-open に移行すべきかを判定する。
     *
     * open 状態になってからクールダウン時間が経過していれば true。
     * open 以外の状態またはタスクが存在しない場合は false。
     */
    suspend fun shouldTransitionToHalfOpen(taskId: String, now: Long): Boolean {
        val task = getWorkTask(taskId) ?: return false
        if (task.resumptionCircuitBreaker != "open") return false
        return now - (task.updatedAt) >= CIRCUIT_BREAKER_COOLDOWN_MS
    }

    // ========================================================================
    // Lease 制御（排他制御と再開処理フラグの分離）
    // ========================================================================


    /**
     * Lease を取得する。
     *
     * 所有者が null または期限切れの場合のみ取得成功。取得成功時は progressState も
     * 原子的に「進行中」に遷移させ、Lease と実行状態の不整合を防ぐ。
     *
     * @param taskId 対象タスク ID
     * @param ownerId 実行主体を一意に識別する ID（UUID 等）
     * @param ttlMs Lease の有効期限（ミリ秒）。省略時は既定値。
     * @return true = 取得成功、false = 既に他の所有者が保持中または取得不可
     */
    suspend fun acquireLease(taskId: String, ownerId: String, ttlMs: Long = LEASE_DEFAULT_TTL_MS): Boolean {
        val now = JstTimeUtils.nowEpochMillis()
        val expiresAt = now + ttlMs
        // Lease 取得と進捗状態遷移（進行中）を同一 UPDATE 文で原子的に実行する。
        return dao.acquireLease(taskId, ownerId, expiresAt, now) > 0
    }

    /**
     * Lease を解放する。所有者ID が一致する場合のみ解放し、
     * resumptionInProgress フラグもリセットする。
     *
     * @param taskId 対象タスク ID
     * @param ownerId Lease 所有者 ID（一致しない場合は解放しない）
     * @return true = 解放成功、false = 所有者不一致または Lease なし
     */
    suspend fun releaseLease(taskId: String, ownerId: String): Boolean {
        val now = JstTimeUtils.nowEpochMillis()
        return dao.releaseLease(taskId, ownerId, now) > 0
    }

    /**
     * Lease の有効期限を延長する。所有者ID が一致する場合のみ延長する。
     *
     * @param taskId 対象タスク ID
     * @param ownerId Lease 所有者 ID（一致しない場合は延長しない）
     * @param ttlMs 延長後の有効期限（ミリ秒）
     * @return true = 延長成功、false = 所有者不一致または Lease なし
     */
    suspend fun extendLease(taskId: String, ownerId: String, ttlMs: Long = LEASE_DEFAULT_TTL_MS): Boolean {
        val now = JstTimeUtils.nowEpochMillis()
        val expiresAt = now + ttlMs
        return dao.extendLease(taskId, ownerId, expiresAt, now) > 0
    }

    /**
     * 期限切れの Lease をすべて回収する。
     * プロセス終了などで所有者が生存しなくなった場合に安全に回収する。
     *
     * @return 回収した Lease の件数
     */
    suspend fun reclaimExpiredLeases(): Int {
        val now = JstTimeUtils.nowEpochMillis()
        return dao.reclaimExpiredLeases(now)
    }

    /**
     * すべての Lease を回収し、対象タスクを「中断」に戻す。
     * プロセス起動直後（実行中の Run が存在しない時点）にだけ呼ぶこと。
     */
    suspend fun reclaimAllLeases(): Int = dao.reclaimAllLeases(JstTimeUtils.nowEpochMillis())

    /**
     * 再開処理実行中フラグを設定する。所有者ID が一致する場合のみ設定する。
     *
     * @param taskId 対象タスク ID
     * @param ownerId Lease 所有者 ID（一致しない場合は設定しない）
     * @param inProgress true = 再開処理進行中、false = 再開処理完了
     * @return true = 設定成功、false = 所有者不一致
     */
    suspend fun setResumptionInProgress(taskId: String, ownerId: String, inProgress: Boolean): Boolean {
        val now = JstTimeUtils.nowEpochMillis()
        val flag = if (inProgress) 1 else 0
        return dao.setResumptionInProgress(taskId, ownerId, flag, now) > 0
    }

    /**
     * プロセス終了後などで残った再開処理中フラグをリセットする。
     * 期限切れ Lease を持つタスクのフラグを対象とする。
     *
     * @return リセットした件数
     */
    suspend fun resetStaleResumptionInProgress(): Int {
        val now = JstTimeUtils.nowEpochMillis()
        return dao.resetStaleResumptionInProgress(now)
    }

    /**
     * 指定タスクの再開関連フラグをクリアする（所有者チェックなし）。
     * プロセス終了後の復旧や、Lease 期限切れ後のクリーンアップに使用する。
     */
    suspend fun clearResumptionFlags(taskId: String): Int {
        val now = JstTimeUtils.nowEpochMillis()
        return dao.clearResumptionFlags(taskId, now)
    }

    // ========================================================================
    // API 利用制限の計測（レート制限の観測記録）
    // ========================================================================

    /**
     * 制限バケット識別子を組み立てる。
     *
     * 実際のクォータ単位はプロバイダ/アカウント/モデルの組み合わせで決まるため、
     * provider・model に加えて API キーの指紋をバケットに含める。API キー本体は
     * 一切保存・出力しない。指紋が無い呼び出し（テスト等）は "nokey" になる。
     */
    fun rateLimitBucket(provider: String, model: String, apiKeyFingerprint: String? = null): String {
        fun esc(s: String) = s.replace("%", "%25").replace("|", "%7C")
        return "${esc(provider)}|${esc(model)}|${apiKeyFingerprint ?: "nokey"}"
    }

    /**
     * API キーから保存可能な指紋を作る。本体は保持しない。
     * ローテーション時は指紋が変わるため、別バケットとして扱われる。
     */
    fun apiKeyFingerprint(apiKey: String?): String? {
        if (apiKey.isNullOrBlank()) return null
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(apiKey.toByteArray())
        return digest.take(16).joinToString("") { "%02x".format(it) }
    }

    /** メタデータ JSON に文字列を安全に埋め込むためのエスケープ。 */
    private fun jsonEscape(value: String): String = buildString {
        for (c in value) {
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
            }
        }
    }

    /**
     * JSON の文字列リテラル（引用符付き）を組み立てる。
     *
     * バケット文字列には provider 名が含まれるため、必ずこのヘルパー経由で埋め込む。
     * 文字列連結で直接埋め込むと、名前に " や \ が含まれた場合に JSON が壊れて
     * メタデータが読めなくなり、診断・解除判定ができなくなる。
     */
    private fun jsonString(value: String): String = "\"" + jsonEscape(value) + "\""

    /** api_request イベントの保持件数。上限超過分は古い行から削除する。 */
    private val apiRequestKeepLimit = 5000

    /**
     * 保持件数チェック用のカウンタ。
     *
     * recordApiRequest は複数コルーチンから並行して呼ばれるため、
     * 非アトミックな Int では更新が失われて整理タイミングがずれる。
     */
    private val apiRequestWritesSincePrune = java.util.concurrent.atomic.AtomicInteger(0)

    /**
     * API リクエスト 1 回の記録。
     *
     * result には実際の結果（"attempt" / "success" / "failure_429" / "failure_other"）を渡す。
     * 保持件数を超えた場合は古い api_request 行を整理し、診断・集計を壊さない範囲で
     * work_events の肥大化を防ぐ。
     *
     * @return 生成されたイベント ID
     */
    suspend fun recordApiRequest(
        provider: String,
        model: String,
        sessionId: String?,
        result: String, // "attempt" / "success" / "failure_429" / "failure_other"
        retryAfterSeconds: Long? = null,
        requestId: String,
        apiKeyFingerprint: String? = null,
    ): String {
        val now = JstTimeUtils.nowEpochMillis()
        val metadata = buildString {
            append("{")
            append("\"provider\":").append(jsonString(provider)).append(",")
            append("\"model\":").append(jsonString(model)).append(",")
            append("\"keyId\":").append(jsonString(apiKeyFingerprint ?: "nokey")).append(",")
            append("\"result\":").append(jsonString(result)).append(",")
            append("\"retryAfterSeconds\":").append(retryAfterSeconds ?: "null").append(",")
            append("\"requestId\":").append(jsonString(requestId))
            append("}")
        }
        val id = recordWorkEvent(
            sessionId = sessionId ?: "",
            eventType = "api_request",
            description = "API request: $provider/$model → $result",
            eventTimestamp = now,
            metadata = metadata,
            dedupKey = "api_request|$provider|$model|$requestId",
        )
        // 低頻度で整理する（1 回ごとの DB 走査を避ける）。
        if (apiRequestWritesSincePrune.incrementAndGet() >= 200) {
            apiRequestWritesSincePrune.set(0)
            runCatching { pruneApiRequestEvents(apiRequestKeepLimit) }
        }
        return id
    }

    /** 保持件数を超えた api_request 行を古い順に削除する。 */
    suspend fun pruneApiRequestEvents(keep: Int = apiRequestKeepLimit) {
        runCatching { dao.pruneWorkEventsByType("api_request", keep) }
    }

    /**
     * 429 発生時の rate limit hit を記録する。
     *
     * 戻り値は常に hitId（行 ID と同一）。呼び出し元がこの値で解除記録を
     * 対応付けられる。行 ID と hitId を一致させることで、同一ミリ秒の
     * hit/clear でも時刻ではなく ID で確実に対応付けできる。
     *
     * @param hitId 既存の hitId（同一リクエスト実行単位内の複数回 429 を1件に収める場合に指定）
     * @return 記録された hitId
     */
    suspend fun recordRateLimitHit(
        provider: String,
        model: String,
        sessionId: String?,
        error: String,
        retryAfterSeconds: Long?,
        hitId: String? = null,
        apiKeyFingerprint: String? = null,
    ): String {
        val effectiveHitId = hitId ?: java.util.UUID.randomUUID().toString()
        runCatching {
            val now = JstTimeUtils.nowEpochMillis()
            val bucket = rateLimitBucket(provider, model, apiKeyFingerprint)
            val estimatedReset = retryAfterSeconds?.let { now + it * 1000L }
            val metadata = buildString {
                append("{")
                append("\"provider\":\"").append(jsonEscape(provider)).append("\",")
                append("\"model\":\"").append(jsonEscape(model)).append("\",")
                append("\"keyId\":\"").append(apiKeyFingerprint ?: "nokey").append("\",")
                append("\"bucket\":\"").append(jsonEscape(bucket)).append("\",")
                append("\"hitId\":\"").append(effectiveHitId).append("\",")
                append("\"hitAt\":").append(now).append(",")
                append("\"retryAfterSeconds\":").append(retryAfterSeconds ?: "null").append(",")
                append("\"estimatedReset\":").append(estimatedReset ?: "null").append(",")
                append("\"error\":\"").append(jsonEscape(error.take(500))).append("\"")
                append("}")
            }
            val dedupKey = "rate_limit_hit|$bucket|$effectiveHitId"
            if (dao.getWorkEventByDedupKey(dedupKey) == null) {
                dao.insertWorkEvent(
                    WorkEventEntity(
                        id = effectiveHitId,
                        sessionId = sessionId ?: "",
                        eventType = "rate_limit_hit",
                        eventTimestamp = now,
                        recordTimestamp = now,
                        description = "API制限到達: $provider/$model",
                        metadata = metadata,
                        dedupKey = dedupKey,
                    )
                )
                cache.invalidateAndBump(resolveChatSessionId(sessionId ?: ""))
            }
        }
        return effectiveHitId
    }

    /**
     * API 利用制限の解除観測（次の API 成功）を記録する。
     * 解除時刻ではなく、429 発生後の次の API 成功時刻を観測値として保存する。
     *
     * 同一 hitId による重複 cleared 記録は UNIQUE インデックスと dedupKey で防ぐ。
     */
    suspend fun recordRateLimitCleared(
        provider: String,
        model: String,
        sessionId: String?,
        hitId: String? = null,
        apiKeyFingerprint: String? = null,
    ): String {
        val now = JstTimeUtils.nowEpochMillis()
        val effectiveHitId = hitId ?: java.util.UUID.randomUUID().toString()
        val bucket = rateLimitBucket(provider, model, apiKeyFingerprint)
        val dedupKey = "rate_limit_cleared|$bucket|$effectiveHitId"
        val metadata = buildString {
                append("{")
                append("\"provider\":").append(jsonString(provider)).append(",")
                append("\"model\":").append(jsonString(model)).append(",")
                append("\"keyId\":").append(jsonString(apiKeyFingerprint ?: "nokey")).append(",")
                append("\"bucket\":").append(jsonString(bucket)).append(",")
                append("\"hitId\":").append(jsonString(effectiveHitId)).append(",")
                append("\"clearedAt\":").append(now).append("}")
            }
        val id = runCatching {
            recordWorkEvent(
                sessionId = sessionId ?: "",
                eventType = "rate_limit_cleared",
                description = "API制限解除: $provider/$model",
                eventTimestamp = now,
                metadata = metadata,
                dedupKey = dedupKey,
            )
        }.getOrNull() ?: ""
        return id
    }

    /** 記録済みのレート制限観測を取得する（同時刻の行は rowid 順で決定可能にする）。 */
    suspend fun getRateLimitObservations(): List<WorkEventEntity> =
        dao.getWorkEventsByTypeOrdered("rate_limit_hit")

    /** 記録済みのレート制限解除観測を取得する（同時刻の行は rowid 順で決定可能にする）。 */
    suspend fun getRateLimitClearedEvents(): List<WorkEventEntity> =
        dao.getWorkEventsByTypeOrdered("rate_limit_cleared")

    /** バケットに一致する直近の hit を取得する（ID 対応付けの起点）。 */
    suspend fun lastRateLimitHit(provider: String, model: String, apiKeyFingerprint: String? = null): WorkEventEntity? {
        val needle = "\"bucket\":" + jsonString(rateLimitBucket(provider, model, apiKeyFingerprint))
        return getRateLimitObservations()
            .filter { it.metadata?.contains(needle) == true }
            .lastOrNull()
    }

    /** バケットに一致する直近の cleared を取得する。 */
    suspend fun lastRateLimitCleared(provider: String, model: String, apiKeyFingerprint: String? = null): WorkEventEntity? {
        val needle = "\"bucket\":" + jsonString(rateLimitBucket(provider, model, apiKeyFingerprint))
        return getRateLimitClearedEvents()
            .filter { it.metadata?.contains(needle) == true }
            .maxByOrNull { it.eventTimestamp }
    }

    /**
     * 未解除の rate_limit_hit イベントを取得する。
     *
     * 時刻ではなく hitId で対応付けるため、同一ミリ秒の hit/clear でも誤判定しない。
     * provider/model/API キー指紋の組み合わせで制限枠を区別し、別制限枠の成功では解除しない。
     *
     * @return 未解除の hit イベント（存在しない場合は null）
     */
    suspend fun getUnclearedRateLimitHit(provider: String, model: String, apiKeyFingerprint: String? = null): WorkEventEntity? {
        val hit = lastRateLimitHit(provider, model, apiKeyFingerprint) ?: return null
        val bucket = rateLimitBucket(provider, model, apiKeyFingerprint)
        val cleared = dao.getWorkEventByDedupKey("rate_limit_cleared|$bucket|${hit.id}")
        return if (cleared == null) hit else null
    }

    /** 未解除のレート制限ヒットが存在するか。 */
    suspend fun hasUnclearedRateLimitHit(provider: String, model: String, apiKeyFingerprint: String? = null): Boolean =
        getUnclearedRateLimitHit(provider, model, apiKeyFingerprint) != null

    /**
     * バケットを問わず、最も古い未解除の rate_limit_hit を返す。
     *
     * Provider/Model を切り替えた後でも、直前に発生した 429 の解除記録を
     * 元のバケットに対して行えるようにするためのフォールバック。
     * 解除判定は時刻ではなく hitId の集合で行うため、同一ミリ秒の hit/clear でも
     * 取り違えない。
     */
    suspend fun getAnyUnclearedRateLimitHit(): WorkEventEntity? {
        val clearedHitIds = getRateLimitClearedEvents()
            .mapNotNull { jsonStringField(it.metadata, "hitId") }
            .toHashSet()
        return getRateLimitObservations().firstOrNull { it.id !in clearedHitIds }
    }

    /**
     * 記録済み hit のメタデータ（記録時の provider/model/APIキー指紋）を使って解除を記録する。
     *
     * Provider/Model が切り替わっている場合でも、hit と同じバケットに対して
     * rate_limit_cleared を記録するため、解除が「別バケットの成功」で
     * 消費されてしまわない。
     *
     * @return 解除記録のイベント ID。メタデータが読めない場合は null。
     */
    suspend fun clearRateLimitHit(hit: WorkEventEntity, sessionId: String?): String? {
        val provider = jsonStringField(hit.metadata, "provider") ?: return null
        val model = jsonStringField(hit.metadata, "model") ?: return null
        val keyId = jsonStringField(hit.metadata, "keyId")?.takeUnless { it == "nokey" }
        return recordRateLimitCleared(
            provider = provider,
            model = model,
            sessionId = sessionId,
            hitId = hit.id,
            apiKeyFingerprint = keyId,
        )
    }

    /** メタデータ JSON から文字列フィールドを取り出す（JSON パーサを unit test に持ち込まないため最小実装）。 */
    private fun jsonStringField(metadata: String?, key: String): String? {
        if (metadata == null) return null
        val pattern = Regex("\"" + Regex.escape(key) + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
        val raw = pattern.find(metadata)?.groupValues?.get(1) ?: return null
        return buildString {
            var i = 0
            while (i < raw.length) {
                val c = raw[i]
                if (c == '\\' && i + 1 < raw.length) {
                    when (val n = raw[i + 1]) {
                        'n' -> append('\n')
                        'r' -> append('\r')
                        't' -> append('\t')
                        'u' -> {
                            val hex = raw.substring(i + 2, (i + 6).coerceAtMost(raw.length))
                            val code = hex.toIntOrNull(16)
                            if (code != null) append(code.toChar()) else append(n)
                            i += 4
                        }
                        else -> append(n)
                    }
                    i += 2
                } else {
                    append(c)
                    i++
                }
            }
        }
    }

    /** 直近のレート制限ヒット時刻を取得する（再開時の待機時間計算に利用）。 */
    suspend fun lastRateLimitHitAt(provider: String, model: String, apiKeyFingerprint: String? = null): Long? =
        lastRateLimitHit(provider, model, apiKeyFingerprint)?.eventTimestamp

    /**
     * 重複防止付きで rate_limit_hit イベントを記録する。
     *
     * 同一 hitId による重複記録は UNIQUE インデックスと dedupKey で防止する。
     * 記録失敗は例外を投げず、呼び出し元で runCatching で guard される。
     *
     * @param hitId 既存の hitId（同一リクエスト実行単位内の複数回 429 を1件に収める場合に指定）
     * @return 記録された hitId（失敗時も呼び出し側で共有できるよう同じ値を返す）
     */
    suspend fun recordRateLimitHitDedupSafe(
        provider: String,
        model: String,
        sessionId: String?,
        error: String,
        retryAfterSeconds: Long?,
        hitId: String? = null,
        apiKeyFingerprint: String? = null,
    ): String {
        val effectiveHitId = hitId ?: java.util.UUID.randomUUID().toString()
        return runCatching {
            recordRateLimitHit(provider, model, sessionId, error, retryAfterSeconds, hitId = effectiveHitId, apiKeyFingerprint = apiKeyFingerprint)
        }.getOrNull() ?: effectiveHitId
    }

    /**
     * ターミナル失敗後に、未解除の rate_limit_hit を DB に永続化する。
     *
     * AgentEngine のメインループが break で終了する場合でも、
     * 429 の hit 情報が DB に残るよう、このメソッドで明示的に永続化する。
     * 既に記録済みの場合は UNIQUE 制約と dedupKey により重複しない。
     * 記録失敗は実行を停止しない（runCatching で guard）。
     *
     * @param hitId 既に記録済みの hitId（recordRateLimitHit で取得した値）
     */
    suspend fun persistPendingRateLimitHit(
        provider: String,
        model: String,
        sessionId: String,
        hitId: String,
        apiKeyFingerprint: String? = null,
    ) {
        runCatching {
            val now = JstTimeUtils.nowEpochMillis()
            val bucket = rateLimitBucket(provider, model, apiKeyFingerprint)
            val dedupKey = "rate_limit_hit|$bucket|$hitId"
            if (dao.getWorkEventByDedupKey(dedupKey) != null) return
            dao.insertWorkEvent(
                WorkEventEntity(
                    id = hitId,
                    sessionId = sessionId,
                    eventType = "rate_limit_hit",
                    eventTimestamp = now,
                    recordTimestamp = now,
                    description = "API制限到達: $provider/$model (terminal failure)",
                    metadata = "{\"provider\":" + jsonString(provider) + ",\"model\":" + jsonString(model) +
                        ",\"keyId\":" + jsonString(apiKeyFingerprint ?: "nokey") + ",\"bucket\":" + jsonString(bucket) +
                        ",\"hitId\":" + jsonString(hitId) + ",\"hitAt\":" + now + ",\"error\":" +
                        jsonString("rate limit (429/quota)") + "}",
                    dedupKey = dedupKey,
                )
            )
            cache.invalidateAndBump(resolveChatSessionId(sessionId))
        }
    }

    // ========================================================================
    // work_task_permissions: ユーザーの明示的な許可・禁止を構造化データとして永続化
    // ========================================================================

    /** ユーザーの明示的な許可・禁止を記録する。既存の同一キーの有効ルールは失効（supersededBy）とする。 */
    suspend fun recordPermission(
        workspacePath: String,
        projectId: String,
        taskId: String?,
        operation: String,
        decision: String,
        scope: String,
        grantedBy: String,
        grantedAt: Long,
        expiresAt: Long?,
        reason: String?,
        source: String,
    ): String {
        val id = java.util.UUID.randomUUID().toString()
        val now = JstTimeUtils.nowEpochMillis()

        // 同じ workspace/project/operation で有効なルールをすべて失効させる（新しい指示が古い指示を更新する）
        val existing = dao.findActivePermissions(workspacePath, projectId, operation, now)
        existing.forEach { perm ->
            dao.revokePermission(
                id = perm.id,
                revokedAt = now,
                reason = "superseded by new permission $id",
                updatedAt = now,
            )
            // supersededBy を更新（Room の @Insert(onConflict = REPLACE) で上書き）
            dao.insertPermission(
                perm.copy(
                    isActive = 0,
                    revokedAt = now,
                    revokedReason = "superseded by new permission $id",
                    supersededBy = id,
                    updatedAt = now,
                )
            )
        }

        dao.insertPermission(
            WorkTaskPermissionEntity(
                id = id,
                workspacePath = workspacePath,
                projectId = projectId,
                taskId = taskId,
                operation = operation,
                decision = decision,
                scope = scope,
                grantedBy = grantedBy,
                grantedAt = grantedAt,
                expiresAt = expiresAt,
                revokedAt = null,
                revokedReason = null,
                isActive = 1,
                supersededBy = null,
                reason = reason,
                source = source,
                createdAt = now,
                updatedAt = now,
            )
        )
        return id
    }

    /**
     * 指定した操作について、現在有効な許可・禁止判定を取得する。
     * 優先順位: 最新のユーザー明示的決定 > それ以前のユーザー決定 > チェックポイント > 会話ルール > エージェント推測
     *
     * @return 決定文字列 ("allow" / "deny" / "require_approval") または null（該当なし）
     */
    suspend fun getEffectivePermission(
        workspacePath: String,
        projectId: String,
        taskId: String?,
        operation: String,
        now: Long = JstTimeUtils.nowEpochMillis(),
    ): String? {
        // タスク単位の許可を優先（作業単位の継続的な許可）
        taskId?.let { tid ->
            val taskPerms = dao.findActiveTaskPermissions(workspacePath, projectId, tid, operation, now)
            if (taskPerms.isNotEmpty()) {
                return taskPerms.first().decision
            }
        }
        // プロジェクト/操作単位の許可
        val perms = dao.findActivePermissions(workspacePath, projectId, operation, now)
        return perms.firstOrNull()?.decision
    }

    /** 指定した操作について、失効・更新済みのルールをすべて取得する（デバッグ・監査用）。 */
    suspend fun getSupersededOrRevokedPermissions(
        workspacePath: String,
        projectId: String,
        operation: String,
    ): List<WorkTaskPermissionEntity> {
        return dao.findSupersededOrRevokedPermissions(workspacePath, projectId, operation)
    }

    /** すべての有効な許可を失効させる（スコープ外への拡張を防止する際などに使用）。 */
    suspend fun revokeAllActivePermissions(
        workspacePath: String,
        projectId: String,
        operation: String,
        revokedAt: Long,
        reason: String?,
    ) {
        dao.revokeAllActivePermissions(
            workspacePath = workspacePath,
            projectId = projectId,
            operation = operation,
            revokedAt = revokedAt,
            reason = reason,
            updatedAt = revokedAt,
        )
    }
}
