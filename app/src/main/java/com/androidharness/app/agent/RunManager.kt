package com.androidharness.app.agent

import android.content.Context
import com.androidharness.app.AgentService
import com.androidharness.app.PendingPrompt
import com.androidharness.app.RuntimeNotifier
import com.androidharness.app.RunResultNotification
import com.androidharness.app.agent.events.AgentEvent
import com.androidharness.app.core.ChatMessage
import com.androidharness.app.core.ImageRef
import com.androidharness.app.core.JstTimeUtils
import com.androidharness.app.core.Role
import com.androidharness.app.core.ToolCallData
import com.androidharness.app.data.CheckpointStore
import com.androidharness.app.data.SessionRepository
import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.env.LinuxEnvironmentManager
import com.androidharness.app.llm.ProviderConfig
import com.androidharness.app.llm.RequestOptions
import com.androidharness.app.llm.effectiveApiKey
import com.androidharness.app.workspace.WorkspaceManager
import com.androidharness.app.workspace.ChatWorkspaceSelection
import com.androidharness.app.workspace.ChatWorkspaceFs
import com.androidharness.app.workspace.workspacePaths
import com.androidharness.app.workspace.workspacePathsOverlap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * Owns agent runs in an application-wide scope, so a run survives minimizing
 * the app, rotating the screen, and navigating away, only process death ends
 * it, and the foreground service + wakelock keep that at bay while a run is
 * active. ChatViewModel renders this state; it no longer owns the loop.
 *
 * All message persistence for a run happens here (via [SessionRepository]) so
 * the DB stays the single source of truth and chat UIs just observe flows.
 */
private const val LEAN_MAX_OUTPUT = 8_192

