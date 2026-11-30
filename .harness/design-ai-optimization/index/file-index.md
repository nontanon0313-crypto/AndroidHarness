# file-index.md - ファイル索引

## 主要ファイル一覧

| ファイルパス | パッケージ | レイヤー | 主要責務 | 主要クラス | 関連ファイル |
|-------------|-----------|---------|---------|-----------|-------------|
| app/src/main/java/com/androidharness/app/agent/AgentEngine.kt | com.androidharness.app.agent | Agent | ハーネスループ、イベント契約、ストリーミング、ツール実行、コンパクション、システムプロンプト生成 | AgentEngine, AgentEvent, ApprovalRequest, QuestionRequest, EnvironmentRequest | RunManager, WorkTimelineRepository, TaskExecutionGuard, LlmProvider, ToolRegistry |
| app/src/main/java/com/androidharness/app/agent/RunManager.kt | com.androidharness.app.agent | Application | 実行ライフサイクル、ライブ状態管理、イベント処理、承認/質問解決、巻き戻し/アンドゥ | RunManager, LiveRunState, DeltaBuffers (private) | AgentEngine, TaskControlStore, ErrorRecordRepository, SessionRepository |
| app/src/main/java/com/androidharness/app/agent/TaskExecutionGuard.kt | com.androidharness.app.agent | Agent | ツール実行前ガード、ループ検知、再実行制御 | TaskExecutionGuard, TaskExecutionGuardApi | WorkTimelineRepository, BgProcessStore |
| app/src/main/java/com/androidharness/app/agent/WorkResumptionManager.kt | com.androidharness.app.agent | Agent | 未完了タスクの自律再開、二層の二重再開防止、回路遮断器 | WorkResumptionManager, WorkResumptionDeps, ResumeOutcome | WorkTimelineRepository, ErrorRecordRepository |
| app/src/main/java/com/androidharness/app/agent/RecoveryPolicy.kt | com.androidharness.app.agent | Agent | 障害分類ごとの自動復旧方針、回路遮断器 | RecoveryPolicy, RecoveryDecision, VerifyResult, ErrorClass, ErrorStage | ErrorRecordRepository |
| app/src/main/java/com/androidharness/app/agent/RequestMetrics.kt | com.androidharness.app.agent | Agent | APIリクエストメトリクス計測・累積 | RequestMetrics, RequestMetricsAccumulator | AgentEngine |
| app/src/main/java/com/androidharness/app/agent/StreamRetrier.kt | com.androidharness.app.agent | Agent | ストリーム型LLMリクエストの共通リトライラッパー、stall検知 | StreamRetrier, StreamActivity, StreamStalledException | AgentEngine |
| app/src/main/java/com/androidharness/app/agent/HistoryCompactor.kt | com.androidharness.app.agent | Agent | コンテキストコンパクション（履歴要約） | HistoryCompactor | AgentEngine, LlmProvider, RequestMetricsAccumulator |
| app/src/main/java/com/androidharness/app/agent/AutoCompaction.kt | com.androidharness.app.agent | Agent | 自動コンパクション閾値判定 | AutoCompaction | AgentEngine |
| app/src/main/java/com/androidharness/app/agent/TaskControl.kt | com.androidharness.app.agent | Agent | タスク記録、ファイル永続化、二重実行防止 | TaskRecord, TaskControlStore, TaskLimits, QueuedPrompt | RunManager |
| app/src/main/java/com/androidharness/app/domain/execution/RunState.kt | com.androidharness.app.domain.execution | Domain | 実行状態列挙と状態遷移ルール | RunState, StateTransition | 各実行クラス |
| app/src/main/java/com/androidharness/app/domain/contracts/DeltaVisibleContract.kt | com.androidharness.app.domain.contracts | Domain | delta/visibleの取り扱い規約 | DeltaVisibleContract | AgentEngine, RunManager |
| app/src/main/java/com/androidharness/app/data/WorkTimelineRepository.kt | com.androidharness.app.data | Work | 作業タイムラインCRUD、タスク実行状態、ループ検知、キャッシュ | WorkTimelineRepository | RunManager, AgentEngine, TaskExecutionGuard, WorkResumptionManager |
| app/src/main/java/com/androidharness/app/data/db/Database.kt | com.androidharness.app.data.db | Infrastructure | Room DB、エンティティ、DAO、マイグレーション | AppDatabase, HarnessDao, WorkTaskEntity, etc. | WorkTimelineRepository, 各リポジトリ |
| app/src/main/java/com/androidharness/app/data/ErrorRecordRepository.kt | com.androidharness.app.data | Infrastructure | 障害記録、回路遮断器証拠 | ErrorRecordRepository | WorkResumptionManager, RecoveryPolicy |
| app/src/main/java/com/androidharness/app/data/BgProcessStore.kt | com.androidharness.app.data | Infrastructure | バックグラウンドプロセス永続登録 | BgProcessStore, BgProcessEntry | TaskExecutionGuard |
| app/src/main/java/com/androidharness/app/data/SessionRepository.kt | com.androidharness.app.data | Infrastructure | チャットセッション管理、メッセージ永続化 | SessionRepository | RunManager |
| app/src/main/java/com/androidharness/app/data/CheckpointStore.kt | com.androidharness.app.data | Infrastructure | チェックポイント管理（巻き戻し用） | CheckpointStore | RunManager |
| app/src/main/java/com/androidharness/app/workspace/StreamTraceLogger.kt | com.androidharness.app.workspace | Infrastructure | ストリーミングトレースログ | StreamTraceLogger | AgentEngine |
| app/src/main/java/com/androidharness/app/tools/Tool.kt | com.androidharness.app.tools | Infrastructure | ツール定義、レジストリ、結果 | Tool, ToolResult, ToolRegistry, ToolContext | AgentEngine |
| app/src/main/java/com/androidharness/app/llm/Llm.kt | com.androidharness.app.llm | Infrastructure | LLMプロバイダインターフェース | LlmProvider, ProviderFactory | AgentEngine |

## 未調査ファイル

以下のファイルは存在が確認されているが、詳細な責務は未調査：

- app/src/main/java/com/androidharness/app/data/db/Database.kt（全エンティティ・DAO・マイグレーションの詳細は未調査）
- app/src/main/java/com/androidharness/app/data/WorkTimelineRepository.kt（キャッシュ実装、ループ検知、システムプロンプトキャッシュ等の詳細は未調査）
- 全テストファイル

---

**最終更新日時**: 2026-11-26
