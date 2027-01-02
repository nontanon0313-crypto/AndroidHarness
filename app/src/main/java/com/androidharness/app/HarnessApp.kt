package com.androidharness.app

import android.app.Application
import android.content.Context
import android.webkit.WebView
import androidx.compose.foundation.ComposeFoundationFlags
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.room.Room
import com.androidharness.app.agent.AgentEngine
import com.androidharness.app.agent.TaskExecutionGuard
import com.androidharness.app.agent.TodoStore
import com.androidharness.app.data.ChatBackupManager
import com.androidharness.app.data.CheckpointStore
import com.androidharness.app.data.ErrorRecordRepository
import com.androidharness.app.data.ImageStore
import com.androidharness.app.data.KeyStoreManager
import com.androidharness.app.data.ProviderRepository
import com.androidharness.app.data.SessionRepository
import com.androidharness.app.data.SettingsRepository
import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.AppDatabase
import com.androidharness.app.llm.ProviderFactory
import com.androidharness.app.llm.effectiveApiKey
import com.androidharness.app.tools.ToolRegistry
import com.androidharness.app.workspace.WorkspaceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class HarnessApp : Application() {
    private val memoryScope = kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO)
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        com.androidharness.app.local.GpuDeliveryFactory.attach(this)
    }
    lateinit var container: AppContainer
        private set

    @OptIn(ExperimentalFoundationApi::class)
    override fun onCreate() {
        super.onCreate()
        // Paused LazyColumn prefetch crashes in LayoutNode.onChildRemoved when chat items change.
        ComposeFoundationFlags.isPausableCompositionInPrefetchEnabled = false
        WebView.enableSlowWholeDocumentDraw()
        // Before any workspace is resolved, so no tool ever sees a filtered shared-storage tree.
        com.androidharness.app.data.env.StorageGate.install(packageName,
            granted = { com.androidharness.app.data.env.StorageAccess.isGranted(this) })
        container = AppContainer(this)
        com.androidharness.app.automation.FeatureUsage.attach(this)
        com.androidharness.app.automation.SilentInstaller.abandonAll(this)
        com.androidharness.app.data.env.StorageGate.installPrivilegedRoute { cwd ->
            container.deviceAccess.liveTier(cwd).let {
                it == com.androidharness.app.data.env.ExecutionTier.ROOT || it == com.androidharness.app.data.env.ExecutionTier.PRIVILEGED
            }
        }
        memoryScope.launch { container.settings.ensureRumbleCombo() }
        // A force stop clears every alarm without telling the app, so set them again on each start.
        memoryScope.launch { runCatching { container.reminders.rescheduleAll() } }
        // 基本ルール（絶対条件・判断基準）の永続保存：アプリ起動時にWork Timelineに登録し、
        // チャットをまたいでも失われないようにする。
        memoryScope.launch {
            container.workTimeline.seedBasicRule(
                id = "basic-rule-001",
                title = "出力ループの禁止",
                content = "同じコマンド・同じ操作を繰り返さない。結果未確定のまま再実行しない。ループ検知により同一失敗の連続実行を停止する。",
                phase = 1,
            )
            container.workTimeline.seedBasicRule(
                id = "basic-rule-002",
                title = "コンテキストの永続化",
                content = "作業状態・タスク進捗をWork Timelineに保存し、チャットをまたいでも失われないようにする。",
                phase = 1,
            )
            container.workTimeline.seedBasicRule(
                id = "basic-rule-003",
                title = "依存関係の尊重",
                content = "依存するタスクがすべて完了するまで、後続タスクを実行しない。",
                phase = 1,
            )
            container.workTimeline.seedBasicRule(
                id = "basic-rule-004",
                title = "エラーの記録と再発防止",
                content = "失敗したタスクの原因を記録し、再発防止ルールを保存する。同じ失敗の繰り返しを防ぐ。",
                phase = 1,
            )
            container.workTimeline.seedBasicRule(
                id = "basic-rule-005",
                title = "完了条件の明確化",
                content = "各タスクに完了条件と検証方法を定義し、未検証の完了宣言をしない。",
                phase = 1,
            )
            container.workTimeline.seedBasicRule(
                id = "basic-rule-006",
                title = "解決できない問題は利用者に判断を仰ぐ",
                content = "権限・トークンの権限範囲・未導入のアプリやサービスなど、ハーネス自身で解決できない問題では、" +
                    "待機・同じことの再試行・代替手段の探索（他のアプリや他の DB を探す等）をせず、" +
                    "request_user_decision で作業を止めて利用者の判断を仰ぐ。",
                phase = 1,
            )
            container.workTimeline.seedBasicRule(
                id = "basic-rule-007",
                title = "外の仕組みの導入や設定を勧めない",
                content = "Shizuku などハーネスの外の仕組みが使えないときに、その導入や設定・再接続を利用者に勧めない。" +
                    "使えない命令（pm など）は避けて別の手段で確かめ、どうしてもできなければ、できないことだけを短く伝える。",
                phase = 1,
            )
        }
        // マスタープラン親タスクとフェーズ1子タスクをWork Timelineに登録。
        // チャットをまたいでも失われないよう、DB（work_tasks テーブル）に保持する。
        memoryScope.launch {
            container.workTimeline.seedWorkTask(
                id = "24ede8920430421295c2f6d20fde6c40",
                parentId = null,
                phase = null,
                title = "Android Harness 自律思考AIエージェント化 マスタープラン",
                purpose = "Android Harness アプリを自律思考AIエージェント化するための全フェーズ計画と進捗管理",
                completionCondition = "フェーズ1〜8の全子タスクが完了し、検証済みであること",
                verificationMethod = "WorkTimelineRepository.getUnfinishedWorkTasks() が空リストを返すこと",
                progressState = "進行中",
                dependsOn = null,
                sessionId = null,
            )
            container.workTimeline.seedWorkTask(
                id = "2ae2b13074634a6395b9a853d50db757",
                parentId = "24ede8920430421295c2f6d20fde6c40",
                phase = 1,
                title = "基本ルールの永続保存",
                purpose = "Work Timeline に絶対条件・判断基準となる5件の基本ルールを保存し、チャットをまたいでも失われないようにする",
                completionCondition = "基本ルール5件が work_tasks テーブルに parentId=マスタープランID で登録済みであること",
                verificationMethod = "WorkTimelineRepository.getBasicRules() で5件取得できること",
                progressState = "完了",
                dependsOn = null,
                sessionId = null,
            )
            container.workTimeline.seedWorkTask(
                id = "de5cab45640941e6b18d7cd5db9a669c",
                parentId = "24ede8920430421295c2f6d20fde6c40",
                phase = 1,
                title = "長期タスクの保存",
                purpose = "長期実行タスクの状態と進行状況をDBに保存し、チャットをまたいでも再開可能にする",
                completionCondition = "長期タスク管理用のテーブルおよびRepositoryメソッドが実装され、DBに保存されていること",
                verificationMethod = "DBスキーマに長期タスク関連テーブルが存在し、WorkTimelineRepositoryでCRUD可能であること",
                progressState = "完了",
                dependsOn = "2ae2b13074634a6395b9a853d50db757",
                sessionId = null,
            )
        }
        // 未完了タスクの自律再開：アプリ起動時（およびバックグラウンド復帰）に
        // 依存が完了した未完了タスクを検出してAI作業を再開する。
        container.workResumptionManager.onAppStart()
        // アプリを操作しなくても一定間隔で未完了タスクを拾う（T1-6）。
        com.androidharness.app.automation.ResumptionWorker.schedulePeriodic(this)
        // nightly の後に新しい版を自分で確かめて取ってくる（デバッグ版のみ）。
        com.androidharness.app.automation.CiUpdateWorker.schedulePeriodic(this)
        com.androidharness.app.automation.TermuxWatchdog.schedule(this)
        runCatching { com.androidharness.app.automation.FxSimWatch.onAppStart(this) }
        // 起動（インストール直後を含む）のあと 1 分で 1 回まわす。定期の回が省電力で遅れても、新しい版の初回の処理
        // （通知の出し直し・記録の見直し）を待たせない（12/19：インストール後 25 分、定期の回が来なかった）。
        com.androidharness.app.automation.CiUpdateWorker.scheduleSoon(this)
        // 実行用アプリ（案A）が入っていれば、その中の作業場所を一覧に用意する。
        kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { container.workspace.ensureExecutorProject() }
            com.androidharness.app.diagnostics.ExitDiagnostics.record(this@HarnessApp)
            com.androidharness.app.agent.PlanApproval.appContext = this@HarnessApp
            com.androidharness.app.agent.LeanMode.appContext = this@HarnessApp
            com.androidharness.app.llm.ModelCooldown.appContext = this@HarnessApp
            com.androidharness.app.llm.ModelCooldown.enabled = true
            com.androidharness.app.automation.KnowledgeBase.appContext = this@HarnessApp
            com.androidharness.app.agent.GuardEvents.appContext = this@HarnessApp
            com.androidharness.app.automation.CodeVolume.appContext = this@HarnessApp
            com.androidharness.app.automation.ProductInventory.appContext = this@HarnessApp
            runCatching { com.androidharness.app.agent.BatteryGate.register(this@HarnessApp) }
            // 12/23 利用者「点検は 1 回終わったらしなくていい。新しい提供元を登録したときに、その提供元だけ」：
            // 定期の点検はやめ、提供元が追加・変更されたときだけ動かす（試していないモデルだけを試す）。
            if (container.modelScout.providersChanged()) {
                runCatching { container.modelScout.run(apply = true) }
            } else if (runCatching { container.settings.settings.first().fallbackPolicy.targets.size }.getOrDefault(0) <
                runCatching { container.modelScout.lastResults().count { it.ok } }.getOrDefault(0)) {
                // 12/23：切り替え先が使えるモデルより少ない（上限 40 の時代の並び）なら並べ直す。試験は前回の結果を使い、
                // まだ試していないモデルが無ければ通信はしない（点検の繰り返しではない）。
                runCatching { container.modelScout.run(apply = true) }
            }
            com.androidharness.app.agent.PlanApproval.notifier = { ctx, parent, titles -> com.androidharness.app.agent.PlanApproval.post(ctx, parent, titles) }
            runCatching { container.taskInbox.sync() }
            runCatching { container.resultsReporter.report() }
        }
        // 01/02 利用者「どっちも動いてるけど」：書き戻しとは別の生存通知（5 分ごと・自分の通信と繰り返し）。
        runCatching { com.androidharness.app.automation.Heartbeat.start(this, container.fetchClientForHeartbeat, { container.github.accessToken() }) }
        // CI から取得した APK を端末へ残さない（入れた版のものは開いた時に消し、入れなかったものも 1 日で消す）。
        runCatching { com.androidharness.app.tools.CiBuildResultTool.cleanupDownloadedApks(this) }
        runCatching {
            androidx.work.WorkManager.getInstance(this)
                .enqueueUniqueWork(
                    com.androidharness.app.automation.ResumptionWorker.WORK_NAME,
                    androidx.work.ExistingWorkPolicy.REPLACE,
                    androidx.work.OneTimeWorkRequest.Builder(
                        com.androidharness.app.automation.ResumptionWorker::class.java
                    ).build()
                )
        }
    }
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::container.isInitialized && level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            memoryScope.launch { container.localModels.releaseCachedModel() }
        }
    }
    override fun onLowMemory() {
        super.onLowMemory()
        if (::container.isInitialized) memoryScope.launch { container.localModels.releaseCachedModel() }
    }
}