class RunManager(
    private val context: Context,
    private val engine: AgentEngine,
    private val sessions: SessionRepository,
    private val checkpoints: CheckpointStore,
    private val workspace: WorkspaceManager,
    private val linuxEnv: LinuxEnvironmentManager,
    private val settings: com.androidharness.app.data.SettingsRepository,
    private val todoStore: TodoStore,
    private val providers: com.androidharness.app.data.ProviderRepository,
    /** 作業タイムライン記録用。HarnessApp から注入される。 */
    private val workTimelineRepository: com.androidharness.app.data.WorkTimelineRepository? = null,
    /** MCP servers; tools are attached per run. Null in tests without MCP. */
    private val mcp: com.androidharness.app.tools.mcp.McpManager? = null,
    private val repoMap: com.androidharness.app.repomap.RepoMapCache? = null,
    private val chatModels: com.androidharness.app.data.ChatModelRepository =
        com.androidharness.app.data.ChatModelRepository(settings, providers, sessions),
    private val canRun: suspend () -> Boolean = { true },
) {

    val controls = TaskControlStore(java.io.File(context.filesDir, "task-controls"))
    val remoteCompletions = RunCompletionStore(java.io.File(context.filesDir, "telegram/run-completions"))
    private val followUps = RunFollowUps(controls)

    /** Live, per-session run state the UI mirrors. */
    data class LiveRunState(
        val sessionId: String,
        val running: Boolean = false,
        val cancelled: Boolean = false,
        val turnId: String? = null,
        val streamingText: String? = null,
        val streamingThinking: String? = null,
        /** Id of the message currently streaming; the commit writes the row under this same id. */
        val liveMessageId: String? = null,
        /** Id of the most recently committed assistant message, for the UI's live→committed handoff. */
        val lastCommittedId: String? = null,
        val runningCalls: List<ToolCallData> = emptyList(),
        val codeDrafts: Map<String, LiveCodeDraft> = emptyMap(),
        val packageProgress: Map<String, com.androidharness.app.data.env.PackageInstallStatus> = emptyMap(),
        val pendingApproval: ApprovalRequest? = null,
        val pendingQuestion: QuestionRequest? = null,
        /** When the open question continues by itself, or null while no countdown runs. */
        val questionAutoAt: Long? = null,
        val pendingEnvironment: EnvironmentRequest? = null,
        val installingEnvironment: EnvironmentRequest? = null,
        val currentToolAction: String? = null,
        /** Live progress lines per running subagent (task tool), newest last. */
        val subagentSteps: Map<String, List<String>> = emptyMap(),
        val error: String? = null,
        /** Transient "Retrying in Ns…" status while the engine backs off. */
        val retryStatus: String? = null,
        val thinkingTiming: ThinkingTiming = ThinkingTiming(),
        val reasoningTokens: Int? = null,
        /** Wall-clock start of the current turn; drives the unified live thinking+tools timer. */
        val turnStartedAt: Long? = null,
        val queuedMessage: String? = null,
        val pendingPlan: String? = null,
        val estimate: ContextEstimate? = null,
        /** While a compaction is in flight ("Context near 90K, summarizing…"). */
        val compactionNote: String? = null,
        /**
         * When true, the UI should not show live streaming text/thinking
         * (e.g. while tools run); the final committed message is still shown.
         */
        val suppressStreaming: Boolean = false,
    )

    /** Pending streamed deltas, published to the UI at frame cadence by the flusher. */
    private class DeltaBuffers {
        val text = StringBuilder()
        val thinking = StringBuilder()
        var dirty = false
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private val workspaceGuard = Mutex()

    /** Keep publication and run starts mutually exclusive for the captured workspace. */
    suspend fun <T> withIdleWorkspace(fs: com.androidharness.app.workspace.WorkspaceFs,
        busyMessage: String = "A task is working in this workspace. Wait for it to finish, then retry publishing.",
        action: suspend () -> T): T = workspaceGuard.withLock {
        check(!workspaceBusy(fs)) {
            busyMessage
        }
        action()
    }

    /** Maintenance holds the same gate as run starts and workspace mutations. */
    suspend fun <T> withIdleStorage(action: suspend () -> T): T = workspaceGuard.withLock {
        check(runningSessionIds.value.isEmpty() && mainRunningSessionIds.value.isEmpty() && subagents.runs.value.none { it.status.active }) { "Wait for running tasks to finish before cleaning storage." }
        action()
    }

    /** Uses the same gate as run starts so a removed chat cannot start working mid-delete. */
    suspend fun <T> withIdleProject(projectId: String, action: suspend () -> T): T = workspaceGuard.withLock {
        check(workspace.projectChats(projectId).none { isRunning(it.id) || hasPendingFollowUp(it.id) }) {
            "Stop running tasks in this project before deleting it."
        }
        action()
    }

    suspend fun assignWorkspace(sessionId: String, projectId: String) = workspaceGuard.withLock {
        if (sessions.session(sessionId)?.projectId == projectId) return@withLock
        check(!isRunning(sessionId) && !hasActiveSubagents(sessionId)) { "Wait for this chat's task to finish before changing its workspace." }
        check(!controls.flow(sessionId).value.resumable) { "Resume or stop this chat's saved task before changing its workspace." }
        check(checkpoints.turnsWithCheckpoints(sessionId).isEmpty() && sessions.fileChangesFor(sessionId).first().isEmpty()) {
            "This chat has saved file changes. Start a new chat to work in another workspace."
        }
        workspace.assignSession(sessionId, projectId)
    }

    private fun workspaceBusy(fs: com.androidharness.app.workspace.WorkspaceFs, except: String? = null): Boolean =
        (mainRunningSessionIds.value + runningSessionIds.value).any { sid -> sid != except && controls.flow(sid).value.let {
            workspacePathsOverlap(fs.workspacePaths(), it.workspacePaths.ifEmpty { listOf(it.workspacePath) })
        } } || subagents.runs.value.any { it.status.active && it.sessionId != except && workspacePathsOverlap(fs.workspacePaths(), it.workspacePaths) }

    suspend fun assignWorkspaces(sessionId: String, selection: ChatWorkspaceSelection) = workspaceGuard.withLock {
        if (selectionChange(sessionId, selection)) applySelection(sessionId, selection)
        // A chat's own primary pick is the latest choice; project chats follow their project instead.
        if (sessions.session(sessionId)?.workProjectId == null) workspace.setActiveProject(selection.primaryId)
    }

    /** Checks that [sessionId] may take [selection]. False when nothing would change. */
    private suspend fun selectionChange(sessionId: String, selection: ChatWorkspaceSelection): Boolean {
        selection.validated()
        check(!isRunning(sessionId) && !hasActiveSubagents(sessionId)) { "Wait for this chat's task to finish before changing workspace access." }
        check(!controls.flow(sessionId).value.resumable) { "Resume or stop this chat's saved task before changing workspace access." }
        val saved = requireNotNull(sessions.session(sessionId)) { "This chat no longer exists." }
        val prior = saved.workspaceSelectionJson?.let { runCatching { ChatWorkspaceSelection.decode(it) }.getOrNull() }
            ?: saved.projectId?.let(ChatWorkspaceSelection::single)
        if (prior == selection) return false
        val hasChanges = checkpoints.turnsWithCheckpoints(sessionId).isNotEmpty() || sessions.fileChangesFor(sessionId).first().isNotEmpty()
        if (hasChanges) {
            check(prior != null && prior.primaryId == selection.primaryId && selection.grants.map { it.projectId }.containsAll(prior.grants.map { it.projectId })) {
                "The chat \"${saved.title}\" has saved file changes. Keep its primary and existing workspaces so undo stays available; you can add workspaces or change access."
            }
        }
        return true
    }

    private suspend fun applySelection(sessionId: String, selection: ChatWorkspaceSelection) {
        workspace.assignSelection(sessionId, selection)
        synchronized(lock) { allowedTools.remove(sessionId) }
    }

    /** A project's workspaces reach the project and every chat in it, or nothing changes. */
    suspend fun assignProjectWorkspaces(workProjectId: String, selection: ChatWorkspaceSelection) = workspaceGuard.withLock {
        workspace.validateSelection(selection.validated())
        val changed = workspace.workProjectChats(workProjectId).filter { selectionChange(it.id, selection) }
        changed.forEach { applySelection(it.id, selection) }
        workspace.saveWorkProjectSelection(workProjectId, selection)
    }

    /** Files an existing chat under a project; it takes the project's workspaces. */
    suspend fun moveChatToProject(sessionId: String, workProjectId: String) = workspaceGuard.withLock {
        val project = requireNotNull(workspace.workProject(workProjectId)) { "This project is no longer available." }
        val selection = ChatWorkspaceSelection.decode(project.selectionJson)
        if (selectionChange(sessionId, selection)) applySelection(sessionId, selection)
        workspace.setChatWorkProject(sessionId, workProjectId)
    }

    /** The name the next chat in this project's series gets, for prefilling a name field. */
    suspend fun nextProjectChatTitle(workProjectId: String): String? =
        workspace.workProject(workProjectId)?.chatNamePattern?.let { nextProjectChatTitle(it, workProjectId) }

    private suspend fun nextProjectChatTitle(pattern: String, workProjectId: String): String =
        com.androidharness.app.core.ChatSeries.next(pattern, workspace.workProjectChats(workProjectId).map { it.title })

    /**
     * [customTitle] names this one chat; otherwise the project's chat name series picks the
     * next number, and a project without one uses [defaultTitle].
     */
    suspend fun createProjectChat(workProjectId: String, defaultTitle: String, customTitle: String? = null): String = workspaceGuard.withLock {
        val project = requireNotNull(workspace.workProject(workProjectId)) { "This project is no longer available." }
        val selection = ChatWorkspaceSelection.decode(project.selectionJson)
        workspace.validateSelection(selection)
        val title = customTitle?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            ?: project.chatNamePattern?.let { nextProjectChatTitle(it, workProjectId) }
            ?: defaultTitle
        val id = sessions.createSession(title, selection.primaryId)
        workspace.assignSelection(id, selection)
        workspace.setChatWorkProject(id, workProjectId)
        id
    }

    /** Removes a project and its chats. Workspaces and the files in them are left alone. */
    suspend fun deleteWorkProject(workProjectId: String): Set<String> {
        val chats = workspace.workProjectChats(workProjectId)
        chats.forEach { stopAndJoin(it.id) }
        return workspaceGuard.withLock {
            val current = workspace.workProjectChats(workProjectId)
            check(current.none { isRunning(it.id) }) { "Stop running tasks in this project before deleting it." }
            sessions.deleteSessions(current)
            workspace.deleteWorkProjectRow(workProjectId)
            current.mapTo(mutableSetOf()) { it.id }
        }
    }
    private val states = mutableMapOf<String, MutableStateFlow<LiveRunState>>()
    private val jobs = mutableMapOf<String, Job>()
    private val followUpJobs = mutableMapOf<String, Job>()
    private val queueWrites = mutableMapOf<String, MutableSet<Job>>()
    private val turnIds = mutableMapOf<String, String>()
    private val allowedTools = mutableMapOf<String, MutableSet<String>>()
    private val grantStore = RememberedGrants(PrefsGrantPersistence(context))
    internal val rememberedGrants = grantStore.grants
    internal fun revokeGrant(grant: RememberedGrants.Grant) = grantStore.revoke(grant)
    internal fun revokeAllGrants(workspacePath: String) = grantStore.revokeAll(workspacePath)
    private val lingerJobs = mutableMapOf<String, Job>()
    private val deltaBuffers = mutableMapOf<String, DeltaBuffers>()

    private val keepalive = KeepaliveTracker(
        onAcquire = { runCatching { AgentService.acquireKeepalive(context) } },
        onRelease = { runCatching { AgentService.releaseKeepalive(context) } },
        onActiveChanged = { active ->
            RuntimeNotifier.setActive(active)
            if (!active) RuntimeNotifier.update(RuntimeNotifier.IDLE_STATUS)
        },
    )

    val subagents = SubagentRuns(
        java.io.File(context.noBackupFilesDir, "subagent-runs.json"), appScope,
        onEvent = { run, event ->
            when (event) {
                is AgentEvent.SubagentMessageCommitted -> sessions.addMessage(run.sessionId, event.message, run.turnId)
                is AgentEvent.Usage -> {
                    val price = if (event.providerName.startsWith("ChatGPT · ")) null else com.androidharness.app.llm.ModelPrices.estimateAt(
                        model = event.model, totalInputTokens = event.inputTokens.toLong(), outputTokens = event.outputTokens.toLong(),
                        cachedTokens = event.cachedInputTokens.toLong(), cacheWriteTokens = event.cacheWriteTokens.toLong(),
                        providerKey = event.providerKey, atMillis = System.currentTimeMillis())
                    kotlin.coroutines.coroutineContext[TaskBudget]?.let { budget ->
                        budget.add(event.inputTokens, event.outputTokens, price)
                        val usage = budget.usage()
                        controls.update(run.sessionId) {
                            if (it.turnId != run.turnId) it else it.copy(usedTokens = usage.first, usedCost = usage.second, elapsedMs = usage.third)
                        }
                    }
                    handleEvent(run.sessionId, event, run.turnId)
                }
                is AgentEvent.ProviderUsed -> controls.update(run.sessionId) { it.copy(usedProviderIds = it.usedProviderIds + event.providerId) }
                is AgentEvent.SubagentStep -> if (mainRunningSessionIds.value.isEmpty()) RuntimeNotifier.update("${run.name}: ${event.line.take(120)}")
                else -> Unit
            }
        },
        onFinished = { run ->
            if (settings.settings.first().subagentCompletionNotifications && run.status != SubagentStatus.STOPPED) {
                runCatching { com.androidharness.app.RunResultNotifications.post(context, RunResultNotification(
                    sessionId = run.sessionId, title = run.name, ok = run.status == SubagentStatus.COMPLETED,
                    summary = run.output.take(4000), notificationTitle = run.name, subagentCallId = run.id)) }
            }
            if (run.status != SubagentStatus.STOPPED) scheduleSubagentFollowUp(run.sessionId)
        },
        acquireKeepalive = ::acquireKeepalive,
        releaseKeepalive = ::releaseKeepalive,
    )
    private val mainRunningSessionIds = MutableStateFlow<Set<String>>(emptySet())
    val runningSessionIds = MutableStateFlow<Set<String>>(emptySet())
    init {
        // Turning subagents off also stops any that are running, so the switch means what it says.
        appScope.launch {
            settings.settings.map { it.subagentsEnabled }.distinctUntilChanged().drop(1).filter { !it }
                .collect { subagents.stopAllAndJoin() }
        }
        appScope.launch {
            combine(mainRunningSessionIds, subagents.activeSessionIds) { main, delegates -> main + delegates }
                .collect { runningSessionIds.value = it }
        }
    }
    private val subagentFollowUps = java.util.concurrent.ConcurrentHashMap<String, Job>()
    private val stoppedSubagentSessions = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private fun scheduleSubagentFollowUp(sessionId: String) {
        if (sessionId in stoppedSubagentSessions) return
        val next = appScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            delay(200)
            synchronized(lock) { jobs[sessionId] }?.join()
            subagents.forSession(sessionId).first { list -> list.none { it.background && it.status.active } }
            if (subagents.pending(sessionId).isEmpty() || sessions.session(sessionId) == null) return@launch
            try {
                workspaceGuard.withLock {
                    if (sessionId in stoppedSubagentSessions || isRunning(sessionId) || subagents.pending(sessionId).isEmpty()) return@withLock
                    val saved = controls.flow(sessionId).value
                    if (!saved.completed || saved.status != "idle" || saved.queue.isNotEmpty() || saved.automationRunId != null) return@withLock
                    val config = saved.provider ?: return@withLock
                    val key = if (config.id == com.androidharness.app.llm.HarnessProvider.ID) providers.harnessApiKey()
                        else config.effectiveApiKey(providers.apiKey(config.id))
                    startRunLocked(sessionId, "", emptyList(), config, key, settings.settings.first().permissionMode,
                        AgentMode.valueOf(saved.mode), saved.maxOutput, saved.maxContext,
                        ThinkingLevel.valueOf(saved.thinking), saved.maxIterations, onlyIfIdle = true, notifyOnFinish = false,
                        subagentContinuation = true)
                }
            } catch (ce: CancellationException) { throw ce }
            catch (_: Exception) { /* Results remain pending for the next user turn. */ }
        }
        subagentFollowUps.put(sessionId, next)?.cancel()
        next.invokeOnCompletion { subagentFollowUps.remove(sessionId, next) }
        next.start()
    }

    private fun stateOf(sessionId: String): MutableStateFlow<LiveRunState> =
        synchronized(lock) {
            states.getOrPut(sessionId) { MutableStateFlow(LiveRunState(sessionId)) }
        }

    private fun buffer(sessionId: String): DeltaBuffers? =
        synchronized(lock) { deltaBuffers[sessionId] }

    /**
     * Publishes buffered stream deltas into [LiveRunState]; a no-op when nothing
     * is pending. Batching deltas here keeps the UI near display cadence no matter
     * how fast the model streams.
     */
    private fun flushDeltas(sessionId: String) {
        val buf = buffer(sessionId) ?: return
        var textOut: String? = null
        var thinkingOut: String? = null
        synchronized(buf) {
            if (!buf.dirty) return
            if (buf.text.isNotEmpty()) {
                textOut = buf.text.toString()
                buf.text.setLength(0)
            }
            if (buf.thinking.isNotEmpty()) {
                thinkingOut = buf.thinking.toString()
                buf.thinking.setLength(0)
            }
            buf.dirty = false
        }
        val text = textOut
        val thinking = thinkingOut
        if (text == null && thinking == null) return
        stateOf(sessionId).update { st ->
            st.copy(
                // An iteration that starts streaming gets a stable id up front;
                // the commit reuses it so the UI's live bubble becomes the row.
                liveMessageId = st.liveMessageId ?: UUID.randomUUID().toString(),
                streamingText = if (text != null) (st.streamingText ?: "") + text else st.streamingText,
                streamingThinking = if (thinking != null) (st.streamingThinking ?: "") + thinking else st.streamingThinking,
            )
        }
    }

    fun live(sessionId: String): StateFlow<LiveRunState> = stateOf(sessionId)

    fun isRunning(sessionId: String?): Boolean =
        sessionId != null && synchronized(lock) { jobs[sessionId]?.isActive == true }

    private fun hasActiveSubagents(sessionId: String) = subagents.runs.value.any { it.sessionId == sessionId && it.status.active }

    fun hasPendingFollowUp(sessionId: String): Boolean = hasActiveSubagents(sessionId) || synchronized(lock) {
        followUpJobs[sessionId]?.isActive == true || jobs[sessionId]?.let { !it.isCompleted } == true
    }

    /** What the run notification should say right now. */
    fun actionText(s: LiveRunState): String? = when {
        s.pendingQuestion != null -> "Waiting for your answer"
        s.pendingApproval != null -> "Waiting for your approval"
        s.installingEnvironment != null -> "Installing Linux environment"
        s.pendingEnvironment != null -> "Linux environment needs your attention"
        s.retryStatus != null -> s.retryStatus
        s.runningCalls.isNotEmpty() -> s.currentToolAction ?: describeToolCall(s.runningCalls.last())
        s.codeDrafts.values.any { it.stage == CodeDraftStage.GENERATING } -> "Generating code…"
        s.streamingThinking != null && s.streamingText.isNullOrEmpty() -> "Thinking…"
        s.streamingText != null -> "Writing response…"
        s.currentToolAction != null -> s.currentToolAction
        s.running -> "Working…"
        else -> null
    }

    // ------------------------------------------------------------------
    // Run lifecycle
    // ------------------------------------------------------------------

    /**
     * Starts an agent run for [text] in [sessionId] (a new session is created
     * when null). Returns the session id. The run executes on an app-wide
     * scope, it is not tied to any ViewModel.
     */
    suspend fun startRun(
        sessionId: String?,
        text: String,
        imageRefs: List<ImageRef>,
        config: ProviderConfig,
        apiKey: String,
        permissionMode: PermissionMode,
        mode: AgentMode,
        maxOutputTokens: Int,
        maxContextTokens: Int,
        thinking: ThinkingLevel,
        maxIterations: Int,
        workspaceOverride: com.androidharness.app.workspace.WorkspaceFs? = null,
        notifyOnFinish: Boolean = true,
        resume: Boolean = false,
        queuedPromptId: String? = null,
        replacementMessageId: String? = null,
        onlyIfIdle: Boolean = false,
        automationRunId: String? = null,
        allowModelFallback: Boolean = true,
        /** Research depth for this run only, instead of the saved setting (Chat's "Dig deeper"). */
        searchDepthOverride: com.androidharness.app.data.SearchDepth? = null,
        /** Work Timeline の作業タスク ID。自律再開などから渡す。 */
        taskId: String? = null,
    ): String = kotlinx.coroutines.withContext(Dispatchers.IO) {
        // 実行系列の始めの検証仕様を覚えておき、終わりの検証はそれで行う（12/13 監査）。
        // シェルはアプリと同じ権限で DB を書けるため、実行中に仕様を書き換えて合格させる迂回を塞ぐ。
        if (taskId != null && !specSnapshots.containsKey(taskId)) {
            runCatching { workTimelineRepository?.getWorkTask(taskId) }.getOrNull()?.let {
                specSnapshots[taskId] = it.verificationMethod.orEmpty()
            }
        }
        val guardWaitStart = System.currentTimeMillis()
        workspaceGuard.withLock {
        // 12/28 03:32 定期点検：再開の開始（resumeStepStart 平均 57 秒）のうち、作業場所の鍵を待った時間を数える（記録だけ）。
        if (taskId != null) (System.currentTimeMillis() - guardWaitStart).let { if (it >= 1_000L) com.androidharness.app.automation.FeatureUsage.time(com.androidharness.app.automation.FeatureUsage.RESUME_STEP_GUARD, it) }
        startRunLocked(sessionId, text, imageRefs, config, apiKey, permissionMode, mode,
            maxOutputTokens, maxContextTokens, thinking, maxIterations, workspaceOverride,
            notifyOnFinish, resume, queuedPromptId, replacementMessageId,
            onlyIfIdle = onlyIfIdle, automationRunId = automationRunId, allowModelFallback = allowModelFallback,
            searchDepthOverride = searchDepthOverride, taskId = taskId)
    } }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private suspend fun startRunLocked(
        sessionId: String?,
        text: String,
        imageRefs: List<ImageRef>,
        config: ProviderConfig,
        apiKey: String,
        permissionMode: PermissionMode,
        mode: AgentMode,
        maxOutputTokens: Int,
        maxContextTokens: Int,
        thinking: ThinkingLevel,
        maxIterations: Int,
        workspaceOverride: com.androidharness.app.workspace.WorkspaceFs? = null,
        notifyOnFinish: Boolean = true,
        resume: Boolean = false,
        queuedPromptId: String? = null,
        replacementMessageId: String? = null,
        followUpRunId: String? = null,
        onlyIfIdle: Boolean = false,
        automationRunId: String? = null,
        allowModelFallback: Boolean = true,
        subagentContinuation: Boolean = false,
        searchDepthOverride: com.androidharness.app.data.SearchDepth? = null,
        taskId: String? = null,
    ): String {
        check(canRun()) { context.getString(com.androidharness.app.R.string.background_run_blocked) }
        val sid = sessionId ?: sessions.createSession(
            text.take(48),
            projectId = workspace.currentProjectOnce().id,
        )
        // WorkTask 実行開始通知：taskId が指定されている場合は Lease に基づく原子的な実行権を獲得し、
        // 重複実行を防止する。acquireLease は所有者が null または期限切れの場合のみ成功し、
        // 成功時に progressState を「進行中」に遷移させる。
        // 正当な自動継続（同一sessionId）では extendLease で有効期限を延長し、
        // 別実行系列や終端状態のタスクからの重複Runは拒否する。
        GuardEvents.bind(sid, taskId)
        val runStartedAt = System.currentTimeMillis()
        taskId?.let { taskId ->
            workTimelineRepository?.let { repo ->
                // 第3引数は有効期間（ミリ秒）。期限時刻を渡すと期限が現在時刻の約2倍になり失効しなくなる（D-5）。
                val acquired = repo.acquireLease(taskId, sid)
                if (!acquired) {
                    val task = repo.getWorkTask(taskId)
                    if (task?.progressState == WorkTimelineRepository.TASK_STATE_IN_PROGRESS
                        && task.leaseOwnerId == sid) {
                        // 正当な自動継続：同一セッションが既に Lease を保持中。有効期限を延長。
                        if (!repo.extendLease(taskId, sid)) {
                            throw TaskAlreadyRunningException("WorkTask $taskId の Lease 延長に失敗しました。")
                        }
                    } else {
                        // 別実行系列の重複、または終端状態（完了/失敗）のタスクへの不正な再実行。
                        throw TaskAlreadyRunningException("WorkTask $taskId は既に別の実行系列が実行中、または終端状態です。")
                    }
                }
                repo.markWorkTaskRunning(taskId)
            }
        }
        if (onlyIfIdle && isRunning(sid)) throw RunBusyException()
        if (!subagentContinuation) {
            stoppedSubagentSessions.remove(sid)
            subagentFollowUps.remove(sid)?.cancel()
        }
        if (resume && automationRunId != null) {
            check(controls.flow(sid).value.automationRunId == automationRunId) { "This chat has moved on. Open it to review the interrupted schedule." }
        }
        synchronized(lock) { jobs[sid] }?.let { previous ->
            previous.cancel()
            previous.join()
        }
        val runConfig = providers.resolveHarnessConfig(config)
        val reasoningPrefs = settings.settings.first()
        val customLevels = if (reasoningPrefs.sameModelAcrossChats && com.androidharness.app.data.ConversationConfig.decode(sessions.session(sid)?.conversationJson).agent == null) reasoningPrefs.customThinkingLevels else
            com.androidharness.app.data.ChatModelSelection.decode(sessions.session(sid)?.modelSelectionJson)?.customThinkingLevels.orEmpty()
        check(allowModelFallback || runConfig.model == config.model) {
            "This chat's model is no longer available. Choose another model in the picker."
        }
        val conversation = com.androidharness.app.data.ConversationConfig.decode(sessions.session(sid)?.conversationJson)
        // A llama.cpp server holds only what it was started with, whatever the settings say.
        val serverContext = com.androidharness.app.llm.ServerContext.tokens(runConfig, apiKey)
        val catalogContext = providers.catalogs.first()[runConfig.id]?.firstOrNull { it.id == runConfig.model }?.contextTokens
        // A gateway can serve a model with less than its own window; its rejection told us how much.
        val learnedContext = reasoningPrefs.learnedContextLimits[TextFileWrites.modelKey(runConfig.id, runConfig.model)]
        val contextLimit = if (conversation.isChat) ChatContextPolicy.limit(maxContextTokens,
            serverContext ?: ChatContextPolicy.modelLimit(catalogContext, learnedContext),
            com.androidharness.app.local.LocalModelCatalog.isLocal(runConfig.id))
            else ChatContextPolicy.codeLimit(maxContextTokens, serverContext, catalogContext, learnedContext)
        val assignedWorkspace = workspace.forSession(sid)
        require(workspaceOverride == null || workspaceOverride.displayPath == assignedWorkspace.displayPath) {
            "This chat's workspace changed while preparing the request. Send the message again."
        }
        val runWorkspace = workspaceOverride ?: assignedWorkspace
        // Advisory only: a failed history scan must never stop the message from sending.
        try { checkpoints.history?.takeUnless { conversation.isChat }?.missingFiles(sid, runWorkspace) }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { null }
            ?.takeIf { it.isNotEmpty() }?.let { missing ->
            sessions.addMessage(sid, ChatMessage(role = Role.SYSTEM,
                text = "Saved workspace files are missing: ${missing.take(20).joinToString()}. " +
                    "Durable copies are available through file_history and file_restore. Inspect prior tool results and recover saved versions if the deletion was unintended. Do not replay completed edits.",
                isError = true))
        }
        if (replacementMessageId != null) {
            check(!resume) { "Cannot replace a message while resuming" }
            check(!rewindRestoresFiles(sid, replacementMessageId) || !workspaceBusy(runWorkspace, except = sid)) {
                "Another task is working in this chat's workspace. Pause it before editing or retrying this message, since that undoes file changes."
            }
            if (conversation.isChat) {
                val rows = sessions.messages(sid)
                val question = rows.lastOrNull { it.role == Role.USER }
                if (question?.id == replacementMessageId && question.text == text) {
                    sessions.archiveChatAnswer(sid, replacementMessageId)
                }
            }
            rewindAndTruncate(sid, replacementMessageId)
        }
        val runId = if (followUpRunId == null) followUps.begin(sid)
            else followUps.advance(sid, followUpRunId) ?: return sid
        val prior = controls.flow(sid).value
        require(!resume || prior.workspacePath == runWorkspace.displayPath) { "Open the original workspace to resume this task" }
        val turnId = if (resume || subagentContinuation) prior.turnId else UUID.randomUUID().toString()
        val record = controls.update(sid) { it.copy(
            status = "running", reason = null, provider = runConfig, workspacePath = runWorkspace.displayPath,
            workspacePaths = runWorkspace.workspacePaths(),
            allowModelFallback = allowModelFallback,
            fallbackPrimary = if (resume) it.fallbackPrimary ?: runConfig else runConfig,
            usedProviderIds = (if (resume) it.usedProviderIds else emptySet()) + runConfig.id,
            mode = mode.name, thinking = thinking.name, maxOutput = maxOutputTokens,
            maxContext = contextLimit, maxIterations = maxIterations, turnId = turnId,
            initialPrompt = if (resume || subagentContinuation) it.initialPrompt else text,
            initialPromptId = if (resume || subagentContinuation) it.initialPromptId else queuedPromptId ?: "$turnId-user",
            automationRunId = if (resume) it.automationRunId else automationRunId,
            completed = false,
            images = if (resume) it.images else imageRefs,
            usedTokens = if (resume || subagentContinuation) it.usedTokens else 0,
            usedCost = if (resume || subagentContinuation) it.usedCost else 0.0,
            elapsedMs = if (resume || subagentContinuation) it.elapsedMs else 0,
            autoContinueAttempts = if (resume) it.autoContinueAttempts else 0,
        ) }
        val budget = TaskBudget(record.limits, record.usedTokens, record.usedCost, record.elapsedMs, scopeText = record.initialPrompt)
        synchronized(lock) {
            turnIds[sid] = turnId
            // Confirm everything means every action asks, so saved approvals stay out of those runs.
            allowedTools[sid] = grantStore.start(sid, runWorkspace.displayPath, useSaved = permissionMode != PermissionMode.CONFIRM_ALL)
            deltaBuffers[sid] = DeltaBuffers()
        }

        val live = stateOf(sid)
        // A fresh user prompt starts a fresh task list; the store is
        // session-owned so nothing leaks across chats.
        if (!resume && !subagentContinuation && !conversation.isChat) todoStore.beginRun(sid)
        val recoveryMessages = if (resume) sessions.messages(sid).filter { it.turnId == turnId } else emptyList()
        RunRecovery.missingResults(sessions.messages(sid)).forEach { sessions.addMessage(sid, it, turnId) }
        val initialId = record.initialPromptId.ifEmpty { "$turnId-user" }
        if (!subagentContinuation && sessions.messages(sid).none { it.id == initialId }) {
            sessions.addMessage(sid, ChatMessage(role = Role.USER, text = record.initialPrompt,
                images = record.images, turnId = turnId, id = initialId), turnId)
        }
        if (runConfig.model != config.model) sessions.addMessage(sid, ChatMessage(
            role = Role.ASSISTANT,
            text = "${config.model} is no longer available in Harness. Using ${runConfig.model}.",
        ), turnId)
        if (!resume && conversation.draftText.isNotBlank()) sessions.saveConversation(sid, conversation.copy(draftText = ""))
        controls.update(sid) { it.copy(queue = it.queue.filterNot { q -> q.id == initialId }) }
        dropDeliveredSteering(sid)
        if (resume) sessions.addMessage(sid, ChatMessage(role = Role.USER,
            text = RunRecovery.resolvePrompt(record.resumePrompt, settings.settings.first().resumePrompt),
            id = if (conversation.isChat) RunRecovery.CHAT_CONTINUATION_ID_PREFIX + UUID.randomUUID() else null), turnId)
        // A new run replaces any plan approval still pending on this session.
        runCatching { sessions.setPendingPlan(sid, null) }
        live.update {
            it.copy(
                running = true, cancelled = false, error = null, turnId = turnId,
                streamingText = "", streamingThinking = null,
                thinkingTiming = ThinkingTiming(), reasoningTokens = null,
                turnStartedAt = ThinkingTiming.now(),
                codeDrafts = emptyMap(), packageProgress = emptyMap(),
                liveMessageId = UUID.randomUUID().toString(), lastCommittedId = null,
                queuedMessage = null, pendingPlan = null,
            )
        }
        mainRunningSessionIds.update { it + sid }
        runningSessionIds.update { it + sid }
        acquireKeepalive()
        RuntimeNotifier.update("Working…")

        val history = with(sessions) {
            RunRecovery.context(historyFor(sid).second.withoutSubagentTurns(), record)
        }
        var end: RunFollowUps.End? = null
        val startSignal = CompletableDeferred<Unit>()
        // Enter try/finally even if a stop lands before the worker is scheduled.
        val fallback = com.androidharness.app.llm.FallbackRun(record.fallbackPrimary) {
            val chat = controls.flow(sid).value
            com.androidharness.app.llm.effectiveFallback(settings.settings.first().fallbackPolicy, chat.fallbackMode, chat.fallbackOverride)
        }
        val job = appScope.launch(budget + RecoveryLedger(recoveryMessages) + fallback, start = kotlinx.coroutines.CoroutineStart.ATOMIC) {
            var promptJob: Job? = null
            var flushJob: Job? = null
            var usageJob: Job? = null
            var completed = false
            var finishedNormally = false
            var lastLoopDetail: String? = null
            var recoverableInterruption = false
            try {
                startSignal.await()
                check(canRun()) { context.getString(com.androidharness.app.R.string.background_run_blocked) }
                kotlin.coroutines.coroutineContext.ensureActive()
                // SSE chunks arrive far faster than frames render; batch them so
                // the UI updates at a steady cadence regardless of model speed.
                flushJob = launch {
                    while (isActive) {
                        delay(STREAM_FLUSH_MS)
                        flushDeltas(sid)
                    }
                }
                // Disk persistence must never stall publication of incoming text.
                usageJob = launch {
                    while (isActive) {
                        delay(2_500)
                        val usage = budget.usage()
                        controls.update(sid) { it.copy(usedTokens = usage.first, usedCost = usage.second, elapsedMs = usage.third) }
                    }
                }
                // Mirror blocking prompts into RuntimeNotifier so the foreground
                // service can post answerable notifications while backgrounded.
                val sessionTitle = runCatching { sessions.session(sid)?.title }.getOrNull() ?: "Chat"
                promptJob = launch {
                    live.map { pendingPromptsOf(it, sessionTitle) }
                        .distinctUntilChanged()
                        .collect { RuntimeNotifier.setSessionPrompts(sid, it) }
                }
                // One catalog fetch per run serves every task `model` override;
                // a provider that cannot list models just refuses overrides.
                val modelResolver = SubagentModelResolver {
                    when (val r = com.androidharness.app.llm.ModelCatalog.listModels(runConfig, apiKey)) {
                        is com.androidharness.app.llm.ModelCatalog.Result.Models -> {
                            if (runConfig.id == com.androidharness.app.llm.HarnessProvider.ID)
                                providers.saveCatalog(runConfig.id, r.models)
                            r.models.map { it.id }
                        }
                        is com.androidharness.app.llm.ModelCatalog.Result.Failed -> error(r.message)
                    }
                }
                val repoMapOn = runCatching { settings.settings.first().repoMapEnabled }.getOrDefault(true)
                val projectConfiguration = if (conversation.isChat) com.androidharness.app.config.HarnessConfig() else
                    kotlinx.coroutines.withContext(Dispatchers.IO) { mcp?.configuration(runWorkspace) ?: engine.configuration(runWorkspace) }
                val projectToolsApproved = conversation.isChat || mcp?.isWorkspaceApproved(runWorkspace, projectConfiguration) == true
                engine.run(
                    sessionId = sid,
                    turnId = turnId,
                    taskId = taskId,
                    config = runConfig,
                    apiKey = apiKey,
                    history = history,
                    // Live read: flipping the permission mode mid-run applies
                    // from the very next tool call, not the next message.
                    permissionMode = {
                        runCatching { settings.settings.first().permissionMode }
                            .getOrDefault(permissionMode)
                    },
                    sessionAllowedTools = allowedTools[sid] ?: mutableSetOf(),
                    workspace = runWorkspace,
                    // 軽量モードのモデルは、返事の長さの上限も無料枠に収まる大きさにする（12/15 実測：OpenRouter が 32768 で 402）。
                    options = RequestOptions(maxOutputTokens = if (LeanMode.isLean(runConfig.id, runConfig.model)) minOf(maxOutputTokens, LEAN_MAX_OUTPUT) else maxOutputTokens, thinking = thinking,
                        modelCatalogs = providers.catalogs.first(), customReasoning = reasoningPrefs.reasoningConfigs,
                        customThinkingLevels = customLevels),
                    maxContextTokens = contextLimit,
                    autoCompactTokens = { controls.flow(sid).value.autoCompactTokens
                        ?: settings.settings.first().autoCompactTokens },
                    mode = if (conversation.isChat) AgentMode.ACT else mode,
                    conversation = conversation,
                    searchDepth = searchDepthOverride ?: reasoningPrefs.searchDepth,
                    chatImageFrequency = reasoningPrefs.chatImageFrequency,
                    chatInstructions = reasoningPrefs.chatInstructions,
                    maxIterations = maxIterations,
                    // Connected MCP servers ride into this run; a failing
                    // server must never block the run itself.
                    extraTools = if (conversation.isChat || runWorkspace is ChatWorkspaceFs) emptyList() else mcp?.activeTools(runWorkspace, projectConfiguration, settings.settings.first().permissionMode, "$sid:$turnId").orEmpty(),
                    projectConfiguration = projectConfiguration,
                    pluginsApproved = projectToolsApproved,
                    resolveSubagentModel = modelResolver::resolve,
                    repoMapEnabled = repoMapOn,
                    pinnedInstructions = record.pins,
                    subagentRuns = subagents,
                    steering = steeringInbox(sid, turnId),
                    durableEvent = { event ->
                        if (event is AgentEvent.Notice && event.text.startsWith(LoopStopSummary.REASON_NOTICE_PREFIX)) {
                            lastLoopDetail = event.text.removePrefix(LoopStopSummary.REASON_NOTICE_PREFIX).take(80)
                        }
                        if (event is AgentEvent.Finished) finishedNormally = event.reason == null
                        if (event is AgentEvent.Finished && LoopStopSummary.isLoopStop(event.reason)) {
                            recordLoopStop(sid, turnId, taskId, event.reason!! + (lastLoopDetail?.let { "（$it）" } ?: ""))
                        }
                        if (event is AgentEvent.Error) recoverableInterruption = event.recoverable
                        if (event is AgentEvent.Usage) {
                            val price = if (event.providerName.startsWith("ChatGPT · ")) null else com.androidharness.app.llm.ModelPrices.estimateAt(
                                model = event.model, totalInputTokens = event.inputTokens.toLong(),
                                outputTokens = event.outputTokens.toLong(), cachedTokens = event.cachedInputTokens.toLong(),
                                cacheWriteTokens = event.cacheWriteTokens.toLong(),
                                providerKey = event.providerKey ?: com.androidharness.app.llm.ModelsDev.providerKeyFor(runConfig.baseUrl),
                                atMillis = System.currentTimeMillis(),
                            )
                            budget.add(event.inputTokens, event.outputTokens, price)
                            if (record.limits.cost > 0 && price == null) {
                                controls.update(sid) { it.copy(reason = "Cost unavailable for this model") }
                            }
                        }
                        handleEvent(sid, event)
                        if (event is AgentEvent.ToolMessageCommitted || event is AgentEvent.Usage || event is AgentEvent.AssistantCommitted) {
                            val usage = budget.usage()
                            controls.update(sid) { it.copy(usedTokens = usage.first, usedCost = usage.second, elapsedMs = usage.third) }
                        }
                    },
                ).collect { }
                completed = finishedNormally && live.value.error == null
            } catch (paused: TaskPaused) {
                controls.update(sid) { it.copy(reason = paused.reasonText) }
            } catch (ce: CancellationException) {
                live.update { it.copy(cancelled = true) }
                throw ce
            } catch (e: Exception) {
                if (com.androidharness.app.data.db.OversizedRowHealer.isOversizedRowError(e)) {
                    // 01/01 18:32 定期点検：大きすぎる行を切り、場所と切った欄を理由に残して、待って続ける（下の分岐）。
                    val healed = runCatching { sessions.healOversizedRows() }.getOrElse { listOf("直せず：${it.message?.take(60)}") }
                    runCatching { com.androidharness.app.automation.FeatureUsage.hit("dbRowHeal") }
                    // 01/02 00:55：評価の集計は理由の頭だけを残すので、切った欄（どの表のどの欄が大きいか）を場所より前に置く。
                    val msg = "${com.androidharness.app.data.db.OversizedRowHealer.MARK}（切った欄 ${healed.joinToString(",").ifBlank { "なし" }}・" +
                        "場所 ${com.androidharness.app.data.db.OversizedRowHealer.whereFrom(e)}）：${e.message.orEmpty().take(80)}"
                    controls.update(sid) { it.copy(reason = msg) }
                    live.update { it.copy(error = msg) }
                } else live.update { it.copy(error = e.message ?: "Unexpected error") }
            } finally {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                mcp?.releaseWorkspaceTools("$sid:$turnId")
                compactionSnapshots.remove(sid)
                flushJob?.cancel()
                usageJob?.cancel()
                promptJob?.cancel()
                val usage = budget.usage()
                val cancelled = live.value.cancelled
                if (taskId != null && !cancelled) runCatching { budget.noteRunEnd(completed, budget.runTokens()) }
                // 12/27 段階 4 子 3（記録だけ）：最後の返事の日付が今の年と食い違うかを、区切りあり・対照群に分けて数える。
                if (taskId != null && completed) runCatching {
                    FactsMismatch.record(taskId, sessions.messages(sid).lastOrNull { it.role == Role.ASSISTANT }?.text, System.currentTimeMillis())
                }
                if (record.initialPromptId.startsWith("telegram-")) runCatching {
                    remoteCompletions.save(RunCompletion(record.initialPromptId, sid, turnId, completed, cancelled,
                        if (completed || cancelled) null else controls.flow(sid).value.reason ?: live.value.error ?: "Task interrupted"))
                }.onFailure { live.update { it.copy(error = "Could not save the remote run outcome. Open this chat to review its results.") } }
                runCatching { controls.update(sid) { it.copy(status = if (completed || cancelled) "idle" else "paused", completed = completed,
                    reason = if (completed || cancelled) null else it.reason ?: live.value.error ?: "Task interrupted",
                    usedTokens = usage.first, usedCost = usage.second, elapsedMs = usage.third) } }
                    .onFailure { failure -> live.update { it.copy(error = "Could not save progress: ${failure.message}") } }
                RuntimeNotifier.setSessionPrompts(sid, emptyList())
                val planText = if (mode == AgentMode.PLAN && completed) {
                    runCatching {
                        sessions.messages(sid).lastOrNull { it.role == Role.ASSISTANT }?.text
                    }.getOrNull()
                } else null
                lingerJobs.remove(sid)?.cancel()
                val pendingPlan = planText?.takeIf { t -> t.isNotBlank() }
                // Persist alongside the live state: the approval card must
                // survive process death, not just this app scope.
                runCatching { sessions.setPendingPlan(sid, pendingPlan) }
                live.update {
                    it.copy(
                        running = false,
                        turnId = null,
                        streamingText = null,
                        streamingThinking = null,
                        turnStartedAt = null,
                        // Keep lastCommittedId: the UI's hold needs it to know
                        // which committed row it is waiting on.
                        liveMessageId = null,
                        runningCalls = emptyList(),
                        codeDrafts = emptyMap(), packageProgress = emptyMap(),
                        pendingApproval = null,
                        pendingQuestion = null,
                        questionAutoAt = null,
                        pendingEnvironment = null,
                        currentToolAction = null,
                        subagentSteps = emptyMap(),
                        retryStatus = null,
                        queuedMessage = null,
                        pendingPlan = pendingPlan,
                    )
                }
                mainRunningSessionIds.update { it - sid }
                runningSessionIds.update { if (hasActiveSubagents(sid)) it else it - sid }
                synchronized(lock) {
                    turnIds.remove(sid)
                    allowedTools.remove(sid)
                    grantStore.finish(sid)
                    deltaBuffers.remove(sid)
                }
                try {
                    val result = if (notifyOnFinish) notifyFinished(sid, if (completed) live.value.error else
                        controls.flow(sid).value.reason ?: "Task paused") else null
                    end = RunFollowUps.End(sid, runId,
                        finishedNotification = completed && (!notifyOnFinish || result?.ok == true),
                        recoverableInterruption = !completed && !cancelled && recoverableInterruption)

                } finally { releaseKeepalive() }
                }
            }
        }
        // 実行系列（自動継続を含む）が終わるまで Lease を延長し続ける。
        // Run の起動が確定してから始める（起動前に例外が出た Lease は延長せず、期限切れで回収させる）。
        taskId?.let { id -> workTimelineRepository?.let { repo -> startLeaseHeartbeat(id, sid, repo) } }
        job.invokeOnCompletion {
            synchronized(lock) { if (jobs[sid] === job) jobs.remove(sid) }
            // 評価基盤：1 回分の実行を残す（完了で消えない累積の試行回数・再試行の消費のため）。
            taskId?.let { id -> val st = controls.flow(sid).value
                GuardEvents.recordRun(id, sid, runStartedAt, System.currentTimeMillis(),
                    if (st.completed) "completed" else st.status, st.reason?.take(120), st.provider?.model)
                // 12/25 14:40 定期点検：打ち切り 65 回中 61 回が 1 つのモデルで、始めのモデルでは 20 回後回しにしているのに
                // そのモデルの実行が 24h で 338 回ある。打ち切った回のモデルが、始めのモデルのままか・途中の切り替えで来たかを数える（動作は変えない）。
                LoopStopSummary.loopStopPath(st.reason, runConfig.model, st.provider?.model, followUpRunId != null)
                    ?.let(com.androidharness.app.automation.FeatureUsage::hit) }
            val ended = end ?: run {
                // End が記録されずに終わった（起動途中の例外等）。延長だけ止め、Lease は期限切れで回収させる。
                taskId?.let(::stopLeaseHeartbeat)
                return@invokeOnCompletion
            }
            if (record.automationRunId != null) {
                taskId?.let(::stopLeaseHeartbeat)
                return@invokeOnCompletion
            }
            val successor = appScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                // Wait outside the completed job so starting its successor cannot join itself.
                job.join()
                // A send accepted while busy must reach durable storage before deciding what follows.
                synchronized(lock) { queueWrites[sid]?.toList() }.orEmpty().forEach { it.join() }
                if (ended.recoverableInterruption) delay(RetryPolicy.delayMs(controls.flow(sid).value.autoContinueAttempts + 1))
                // 12/28 08:32 [効率]：確認の命令（確認用アプリで試験を流す）を作業場所の鍵の中で走らせていたので、その間すべての実行の開始が
                // 待たされた（resumeStepGuard 平均 179 秒・始められる作業ありの回の 31/41 が再開の判定のロック待ち）。鍵を取る前に先に走らせておく。
                // 判定（合格・不合格の扱い）は鍵の中でこれまでどおり行う。仕様が鍵の中で読んだものと違えば、鍵の中で確かめ直す。
                val preVerified = if (taskId == null) null else kotlinx.coroutines.withContext(Dispatchers.IO) {
                    runCatching { preVerify(taskId, sid, ended, runWorkspace) }.getOrNull()
                }
                val guardWaitAt = System.currentTimeMillis()
                kotlinx.coroutines.withContext(Dispatchers.IO) { workspaceGuard.withLock {
                    val guardHeldAt = System.currentTimeMillis()
                    try {
                    dropDeliveredSteering(sid)
                    when (val action = followUps.next(ended)) {
                        null -> {
                            // 自動継続なし：Run単位の終了がWorkTask全体の終了を意味する。
                            // 正常完了なら「完了」、キャンセルなら「中断」、異常終了なら「失敗」として進捗を永続化する。
                            // 実行中マーカーも解放して、二重実行防止の状態を整合させる。
                            taskId?.let { taskId ->
                                workTimelineRepository?.let { repo ->
                                    // 後処理の途中で取り消されると「進行中」のまま残り、自動再開の対象から外れる（T8B）。
                                    // 取り消しを受け付けずに最後まで行い、例外でも状態を必ず確定させる。
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                                    // 正常完了・異常終了・キャンセルのいずれでも Lease を解放し、
                                    // 実行中マーカーも解放する。所有者不一致時は false を返すのみで
                                    // エラーにはならない。
                                    stopLeaseHeartbeat(taskId)
                                    repo.releaseLease(taskId, sid)
                                    repo.clearWorkTaskRunning(taskId)
                                    // 追加課題 E：この作業が借りていたファイルを返す。
                                    FileLocks.releaseAll(sid)
                                    // 12/20：作業が終わったら 1 分後に見回り（経験の記録・発見）を回す。15 分ごとの回を待つと、
                                    // 手が空いてから次の作業までが長かった。
                                    runCatching { com.androidharness.app.automation.CiUpdateWorker.scheduleSoon(context) }
                                    val specAtStart = specSnapshots.remove(taskId)
                                    try {
                                    repo.getWorkTask(taskId)?.let { task ->
                                        // invokeOnCompletion からは job 内のローカル completed/cancelled を参照できない。
                                        // End のフラグと controls 状態から判定する。
                                        val saved = controls.flow(sid).value
                                        when {
                                            saved.reason in TaskBudget.LIMIT_REASONS -> {
                                                // 1 回の実行の使用量の上限に達した（T7-1）。12/20 利用者：見ていない間に止まったままになるので、
                                                // 利用者の判断は待たない。6 時間あけて（モデルの選び直し・学習が進むのを待って）新しい上限で
                                                // 自動で続け、それが [BUDGET_AUTO_RESUMES] 回を超えたら失敗にして、発見に計画し直させる。
                                                val prefs = context.getSharedPreferences("budget_resumes", Context.MODE_PRIVATE)
                                                val n = prefs.getInt(task.id, 0) + 1
                                                prefs.edit().putInt(task.id, n).apply()
                                                val what = "使用量の上限に達しました（${saved.reason}、${saved.usedTokens / 1000}k トークン・${saved.elapsedMs / 60_000} 分）"
                                                if (n <= BUDGET_AUTO_RESUMES) {
                                                    // 12/22：6 時間待ちで、残った作業がすべて止まり何時間も空いた（止まり 137 分）。上限はこの作業の使用量で、
                                                    // 提供元の上限ではないので長く待つ意味は無い。30 分後に、この回で使ったモデルを避けて（別のモデルで）続ける。
                                                    saved.provider?.let { p -> ModelAvoid.add(context, task.id, p.id, p.model) }
                                                    repo.setWorkTaskInterruptionReason(task.id, "$what。30 分後に別のモデルで続けます（$n/$BUDGET_AUTO_RESUMES 回目）")
                                                    repo.setWorkTaskRetryAfter(task.id, JstTimeUtils.nowEpochMillis() + 30 * 60_000L)
                                                    repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                                                } else {
                                                    repo.setWorkTaskInterruptionReason(task.id, "$what。自動で続ける回数（$BUDGET_AUTO_RESUMES 回）を使い切ったので失敗にしました")
                                                    repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_FAILED)
                                                }
                                                recordTaskFailure(com.androidharness.app.data.ErrorClass.TASK_FAILED, task, sid,
                                                    "使用量の上限（${saved.reason}）$n 回目")
                                            }
                                            UserDecisionGate.isWaiting(task) -> {
                                                // 利用者の判断待ち（T4-4）。検証や自動再開にかけず、利用者の指示まで中断のまま残す。
                                                repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                                                recordTaskFailure(com.androidharness.app.data.ErrorClass.NEEDS_USER_DECISION, task, sid,
                                                    task.interruptionReason!!.removePrefix(UserDecisionGate.WAITING_PREFIX))
                                            }
                                            ended.finishedNotification || saved.completed -> {
                                                // モデルが作業を終えただけでは「完了」にしない。
                                                // 検証仕様をプログラムで実行し、合格したときだけ完了にする（T2-2）。
                                                val tampered = specAtStart != null && specAtStart != task.verificationMethod.orEmpty()
                                                if (tampered) recordTaskFailure(com.androidharness.app.data.ErrorClass.VERIFICATION_FAILED, task, sid,
                                                    "検証仕様が実行中に書き換えられたため、実行開始時の仕様で検証した")
                                                val spec = CompletionVerifier.parse(if (specAtStart != null) specAtStart.ifEmpty { null } else task.verificationMethod)
                                                val activeChildren = repo.getWorkTasks(task.id)
                                                    .count { it.progressState in WorkResumptionManager.ACTIVE_CHILD_STATES }
                                                if (activeChildren > 0) {
                                                    // 子タスクに分けた（T5-1）。子がすべて終わるまで待ち、その後に親を再開して検証する。
                                                    // 失敗ではないため試行回数は戻す。
                                                    repo.setWorkTaskInterruptionReason(task.id, "子タスクの完了待ち（${activeChildren} 件）")
                                                    repo.saveResumptionAttemptCount(task.id, 0)
                                                    repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                                                } else if (spec == null) {
                                                    val reason = "検証仕様がないため完了を確認できません（verificationMethod に JSON の checks が必要）"
                                                    repo.setWorkTaskInterruptionReason(task.id, reason)
                                                    repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_FAILED)
                                                    recordTaskFailure(com.androidharness.app.data.ErrorClass.TASK_FAILED, task, sid, reason)
                                                } else {
                                                    // 12/27：file_exists がフォルダを指すときはフォルダがあれば合格（以前は必ず不合格）。
                                                    val dirCheck = CompletionVerifier.workspaceDirChecker(runWorkspace)
                                                    val specRaw = if (specAtStart != null) specAtStart.ifEmpty { null } else task.verificationMethod
                                                    val rawResult = preVerified?.takeIf { it.first == specRaw }?.second
                                                        ?: CompletionVerifier.verifyWithCommandsAndDirs(spec,
                                                        CompletionVerifier.workspaceReader(runWorkspace),
                                                        isDirectory = dirCheck,
                                                        runCommand = commandRunner?.let { r -> { cmd: String -> r(runWorkspace, cmd) } })
                                                    if (preVerified != null && preVerified.first != specRaw) com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.VERIFY_PRE_MISMATCH)
                                                    repeat(runCatching { CompletionVerifier.dirExistsPasses(spec, dirCheck) }.getOrDefault(0)) {
                                                        com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.VERIFY_DIR_EXISTS)
                                                    }
                                                    // 12/26：「ファイルがありません」の不合格に、同じ名前のファイルが別の場所にあればその場所を添え、数える（判定は変えない）。
                                                    val (result, missing) = runCatching {
                                                        CompletionVerifier.addMissingFileHints(rawResult, spec, CompletionVerifier.workspaceNameFinder(runWorkspace))
                                                    }.getOrDefault(rawResult to (0 to 0))
                                                    repeat(missing.first) { com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.VERIFY_MISSING_ELSEWHERE) }
                                                    repeat(missing.second) { com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.VERIFY_MISSING_NOWHERE) }
                                                    // 評価基盤：自己申告・実装の確認（ファイルの確認）・検証の成功を分けて残す。目的の達成は確かめる方法が無いので未検証（null）。
                                                    runCatching { OutcomeRecorder.record(task.id, sid, saved.provider?.model, spec, result, tampered) }
                                                    // 12/24：確認の準備（写し）が実行用・確認用アプリの応答待ちで失敗したのは作業の誤りではない。
                                                    // 同じ不合格の数に入れず、失敗の記録も残さずに待って確かめ直す（合格にはしない）。
                                                    val infraDown = !result.passed && VerifyRepeat.infraUnavailable(result.summary())
                                                    // 12/27 22:32：不合格の数が前回より減ったか（進んでいるか）を数える（記録だけ・判定は変えない）。
                                                    if (!result.passed && !infraDown) runCatching {
                                                        when (VerifyRepeat.progress(context, task.id, result.summary())) {
                                                            "fewer" -> com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.VERIFY_FAIL_FEWER)
                                                            "same" -> com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.VERIFY_FAIL_SAME_COUNT)
                                                            "more" -> com.androidharness.app.automation.FeatureUsage.hit(com.androidharness.app.automation.FeatureUsage.VERIFY_FAIL_MORE)
                                                        }
                                                    }
                                                    val stopWhy = if (result.passed) { VerifyRepeat.clear(context, task.id); null }
                                                        else if (infraDown) null
                                                        else VerifyRepeat.stop(context, task.id, result.summary())
                                                    if (result.passed) {
                                                        runCatching { com.androidharness.app.automation.CodeVolume.verified(task.id) }
                                                        // 12/28 フェーズ 13：ファイルの有無だけで合格した作業のファイルが中身の無いものかを数える（記録だけ・判定は変えない）。
                                                        runCatching { com.androidharness.app.automation.CheckFollowUp.recordShallow(spec.checks.map { it.type to it.path }, CompletionVerifier.workspaceReader(runWorkspace)) }
                                                        repo.setWorkTaskInterruptionReason(task.id, null)
                                                        Blackboard.post(context, task.parentId, "完了：${task.title.take(60)}（確認：${CompletionVerifier.describe(spec).replace("\n", " ").take(100)}）")
                                                        repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_COMPLETED,
                                                            completedAt = JstTimeUtils.nowEpochMillis())
                                                        // 完了したら自動再開の試行回数と遮断状態を戻す。
                                                        repo.saveResumptionAttemptCount(task.id, 0)
                                                        repo.saveResumptionCircuitBreaker(task.id, WorkResumptionManager.CIRCUIT_BREAKER_CLOSED)
                                                        TransientRefund.clear(context, task.id)
                                                        // このタスクの過去の失敗は解決済みにする（教訓としては残る）。
                                                        runCatching { errorRecords?.resolveTaskErrors(task.id, "検証に合格して完了") }
                                                    } else if (infraDown) {
                                                        repo.setWorkTaskInterruptionReason(task.id,
                                                            "確認を実行できなかった（実行用・確認用アプリの応答待ち。作業の誤りではないので、作業を変えずに確かめ直す）: ${result.summary().take(300)}")
                                                        repo.setWorkTaskRetryAfter(task.id,
                                                            JstTimeUtils.nowEpochMillis() + WorkResumptionManager.TRANSIENT_WAIT_MS)
                                                        repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                                                    } else if (stopWhy != null) {
                                                        // 12/22：直らない不合格（確認の命令が環境で動かない・同じ不合格の繰り返し）を何度も再開しない。
                                                        // 検証の判定そのものは変えない（合格にはしない）。打ち切って、発見に計画し直させる。
                                                        val why = stopWhy
                                                        recordTaskFailure(com.androidharness.app.data.ErrorClass.VERIFICATION_FAILED,
                                                            task, sid, "検証失敗（$why）: ${result.summary()}")
                                                        repo.setWorkTaskInterruptionReason(task.id, "検証失敗のため打ち切り（$why）: ${result.summary().take(300)}")
                                                        Blackboard.post(context, task.parentId, "打ち切り：${task.title.take(50)}（$why）${result.summary().take(100)}")
                                                        repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_FAILED)
                                                    } else {
                                                        recordTaskFailure(com.androidharness.app.data.ErrorClass.VERIFICATION_FAILED,
                                                            task, sid, "検証失敗: ${result.summary()}")
                                                        Blackboard.post(context, task.parentId, "不合格：${task.title.take(50)}：${result.summary().take(120)}")
                                                        // 不合格の理由を残し、待機後に再開させる。再開の上限は WorkResumptionManager が管理する。
                                                        repo.setWorkTaskInterruptionReason(task.id, "検証失敗: ${result.summary()}")
                                                        repo.setWorkTaskRetryAfter(task.id,
                                                            JstTimeUtils.nowEpochMillis() + WorkResumptionManager.TRANSIENT_WAIT_MS)
                                                        repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                                                    }
                                                }
                                            }
                                            ended.recoverableInterruption -> {
                                                // 回復可能な中断。理由に応じた待機時間を置いてから自動再開の対象に戻す。
                                                val reasonClass = classifyInterruptionText(saved.reason.orEmpty())
                                                if (reasonClass == InterruptionReason.API_QUOTA) {
                                                    // 利用制限（トークン切れ）はタスクの失敗ではない。回復時刻が分からないため、
                                                    // 試行回数を戻して、回復するまで待機と再開を繰り返す（B-8）。
                                                    repo.saveResumptionAttemptCount(task.id,
                                                        (repo.getResumptionAttemptCount(task.id) - 1).coerceAtLeast(0))
                                                } else if (TransientRefund.take(context, task.id, saved.reason.orEmpty())) {
                                                    // 12/25：混雑・通信・実行用アプリの応答なし・空の返答も作業の誤りではない。回数を返す（上限つき）。
                                                    repo.saveResumptionAttemptCount(task.id,
                                                        (repo.getResumptionAttemptCount(task.id) - 1).coerceAtLeast(0))
                                                }
                                                val wait = WorkResumptionManager.waitMillisFor(reasonClass)
                                                repo.setWorkTaskRetryAfter(task.id, JstTimeUtils.nowEpochMillis() + wait)
                                                repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                                            }
                                            saved.status == "idle" && !saved.completed -> {
                                                // ユーザーの停止（キャンセルは idle + completed=false になる）。
                                                // 自動再開でユーザーの停止を上書きしないよう、再開可能時刻を無期限にする。
                                                repo.setWorkTaskRetryAfter(task.id, Long.MAX_VALUE)
                                                repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                                            }
                                            LoopStopSummary.containsLoopStop(saved.reason) -> {
                                                // 12/26：tool_call_signature_repeat などほかの打ち切りも同じ扱い（以前は 1 回目で「失敗」になっていた）。
                                                // 12/20：モデルが同じ返答・道具の呼び出しを繰り返して打ち切られた。作業そのものの失敗とは限らない
                                                // （同じ時間帯に 3 件がこれで即「失敗」になり、何時間も作業が無くなった）。30 分あけて再開する。
                                                // 再開の回数は自動再開の上限で数えるので、何度も続けば失敗になる。
                                                // 12/22：同じモデルで再開すると同じ繰り返しに陥る（kilo-auto/free で 28 回）。この作業では 24 時間そのモデルを避ける。
                                                saved.provider?.let { p -> ModelAvoid.add(context, task.id, p.id, p.model) }
                                                // 12/26 22:32：別のモデルで続けた次の回は 9 割が完了するので、打ち切りの回は 2 回まで再開の回数を返す。
                                                if (TransientRefund.takeLoop(context, task.id, saved.reason))
                                                    repo.saveResumptionAttemptCount(task.id, (repo.getResumptionAttemptCount(task.id) - 1).coerceAtLeast(0))
                                                repo.setWorkTaskInterruptionReason(task.id, "返答の繰り返しで打ち切り（${saved.reason.orEmpty().take(80)}）。3 分後に別のモデルで再開")
                                                // 12/21：30 分→3 分（止まる時間を減らす。回数は自動再開の上限で数えるので無限には続かない）。
                                                repo.setWorkTaskRetryAfter(task.id, JstTimeUtils.nowEpochMillis() + 3 * 60_000L)
                                                repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                                                recordTaskFailure(com.androidharness.app.data.ErrorClass.TASK_FAILED, task, sid,
                                                    "返答の繰り返しで打ち切り: ${saved.reason.orEmpty().take(120)}")
                                            }
                                            BatteryGate.PAUSE_REASON in saved.reason.orEmpty() -> {
                                                // 12/28 20:32 定期点検：電池の一時停止（BatteryGate）の文がどの種類にも当たらず、下の else で
                                                // 「回復できない停止」→失敗になっていた（24h で 4 作業・164 分、自己診断の作業まで作られた）。
                                                // 利用者の決定は「止めて、充電されたら再開」なので中断にし、再開の回数も返す（始めるのは BatteryGate が止める）。
                                                repo.setWorkTaskInterruptionReason(task.id, BatteryGate.PAUSE_REASON)
                                                repo.saveResumptionAttemptCount(task.id, (repo.getResumptionAttemptCount(task.id) - 1).coerceAtLeast(0))
                                                repo.setWorkTaskRetryAfter(task.id, JstTimeUtils.nowEpochMillis() + 60_000L)
                                                repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                                                runCatching { com.androidharness.app.automation.FeatureUsage.hit("batteryPausedTask") }
                                            }
                                            classifyInterruptionText(saved.reason.orEmpty()).let {
                                                it == InterruptionReason.API_QUOTA || it == InterruptionReason.MODEL_PROVIDER_ERROR ||
                                                    it == InterruptionReason.NETWORK_ERROR
                                            } -> {
                                                // 12/21：通信の切断（Software caused connection abort）・提供元の 5xx（Upstream server error）・
                                                // 思考中の出力上限で、86 万トークン分の作業がその場で「失敗」になっていた。これも待って続ける
                                                // （再開の回数は自動再開の上限で数える）。
                                                // 全モデルが上限（429）やモデル側の誤りで止まったのは、作業の失敗ではない（12/18 実測：
                                                // 6 件を同時に流し、無料枠の毎分の上限で 5 件が「失敗」になった）。待ってから続ける。
                                                val reasonClass = classifyInterruptionText(saved.reason.orEmpty())
                                                repo.setWorkTaskInterruptionReason(task.id, "モデル・通信の誤りで中断: ${saved.reason.orEmpty().take(200)}")
                                                // 12/25：利用制限に加え、混雑・通信・実行用アプリの応答なし・空の返答でも回数を返す（同じ作業で上限つき。
                                                // circuitTasks で打ち切りの 13 作業中 7 作業がこれらで 3 回の枠を使っていた）。
                                                if (reasonClass == InterruptionReason.API_QUOTA || TransientRefund.take(context, task.id, saved.reason.orEmpty()))
                                                    repo.saveResumptionAttemptCount(task.id, (repo.getResumptionAttemptCount(task.id) - 1).coerceAtLeast(0))
                                                repo.setWorkTaskRetryAfter(task.id, JstTimeUtils.nowEpochMillis() + WorkResumptionManager.waitMillisFor(reasonClass))
                                                repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                                            }
                                            com.androidharness.app.data.db.OversizedRowHealer.isOversizedRowText(saved.reason.orEmpty()) &&
                                                healRawOversized(saved.reason.orEmpty()) && TransientRefund.takeOrphan(context, task.id) -> {
                                                // 01/01 18:32 定期点検：CursorWindow の失敗はハーネスの記録の大きさの問題で、作業の中身の失敗ではない。
                                                // 行を切った後に 1 分待って続ける（同じ作業で返すのは TransientRefund の枠まで）。
                                                repo.setWorkTaskInterruptionReason(task.id, saved.reason.orEmpty().take(300))
                                                repo.saveResumptionAttemptCount(task.id, (repo.getResumptionAttemptCount(task.id) - 1).coerceAtLeast(0))
                                                repo.setWorkTaskRetryAfter(task.id, JstTimeUtils.nowEpochMillis() + 60_000L)
                                                repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_PAUSED)
                                            }
                                            else -> {
                                                repo.updateWorkTaskProgress(task.id, WorkTimelineRepository.TASK_STATE_FAILED)
                                                recordTaskFailure(com.androidharness.app.data.ErrorClass.TASK_FAILED, task, sid,
                                                    "回復できない停止: ${saved.reason ?: "理由不明"}")
                                            }
                                        }
                                    }
                                    } catch (e: Exception) {
                                        recordBookkeepingFailure(repo, taskId, sid, e)
                                    }
                                    }
                                    // 依存が解けた次のタスクや待機中のタスクを拾うため、再開判定を予約する（T1-6）。
                                    runCatching { onTaskSeriesEnded?.invoke() }
                                }
                            }
                        }
                        else -> try {
                            val saved = controls.flow(sid).value
                            val continuing = action is RunFollowUps.Action.Continue
                            if (continuing) TaskBudget(saved.limits, saved.usedTokens, saved.usedCost, saved.elapsedMs).check()
                            val prompt = (action as? RunFollowUps.Action.Send)?.prompt
                            startRunLocked(sid, prompt?.text.orEmpty(), emptyList(), saved.provider ?: runConfig, apiKey,
                                settings.settings.first().permissionMode, mode, maxOutputTokens,
                                maxContextTokens, thinking, maxIterations, workspaceOverride = runWorkspace,
                                notifyOnFinish = notifyOnFinish, resume = continuing, queuedPromptId = prompt?.id,
                                followUpRunId = ended.runId, allowModelFallback = saved.allowModelFallback,
                                // 自動継続も同じタスクの実行系列として Lease を引き継ぐ（D-20）。
                                taskId = taskId)
                        } catch (ce: CancellationException) { throw ce }
                        catch (e: Exception) {
                            val reason = "Could not ${if (action is RunFollowUps.Action.Continue) "continue task" else "send queued message"}: ${e.message}"
                            // 継続を開始できなかった場合も実行系列は終わる。Lease を解放し「中断」に戻す。
                            taskId?.let { id ->
                                stopLeaseHeartbeat(id)
                                workTimelineRepository?.let { repo ->
                                    runCatching {
                                        repo.releaseLease(id, sid)
                                        repo.clearWorkTaskRunning(id)
                                        repo.updateWorkTaskProgress(id, WorkTimelineRepository.TASK_STATE_PAUSED)
                                    }
                                }
                                runCatching { onTaskSeriesEnded?.invoke() }
                            }
                            controls.update(sid) { it.copy(status = "paused", reason = reason) }
                            stateOf(sid).update { it.copy(error = reason) }
                            if (notifyOnFinish) notifyFinished(sid, reason)
                        }
                    }
                    } finally {
                        // 12/28 08:32：作業の後処理が鍵を待った時間・持っていた時間（1 秒以上だけ。記録だけ）。
                        if (taskId != null) {
                            val now = System.currentTimeMillis()
                            (guardHeldAt - guardWaitAt).let { if (it >= 1_000L) com.androidharness.app.automation.FeatureUsage.time(com.androidharness.app.automation.FeatureUsage.FINISH_GUARD_WAIT, it) }
                            (now - guardHeldAt).let { if (it >= 1_000L) com.androidharness.app.automation.FeatureUsage.time(com.androidharness.app.automation.FeatureUsage.FINISH_GUARD_HOLD, it) }
                        }
                    }
                } }
            }
            synchronized(lock) { followUpJobs[sid] = successor }
            successor.invokeOnCompletion { synchronized(lock) { if (followUpJobs[sid] === successor) followUpJobs.remove(sid) } }
            successor.start()
        }
        synchronized(lock) {
            jobs[sid] = job
            // A stop during setup must also cancel the run whose job was not registered yet.
            if (!followUps.isCurrent(sid, runId)) job.cancel()
            startSignal.complete(Unit)
        }
        return sid
    }

    /**
     * 12/28 08:32 [効率]：作業の後処理で、確認の命令を作業場所の鍵を取る前に走らせる（鍵の中の判定と同じ条件のときだけ）。
     * 返すのは（鍵の外で読んだ仕様の文字列, 確認の結果）。条件に当たらない・確認の命令が無いときは null（鍵の中でこれまでどおり確かめる）。
     */
    private suspend fun preVerify(taskId: String, sid: String, ended: RunFollowUps.End,
        runWorkspace: com.androidharness.app.workspace.WorkspaceFs): Pair<String?, TaskVerificationResult>? {
        val repo = workTimelineRepository ?: return null
        val task = repo.getWorkTask(taskId) ?: return null
        val saved = controls.flow(sid).value
        if (saved.reason in TaskBudget.LIMIT_REASONS || UserDecisionGate.isWaiting(task)) return null
        if (!(ended.finishedNotification || saved.completed)) return null
        val specAtStart = specSnapshots[taskId]
        val specRaw = if (specAtStart != null) specAtStart.ifEmpty { null } else task.verificationMethod
        val spec = CompletionVerifier.parse(specRaw) ?: return null
        if (spec.checks.none { it.type == CompletionVerifier.COMMAND }) return null
        if (repo.getWorkTasks(task.id).any { it.progressState in WorkResumptionManager.ACTIVE_CHILD_STATES }) return null
        val at = System.currentTimeMillis()
        val result = CompletionVerifier.verifyWithCommandsAndDirs(spec,
            CompletionVerifier.workspaceReader(runWorkspace),
            isDirectory = CompletionVerifier.workspaceDirChecker(runWorkspace),
            runCommand = commandRunner?.let { r -> { cmd: String -> r(runWorkspace, cmd) } })
        com.androidharness.app.automation.FeatureUsage.time(com.androidharness.app.automation.FeatureUsage.VERIFY_PRE_TIME, System.currentTimeMillis() - at)
        return specRaw to result
    }

    /**
     * タスクの実行系列が終わったときに呼ぶ（次の再開判定の予約に使う）。
     * Run の後処理の中で再開判定を直接実行すると Run の開始処理と競合し得るため、予約だけを行う。
     */
    @Volatile var onTaskSeriesEnded: (() -> Unit)? = null

    /** 失敗の記録先（T4-1）。null なら記録しない。 */
    @Volatile var errorRecords: com.androidharness.app.data.ErrorRecordRepository? = null

    /**
     * 実行後の後処理（検証・状態の確定）で例外が起きたとき、タスクを「中断」にして自動再開に戻す。
     * 「進行中」のまま残すと、プロセスを再起動するまで誰も拾わない（T8B）。
     */
    /**
     * 01/02 22:35 定期点検（E-1h-7）：CursorWindow の失敗が、実行の中（道具・記録の読み込み）で AgentEvent.Error の文として届くと、
     * 上の catch（行を切る直し）を通らず、切らないまま 1 分後に続けて同じ行で落ち、返す枠を使い切って「失敗」になっていた
     * （24h 3 作業・14 万トークン・114 分、理由は印の無い「Couldn't read row …」）。ここでも行を切ってから続ける。いつも true。
     */
    private suspend fun healRawOversized(reason: String): Boolean {
        if (com.androidharness.app.data.db.OversizedRowHealer.MARK in reason) return true
        runCatching { sessions.healOversizedRows() }
        runCatching { com.androidharness.app.automation.FeatureUsage.hit("dbRowHealLate") }
        return true
    }

    private suspend fun recordBookkeepingFailure(
        repo: WorkTimelineRepository,
        taskId: String,
        sessionId: String,
        e: Exception,
    ) {
        val reason = "実行後の後処理で例外: ${e::class.simpleName}: ${e.message.orEmpty().take(200)}"
        runCatching {
            repo.setWorkTaskInterruptionReason(taskId, reason)
            repo.setWorkTaskRetryAfter(taskId, JstTimeUtils.nowEpochMillis() + WorkResumptionManager.TRANSIENT_WAIT_MS)
            repo.updateWorkTaskProgress(taskId, WorkTimelineRepository.TASK_STATE_PAUSED)
        }
        runCatching {
            errorRecords?.recordFailure(
                stage = com.androidharness.app.data.ErrorStage.RUN,
                errorClass = com.androidharness.app.data.ErrorClass.EXCEPTION,
                message = reason,
                taskId = taskId,
                sessionId = sessionId,
                dedupKey = "bookkeeping|$taskId|${e::class.simpleName}",
            )
        }
    }

    private suspend fun recordTaskFailure(
        errorClass: com.androidharness.app.data.ErrorClass,
        task: com.androidharness.app.data.db.WorkTaskEntity,
        sessionId: String,
        message: String,
    ) {
        runCatching {
            errorRecords?.recordFailure(
                stage = com.androidharness.app.data.ErrorStage.RUN,
                errorClass = errorClass,
                message = "タスク「${task.title}」: $message",
                taskId = task.id,
                sessionId = sessionId,
                // 同じタスクの同じ失敗は 1 行にまとめる。
                dedupKey = "${errorClass.name}|${task.id}|${message.hashCode()}",
            )
        }
    }

    /**
     * 検証仕様のコマンドの確認（T2-4）を実行する。HarnessApp がシェルのツールで実装して渡す。
     * 未設定ならコマンドの確認は不合格になる。
     */
    @Volatile var commandRunner: (suspend (com.androidharness.app.workspace.WorkspaceFs, String) -> VerificationCommandRun)? = null

    /**
     * 出力ループによる停止を障害記録に残す（B-1 の計測用）。会話の中身は残さず、流れの形だけを残す。
     * 同じ実行の同じ理由は 1 行にまとめる。
     */
    private suspend fun recordLoopStop(sessionId: String, turnId: String, taskId: String?, reason: String) {
        runCatching {
            val summary = LoopStopSummary.describe(sessions.messages(sessionId))
            errorRecords?.recordFailure(
                stage = com.androidharness.app.data.ErrorStage.TURN,
                errorClass = com.androidharness.app.data.ErrorClass.OUTPUT_LOOP,
                message = "$reason: $summary",
                taskId = taskId,
                sessionId = sessionId,
                dedupKey = "OUTPUT_LOOP|$sessionId|$turnId|$reason",
            )
        }
    }

    /** タスクの実行系列の始めの検証仕様（[startRun] で記録、系列の終わりの検証で使う）。 */
    private val specSnapshots = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** タスクごとの Lease 延長ジョブ。実行系列（自動継続を含む）の間だけ動く。 */
    private val leaseHeartbeats = java.util.concurrent.ConcurrentHashMap<String, Job>()

    private fun startLeaseHeartbeat(taskId: String, owner: String, repo: WorkTimelineRepository) {
        leaseHeartbeats.computeIfAbsent(taskId) {
            appScope.launch(Dispatchers.IO) {
                while (true) {
                    delay(WorkTimelineRepository.LEASE_HEARTBEAT_MS)
                    // 延長できない＝Lease を失った（解放・回収済み）。延長を止める。
                    if (!runCatching { repo.extendLease(taskId, owner) }.getOrDefault(false)) break
                }
            }.also { heartbeat -> heartbeat.invokeOnCompletion { leaseHeartbeats.remove(taskId, heartbeat) } }
        }
    }

    private fun stopLeaseHeartbeat(taskId: String) {
        leaseHeartbeats.remove(taskId)?.cancel()
    }

    private val compactionSnapshots = java.util.concurrent.ConcurrentHashMap<String, SessionRepository.CompactionSnapshot>()

    private suspend fun handleEvent(sessionId: String, event: AgentEvent, persistedTurnId: String? = null) {
        val live = stateOf(sessionId)
        val turnId = persistedTurnId ?: synchronized(lock) { turnIds[sessionId] }
        when (event) {
            is AgentEvent.ThinkingProgress -> live.update { it.copy(thinkingTiming = event.timing) }
            is AgentEvent.Text -> {
                val buf = buffer(sessionId) ?: return
                synchronized(buf) {
                    buf.text.append(event.delta)
                    buf.dirty = true
                }
                live.update {
                    // Answer text closes the latest received reasoning span.
                    if (event.delta.isNotEmpty() && it.thinkingTiming.startedAt != null) {
                        it.copy(thinkingTiming = it.thinkingTiming.stop(ThinkingTiming.now()), retryStatus = null)
                    } else if (it.retryStatus != null) {
                        it.copy(retryStatus = null)
                    } else it
                }
            }

            is AgentEvent.Thinking -> {
                val buf = buffer(sessionId) ?: return
                synchronized(buf) {
                    buf.thinking.append(event.delta)
                    buf.dirty = true
                }
                live.update {
                    it.copy(
                        thinkingTiming = if (event.delta.isNotEmpty()) it.thinkingTiming.start(ThinkingTiming.now()) else it.thinkingTiming,
                        retryStatus = null,
                    )
                }
            }

            is AgentEvent.AssistantCommitted -> {
                flushDeltas(sessionId)
                // Commit under the id the live bubble has been using, so the UI
                // swaps live → committed in place instead of remove + insert.
                val id = live.value.liveMessageId ?: UUID.randomUUID().toString()
                val msg = event.message.copy(turnId = turnId, id = id)
                sessions.addMessage(sessionId, msg, turnId)
                live.update {
                    it.copy(
                        streamingText = null, streamingThinking = null,
                        liveMessageId = null, lastCommittedId = id,
                        thinkingTiming = ThinkingTiming(), reasoningTokens = null,
                        codeDrafts = it.codeDrafts.filterValues { draft -> draft.stage != CodeDraftStage.GENERATING },
                    )
                }
            }

            is AgentEvent.CodeDraft -> live.update { st ->
                val current = st.codeDrafts.filterValues { it.stage != CodeDraftStage.SAVED && it.stage != CodeDraftStage.FAILED }
                st.copy(codeDrafts = (current + (event.draft.id to event.draft)).entries.toList().takeLast(8).associate { it.toPair() },
                    thinkingTiming = st.thinkingTiming.stop(ThinkingTiming.now()), retryStatus = null)
            }
            AgentEvent.DraftDiscarded -> {
                buffer(sessionId)?.let { buf -> synchronized(buf) { buf.text.setLength(0) } }
                live.update { it.copy(streamingText = null) }
            }
            is AgentEvent.CodeDraftRemoved -> live.update { st -> st.copy(codeDrafts = st.codeDrafts - event.id) }
            AgentEvent.CodeDraftsCleared -> live.update { st -> st.copy(codeDrafts = st.codeDrafts.filterValues {
                it.stage == CodeDraftStage.SAVED || it.stage == CodeDraftStage.FAILED
            }) }
            is AgentEvent.ToolStarted -> {
                flushDeltas(sessionId)
                lingerJobs.remove(sessionId)?.cancel()
                // A large batch may have evicted this preview. Bring the active file to the end,
                // where a chat following live work can see it, even for one-shot tool responses.
                val preview = live.value.codeDrafts[event.call.id] ?: LiveCodePreview.build(
                    event.call.id, event.call.name, event.call.argumentsJson, complete = true,
                )?.copy(comparisonAvailable = event.call.name != "write_file",
                    responseOutputTokens = live.value.codeDrafts.values.firstOrNull {
                        it.stage != CodeDraftStage.SAVED && it.stage != CodeDraftStage.FAILED
                    }?.responseOutputTokens)
                live.update {
                    it.copy(
                        runningCalls = it.runningCalls + event.call,
                        currentToolAction = describeToolCall(event.call),
                        codeDrafts = if (preview == null) it.codeDrafts else
                            it.codeDrafts.filterValues { draft -> draft.stage != CodeDraftStage.SAVED && draft.stage != CodeDraftStage.FAILED } - event.call.id +
                                (event.call.id to preview.copy(stage = CodeDraftStage.WRITING)),
                    )
                }
            }

            is AgentEvent.PackageProgress -> live.update { st ->
                if (st.runningCalls.any { it.id == event.callId })
                    st.copy(packageProgress = st.packageProgress + (event.callId to event.status)) else st
            }
            is AgentEvent.ApprovalNeeded -> live.update { it.copy(pendingApproval = event.request) }
            is AgentEvent.QuestionNeeded -> {
                live.update { it.copy(pendingQuestion = event.request, questionAutoAt = null) }
                // Only Code questions continue on their own, and only when there is something to recommend.
                if (QuestionAutoContinue.answer(event.request) != null &&
                    !com.androidharness.app.data.ConversationConfig.decode(sessions.session(sessionId)?.conversationJson).isChat)
                    watchQuestion(sessionId, event.request)
            }
            is AgentEvent.EnvironmentNeeded -> live.update { it.copy(pendingEnvironment = event.request) }

            is AgentEvent.ToolMessageCommitted -> sessions.addMessage(sessionId, event.message, turnId)

            // Inner subagent turns persist under the parent session; the main
            // chat hides them (assistant rows carry the parent call id).
            is AgentEvent.SubagentMessageCommitted ->
                sessions.addMessage(sessionId, event.message, turnId)

            is AgentEvent.CodeActivity -> sessions.recordCodeActivity(sessionId, event.path, event.added, event.removed, event.activityId)
            is AgentEvent.FileEdited -> {
                live.update { st -> st.copy(codeDrafts = st.codeDrafts.mapValues { (id, draft) ->
                    if (id != event.callId) draft else draft.copy(comparisonAvailable = true, files = draft.files.map { file ->
                        if (com.androidharness.app.workspace.normalizeRelPath(file.path) != event.relPath) file
                        else file.copy(added = event.added.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), removed = event.removed.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                    })
                }) }
                event.callId?.let { callId -> sessions.recordToolCodeChange(
                    sessionId, event.turnId, callId, event.relPath, event.added, event.removed) }
                repoMap?.invalidate(event.relPath)
                sessions.recordFileEdit(
                    sessionId, event.turnId, event.relPath, event.added, event.removed,
                    activityId = "$sessionId:${event.turnId}:${event.callId ?: UUID.randomUUID()}:${event.relPath}",
                    countForUsage = event.countsKnown,
                )
                // Cumulative per-session tracking for the Files-changed view.
                sessions.recordFileChange(
                    sessionId = sessionId,
                    relPath = event.relPath,
                    added = event.added,
                    removed = event.removed,
                    existedBefore = event.existedBefore,
                    existsAfter = event.existsAfter,
                    beforeText = event.beforeText,
                )
            }

            is AgentEvent.ToolFinished -> {
                val remaining = live.value.runningCalls.filterNot { c -> c.id == event.callId }
                live.update {
                    it.copy(
                        runningCalls = remaining,
                        packageProgress = it.packageProgress - event.callId,
                        pendingApproval = null,
                        subagentSteps = it.subagentSteps - event.callId,
                        codeDrafts = it.codeDrafts.mapValues { (id, draft) ->
                            if (id == event.callId) draft.copy(stage = if (event.result.ok) CodeDraftStage.SAVED else CodeDraftStage.FAILED) else draft
                        },
                    )
                }
                if (remaining.isEmpty()) {
                    // linger the last action briefly so fast edits are perceptible
                    lingerJobs[sessionId] = appScope.launch {
                        delay(1_500)
                        live.update { it.copy(currentToolAction = null) }
                    }
                }
            }

            // Already saved by the steering inbox, before it left the queue.
            is AgentEvent.UserMessageInjected -> live.update { it.copy(queuedMessage = null) }

            is AgentEvent.Usage -> {
                if (event.parentCallId == null) live.update { st -> st.copy(reasoningTokens = event.reasoningTokens, codeDrafts = st.codeDrafts.mapValues { (_, draft) ->
                    if (draft.stage == CodeDraftStage.SAVED || draft.stage == CodeDraftStage.FAILED) draft
                    else draft.copy(responseOutputTokens = event.outputTokens.takeIf { it > 0 })
                }) }
                sessions.addUsage(
                    sessionId,
                    event.inputTokens.toLong(),
                    event.outputTokens.toLong(),
                    event.cachedInputTokens.toLong(),
                    event.cacheWriteTokens.toLong(),
                )
                sessions.recordUsage(
                    sessionId,
                    event.providerName,
                    event.model,
                    event.inputTokens.toLong(),
                    event.outputTokens.toLong(),
                    event.cachedInputTokens.toLong(),
                    event.cacheWriteTokens.toLong(),
                    turnId = turnId,
                    cacheReported = event.cacheReported,
                    cachePrices = event.cachePrices,
                )
            }

            is AgentEvent.ProviderChanged -> {
                controls.flow(sessionId).value.provider?.takeIf { event.persistSelection }?.let { from ->
                    try { chatModels.providerChanged(sessionId, from, event.config) }
                    catch (ce: CancellationException) { throw ce }
                    catch (_: Exception) { /* The running task still records the actual account below. */ }
                }
                controls.update(sessionId) { it.copy(provider = event.config, usedProviderIds = it.usedProviderIds + event.config.id) }
                val noticeId = sessions.addMessage(sessionId, ChatMessage(role = Role.SYSTEM, text = event.reason, turnId = turnId))
                compactionSnapshots[sessionId]?.let { snapshot ->
                    // This known notification is not a conversation edit. Keep the original retention boundary.
                    compactionSnapshots[sessionId] = snapshot.copy(messageIds = snapshot.messageIds + noticeId)
                }
                live.update { it.copy(retryStatus = event.reason) }
            }

            is AgentEvent.ProviderUsed -> controls.update(sessionId) { it.copy(usedProviderIds = it.usedProviderIds + event.providerId) }

            is AgentEvent.Notice -> {
                val noticeId = sessions.addMessage(sessionId, ChatMessage(role = Role.SYSTEM, text = event.text, turnId = turnId))
                compactionSnapshots[sessionId]?.let { snapshot -> compactionSnapshots[sessionId] = snapshot.copy(messageIds = snapshot.messageIds + noticeId) }
            }

            is AgentEvent.RateLimited -> {
                val seconds = (event.retryAfterMs / 1000.0).let { if (it < 1) "<1" else "%.0f".format(it) }
                live.update {
                    it.copy(retryStatus = "Rate limited · retry in ${seconds}s", codeDrafts = emptyMap())
                }
            }

            is AgentEvent.Retrying -> {
                val seconds = (event.delayMs / 1000.0).let { if (it < 1) "<1" else "%.0f".format(it) }
                live.update {
                    it.copy(retryStatus = "Retrying in ${seconds}s (attempt ${event.attempt}): ${event.reason}", codeDrafts = emptyMap())
                }
            }

            is AgentEvent.EstimatedContext -> live.update { it.copy(estimate = event.estimate) }
            is AgentEvent.Compacting -> {
                if (!compactionSnapshots.containsKey(sessionId)) compactionSnapshots[sessionId] = sessions.compactionSnapshot(sessionId)
                RuntimeNotifier.update(event.reason)
                live.update { it.copy(compactionNote = event.reason) }
            }

            is AgentEvent.Compacted -> {
                val snapshot = requireNotNull(compactionSnapshots[sessionId])
                val before = sessions.commitCompaction(sessionId, event.summary, snapshot, event.retainedMessageCount)
                compactionSnapshots.remove(sessionId)
                controls.update(sessionId) { it.copy(summaryOverride = event.summary, contextAfter = before) }
                live.update { it.copy(compactionNote = null) }
            }

            is AgentEvent.Error -> {
                if (compactionSnapshots.remove(sessionId) != null) {
                    sessions.addMessage(sessionId, ChatMessage(role = Role.SYSTEM, text = event.message, isError = true))
                }
                live.update { it.copy(error = event.message, compactionNote = null, codeDrafts = emptyMap()) }
            }

            is AgentEvent.SubagentStep -> live.update { st ->
                st.copy(
                    subagentSteps = st.subagentSteps +
                        (event.toolCallId to st.subagentSteps[event.toolCallId].orEmpty() + event.line),
                )
            }
            is AgentEvent.SubagentPreview -> Unit
            is AgentEvent.Finished -> event.reason?.let { reason ->
                // Abnormal end (no visible answer), show why instead of
                // ending the run silently.
                live.update { it.copy(error = reason) }
            }
        }
        actionText(live.value)?.let { RuntimeNotifier.update(it) }
    }

    // ------------------------------------------------------------------
    // User actions during a run
    // ------------------------------------------------------------------

    fun approve(sessionId: String, rememberForSession: Boolean) {
        val state = stateOf(sessionId).value
        val pending = state.pendingApproval ?: return
        resolveApproval(sessionId, state.turnId ?: return, pending.call.id, true, rememberForSession)
    }

    fun deny(sessionId: String) {
        val state = stateOf(sessionId).value
        resolveApproval(sessionId, state.turnId ?: return, state.pendingApproval?.call?.id ?: return, false, false)
    }

    /** A delayed Telegram button can resolve only the exact run and tool shown on that button. */
    fun respondToRemoteApproval(sessionId: String, turnId: String, callId: String, allow: Boolean, fingerprint: String? = null): Boolean =
        resolveApproval(sessionId, turnId, callId, allow, false, fingerprint)

    private fun resolveApproval(sessionId: String, turnId: String, callId: String, allow: Boolean, remember: Boolean, fingerprint: String? = null): Boolean {
        val live = stateOf(sessionId)
        while (true) {
            val current = live.value
            val pending = current.pendingApproval ?: return false
            if (current.turnId != turnId || pending.call.id != callId) return false
            if (fingerprint != null && RemotePromptIdentity.approval(pending) != fingerprint) return false
            if (!live.compareAndSet(current, current.copy(pendingApproval = null))) continue
            if (allow && remember) synchronized(lock) { grantStore.remember(sessionId, pending.grantKey) }
            return pending.response.complete(allow)
        }
    }

    fun answerQuestion(sessionId: String, answer: String) {
        val state = stateOf(sessionId).value
        respondToRemoteQuestion(sessionId, state.turnId ?: return, state.pendingQuestion?.callId ?: return, answer)
    }

    fun respondToRemoteQuestion(sessionId: String, turnId: String, callId: String, answer: String, fingerprint: String? = null): Boolean {
        val live = stateOf(sessionId)
        while (true) {
            val current = live.value
            val pending = current.pendingQuestion ?: return false
            if (current.turnId != turnId || pending.callId != callId) return false
            if (fingerprint != null && RemotePromptIdentity.question(pending) != fingerprint) return false
            if (!live.compareAndSet(current, current.copy(pendingQuestion = null, questionAutoAt = null))) continue
            return pending.response.complete(answer.ifBlank { "(no answer given)" })
        }
    }

    /** One countdown per open Code question; it follows the setting live and ends with the question. */
    private fun watchQuestion(sessionId: String, request: QuestionRequest) {
        val live = stateOf(sessionId)
        appScope.launch {
            QuestionAutoContinue.watch(
                askedAt = request.askedAt,
                enabled = settings.settings.map { it.autoContinueQuestions }.distinctUntilChanged(),
                open = live.map { it.pendingQuestion === request }.distinctUntilChanged(),
                onDeadline = { at -> live.update { if (it.pendingQuestion === request) it.copy(questionAutoAt = at) else it } },
                onExpired = { continueQuestion(sessionId, request) },
            )
        }
    }

    /** Answers with the recommendation, unless the user or a run ending got there first. */
    private fun continueQuestion(sessionId: String, request: QuestionRequest) {
        val live = stateOf(sessionId)
        val answer = QuestionAutoContinue.answer(request) ?: return
        while (true) {
            val current = live.value
            if (current.pendingQuestion !== request) return
            if (!live.compareAndSet(current, current.copy(pendingQuestion = null, questionAutoAt = null))) continue
            request.autoAnswered = true
            request.response.complete(answer)
            return
        }
    }

    /** Installs the full Linux environment and lets the run continue. */
    fun approveEnvironmentInstall(sessionId: String) {
        val state = stateOf(sessionId).value
        respondToRemoteEnvironment(sessionId, state.turnId ?: return, state.pendingEnvironment?.call?.id ?: return, true)
    }

    fun respondToRemoteEnvironment(sessionId: String, turnId: String, callId: String, allow: Boolean, fingerprint: String? = null): Boolean {
        val live = stateOf(sessionId)
        while (true) {
            val current = live.value
            val pending = current.pendingEnvironment ?: return false
            if (current.turnId != turnId || pending.call.id != callId) return false
            if (fingerprint != null && RemotePromptIdentity.environment(pending) != fingerprint) return false
            if (!live.compareAndSet(current, current.copy(pendingEnvironment = null,
                    installingEnvironment = if (allow) pending else current.installingEnvironment))) continue
            if (allow) installEnvironment(sessionId, pending) else pending.response.complete(false)
            return true
        }
    }

    private fun installEnvironment(sessionId: String, pending: EnvironmentRequest) {
        val live = stateOf(sessionId)
        appScope.launch {
            try {
                if (pending.repair && !linuxEnv.needsRepair()) {
                    // Nothing actually broken (e.g. self-heal fixed it first):
                    // answer immediately without a pointless reinstall.
                    pending.response.complete(true)
                    return@launch
                }
                linuxEnv.install(linuxEnv.fullPackages).getOrThrow()
                if (linuxEnv.isReady) {
                    pending.response.complete(true)
                } else {
                    val msg = (linuxEnv.state.value as? com.androidharness.app.data.env.EnvState.Failed)
                        ?.message ?: "Install did not complete"
                    live.update { it.copy(error = "Linux environment install failed: $msg") }
                    pending.response.complete(false)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                live.update { it.copy(error = "Linux environment install failed: ${e.message}") }
                pending.response.complete(false)
            } finally {
                live.update { if (it.installingEnvironment === pending) it.copy(installingEnvironment = null) else it }
            }
        }
    }

    fun denyEnvironmentInstall(sessionId: String) {
        val state = stateOf(sessionId).value
        respondToRemoteEnvironment(sessionId, state.turnId ?: return, state.pendingEnvironment?.call?.id ?: return, false)
    }

    fun stop(sessionId: String) {
        stoppedSubagentSessions += sessionId
        subagentFollowUps.remove(sessionId)?.cancel()
        subagents.stopSession(sessionId)
        followUps.stop(sessionId)
        synchronized(lock) { followUpJobs[sessionId]?.cancel() }
        synchronized(lock) { jobs[sessionId]?.cancel() }
    }

    /** Serializes stopping with run registration, including queued and subagent continuations. */
    internal suspend fun stopIfBackgroundDisabled() = workspaceGuard.withLock {
        if (!canRun()) stopAllAndJoin()
    }

    /** Cancels every live agent run and waits for each run's cleanup. */
    suspend fun stopAllAndJoin() {
        stoppedSubagentSessions += runningSessionIds.value
        subagentFollowUps.values.toList().forEach { it.cancel() }
        followUps.stopAll()
        val successors = synchronized(lock) { followUpJobs.values.toList() }
        successors.forEach { it.cancel() }
        val active = synchronized(lock) { jobs.values.toList() }
        active.forEach { it.cancel() }
        subagents.stopAllAndJoin()
        active.forEach { runCatching { it.join() } }
        successors.forEach { runCatching { it.join() } }
    }

    /**
     * Cancels the run and suspends until its cleanup has finished, so a follow-up
     * [startRun] cannot race the old job's finally block.
     */
    suspend fun stopAndJoin(sessionId: String) {
        stoppedSubagentSessions += sessionId
        subagentFollowUps.remove(sessionId)?.cancelAndJoin()
        followUps.stop(sessionId)
        synchronized(lock) { followUpJobs[sessionId] }?.cancelAndJoin()
        val job = synchronized(lock) { jobs[sessionId] }
        job?.cancel()
        subagents.stopSessionAndJoin(sessionId)
        job?.join()
    }

    /** Dismisses the pending PLAN-mode plan card without executing it. */
    fun clearPendingPlan(sessionId: String) {
        stateOf(sessionId).update { it.copy(pendingPlan = null) }
        appScope.launch { runCatching { sessions.setPendingPlan(sessionId, null) } }
    }

    /**
     * Re-arms a plan approval persisted on the session row after process
     * death wiped the in-memory live state; a live plan always wins.
     */
    fun seedPendingPlan(sessionId: String, plan: String?) {
        if (plan.isNullOrBlank()) return
        stateOf(sessionId).update { if (it.pendingPlan == null) it.copy(pendingPlan = plan) else it }
    }

    /**
     * AH Auto: the running task reads queued messages between steps. Each one
     * is saved to the chat before it leaves the queue. If the process dies in
     * between, [dropDeliveredSteering] finds the saved copy, so it is never
     * sent twice. After task leaves the queue alone for the next turn.
     * A message's own pick from holding send wins over the Settings mode.
     */
    private fun steeringInbox(sessionId: String, turnId: String) = SteeringInbox {
        val fallback = settings.settings.first().steeringMode
        synchronized(lock) { queueWrites[sessionId]?.toList() }.orEmpty().forEach { it.join() }
        val queue = controls.flow(sessionId).value.queue
            .filter { (it.steering ?: fallback) == com.androidharness.app.data.SteeringMode.AH_AUTO }
        if (queue.isEmpty()) return@SteeringInbox emptyList()
        val saved = sessions.messages(sessionId).mapNotNullTo(HashSet()) { it.id }
        val messages = queue.map { prompt ->
            ChatMessage(role = Role.USER, text = prompt.text, id = Steering.messageId(prompt.id), turnId = turnId).also {
                if (it.id !in saved) sessions.addMessage(sessionId, it, turnId)
            }
        }
        val taken = queue.mapTo(HashSet()) { it.id }
        controls.update(sessionId) { record -> record.copy(queue = record.queue.filterNot { it.id in taken }) }
        messages
    }

    private suspend fun dropDeliveredSteering(sessionId: String) {
        val queue = controls.flow(sessionId).value.queue
        if (queue.isEmpty()) return
        val saved = sessions.messages(sessionId).mapNotNullTo(HashSet()) { it.id }
        if (queue.none { Steering.messageId(it.id) in saved }) return
        controls.update(sessionId) { record -> record.copy(queue = record.queue.filterNot { Steering.messageId(it.id) in saved }) }
    }

    fun inject(sessionId: String, text: String, steering: com.androidharness.app.data.SteeringMode? = null) {
        val job = appScope.launch(Dispatchers.IO, start = kotlinx.coroutines.CoroutineStart.LAZY) {
            controls.update(sessionId) { it.copy(queue = it.queue + QueuedPrompt(text = text, steering = steering)) }
        }
        synchronized(lock) { queueWrites.getOrPut(sessionId) { mutableSetOf() }.add(job) }
        job.invokeOnCompletion { synchronized(lock) {
            queueWrites[sessionId]?.let { pending ->
                pending.remove(job)
                if (pending.isEmpty()) queueWrites.remove(sessionId)
            }
        } }
        job.start()
    }

    fun editQueued(sessionId: String, id: String, text: String) {
        appScope.launch { controls.update(sessionId) { it.copy(queue = it.queue.map { q ->
            if (q.id == id) q.copy(text = text.trim()) else q
        }.filter { q -> q.text.isNotBlank() }) } }
    }

    fun moveQueued(sessionId: String, id: String, offset: Int) {
        appScope.launch { controls.update(sessionId) { record ->
            val list = record.queue.toMutableList()
            val index = list.indexOfFirst { it.id == id }
            if (index >= 0) { val item = list.removeAt(index); list.add((index + offset).coerceIn(0, list.size), item) }
            record.copy(queue = list)
        } }
    }

    fun cancelQueued(sessionId: String) {
        appScope.launch { controls.update(sessionId) { it.copy(queue = emptyList()) } }
    }

    /** Release a completed schedule before advancing messages accepted while it was busy. */
    internal suspend fun finishScheduledRun(sessionId: String, ownerId: String, apiKey: String) =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            synchronized(lock) { queueWrites[sessionId]?.toList() }.orEmpty().forEach { it.join() }
            workspaceGuard.withLock {
                val saved = controls.flow(sessionId).value
                if (saved.automationRunId != ownerId || isRunning(sessionId) || saved.status != "idle" || !saved.completed) return@withLock
                controls.update(sessionId) { it.copy(automationRunId = null) }
                val prompt = saved.queue.firstOrNull() ?: return@withLock
                try {
                    val config = saved.provider ?: error("Saved provider is unavailable")
                    startRunLocked(sessionId, prompt.text, emptyList(), config, apiKey,
                        settings.settings.first().permissionMode, AgentMode.valueOf(saved.mode), saved.maxOutput,
                        saved.maxContext, ThinkingLevel.valueOf(saved.thinking), saved.maxIterations,
                        workspaceOverride = workspace.forSession(sessionId), queuedPromptId = prompt.id, onlyIfIdle = true,
                        allowModelFallback = saved.allowModelFallback)
                } catch (ce: CancellationException) { throw ce }
                catch (e: Exception) {
                    val reason = "Could not send queued message: ${e.message}"
                    controls.update(sessionId) { it.copy(status = "paused", reason = reason) }
                    stateOf(sessionId).update { it.copy(error = reason) }
                }
            }
        }

    suspend fun resumeTask(sessionId: String, apiKey: String, automationRunId: String? = null, notifyOnFinish: Boolean = true) {
        check(!isRunning(sessionId)) { "Task is already running" }
        val saved = controls.flow(sessionId).value
        check(saved.resumable) { "No interrupted task to resume" }
        val config = saved.provider ?: error("Saved provider is unavailable")
        TaskBudget(saved.limits, saved.usedTokens, saved.usedCost, saved.elapsedMs).check()
        val fs = workspace.forSession(sessionId)
        require(fs.displayPath == saved.workspacePath) { "The original workspace has changed" }
        startRun(sessionId, "", emptyList(), config, apiKey, settings.settings.first().permissionMode,
            AgentMode.valueOf(saved.mode), saved.maxOutput, saved.maxContext,
            ThinkingLevel.valueOf(saved.thinking), saved.maxIterations, workspaceOverride = fs, resume = true,
            onlyIfIdle = true, automationRunId = automationRunId, notifyOnFinish = notifyOnFinish,
            allowModelFallback = saved.allowModelFallback)
    }

    /**
     * Leaves a paused or interrupted task the user chose not to continue (issue #102).
     * History, usage and settings stay saved; the saved task stops blocking the chat,
     * and the next message starts a fresh run.
     */
    suspend fun dismissPausedTask(sessionId: String) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        check(!isRunning(sessionId)) { "Stop the running task before dismissing it" }
        // A pending auto-continue or queued send would otherwise start a new run
        // and put the same failure back on screen.
        followUps.stop(sessionId)
        synchronized(lock) {
            followUpJobs[sessionId]?.cancel()
            jobs[sessionId]?.cancel()
        }
        controls.update(sessionId) { it.copy(status = "idle", reason = null) }
    }

    // ------------------------------------------------------------------
    // Edit / rewind
    // ------------------------------------------------------------------

    /**
     * Rewinds workspace files to the state before the message [messageId] and
     * deletes that message and everything after it. The caller then re-sends
     * the edited text as a fresh run.
     */
    /** Whether resending from [messageId] would restore saved file versions, not just trim the conversation. */
    private suspend fun rewindRestoresFiles(sessionId: String, messageId: String): Boolean {
        val msgs = sessions.messages(sessionId)
        val index = msgs.indexOfFirst { it.id == messageId }
        if (index < 0) return false
        val withFiles = checkpoints.turnsWithCheckpoints(sessionId)
        return msgs.drop(index).any { it.turnId != null && it.turnId in withFiles }
    }

    suspend fun rewindAndTruncate(sessionId: String, messageId: String) {
        stopAndJoin(sessionId)
        engine.sideContexts.clear(sessionId)
        val msgs = sessions.messages(sessionId)
        val index = msgs.indexOfFirst { it.id == messageId }
        check(index >= 0) { "This message no longer exists. Refresh the chat before retrying." }
        check(msgs[index].role == Role.USER) { "Only user messages can be resent" }
        // distinct turns from the edited message onward, newest first
        val turnIds = msgs.drop(index).mapNotNull { it.turnId }.distinct().reversed()
        val fs = workspace.forSession(sessionId)
        // Only a rewind that puts files back can collide with another task in the same folder.
        val restoresFiles = checkpoints.turnsWithCheckpoints(sessionId).let { saved -> turnIds.any { it in saved } }
        check(!restoresFiles || !workspaceBusy(fs, except = sessionId)) {
            "Another task is working in this chat's workspace. Pause it before editing or retrying this message, since that undoes file changes."
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
            for (tid in turnIds) {
                val result = checkpoints.rewind(sessionId, tid, fs)
                check(result.failed == 0) { "Some files could not be restored. History and failed checkpoints were kept; retry undo." }
            }
            sessions.truncateFrom(sessionId, messageId)
        }
    }

    /**
     * Full undo of a checkpointed turn: every file touched in [turnId] or any
     * later turn returns to its pre-turn state (snapshots replayed newest-turn
     * first so the earliest pre-state wins per path), the conversation rolls
     * back to just before that turn's first agent message, the "+N −M" chip
     * rows of the removed turns are dropped, and cumulative change counters
     * are recomputed against the session baseline.
     */
    suspend fun rewindFromTurn(sessionId: String, turnId: String): RewindSummary = kotlinx.coroutines.withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { workspaceGuard.withLock {
        engine.sideContexts.clear(sessionId)
        val fs = workspace.forSession(sessionId)
        check(!workspaceBusy(fs)) {
            "Pause tasks in this workspace before undoing changes"
        }
        val ordered = checkpoints.turnsOrdered(sessionId)
        val idx = ordered.indexOfFirst { it.turnId == turnId }
        val affectedTurns = if (idx >= 0) ordered.drop(idx).map { it.turnId } else listOf(turnId)

        var restored = 0
        var failed = 0
        val paths = LinkedHashSet<String>()
        for (tid in affectedTurns.reversed()) {
            val result = checkpoints.rewind(sessionId, tid, fs)
            restored += result.restored
            failed += result.failed
            result.paths.forEach { paths += com.androidharness.app.workspace.normalizeRelPath(it) }
            // Older snapshots must not overwrite a newer failed restore before retry.
            if (result.failed > 0) break
        }

        // Chat rolls back: delete from this turn's first agent message onward.
        val msgs = sessions.messages(sessionId)
        val boundary = msgs.indexOfFirst { it.turnId == turnId && it.role != Role.USER }
        var messagesDeleted = 0
        if (failed == 0 && boundary >= 0) {
            msgs[boundary].id?.let { boundaryId ->
                messagesDeleted = msgs.size - boundary
                sessions.truncateFrom(sessionId, boundaryId)
            }
        }

        // The removed turns' diff-chip rows point at messages that no longer exist.
        if (failed == 0) sessions.deleteFileEditsForTurns(sessionId, affectedTurns)

        // Keep the Files-changed view honest: recompute restored paths live.
        for (path in paths) {
            runCatching {
                val node = runCatching { fs.resolve(path) }.getOrNull()
                val exists = node?.exists == true && node.isFile
                val text = if (exists && node != null && node.length <= 512_000) {
                    runCatching { node.readText() }.getOrNull()
                } else {
                    null
                }
                sessions.refreshFileChangeAfterRewind(sessionId, path, exists, text)
            }
        }
        RewindSummary(restored, failed, messagesDeleted, paths.size)
    } }

    suspend fun undoSelection(
        sessionId: String,
        change: com.androidharness.app.data.db.SessionFileChangeEntity,
        expected: String,
        expectedExists: Boolean,
        section: com.androidharness.app.core.Diff.UndoSection?,
    ) = kotlinx.coroutines.withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { workspaceGuard.withLock {
        val fs = workspace.forSession(sessionId)
        check(!workspaceBusy(fs)) {
            "Pause tasks in this workspace before undoing changes"
        }
        check(change.hasBase) { "The original file content is unavailable" }
        val node = fs.resolve(change.relPath)
        check(!node.exists || (node.isFile && !node.isBinary() && node.length <= 1000000)) { "File cannot be safely restored" }
        val current = if (node.exists) node.readText() else ""
        check(node.exists == expectedExists && current == expected) { "File changed since this preview. Reopen it before undoing." }
        val base = if (change.isNew) "" else change.baseGzip?.let {
            java.util.zip.GZIPInputStream(it.inputStream()).bufferedReader(Charsets.UTF_8).use { reader -> reader.readText() }
        } ?: error("The original file content is unavailable")
        val restored = if (section == null) base else {
            check(section in com.androidharness.app.core.Diff.undoSections(base, current)) { "Section no longer matches" }
            com.androidharness.app.core.Diff.undoSection(current, expected, section)
        }
        // Retain a checkpoint of the undo itself so this action is recoverable too.
        checkpoints.snapshot(sessionId, "undo-${UUID.randomUUID()}", fs, change.relPath)
        if (section == null && change.isNew) {
            check(!node.exists || node.delete()) { "Could not remove the new file" }
        } else node.writeText(restored)
        checkpoints.saveVersion(sessionId, fs, change.relPath, "after undo", recordMissing = true)
        repoMap?.invalidate(change.relPath)
        sessions.refreshFileChangeAfterRewind(sessionId, change.relPath, node.exists, if (node.exists) restored else null)
        sessions.addMessage(sessionId, ChatMessage(role = Role.USER,
            text = "I undid ${if (section == null) "all changes in" else "one changed section of"} ${change.relPath}. Inspect the current file before editing it again."))
    } }

    data class RewindSummary(
        val filesRestored: Int,
        val filesFailed: Int,
        val messagesDeleted: Int,
        val filesTouched: Int,
    )

    // ------------------------------------------------------------------
    // Keep-alive plumbing
    // ------------------------------------------------------------------

    /** Active work may appear in Live Activities; passive services may not. */
    /** The request the main loop last sent on this chat, while this process still holds it. */
    fun sideContext(sessionId: String): SideContext? = engine.sideContexts[sessionId]

    /**
     * A side context rebuilt from saved history when no live request exists,
     * such as after the app restarted. It has no tools and no warm cache.
     */
    suspend fun coldSideContext(sessionId: String, config: ProviderConfig, apiKey: String, maxContextTokens: Int): SideContext =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            val runConfig = providers.resolveHarnessConfig(config)
            val history = with(sessions) { RunRecovery.context(historyFor(sessionId).second.withoutSubagentTurns(), controls.flow(sessionId).value) }
            check(history.any { it.role == Role.USER || it.role == Role.ASSISTANT }) {
                context.getString(com.androidharness.app.R.string.btw_error_empty_chat)
            }
            val outputTokens = minOf(4_096, (maxContextTokens / 8).coerceAtLeast(512))
            val chars = ((maxContextTokens - outputTokens - 2_048) * 3L).coerceIn(8_000L, 600_000L).toInt()
            SideContext(
                sessionId = sessionId, turnId = "", config = runConfig, apiKey = apiKey,
                systemPrompt = SideQuestion.COLD_SYSTEM_PROMPT, tools = emptyList(),
                messages = SideQuestion.coldMessages(history, chars),
                options = RequestOptions(maxOutputTokens = outputTokens, cacheKey = sessionId, modelCatalogs = providers.catalogs.first()),
                registry = com.androidharness.app.tools.ToolRegistry(emptyList()),
                workspace = workspace.forSession(sessionId), sandboxOff = false,
                permissionMode = PermissionMode.CONFIRM_RISKY, runContext = null, warm = false,
            )
        }

    /**
     * Streams a side question. Usage lands in the chat's cost totals under its
     * own turn id, so it never moves a main turn's cache footer, and nothing
     * else about the exchange is written anywhere.
     */
    fun askAside(context: SideContext, question: String, history: List<SideTurn> = emptyList()): kotlinx.coroutines.flow.Flow<SideEvent> {
        val sid = context.sessionId
        check(!(com.androidharness.app.local.LocalModelCatalog.isLocal(context.config.id) && isRunning(sid))) {
            this.context.getString(com.androidharness.app.R.string.btw_error_local_busy)
        }
        val turnId = SIDE_TURN_PREFIX + UUID.randomUUID()
        val fallback = com.androidharness.app.llm.FallbackRun(context.config) {
            val chat = controls.flow(sid).value
            com.androidharness.app.llm.effectiveFallback(settings.settings.first().fallbackPolicy, chat.fallbackMode, chat.fallbackOverride)
        }
        return engine.askAside(context, question, history).onEach { event ->
            if (event is SideEvent.Usage) with(event.usage) {
                sessions.addUsage(sid, inputTokens.toLong(), outputTokens.toLong(), cachedInputTokens.toLong(), cacheWriteTokens.toLong())
                sessions.recordUsage(sid, providerName, model, inputTokens.toLong(), outputTokens.toLong(),
                    cachedInputTokens.toLong(), cacheWriteTokens.toLong(), turnId = turnId,
                    cacheReported = cacheReported, cachePrices = cachePrices)
            }
            if (event is SideEvent.ProviderChanged) controls.update(sid) { it.copy(usedProviderIds = it.usedProviderIds + event.config.id) }
        }.flowOn(Dispatchers.IO + fallback)
    }

    /**
     * The fixed part of a Live Mode request: the live model, its tools and a
     * snapshot of the chat as a bounded transcript. Read tools come from the
     * chat's latest run when there is one, so they see the same workspace.
     */
    suspend fun liveContext(
        sessionId: String,
        config: ProviderConfig,
        apiKey: String,
        maxContextTokens: Int,
        access: com.androidharness.app.data.LiveModeAccess,
    ): Pair<SideContext, String?> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val runConfig = providers.resolveHarnessConfig(config)
        val warm = engine.sideContexts[sessionId]
        val fs = warm?.workspace ?: workspace.forSession(sessionId)
        val sandboxOff = warm?.sandboxOff ?: false
        val registry = if (access == com.androidharness.app.data.LiveModeAccess.TALK) com.androidharness.app.tools.ToolRegistry(emptyList())
            else (warm?.registry?.filter(SideQuestion::allows) ?: engine.asideRegistry())
        val tools = registry.schemas(context = com.androidharness.app.tools.ToolContext(fs, sandboxOff, sessionId)) +
            listOfNotNull(LiveMode.startTaskSchema().takeIf { access == com.androidharness.app.data.LiveModeAccess.START_TASKS })
        val history = with(sessions) { RunRecovery.context(historyFor(sessionId).second.withoutSubagentTurns(), controls.flow(sessionId).value) }
        val chars = ((maxContextTokens - LiveMode.MAX_OUTPUT_TOKENS - 4_096) * 3L).coerceIn(8_000L, LiveMode.MAX_TRANSCRIPT_CHARS.toLong()).toInt()
        val transcript = history.takeIf { it.any { m -> m.role == Role.USER || m.role == Role.ASSISTANT } }
            ?.let { SideQuestion.coldMessages(it, chars).single().text }
        SideContext(
            sessionId = sessionId, turnId = "", config = runConfig, apiKey = apiKey,
            systemPrompt = LiveMode.systemPrompt(access), tools = tools, messages = emptyList(),
            options = RequestOptions(maxOutputTokens = LiveMode.MAX_OUTPUT_TOKENS, cacheKey = "live-$sessionId",
                modelCatalogs = providers.catalogs.first()),
            registry = registry, workspace = fs, sandboxOff = sandboxOff,
            permissionMode = PermissionMode.CONFIRM_RISKY, runContext = null, warm = false,
        ) to transcript
    }

    private data class LiveCard(val messageId: String, val from: Int, val until: Int)
    private val liveCards = java.util.concurrent.ConcurrentHashMap<String, LiveCard>()
    private val liveSaves = java.util.concurrent.ConcurrentHashMap<String, Job>()
    private val liveSaveLock = Mutex()

    /**
     * Saves a Live Mode conversation into the chat once no task is running, so
     * a working agent is never interrupted and its tool history stays intact.
     * The card is rewritten while it is the newest message; after the chat
     * moves on, later exchanges start a new card below. A newer call replaces
     * a save still waiting for the run to end. Runs on the app scope so
     * closing the chat does not lose it.
     */
    fun saveLiveTranscript(sessionId: String, liveId: String, exchanges: List<LiveExchange>): Job? {
        if (exchanges.isEmpty()) return null
        val job = appScope.launch(Dispatchers.IO, start = kotlinx.coroutines.CoroutineStart.LAZY) {
            stateOf(sessionId).first { !it.running }
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                liveSaveLock.withLock {
                    val card = liveCards[liveId] ?: LiveCard(LiveTranscript.messageId(liveId), 0, 0)
                    // A replaced save can still reach the lock after its successor.
                    if (exchanges.size < card.until) return@withLock
                    val target = if (!sessions.messageExists(card.messageId) || sessions.isLastMessage(sessionId, card.messageId)) card
                        else LiveCard(LiveTranscript.messageId(UUID.randomUUID().toString()), card.until, card.until)
                    val slice = exchanges.drop(target.from)
                    if (slice.isEmpty()) return@withLock
                    sessions.saveLiveTranscript(sessionId, target.messageId, LiveTranscript.format(slice))
                    liveCards[liveId] = target.copy(until = exchanges.size)
                }
            }
        }
        liveSaves.put(liveId, job)?.cancel()
        job.invokeOnCompletion { liveSaves.remove(liveId, job) }
        job.start()
        return job
    }

    /** One Live Mode reply. Usage counts toward the chat under its own turn id, like a side question. */
    fun askLive(
        context: SideContext,
        messages: List<ChatMessage>,
        intercept: suspend (ToolCallData) -> com.androidharness.app.tools.ToolResult?,
    ): kotlinx.coroutines.flow.Flow<SideEvent> {
        val sid = context.sessionId
        check(!(com.androidharness.app.local.LocalModelCatalog.isLocal(context.config.id) && isRunning(sid))) {
            this.context.getString(com.androidharness.app.R.string.btw_error_local_busy)
        }
        val turnId = LiveMode.TURN_PREFIX + UUID.randomUUID()
        return engine.streamAside(context, messages,
            refusal = { name -> "$name is not available in Live Mode. Answer from what you already know." },
            intercept = intercept,
        ).onEach { event ->
            if (event is SideEvent.Usage) with(event.usage) {
                sessions.addUsage(sid, inputTokens.toLong(), outputTokens.toLong(), cachedInputTokens.toLong(), cacheWriteTokens.toLong())
                sessions.recordUsage(sid, providerName, model, inputTokens.toLong(), outputTokens.toLong(),
                    cachedInputTokens.toLong(), cacheWriteTokens.toLong(), turnId = turnId,
                    cacheReported = cacheReported, cachePrices = cachePrices)
            }
        }.flowOn(Dispatchers.IO)
    }

    fun acquireKeepalive() = keepalive.acquire()
    fun releaseKeepalive() = keepalive.release()
    fun acquireBackgroundKeepalive() = keepalive.acquire(activeTask = false)
    fun releaseBackgroundKeepalive() = keepalive.release(activeTask = false)

    private suspend fun notifyFinished(sessionId: String, error: String?): RunResultNotification {
        val title = runCatching { sessions.session(sessionId)?.title }.getOrNull() ?: "Chat"
        val result = RunResultNotification(
            sessionId = sessionId,
            title = title,
            ok = error == null,
            summary = if (error == null) "Run finished" else "Stopped: ${error.take(120)}",
        )
        RuntimeNotifier.notifyResult(result)
        return result
    }

    companion object {
        /** 使用量の上限で止まった作業を、利用者の判断を待たずに自動で続ける回数（12/20）。 */
        const val BUDGET_AUTO_RESUMES = 2
        /** Usage rows of side questions; never a real turn, so no main footer picks them up. */
        const val SIDE_TURN_PREFIX = "btw:"

        /** UI refreshes at ~30 fps; network chunks are consumed independently. */
        private const val STREAM_FLUSH_MS = 16L

        /**
         * The blocking prompts of [state] as answerable notification payloads.
         * Pure so the receiver/alert pipeline can be unit-tested.
         */
        internal fun pendingPromptsOf(state: LiveRunState, sessionTitle: String): List<PendingPrompt> =
            buildList {
                state.pendingApproval?.let { r ->
                    add(PendingPrompt(
                        sessionId = state.sessionId,
                        kind = PendingPrompt.Kind.APPROVAL,
                        sessionTitle = sessionTitle,
                        headline = "${r.call.name}: ${r.toolDescription}",
                        detail = r.diffPreview,
                    ))
                }
                state.pendingQuestion?.let { q ->
                    add(PendingPrompt(
                        sessionId = state.sessionId,
                        kind = PendingPrompt.Kind.QUESTION,
                        sessionTitle = sessionTitle,
                        headline = q.question,
                        options = q.options,
                    ))
                }
                state.pendingEnvironment?.let { e ->
                    add(PendingPrompt(
                        sessionId = state.sessionId,
                        kind = PendingPrompt.Kind.ENVIRONMENT,
                        sessionTitle = sessionTitle,
                        headline =
                            if (e.repair) "Repair the Linux environment (missing: ${e.missingTool})"
                            else "Install the Linux environment to run: ${e.command.take(120)}",
                    ))
                }
            }
    }
}

class RunBusyException : IllegalStateException("Waiting for this chat to finish")
