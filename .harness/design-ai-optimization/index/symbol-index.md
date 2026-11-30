# symbol-index.md - シンボル索引

## 主要シンボル一覧

| シンボル名 | 種類 | 定義ファイル | 定義位置 | 所属パッケージ | 呼び出し元 | 呼び出し先 | 関連テスト |
|-----------|------|-------------|---------|-------------|---------|---------|---------|
| AgentEngine | class | app/src/main/java/com/androidharness/app/agent/AgentEngine.kt | L258 | com.androidharness.app.agent | RunManager.startRun() | channelFlow, AgentEvent, executeCalls, streamEventHandler, WorkTimelineRepository | 未確認 |
| RunManager | class | app/src/main/java/com/androidharness/app/agent/RunManager.kt | L59 | com.androidharness.app.agent | HarnessApp | AgentEngine.run(), handleEvent(), startRun(), stop() | 未確認 |
| AgentEvent | sealed interface | app/src/main/java/com/androidharness/app/agent/AgentEngine.kt | L165 | com.androidharness.app.agent | AgentEngine.run() (emit) | RunManager.handleEvent() (receive) | 未確認 |
| LiveRunState | data class | app/src/main/java/com/androidharness/app/agent/RunManager.kt | L84 | com.androidharness.app.agent | RunManager | Presentation (UI) | 未確認 |
| RunState | enum class | app/src/main/java/com/androidharness/app/domain/execution/RunState.kt | L26 | com.androidharness.app.domain.execution | 各実行クラス | StateTransition | RunStateTest |
| StateTransition | object | app/src/main/java/com/androidharness/app/domain/execution/RunState.kt | L47 | com.androidharness.app.domain.execution | 各実行クラス | RunState | RunStateTest |
| DeltaVisibleContract | object | app/src/main/java/com/androidharness/app/domain/contracts/DeltaVisibleContract.kt | L16 | com.androidharness.app.domain.contracts | AgentEngine, RunManager | なし | 未確認 |
| WorkTimelineRepository | class | app/src/main/java/com/androidharness/app/data/WorkTimelineRepository.kt | L27 | com.androidharness.app.data | RunManager, AgentEngine, TaskExecutionGuard, WorkResumptionManager | HarnessDao | WorkTimelineRepositoryTest |
| TaskExecutionGuard | class | app/src/main/java/com/androidharness/app/agent/TaskExecutionGuard.kt | L72 | com.androidharness.app.agent | AgentEngine (間接的に) | WorkTimelineRepository, BgProcessStore | 未確認 |
| WorkResumptionManager | class | app/src/main/java/com/androidharness/app/agent/WorkResumptionManager.kt | L66 | com.androidharness.app.agent | HarnessApp (起動時) | WorkTimelineRepository, ErrorRecordRepository | WorkResumptionManagerTest |
| DeltaBuffers | private class | app/src/main/java/com/androidharness/app/agent/RunManager.kt | L124 | com.androidharness.app.agent | RunManager.handleEvent() | なし | DeltaBuffersTest |
| StreamRetrier | object/class | app/src/main/java/com/androidharness/app/agent/StreamRetrier.kt | - | com.androidharness.app.agent | AgentEngine | channelFlow, Flow | StreamRetrierTest |
| HistoryCompactor | object | app/src/main/java/com/androidharness/app/agent/HistoryCompactor.kt | L12 | com.androidharness.app.agent | AgentEngine | LlmProvider, RequestMetricsAccumulator | HistoryCompactorTest |
| RequestMetricsAccumulator | class | app/src/main/java/com/androidharness/app/agent/RequestMetrics.kt | L62 | com.androidharness.app.agent | AgentEngine, HistoryCompactor | なし | RequestMetricsTest |
| RecoveryPolicy | data class | app/src/main/java/com/androidharness/app/agent/RecoveryPolicy.kt | L31 | com.androidharness.app.agent | WorkResumptionManager | ErrorClass, ErrorStage | 未確認 |
| ErrorRecordRepository | class | app/src/main/java/com/androidharness/app/data/ErrorRecordRepository.kt | L39 | com.androidharness.app.data | WorkResumptionManager | HarnessDao | 未確認 |
| BgProcessStore | class | app/src/main/java/com/androidharness/app/data/BgProcessStore.kt | L56 | com.androidharness.app.data | TaskExecutionGuard | LinuxEnvironmentManager, ShizukuManager | 未確認 |
| SessionRepository | class | app/src/main/java/com/androidharness/app/data/SessionRepository.kt | L52 | com.androidharness.app.data | RunManager | AppDatabase | 未確認 |
| CheckpointStore | class | app/src/main/java/com/androidharness/app/data/CheckpointStore.kt | L13 | L13 | com.androidharness.app.data | RunManager | 未確認 |
| StreamTraceLogger | class | app/src/main/java/com/androidharness/app/workspace/StreamTraceLogger.kt | L20 | com.androidharness.app.workspace | AgentEngine | なし | 未確認 |
| ToolRegistry | class | app/src/main/java/com/androidharness/app/tools/Tool.kt | L57 | com.androidharness.app.tools | AgentEngine | Tool | 未確認 |
| ToolResult | data class | app/src/main/java/com/androidharness/app/tools/Tool.kt | L28 | com.androidharness.app.tools | AgentEngine | なし | 未確認 |
| LlmProvider | interface | app/src/main/java/com/androidharness/app/llm/Llm.kt | L197 | com.androidharness.app.llm | AgentEngine | ProviderConfig, StreamEvent | 未確認 |

## 未確認シンボル

以下のシンボルは存在が確認されているが、詳細な呼び出し関係は未調査：

- ToolExecutor, ToolPermissionGate（AgentEngine.kt内で実装、分割予定）
- SystemPromptBuilder, ContextEstimator, ContextCompactor（AgentEngine.kt内で実装、分割予定）
- RunLifecycle, RunEventHandler（未実装、分割予定）

---

**最終更新日時**: 2026-11-26
