# 子タスク7: 統合設計・移行計画

## タスクID
`ai-optimization-child-007`

## 親タスクID
`ai-optimization-parent-001`

## 目的
子タスク1〜6の結果を統合し、最終的なKotlinファイル構成、共通化・責務分離の方針、依存関係、状態所有者、AI検索方式、読み取り範囲制御、ドキュメント構成、タスク管理方式、実装の優先順位、段階的な移行順序、回帰テスト計画、リスクと未解決事項を明確にする。

## 背景
一度に全ファイルを分割する計画にせず、変更の影響範囲を限定できる単位に分け、検証可能な順序を設計する。

## 完了条件
以下の成果物がすべて保存されていること。
1. 統合設計書
2. 実装ロードマップ
3. タスク依存関係
4. 各段階の完了条件
5. テスト計画

## 調査終了条件
上記5項目の統合計画が保存され、段階的な移行順序と回帰テスト計画が明確になっていること。

## 現在の状態
設計未着手

## 実施済み作業
なし

## 確認済み事実
1. 既存のパッケージ構成案は `.harness/memory/package-proposal.md` に存在（Phase 1-5の段階的移行計画）
2. 既存の Phase 1（状態・イベント契約）は実装済み：RunState.kt, DeltaVisibleContract.kt, RunStateTest.kt
3. 既存の決定記録は `.harness/decisions/2026-11-25-code-restructure.md` に存在（移行順序、ロジック変更とファイル分離の分離）
4. 既存の未コミット変更は21ファイル（変更14 + 新規7）、コミット・プッシュ禁止
5. KSPエラーにより `:app:testDebugUnitTest` がブロック中（環境要因）
6. `:app:compileDebugKotlin` は過去に成功実績あり（プロセス37）

## 未確認事項
- 各段階のコンパイル検証が実際に通るか（KSPエラーにより未検証）
- テスト実行が可能になる時期（AAPT2デーモン起動失敗が環境要因）

## 発生した問題
- KSPエラー（`libsqlitejdbc.so` ロード失敗）によりテスト実行がブロック
- AAPT2デーモン起動失敗によりテスト実行がブロック

## 変更対象
なし（設計のみ、ソースコードは変更しない）

## 依存タスク
子タスク1〜6が完了していること

## 次に実行する作業
全タスク完了後、検証・報告フェーズに移行する。

## 最終更新日時
2026-11-26

---

# 統合設計書

## 1. 最終的なKotlinファイル構成