class AppContainer(val appContext: Context) {
    /** Deep-link channel: run-result notifications deliver a session id here. */
    val pendingSessionId = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 1)
    val pendingSubagentChat = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)
    /** Successful repository imports open their own files, independent of the old chat's workspace. */
    val pendingImportedWorkspace = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Share-target channel: content awaiting a regular Chat destination and draft import. */
    val pendingShare = kotlinx.coroutines.flow.MutableStateFlow<com.androidharness.app.data.PendingShare?>(null)

    /** Selected-code prompt waiting for its specific chat composer. */
    val pendingCodeDraft = kotlinx.coroutines.flow.MutableStateFlow<com.androidharness.app.ui.files.CodeChatDraft?>(null)

    /** Build/test failure prompt waiting for a fresh chat to run it. */
    val pendingAgentPrompt = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** In-app nav channel: a screen asking Settings to scroll to a section. */
    val pendingSettingsScroll = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    val keys = KeyStoreManager(appContext)
    init { com.androidharness.app.llm.ProviderNetwork.settings = keys::providerProxy }
    val settings = SettingsRepository(appContext)

    /** Durable request log; opened lazily so a user who never enables it pays nothing. */
    val debugLog: com.androidharness.app.llm.debug.DebugLogRepository by lazy {
        com.androidharness.app.llm.debug.DebugLogRepository(
            com.androidharness.app.llm.debug.DebugLogDatabase.open(appContext).dao(),
        ) { id -> db.dao().session(id)?.title }
    }

    @Volatile private var debugPersist = false

    init {
        // Provider debug console: persisted switches. History lives in its own database,
        // so nothing has to be restored into memory at startup.
        val debugCapture = com.androidharness.app.llm.debug.DebugCapture
        // The file-based archive is gone; drop its leftover so no old log lingers.
        runCatching { java.io.File(appContext.filesDir, "provider-debug-traces.enc").delete() }
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
            settings.settings.collect { value ->
                debugCapture.enabled = value.debugConsoleEnabled
                debugCapture.captureBodies = value.debugConsoleBodies
                debugPersist = value.debugConsolePersist && value.debugConsoleEnabled
            }
        }
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
            // A live stream republishes every half second; debounce the write so a
            // running answer does not hit SQLite on every event.
            var pending: kotlinx.coroutines.Job? = null
            debugCapture.store.traces.collect { traces ->
                if (!debugPersist) return@collect
                pending?.cancel()
                pending = launch {
                    kotlinx.coroutines.delay(800)
                    debugLog.save(traces)
                    debugLog.prune()
                }
            }
        }
    }
    private val configurationRevision = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val pluginManager = com.androidharness.app.plugins.PluginManager(appContext, configurationRevision,
        com.androidharness.app.plugins.PluginDownloads(githubToken = { github.accessToken() })) { pluginRuntime }
    private val pluginRuntime by lazy {
        object : com.androidharness.app.plugins.PluginRuntime {
            override val ready get() = linuxEnv.isReady
            override suspend fun available(wanted: List<String>): List<String> {
                val index = linuxEnv.getPackageIndex()
                // A fresh environment needs its core shell before any runtime can start.
                val core = if (linuxEnv.bashExecutable() == null) linuxEnv.corePackages else emptyList()
                return (core + wanted).distinct().filter { it in index }
            }
            override suspend fun install(packages: List<String>, requester: String,
                progress: suspend (com.androidharness.app.data.env.PackageInstallStatus) -> Unit) {
                if (packages.isNotEmpty()) linuxEnv.install(packages, requester, progress).getOrThrow()
            }
            override fun process(command: String) = linuxEnv.shellProcessBuilder(command)
        }
    }
    val configuration = com.androidharness.app.config.HarnessConfigRepository(appContext, keys, pluginManager, configurationRevision)
    val pluginHooks = com.androidharness.app.config.PluginHooks(appContext) { linuxEnv.shellProcessBuilder(it) }
    init {
        // Plugins with automatic updates are checked shortly after start, away from the first screen's work.
        kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            kotlinx.coroutines.delay(30_000)
            runCatching { pluginManager.autoUpdate() }
        }
    }
    internal val runtimePolicy = AppRuntimePolicy(appContext, settings)
    /** Voice providers (speech-to-text and text-to-speech) with per-provider keys. */
    val voiceProviders = com.androidharness.app.data.audio.VoiceProviderRepository(appContext, keys)
    /** Microsoft Edge voice catalogue, cached on disk for a day. */
    val edgeVoices = com.androidharness.app.data.audio.EdgeVoiceCatalog(appContext)
    /** Keeps the advertised Edge build current so read-aloud is not refused. */
    val edgeVersion = com.androidharness.app.data.audio.EdgeVersionProvider(appContext)
    /** Reads assistant replies with Android TTS or the selected voice provider. */
    val tts = com.androidharness.app.data.audio.TtsController(appContext, settings, keys, voiceProviders, edgeVoices, edgeVersion)
    internal val editorScope = kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    internal val editorDrafts = com.androidharness.app.ui.files.EditorDraftStore(
        java.io.File(appContext.noBackupFilesDir, "editor-drafts"), editorScope)
    internal val editorTabs = com.androidharness.app.ui.files.EditorTabsStore(
        java.io.File(appContext.noBackupFilesDir, "editor-tabs"), editorScope)
    val localModels = com.androidharness.app.local.LocalModelManager(appContext)
    val chatGpt = com.androidharness.app.chatgpt.ChatGptAccounts(keys::chatGptCredentials, keys::putChatGptCredentials,
        onConnected = { config ->
            settings.setActiveSelection(config.id, config.model)
        }, onDisconnected = { id ->
            runManager.runningSessionIds.value.filter {
                val saved = runManager.controls.flow(it).value
                saved.provider?.id == id || id in saved.usedProviderIds ||
                    runManager.subagents.runs.value.any { run -> run.sessionId == it && run.status.active && run.providerId == id }
            }
                .forEach { runManager.stopAndJoin(it) }
        })
    val providers: ProviderRepository = ProviderRepository(appContext, keys, localModels, chatGpt, settings)

    init {
        com.androidharness.app.llm.RotatingKeyProvider.pools = providers::controls
        ProviderFactory.chatGptProvider = com.androidharness.app.chatgpt.ChatGptProvider(chatGpt::accessToken,
            modelEntry = { id, model -> chatGpt.state.value.accounts.firstOrNull { it.providerId == id }?.models?.firstOrNull { it.id == model } })
        com.androidharness.app.llm.ModelCatalog.chatGptModels = { chatGpt.refreshModels(it) }
        ProviderFactory.localProvider = com.androidharness.app.local.LocalModelProvider(localModels) {
            settings.settings.first().localModelAgentContext
        }
    }
    val screenshotPolicy = com.androidharness.app.data.ScreenshotPolicy()

    private val db = Room.databaseBuilder(appContext, AppDatabase::class.java, "harness.db")
        .addMigrations(
            AppDatabase.MIGRATION_26_27, AppDatabase.MIGRATION_27_28, AppDatabase.MIGRATION_28_29, AppDatabase.MIGRATION_29_30, AppDatabase.MIGRATION_25_26, AppDatabase.MIGRATION_24_25, AppDatabase.MIGRATION_23_24, AppDatabase.MIGRATION_22_23, AppDatabase.MIGRATION_21_22, AppDatabase.MIGRATION_20_21, AppDatabase.MIGRATION_19_20, AppDatabase.MIGRATION_18_19, AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6,
            AppDatabase.MIGRATION_6_7, AppDatabase.MIGRATION_7_8,
            AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10, AppDatabase.MIGRATION_10_11, AppDatabase.MIGRATION_11_12, AppDatabase.MIGRATION_12_13, AppDatabase.MIGRATION_13_14, AppDatabase.MIGRATION_14_15, AppDatabase.MIGRATION_15_16, AppDatabase.MIGRATION_16_17, AppDatabase.MIGRATION_17_18,
            AppDatabase.MIGRATION_30_31, AppDatabase.MIGRATION_31_32, AppDatabase.MIGRATION_32_33,
            AppDatabase.MIGRATION_33_34, AppDatabase.MIGRATION_34_35, AppDatabase.MIGRATION_35_36, AppDatabase.MIGRATION_36_37, AppDatabase.MIGRATION_37_38, AppDatabase.MIGRATION_38_39, AppDatabase.MIGRATION_39_40, AppDatabase.MIGRATION_40_41,
        )
        .addCallback(AppDatabase.OVERSIZED_ROW_SANITIZER)
        // Only kicks in when no migration path exists (pre-v4 databases);
        // the v4→v5 path above preserves sessions and usage totals.
        .fallbackToDestructiveMigration(true)
        .build()
    val images = ImageStore(appContext)
    val sessions = SessionRepository(db, images)
    val workTimeline = WorkTimelineRepository(db.dao())
    /** 障害記録・回路遮断器。クラッシュ・例外・タイムアウト・API エラー・ビルド失敗を構造化して保存する。 */
    val errorRecordRepository = ErrorRecordRepository(db.dao())
    val memory = com.androidharness.app.data.MemoryRepository(db, settings)
    val chatModels = com.androidharness.app.data.ChatModelRepository(settings, providers, sessions)
    suspend fun startChatAgent(profile: com.androidharness.app.data.ChatAgentProfile): String {
        profile.validated()
        val id = sessions.createSession(profile.name, workspace.currentProjectOnce().id,
            com.androidharness.app.data.ConversationConfig(kind = com.androidharness.app.data.ConversationKind.CHAT, agent = profile))
        chatModels.initialize(id)
        settings.setLastActiveSessionId(id)
        return id
    }

    private suspend fun canRecallChat(from: String?, target: String): Boolean {
        val source = from?.let { sessions.session(it) } ?: return false
        val destination = sessions.session(target) ?: return false
        val config = com.androidharness.app.data.ConversationConfig.decode(source.conversationJson)
        return com.androidharness.app.data.ChatHistoryPolicy.canRead(config,
            com.androidharness.app.data.ConversationConfig.decode(destination.conversationJson), settings.settings.first())
    }
    val chatBackup by lazy { ChatBackupManager(db, appContext, workspace) }
    val snippets = com.androidharness.app.data.SnippetRepository(db.dao())

    val sshConnections = com.androidharness.app.workspace.SshConnections(keys)
    val workspace = WorkspaceManager(appContext, db.dao(), sshConnections)
    val fileHistory = com.androidharness.app.data.WorkspaceFileHistory(java.io.File(appContext.filesDir, "workspace-file-history"))
    val checkpoints = CheckpointStore(db.dao(), fileHistory)

    val todoStore = TodoStore()
    val repoMap = com.androidharness.app.repomap.RepoMapCache()
    private val fetchClient = OkHttpClient()
    /** 01/02 生存通知（Heartbeat）用。接続の設定は Heartbeat 側で自分用に作る。 */
    val fetchClientForHeartbeat: OkHttpClient get() = fetchClient
    val linuxEnv =
        com.androidharness.app.data.env.LinuxEnvironmentManager(appContext) { keys.githubToken() }
    val wirelessAdb = com.androidharness.app.data.env.adb.WirelessAdbManager(appContext)
    val shizuku = com.androidharness.app.data.env.ShizukuManager(appContext, wireless = wirelessAdb)
    val dhizuku = com.androidharness.app.data.env.DhizukuManager(appContext)
    val deviceAccess = com.androidharness.app.data.env.DeviceAccessManager(appContext, shizuku, linuxEnv,
        projectForSession = { sessions.session(it)?.projectId }, dhizuku = dhizuku)
    val shellRouter = com.androidharness.app.data.env.ShellTierRouter(appContext, shizuku, linuxEnv, deviceAccess)
    val codeGraph = com.androidharness.app.data.env.CodeGraphManager(linuxEnv, shellRouter)
    private val deployScope = kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        // Package-set changes must invalidate the deployed-copy cache, or the
        // privileged tier keeps serving the old toolchain until a restart.
        // The new package set is also re-staged and deployed right away, in the
        // background, so the work overlaps the model's next turn instead of
        // stalling the first privileged shell command after an install.
        linuxEnv.deployStateListener = {
            shizuku.invalidateDeployState()
            if (shizuku.state.value == com.androidharness.app.data.env.ShizukuState.GRANTED &&
                shizuku.serviceState.value.isReady
            ) {
                deployScope.launch {
                    runCatching { linuxEnv.ensureShellDeploy(shizuku) }
                        .onFailure { android.util.Log.e("HarnessApp", "background shell-tier deploy failed", it) }
                }
            }
        }
    }

    val updates = com.androidharness.app.data.update.UpdateManager(appContext, deviceAccess)
    internal val sync by lazy { com.androidharness.app.data.transfer.SyncManager(keys, sshConnections) { fs, action ->
        runManager.withIdleWorkspace(fs, "Stop running tasks in this workspace before syncing files.", action)
    } }
    internal val ftpShare by lazy { com.androidharness.app.data.transfer.FtpShareManager(appContext) { fs, action ->
        runManager.withIdleWorkspace(fs, "Stop running tasks in this workspace before changing shared files.", action)
    } }
    val backgroundProcesses = com.androidharness.app.data.BgProcessStore(
        appContext, linuxEnv, shizuku, workspaceRoot = workspace.appPrivateRoot, deviceAccess = deviceAccess,
    )

    init { deviceAccess.stopBackgroundTasks = backgroundProcesses::stopPrivilegedTasks }

    @Volatile
    private var projectSkillsDir: java.io.File? = null
    private val disabledSkills = AtomicReference<Set<String>>(emptySet())
    private val webSearchProvider = AtomicReference("keyless")
    private val disabledSearchProviders = AtomicReference<Set<String>>(emptySet())
    private val searchKeyMigrated = AtomicBoolean(false)

    /**
     * Every search provider web_search may use, resolved per call so Settings changes
     * apply to the very next search without a restart. Tool descriptions read this
     * without rotating keys so listing the tools does not skip a key's turn.
     */
    val searchSetup: com.androidharness.app.tools.SearchSetup
        get() = buildSearchSetup(disabledSearchProviders.get(), rotate = false)

    /** The provider web_fetch borrows page extraction from: Tavily when it is on, else the first ready one. */
    val searchApiConfig: com.androidharness.app.tools.SearchApiConfig?
        get() = searchSetup.let { it.config("tavily") ?: it.apis.firstOrNull() }

    private fun buildSearchSetup(disabled: Set<String>, rotate: Boolean): com.androidharness.app.tools.SearchSetup {
        val apis = com.androidharness.app.tools.SearchProviders.apis.filter { it.id !in disabled }.mapNotNull { info ->
            searchApiConfigFor(info.id, rotate).takeIf { it.keys.isNotEmpty() || info.sharedKey != null }
        }
        return com.androidharness.app.tools.SearchSetup(apis, keyless = com.androidharness.app.tools.SearchProviders.KEYLESS !in disabled)
    }

    /**
     * Enabled keys in this call's order: rotation moves the start key, the rest are
     * failover. Tool descriptions read it without [rotate] so they do not skip a turn.
     */
    private fun searchApiConfigFor(provider: String, rotate: Boolean = true): com.androidharness.app.tools.SearchApiConfig {
        val pool = runCatching { keys.searchKeyPool(provider) }.getOrNull()
            ?: return com.androidharness.app.tools.SearchApiConfig(provider, keys.searchApiKey(provider).orEmpty())
        val ordered = (if (rotate) com.androidharness.app.llm.RotatingKeyProvider.orderedKeys("search:$provider", pool)
            else pool.keys.filter { it.enabled }).map { it.value }
        return com.androidharness.app.tools.SearchApiConfig(provider, ordered.firstOrNull().orEmpty(), ordered.drop(1))
    }

    private suspend fun resolveSearchSetup(): com.androidharness.app.tools.SearchSetup {
        val current = settings.settings.first()
        keys.migrateLegacySearchKey(current.webSearchProvider)
        webSearchProvider.set(current.webSearchProvider)
        disabledSearchProviders.set(current.disabledSearchProviders)
        return buildSearchSetup(current.disabledSearchProviders, rotate = true)
    }

    private suspend fun resolveSearchApiConfig(): com.androidharness.app.tools.SearchApiConfig? =
        resolveSearchSetup().let { it.config("tavily") ?: it.apis.firstOrNull() }

    private val cavemanSettings = AtomicReference(com.androidharness.app.data.AppSettings())
    val skills = com.androidharness.app.skills.SkillStore(
        bundled = com.androidharness.app.skills.SkillAssets.load(appContext.assets),
        userDir = java.io.File(appContext.filesDir, "skills").apply { mkdirs() },
        projectDir = { projectSkillsDir },
        disabled = { disabledSkills.get() },
        optionalBundled = {
            if (cavemanSettings.get().cavemanInstalled) com.androidharness.app.caveman.CavemanPolicy.skills else emptyMap()
        },
    )
    val browser = com.androidharness.app.browser.BrowserController(appContext, images)
    /** CI の結果確認と成果物のインストール（T2-5）。ツールと、nightly 後の自動確認（CiUpdateWorker）で共用する。 */
    /** 実行用アプリ（案A）へ道具一式を渡す。作業場所（ExecutorFs）のシェルからも使う。 */
    val executorEnvSync = com.androidharness.app.executor.ExecutorEnvSync(appContext, linuxEnv)
        .also {
            com.androidharness.app.executor.ExecutorRuntime.envSync = it
            com.androidharness.app.executor.ExecutorRuntime.envSyncFactory = { pkg ->
                com.androidharness.app.executor.ExecutorEnvSync(appContext, linuxEnv, com.androidharness.app.executor.ExecutorClient(appContext, pkg))
            }
        }
        .also {
            // 案A / A5：実行用アプリが入っていれば、本体の権限でのコマンド実行を止める。
            com.androidharness.app.tools.WorkspaceToolRouting.executorInstalled =
                { com.androidharness.app.executor.ExecutorClient(appContext).isInstalled() }
        }
    /** 確認用アプリ（案A / A3）。完了の確認コマンドを、作業場所の写しに対して実行する。 */
    /** 12/31 E-1d：確認用アプリへ頼んで結果を待っている確認の命令の数（記録だけ）。 */
    private val verifyInFlight = java.util.concurrent.atomic.AtomicInteger(0)
    val executorVerifier = com.androidharness.app.executor.ExecutorVerifier(
        com.androidharness.app.executor.ExecutorClient(appContext, com.androidharness.app.executor.ExecutorClient.VERIFIER_PACKAGE),
        com.androidharness.app.executor.ExecutorEnvSync(appContext, linuxEnv,
            com.androidharness.app.executor.ExecutorClient(appContext, com.androidharness.app.executor.ExecutorClient.VERIFIER_PACKAGE)),
        java.io.File(appContext.filesDir, "diagnostics/verify"),
    )
    val ciBuildResult = com.androidharness.app.tools.CiBuildResultTool(fetchClient, { github.accessToken() }, appContext)
    /** 作業タスクの受け取り口（自動ループ）。main の docs/autonomy/tasks の JSON を拾って登録する。 */
    /** 使えるモデルを探して自動で選ぶ（12/15）。 */
    /** 自動レビュー（12/17）：AI のプルリクエストにレビューのタスクを作る。 */
    val reviewWatcher: com.androidharness.app.automation.ReviewWatcher =
        com.androidharness.app.automation.ReviewWatcher(fetchClient, { github.accessToken() }, appContext, db.dao())
    /** 次世代 B：経験の記録（完了・失敗した作業タスクごとに 1 件）。 */
    val experienceRecorder = com.androidharness.app.automation.ExperienceRecorder(db.dao())
    /** 見回り（Housekeeping）などが DB を直接使うための入口。 */
    val dao: com.androidharness.app.data.db.HarnessDao get() = db.dao()
    val learner: com.androidharness.app.automation.Learner = com.androidharness.app.automation.Learner(appContext, providers, settings, db.dao())
        .also { com.androidharness.app.automation.KnowledgeBase.dao = db.dao() }
    /** 成果物の通知・通知でのマージ・使用量の日次のまとめ（12/17）。 */
    val supervision: com.androidharness.app.automation.Supervision = com.androidharness.app.automation.Supervision(
        fetchClient, { github.accessToken() }, appContext, db.dao(), workspace)
    val modelScout: com.androidharness.app.automation.ModelScout = com.androidharness.app.automation.ModelScout(appContext, providers, settings)
    val taskInbox: com.androidharness.app.automation.TaskInbox = com.androidharness.app.automation.TaskInbox(fetchClient, { github.accessToken() }, appContext, db.dao(),
        hasTool = { name -> runCatching { registry.get(name) != null }.getOrDefault(false) })
    /** 結果の書き戻し（自動ループ）。harness-results ブランチに試験タスクの結果を書く。 */
    val resultsReporter: com.androidharness.app.automation.ResultsReporter = com.androidharness.app.automation.ResultsReporter(fetchClient, { github.accessToken() }, appContext, db.dao())

    val registry: ToolRegistry = ToolRegistry.default(
        fetchClient, todoStore, backgroundProcesses, linuxEnv, shizuku, shellRouter, skills, codeGraph,
        imageStore = images,
        browserController = browser,
        searchApi = { searchApiConfig },
        searchApiRefresh = ::resolveSearchApiConfig,
        searchSetup = { searchSetup },
        searchSetupRefresh = ::resolveSearchSetup,
        artifactLoader = sessions::artifacts,
        toolOutputLoader = sessions::toolOutput,
        fileHistory = fileHistory,
        memory = memory,
        dhizuku = dhizuku,
        deviceAccess = deviceAccess,
        // Declared below; resolved on each call, after construction.
        pullRequests = { githubRepositories },
        sessionMessages = { sessions.messages(it) },
        appSettings = settings,
        plugins = pluginManager,
        workTimelineRepository = workTimeline,
        sessionRepository = sessions,
        // T2-5: CI の結果確認と成果物のインストール。github は下で宣言され、呼び出し時に解決する。
        extraTools = listOf(ciBuildResult, com.androidharness.app.executor.ExecutorCheckTool(appContext, executorEnvSync),
            com.androidharness.app.automation.LoopStatusTool(appContext, taskInbox, resultsReporter),
            // 段階 2-1b-3：作業から自分の直しを提案として出す（決まりは判定側が当てる）。
            com.androidharness.app.automation.SelfPatchTool(appContext, resultsReporter),
            // フェーズ 8 子 3 の計算の道具（CalcTool）は 01/01 14:25 に片付けた：見せた 6,985 回で使われたのは 1 回、案内 51 回でも 1 回。
            // 作業は計算を shell の python で行っており（692 回）、推論で数を出す誤りを防ぐ目的は満たされている（docs/autonomy/TOOLS.md）。
            // 12/31 実行フロー：手順をまとめて渡し、ハーネスがモデルを呼ばずに実行する（実行フローの組の作業にだけ見せる）。
            com.androidharness.app.agent.RunSteps.RunStepsTool(),
            com.androidharness.app.automation.ModelScoutTool(modelScout),
            // 深い調査・グラフとダッシュボード（12/17）。
            com.androidharness.app.tools.ResearchCollectTool { registry },
            com.androidharness.app.tools.MakeDashboardTool(),
            com.androidharness.app.automation.ProposeGoalTool(db.dao(), appContext),
            // 案A / A4：隔離作業場所の Git の取得と送信は本体が仲介する。
            com.androidharness.app.executor.IsolatedGitCloneTool(shellRouter, appContext.cacheDir, { github.accessToken() }),
            com.androidharness.app.executor.IsolatedGitPushTool(shellRouter, appContext.cacheDir, { github.accessToken() })),
        // Declared below; resolved on each call, after construction.
        automations = com.androidharness.app.tools.AutomationToolHost(
            target = { sid ->
                val session = sessions.session(sid)
                val project = session?.projectId?.let { db.dao().project(it) }
                if (project == null) null else {
                    val provider = runManager.controls.flow(sid).value.provider
                    com.androidharness.app.tools.AutomationTarget(project.id, project.name, provider?.id, provider?.model)
                }
            },
            manager = { automation },
        ),
    )
    val mcp = com.androidharness.app.tools.mcp.McpManager(appContext, linuxEnv, keys, codeGraph, configuration)
    val github = com.androidharness.app.github.GitHubAuth(BuildConfig.GITHUB_CLIENT_ID,
        keys::githubCredential, keys::putGitHubCredential, { refreshGitHubAuth() })
    fun routedProvider(): com.androidharness.app.llm.LlmProvider =
        com.androidharness.app.llm.FallbackProvider(
                factory = ProviderFactory::create,
                resolve = { target ->
                    providers.providers.first().firstOrNull { it.id == target.providerId && it.enabled }
                        ?.takeIf { provider -> com.androidharness.app.llm.ProviderModelSearch.models(provider, providers.catalog(target.providerId)).any { it.id == target.model } }
                        ?.copy(model = target.model)
                },
                keyFor = { config ->
                    if (config.id == com.androidharness.app.llm.HarnessProvider.ID) providers.harnessApiKey()
                    else {
                        val live = providers.providers.first().firstOrNull { it.id == config.id }
                        if (live == null || live.baseUrl != config.baseUrl || live.type != config.type) ""
                        else config.effectiveApiKey(providers.apiKey(config.id))
                    }
                },
                destination = { config ->
                    if (config.id == com.androidharness.app.llm.HarnessProvider.ID)
                        com.androidharness.app.llm.HarnessProvider.pool[config.model]?.baseUrl ?: config.baseUrl
                    else config.baseUrl
                },
                currentStallTimeoutMs = {
                    com.androidharness.app.agent.StreamRetrier.stallTimeoutMs(settings.settings.first().streamStallTimeoutSeconds)
                },
        )

    val metrics = com.androidharness.app.agent.RequestMetricsAccumulator()

    val engine: AgentEngine = AgentEngine(
        metrics = metrics,
        appPrivateRoot = workspace.appPrivateRoot,
        providerFactory = { routedProvider() },
        registry = registry,
        checkpointer = checkpoints,
        imageStore = images,
        linuxEnv = linuxEnv,
        shizuku = shizuku,
        skills = skills,
        resolveConfiguration = { configuration.load(it) },
        pluginHooks = pluginHooks,
        markBufferedToolCalls = { settings.markBufferedToolCalls(it) },
        markFileBlocksDeclined = { settings.markFileBlocksDeclined(it) },
        learnContextLimit = { key, tokens -> settings.learnContextLimit(key, tokens) },
        todoStore = todoStore,
        repoMap = repoMap,
        cavemanSettings = { settings.settings.first().also { cavemanSettings.set(it); disabledSkills.set(it.disabledSkills) } },
        configuredSubagent = {
            com.androidharness.app.agent.SubagentConfiguration.configured(
                settings.settings.first(), providers.providers.first(), providers::apiKey,
            )?.let { connection ->
                com.androidharness.app.agent.SubagentConnection(
                    providers.resolveHarnessConfig(connection.config), connection.apiKey,
                )
            }
        },
        prepareGitHub = { github.refreshIfNeeded() },
        deviceAccess = deviceAccess,
        universalMemory = memory,
        chatOnlyTools = listOf(com.androidharness.app.tools.ReadChatTextTool(sessions::messages),
            com.androidharness.app.tools.ViewChatImageTool(images),
            com.androidharness.app.tools.BrowserReadTool(browser),
            com.androidharness.app.tools.SearchChatsTool { query, fuzzy, limit, offset ->
                sessions.searchRecallMessages(query, fuzzy, limit, offset)
            }.apply { canAccess = ::canRecallChat },
            com.androidharness.app.tools.RecentChatsTool(sessions.sessions).apply { canAccess = ::canRecallChat },
            com.androidharness.app.tools.ReadChatSnippetTool(sessions::messages, sessions::session).apply { canAccess = ::canRecallChat },
            com.androidharness.app.tools.OfferCodeHandoffTool(),
            com.androidharness.app.tools.GitHubApiTool(fetchClient) { github.accessToken() },
            com.androidharness.app.tools.GitHubSearchTool(fetchClient) { github.accessToken() },
            com.androidharness.app.tools.GitHubFileTool(fetchClient) { github.accessToken() }) +
            // Resolved on each call: the manager is declared below.
            com.androidharness.app.tools.ReminderTools.all({ reminders }, { clockAlarms }),
        remindersEnabled = { settings.settings.first().chatRemindersEnabled },
        workTimelineRepository = workTimeline,
        taskExecutionGuard = TaskExecutionGuard(workTimeline, backgroundProcesses),
    )
    val runManager = com.androidharness.app.agent.RunManager(
        context = appContext,
        engine = engine,
        sessions = sessions,
        checkpoints = checkpoints,
        workspace = workspace,
        linuxEnv = linuxEnv,
        settings = settings,
        todoStore = todoStore,
        providers = providers,
        workTimelineRepository = workTimeline,
        mcp = mcp,
        repoMap = repoMap,
        chatModels = chatModels,
        canRun = runtimePolicy::canRun,
    )
    val githubRepositories = com.androidharness.app.github.GitHubWorkspaces(this)
    val automation = com.androidharness.app.automation.AutomationManager(this)
    /** 未完了タスクの自律再開をトリガーするマネージャー。 */
    val workResumptionManager = com.androidharness.app.agent.WorkResumptionManager.fromContainer(this).also {
        runManager.onTaskSeriesEnded = { com.androidharness.app.automation.ResumptionWorker.scheduleNow(appContext) }
        // 失敗の記録と、次のタスクへの教訓の受け渡し（T4）。
        runManager.errorRecords = errorRecordRepository
        engine.errorRecords = errorRecordRepository
        // 検証仕様のコマンドの確認（T2-4）。シェルのツールで、そのタスクのワークスペースで実行する。
        runManager.commandRunner = { ws, cmd ->
            com.androidharness.app.agent.OperationPolicy.denyReason("shell", cmd)?.let {
                com.androidharness.app.agent.VerificationCommandRun(false, it)
            } ?: if (ws is com.androidharness.app.executor.ExecutorFs) {
                // 案A：隔離作業場所の確認は、AI の届かない確認用アプリで、作業場所の写しに対して行う。
                // 12/31 E-1d：確認用アプリの順番待ちと 1 回の確かめの時間を分けて測る（記録だけ）。
                val fu = com.androidharness.app.automation.FeatureUsage
                val ahead = verifyInFlight.getAndIncrement()
                val at = System.currentTimeMillis()
                try { executorVerifier.run(ws, cmd) } finally {
                    verifyInFlight.decrementAndGet()
                    val ms = System.currentTimeMillis() - at
                    runCatching {
                        fu.time(fu.VERIFY_CMD_QUEUE, ahead * 1000L)
                        fu.time(fu.VERIFY_CMD_TIME, ms)
                        if (ahead == 0) fu.time(fu.VERIFY_CMD_SOLO, ms)
                    }
                }
            } else if (com.androidharness.app.executor.ExecutorClient(appContext).isInstalled()) {
                // A5：AI が書いたファイルを本体の権限で動かさない。確認コマンドは隔離作業場所のタスクでだけ使える。
                com.androidharness.app.agent.VerificationCommandRun(false,
                    "確認コマンドは隔離作業場所のタスクでだけ実行できます（本体の権限では実行しません）。")
            } else run {
                val shell = registry.get("shell")
                    ?: return@run com.androidharness.app.agent.VerificationCommandRun(false, "シェルのツールがありません")
                val r = shell.execute(
                    kotlinx.serialization.json.buildJsonObject {
                        put("command", kotlinx.serialization.json.JsonPrimitive(cmd))
                        put("timeout_seconds", kotlinx.serialization.json.JsonPrimitive(120))
                    },
                    com.androidharness.app.tools.ToolContext(workspace = ws),
                )
                com.androidharness.app.agent.VerificationCommandRun(r.ok, r.output)
            }
        }
    }
    val reminders = com.androidharness.app.reminders.ReminderManager(appContext)
    val clockAlarms = com.androidharness.app.reminders.ClockAlarms(appContext)
    val projectDeletion = com.androidharness.app.workspace.ProjectDeletion(this)
    internal var telegram = com.androidharness.app.telegram.TelegramManager(this)
    val interactiveTerminal = com.androidharness.app.terminal.InteractiveTerminalManager(linuxEnv, runManager)
    val terminal = com.androidharness.app.data.TerminalManager(appContext, linuxEnv, shizuku, runManager, shellRouter, interactiveTerminal)
    val storage = com.androidharness.app.data.storage.StorageManager(this)
    val projectChecks = com.androidharness.app.data.ProjectCheckStore(appContext, terminal)

    /**
     * Applies a GitHub token change end-to-end: re-materialize the prefix
     * copies (token file + gitconfig rewrite), then redeploy the shell-tier
     * toolchain so the new auth is live without an app restart.
     */
    val nineRouter by lazy { com.androidharness.app.router.NineRouterManager(appContext, linuxEnv,
        runManager::acquireBackgroundKeepalive, runManager::releaseBackgroundKeepalive, providers, settings) }

    suspend fun refreshGitHubAuth() = linuxEnv.refreshGitHub(shizuku, strict = true)

    init {
        runtimePolicy.start(onBackgroundDisabled = {
            runManager.stopIfBackgroundDisabled()
            if (!runtimePolicy.canRun()) {
                // One unavailable device backend must not disable the policy observer.
                runCatching { telegram.suspendForBackground() }
                runCatching { ftpShare.stop() }
                runCatching { terminal.stopTerminal() }
                runCatching { backgroundProcesses.killAll() }
                AgentService.stop(appContext)
            }
        }, onAvailable = {
            telegram.restoreIfEnabled()
            // アプリ復帰時にも未完了作業の再開を試みる。
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
                runCatching { workResumptionManager.trigger() }
            }
        })
        // models.dev thinking-capability catalog: serve the cached copy
        // synchronously, then refresh in the background (daily cadence).
        com.androidharness.app.llm.ModelsDev.load(appContext)
        kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            combine(settings.settings, providers.providers) { saved, available -> saved to available.map { it.id }.toSet() }
                .collect { (saved, availableIds) ->
                    val selected = listOf(saved.activeProviderId, saved.planningProviderId, saved.executionProviderId, saved.subagentProviderId)
                    if (selected.any { it != null && (com.androidharness.app.local.LocalModelCatalog.isLocal(it) || com.androidharness.app.chatgpt.ChatGptProtocol.isProvider(it)) && it !in availableIds }) {
                        settings.clearMissingLocalProviderSelections(availableIds)
                    }
                }
        }
        kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            // Chats that held several workspaces before projects existed each move into a project of their own.
            runCatching { workspace.adoptUnfiledChats() }
        }
        kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            // Learned wire per Harness model (chat vs anthropic vs responses),
            // persisted by the first-request probe; mirrored into memory so
            // every request path reads it synchronously.
            providers.harnessWires.collect { com.androidharness.app.llm.HarnessProvider.pins = it }
        }
        kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            // Restore routes before fetching; failed refreshes leave the cache intact.
            providers.providers.first()
            when (val result = com.androidharness.app.llm.ModelCatalog.listModels(
                com.androidharness.app.llm.HarnessProvider.config,
                com.androidharness.app.llm.HarnessProvider.KEYLESS,
            )) {
                is com.androidharness.app.llm.ModelCatalog.Result.Models ->
                    providers.saveCatalog(com.androidharness.app.llm.HarnessProvider.ID, result.models)
                is com.androidharness.app.llm.ModelCatalog.Result.Failed -> Unit
            }
        }
        kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            com.androidharness.app.llm.ModelsDev.refresh(appContext)
        }
        kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            settings.settings.collect {
                disabledSkills.set(it.disabledSkills)
                cavemanSettings.set(it)
                // The search key store moved to per-provider slots; attribute
                // the pre-split key to whichever provider was active first.
                if (searchKeyMigrated.compareAndSet(false, true)) {
                    keys.migrateLegacySearchKey(it.webSearchProvider)
                }
                webSearchProvider.set(it.webSearchProvider)
                disabledSearchProviders.set(it.disabledSearchProviders)
            }
        }
        kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            workspace.current.collect { fs ->
                projectSkillsDir = fs.shellRoot?.resolve(".harness/skills")
            }
        }
        // Regenerate the linker shims the moment the environment is ready: an
        // older format (broken argv[0] for coreutils applets) must not survive
        // an app update, and the header check makes this a no-op when current.
        kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            linuxEnv.state.collect {
                if (it is com.androidharness.app.data.env.EnvState.Ready) linuxEnv.ensureShims()
            }
        }
        // Eagerly deploy the shell-user toolchain copy the moment both the
        // Linux environment and Shizuku are ready, so every tier works from
        // the first command (foreground shell, background spawn, terminal).
        kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            // include serviceState so a retry fires once the user service binds
            combine(linuxEnv.state, shizuku.state, shizuku.serviceState) { e, s, v -> Triple(e, s, v) }
                .collect { (e, s, v) ->
                    if (e is com.androidharness.app.data.env.EnvState.Ready &&
                        s == com.androidharness.app.data.env.ShizukuState.GRANTED &&
                        v.isReady
                    ) {
                        linuxEnv.ensureShellDeploy(shizuku)
                    }
                }
        }
        // Self-heal prefixes installed by older builds: relink dangling
        // termux-absolute symlinks, rewrite Termux shebangs, resume installs
        // that were interrupted and reinstall packages whose binaries
        // vanished. Silent when the prefix is already healthy; network
        // failures never demote a Ready environment (retried next launch).
        kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val repaired = linuxEnv.repairIfNeeded()
            // A repair changes prefix content (reinstalled pip, rewritten
            // shebangs) without necessarily changing the package-set hash, and
            // StateFlow conflates the unchanged Ready state so the deploy
            // collector above never re-fires, re-stage the shell-tier copy
            // explicitly so it picks the fixes up.
            if (repaired != null &&
                shizuku.state.value == com.androidharness.app.data.env.ShizukuState.GRANTED &&
                shizuku.serviceState.value.isReady
            ) {
                linuxEnv.ensureShellDeploy(shizuku)
            }
        }
    }
}