```
com.androidharness.app/
├── presentation/                    # Presentation層：画面表示・ユーザー操作
│   ├── chat/                        # チャット画面（ChatViewModel等）
│   └── work/                        # 作業タイムライン画面
├── application/                     # Application層：実行計画・実行管理・停止・再開
│   ├── execution/
│   │   ├── RunManager.kt            # アプリケーション全スコープでのエージェント実行所有
│   │   ├── RunLifecycle.kt          # 開始・停止・再開ライフサイクル（RunManagerから抽出）
│   │   └── RunEventHandler.kt       # AgentEvent の受信・LiveRunState更新（RunManagerから抽出）
│   ├── lifecycle/
│   │   ├── SessionLifecycle.kt      # セッション生存期間管理
│   │   └── WorkspaceGuard.kt        # ワークスペース排他制御
│   └── orchestration/
│       ├── AgentOrchestrator.kt     # エージェント実行オーケストレーション（AgentEngineから抽出）
│       └── SubagentOrchestrator.kt  # サブエージェント管理
├── agent/                           # Agent層：AIリクエスト・ストリーミング・ツール実行・コンテキスト構築
│   ├── engine/
│   │   ├── AgentEngine.kt           # ハーネスループ（ストリーミング→ツール実行→フィードバック）
│   │   ├── AgentLoop.kt             # メインループ制御（while(true)部分）
│   │   └── AgentContext.kt          # エージェント実行コンテキスト
│   ├── streaming/
│   │   ├── DeltaBuffers.kt          # ストリーミングデルタバッファ（RunManagerから抽出）
│   │   ├── StreamFlushScheduler.kt  # フラッシャージョブ
│   │   └── StreamTraceLogger.kt     # ストリーミングトレースログ（workspaceから移動）
│   ├── tools/
│   │   ├── ToolExecutor.kt          # ツール実行（AgentEngineから抽出）
│   │   ├── ToolPermissionGate.kt    # 権限ゲート（executeWithPermission等）
│   │   └── ToolResultHandler.kt     # ツール結果処理
│   ├── context/
│   │   ├── SystemPromptBuilder.kt   # システムプロンプト生成（chatSystemPrompt, systemPrompt）
│   │   ├── ContextEstimator.kt      # コンテキスト見積もり（estimateContext）
│   │   └── ContextCompactor.kt      # コンテキストコンパクション（compact）
│   └── events/
│       ├── AgentEvent.kt            # AgentEvent sealed interface（AgentEngineから抽出）
│       ├── AgentEventPublisher.kt   # イベント発行インターフェース
│       └── StreamEvent.kt           # LLMストリーミングイベント
├── domain/                          # Domain層：状態・ルール・イベント契約
│   ├── execution/
│   │   ├── RunState.kt              # 実行状態列挙（CREATED, RUNNING, STOP_REQUESTED, COMPLETED, FAILED, BLOCKED）【既存】
│   │   ├── StateTransition.kt       # 状態遷移ルール【既存】
│   │   └── TaskRecord.kt            # タスク実行レコード（TaskControlから抽出）
│   ├── state/
│   │   └── LiveRunState.kt          # ライブ実行状態（RunManagerから抽出）
│   └── contracts/
│       └── DeltaVisibleContract.kt  # delta/visibleの取り扱い規約【既存】
├── work/                            # Work層：作業履歴管理
│   ├── timeline/
│   │   └── WorkTimelineRepository.kt  # data/からwork/timeline/へ移動（パッケージ変更のみ）
│   ├── guard/
│   │   └── TaskExecutionGuard.kt    # agent/からwork/guard/へ移動（パッケージ変更のみ）
│   └── resumption/
│       └── WorkResumptionManager.kt # agent/からwork/resumption/へ移動（パッケージ変更のみ）
└── infrastructure/                  # Infrastructure層：DB・ファイル・API・外部ツール
    ├── database/
    │   ├── Database.kt              # Room DB（data/dbから移動）
    │   ├── HarnessDao.kt            # DAOインターフェース（Database.ktから抽出）
    │   └── entities/                # Roomエンティティ（個別ファイルに分離）
    │       ├── WorkTaskEntity.kt
    │       ├── WorkSessionEntity.kt
    │       ├── WorkStateEntity.kt
    │       ├── WorkEventEntity.kt
    │       ├── JudgmentEntity.kt
    │       ├── TaskExecutionEntity.kt
    │       └── ExecutionEventEntity.kt
    ├── filesystem/
    │   ├── TaskControlStore.kt      # ファイルベースタスク状態永続化（TaskControlから抽出）
    │   └── WorkspaceFs.kt           # ワークスペースファイルシステム
    ├── network/
    │   ├── LlmProvider.kt           # LLMプロバイダ実装（llmから移動、または参照）
    │   └── StreamRetrier.kt         # ストリームリトライ（agentから移動、または参照）
    └── logging/
        └── StreamTraceLogger.kt     # ストリーミングトレースログ（agent/streamingから移動、または参照）
```

## 2. 共通化・責務分離の方針

### 方針1: 責務の分離（原則1）
1クラスに複数の異なる責務を集中させない。AgentEngine (3423行)、RunManager (1868行)、Database.kt (1940行) の巨大クラスを、責務ごとに分割する。

### 方針2: 依存方向の統一（原則2）
Presentation > Application > Agent > Domain > Work > Infrastructure の単方向依存。循環依存を禁止。

### 方針3: 状態管理の一元化（原則3）
実行単位の状態と遷移ルールを明確に定義。RunState / StateTransition で状態遷移の責任を集約。

### 方針4: イベント契約の統一（原則4）
deltaとvisibleを混同しない。AgentEvent.Text には delta のみを渡し、visible は LiveRunState で管理。

### 方針5: テスト可能性（原則5）
DeltaBuffers、停止判定、イベント変換、状態遷移、実行ループ制御、Guard判定、再開判定を独立してテスト可能にする。

### 方針6: ロジック変更とファイル分離の分離
ロジック変更とファイル分割を同時に行わない。まずファイル移動・クラス抽出のみを行い、ロジック変更は後続の別作業として実行する。

## 3. 依存関係

```
Presentation
    ↓
Application
    ↓
Agent
    ↓
Domain
    ↓
Work
    ↓
Infrastructure
```

上位レイヤーは下位のインターフェースにのみ依存。循環依存を禁止。

具体的な依存関係（現状確認済み）:
- AgentEngine → WorkTimelineRepository, TaskExecutionGuard, LlmProvider, ToolRegistry, CheckpointStore, ImageStore
- RunManager → AgentEngine, TaskControlStore, ErrorRecordRepository, SessionRepository, CheckpointStore
- TaskExecutionGuard → WorkTimelineRepository, BgProcessStore
- WorkResumptionManager → WorkTimelineRepository, ErrorRecordRepository

## 4. 状態所有者

| 状態 | 所有するクラス | レイヤー |
|------|--------------|---------|
| LiveRunState | RunManager | Application |
| RunState | StateTransition (純粋関数) | Domain |
| WorkTaskEntity | WorkTimelineRepository | Work |
| TaskExecutionState | WorkTimelineRepository | Work |
| TaskControlStore | TaskControl | Agent |
| AgentEvent | AgentEngine | Agent |

## 5. AI検索方式

`.harness/design-ai-optimization/index/` 配下に6種類の索引をMarkdownファイルとして保存。

| 索引 | ファイル | 内容 |
|------|---------|------|
| 機能索引 | index/function-index.md | 機能名・説明・対象ファイル・主要シンボル |
| ファイル索引 | index/file-index.md | ファイルパス・パッケージ・レイヤー・責務・関連ファイル |
| シンボル索引 | index/symbol-index.md | シンボル名・定義場所・種類・参照元・参照先 |
| 呼び出し関係索引 | index/call-graph-index.md | 呼び出し元・呼び出し先・パターン・例外伝播 |
| データフロー索引 | index/data-flow-index.md | データ名・生成元・所有者・更新元・参照元・ライフサイクル |
| テスト対応索引 | index/test-index.md | 実装クラス・テストクラス・テストケース数・独立実行・最終結果 |

検索は手動索引（Markdown）を基本とし、grepを補助的に併用。

## 6. 読み取り範囲制御

5段階の段階的読み取りフローを採用。

| 段階 | 実行内容 |
|------|---------|
| 1 | 索引・設計書を読む |
| 2 | 対象シンボルと関連情報を特定する |
| 3 | 必要な関数・クラスの実装を部分的に読む |
| 4 | 必要に応じて呼び出し元・呼び出し先・状態管理箇所を読む |
| 5 | 根拠が揃ったら調査を終了する |

読み取り範囲拡張には理由が必要。ファイルサイズや行数だけで範囲を決めない。

## 7. ドキュメント構成

| ドキュメント | パス | 用途 |
|-------------|------|------|
| 親タスク | `.harness/design-ai-optimization/00_parent_task.md` | プロジェクト全体の目的・背景・完了条件 |
| 子タスク1 | `.harness/design-ai-optimization/01_child_task_1_investigation.md` | 現状ソース構造調査 |
| 子タスク2 | `.harness/design-ai-optimization/02_child_task_2_commonization_design.md` | 共通化・責務分離設計 |
| 子タスク3 | `.harness/design-ai-optimization/03_child_task_3_architecture_docs.md` | アーキテクチャ設計書 |
| 子タスク4 | `.harness/design-ai-optimization/04_child_task_4_search_index_design.md` | AI向け検索・索引設計 |
| 子タスク5 | `.harness/design-ai-optimization/05_child_task_5_reading_scope_control.md` | 読み取り範囲制御設計 |
| 子タスク6 | `.harness/design-ai-optimization/06_child_task_6_persistence_design.md` | 永続ドキュメント・作業状態管理設計 |
| 子タスク7 | `.harness/design-ai-optimization/07_child_task_7_integration_plan.md` | 統合設計・移行計画（本ファイル） |

既存ドキュメント:
- `.harness/ARCHITECTURE.md` - アーキテクチャと依存関係
- `.harness/PROJECT_INDEX.md` - 全体索引・入り口
- `.harness/ENVIRONMENT.md` - 開発環境情報
- `.harness/COMMANDS.md` - 実証済みコマンド一覧
- `.harness/BUILD_RULES.md` - ビルド方法と制約
- `.harness/TEST_RULES.md` - テスト方法と制約
- `.harness/TROUBLESHOOTING.md` - 既知の問題と解決方法
- `.harness/decisions/` - 設計判断記録

## 8. タスク管理方式

タスクは `.harness/design-ai-optimization/` 配下のMarkdownファイルとして永続保存。各タスクファイルには以下を保持。

- タスクID、親タスクID、目的、背景、完了条件、現在の状態、実施済み作業、確認済み事実、未確認事項、発生した問題、変更対象、依存タスク、次に実行する作業、最終更新日時

再開時は親タスク → 子タスク → 設計書 → 読み取りログ の順で読み込む。

## 9. 実装の優先順位

| 優先順位 | 対象 | 理由 |
|---------|------|------|
| 1 (最高) | Domain層の状態・イベント契約 | 影響が小さく、独立してテスト可能（原則5） |
| 2 | Agent層のイベント契約（AgentEvent抽出） | AgentEngineとRunManagerの両方が参照 |
| 3 | Application層のRunEventHandler抽出 | RunManagerからの抽出、テスト容易 |
| 4 | Agent層のDeltaBuffers抽出 | 既にスタンドアロンテスト済み |
| 5 | Domain層のLiveRunState抽出 | UIとAgent間で状態を共有 |
| 6 | Work層のパッケージ移動 | パッケージ変更のみ、ロジック変更なし |
| 7 | Infrastructure層のDatabase分割 | エンティティ・DAOを個別ファイルに |
| 8 (最低) | AgentEngineのメインループ分割 | 最も複雑、影響範囲が大きい |

## 9.5 分割後のクラス責務とインターフェース詳細

各段階で抽出するクラスの具体的な責務とインターフェースを定義する。

### Phase 2: AgentEvent.kt (agent/events/AgentEvent.kt)

**責務**: エージェントイベント契約の定義。AgentEngineとRunManagerの間でイベントをやり取りする。

**インターフェース**:
```kotlin
sealed interface AgentEvent {
    data class Text(val delta: String) : AgentEvent
    data class Thinking(val delta: String) : AgentEvent
    data class ToolStarted(val call: ToolCallData) : AgentEvent
    data class ToolFinished(val callId: String, val result: ToolResult) : AgentEvent
    data class AssistantCommitted(val message: ChatMessage) : AgentEvent
    data class ToolMessageCommitted(val message: ChatMessage) : AgentEvent
    data class ApprovalNeeded(val request: ApprovalRequest) : AgentEvent
    data class QuestionNeeded(val request: QuestionRequest) : AgentEvent
    data class EnvironmentNeeded(val request: EnvironmentRequest) : AgentEvent
    data class Usage(...) : AgentEvent
    data class Error(val message: String, val recoverable: Boolean) : AgentEvent
    data class Finished(val reason: String? = null) : AgentEvent
}
```

**依存関係**: ToolCallData, ToolResult, ChatMessage, ApprovalRequest, QuestionRequest, EnvironmentRequest

**呼び出し側**: AgentEngine.run() (発行)、RunManager.handleEvent() (受信)

### Phase 2: DeltaBuffers.kt (agent/streaming/DeltaBuffers.kt)

**責務**: ストリーミングデルタのバッファリング。text/thinking の累積と dirty フラグ管理。

**インターフェース**:
```kotlin
class DeltaBuffers {
    val text = StringBuilder()
    val thinking = StringBuilder()
    var dirty: Boolean = false
    fun appendText(delta: String)
    fun appendThinking(delta: String)
    fun flushText(): String
    fun flushThinking(): String
    fun clear()
}
```

**依存関係**: なし（純粋Kotlin）

**呼び出し側**: RunManager.handleEvent(), RunManager.flushDeltas()

### Phase 2: SystemPromptBuilder.kt (agent/context/SystemPromptBuilder.kt)

**責務**: システムプロンプトの生成。AgentEngine から抽出。

**インターフェース**:
```kotlin
class SystemPromptBuilder {
    fun build(workspace: WorkspaceFs, mode: AgentMode, fullAccess: Boolean, ...): String
    fun chatSystemPrompt(sessionId: String, ...): String
}
```

**依存関係**: WorkspaceFs, AgentMode, ProviderConfig

**呼び出し側**: AgentEngine.run()

### Phase 3: RunLifecycle.kt (application/execution/RunLifecycle.kt)

**責務**: エージェント実行のライフサイクル管理（開始・停止・再開）。

**インターフェース**:
```kotlin
class RunLifecycle {
    suspend fun startRun(sessionId: String): Unit
    suspend fun stopRun(sessionId: String): Unit
    suspend fun resumeTask(taskId: String): Unit
}
```

**依存関係**: AgentEngine, RunState, LiveRunState

**呼び出し側**: RunManager.startRun(), RunManager.stop()

### Phase 3: RunEventHandler.kt (application/execution/RunEventHandler.kt)

**責務**: AgentEvent の受信・LiveRunState 更新・DB 永続化。

**インターフェース**:
```kotlin
interface RunEventHandler {
    suspend fun handleEvent(sessionId: String, event: AgentEvent)
}
```

**依存関係**: AgentEvent, LiveRunState, WorkTimelineRepository

**呼び出し側**: AgentEngine.run() (streamEventHandler として)

### Phase 5: Database.kt 分割 (infrastructure/database/)

**責務**: Room DB のエンティティ、DAO、マイグレーションを個別ファイルに分離。

**分割ファイル**:
- `infrastructure/database/Database.kt`: Room DB 設定、マイグレーション登録
- `infrastructure/database/HarnessDao.kt`: DAO インターフェース
- `infrastructure/database/entities/WorkTaskEntity.kt`: WorkTaskEntity
- `infrastructure/database/entities/WorkSessionEntity.kt`: WorkSessionEntity
- `infrastructure/database/entities/WorkStateEntity.kt`: WorkStateEntity
- `infrastructure/database/entities/WorkEventEntity.kt`: WorkEventEntity
- `infrastructure/database/entities/JudgmentEntity.kt`: JudgmentEntity
- `infrastructure/database/entities/TaskExecutionEntity.kt`: TaskExecutionEntity
- `infrastructure/database/entities/ExecutionEventEntity.kt`: ExecutionEventEntity

**依存関係**: Room, 各エンティティクラス

**呼び出し側**: WorkTimelineRepository, 各リポジトリ

## 11. 段階的な移行順序

### Phase 1: 状態・イベント契約（リスク低、完了済み）
- RunState.kt（実行状態列挙）✅ 実装済み
- DeltaVisibleContract.kt（delta/visible契約）✅ 実装済み
- RunStateTest.kt（16テストケース）✅ 実装済み

### Phase 2: AgentEngineの抽出（リスク中）
- AgentEvent.kt を agent/events/ に抽出
- DeltaBuffers.kt を agent/streaming/ に抽出
- SystemPromptBuilder.kt を agent/context/ に抽出
- ContextEstimator.kt を agent/context/ に抽出
- ContextCompactor.kt を agent/context/ に抽出

### Phase 3: RunManagerの抽出（リスク中）
- RunLifecycle.kt を application/execution/ に抽出
- RunEventHandler.kt を application/execution/ に抽出
- WorkspaceGuard.kt を application/lifecycle/ に抽出

### Phase 4: WorkTimeline関連のパッケージ移動（リスク中）
- WorkTimelineRepository.kt を work/timeline/ へ移動
- TaskExecutionGuard.kt を work/guard/ へ移動
- WorkResumptionManager.kt を work/resumption/ へ移動

### Phase 5: その他の巨大ファイル（リスク中〜高）
- Database.kt を infrastructure/database/ へ移動、エンティティを個別ファイルに分離
- ToolExecutor.kt を agent/tools/ に抽出
- ToolPermissionGate.kt を agent/tools/ に抽出

## 12. 各段階の完了条件

| 段階 | 完了条件 |
|------|---------|
| Phase 1 | コンパイルエラーゼロ、RunStateTest全通過 |
| Phase 2 | コンパイルエラーゼロ、DeltaBuffersTest全通過 |
| Phase 3 | コンパイルエラーゼロ、既存機能の動作変更なし |
| Phase 4 | コンパイルエラーゼロ、WorkTimelineRepositoryTest全通過 |
| Phase 5 | コンパイルエラーゼロ、assembleDebug成功 |

共通完了条件:
- 未コミット変更の保全
- 影響範囲を確認できない変更は実行しない
- 各段階でコンパイル検証を行う

## 13. 回帰テスト計画

| テスト対象 | テストクラス | 独立実行 | 実行タイミング |
|-----------|------------|---------|-------------|
| RunState遷移 | RunStateTest | ○ | Phase 1 完了後 |
| DeltaBuffers | DeltaBuffersTest | ○ | Phase 2 完了後 |
| タスク制御 | TaskControlTest | ○ | 各段階後 |
| 作業再開 | WorkResumptionManagerTest | ○ | Phase 4 完了後 |
| 作業タイムライン | WorkTimelineRepositoryTest | ○ | Phase 4 完了後 |
| ストリームリトライ | StreamRetrierTest | ○ | 各段階後 |
| リクエストメトリクス | RequestMetricsTest | ○ | 各段階後 |

**制約**: KSPエラーにより `:app:testDebugUnitTest` が現在ブロック中。テスト実行は環境修正後に行う。

## 14. リスクと未解決事項

| リスク | 影響 | 対策 |
|--------|------|------|
| KSPエラー（`libsqlitejdbc.so`） | テスト実行がブロック | 環境修正（`-x kspDebugKotlin` で回避、または `.gradle-home/.tmp` 設定） |
| AAPT2デーモン起動失敗 | テスト実行がブロック | 環境修正が必要、ユーザー判断 |
| 巨大クラスの分割による副作用 | 動作変更のリスク | ロジック変更とファイル分離を同時に行わない、各段階でコンパイル検証 |
| 循環依存の導入 | アーキテクチャ違反 | 依存方向を厳守、各段階で依存関係を確認 |
| 未コミット変更の破棄 | 作業の喪失 | コミット・プッシュ禁止、未コミット変更を保全 |

### 未解決事項
1. KSPエラーの根本的な解決方法（環境修正 vs 回避策）
2. テスト実行が可能になる時期
3. 読み取りログの永続化方式（DB vs ファイル）

## 次に実行する作業
全タスク（子タスク1〜7）の完了後、検証フェーズに移行する。

## 最終更新日時
2026-11-26
