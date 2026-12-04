# 子タスク2: Kotlinの共通化・責務分離設計

## タスクID
`ai-optimization-child-002`

## 親タスクID
`ai-optimization-parent-001`

## 目的
Kotlinの言語機能（interface, data class, sealed interface/class, extension function, object, delegation, higher-order function, coroutine共通処理）を活用し、重複コードの削減と責務の明確化を設計する。

## 背景
現状ではAgentEngine.kt (3423行)、RunManager.kt (1868行) に複数の責務が集中し、責務境界が不明確。単に処理を別ファイルへ移動するだけではなく、本当に共通化すべきか、依存関係が複雑にならないか、変更の波及範囲、抽象化の過剰さ、テスト容易性を判断する。

## 完了条件
以下の成果物がすべて保存されていること。
1. 共通化候補一覧
2. 共通化する理由
3. 共通化しない処理とその理由
4. 分割後のクラス・ファイル構成案
5. クラス間インターフェース案

## 調査終了条件
上記5項目が設計書として保存され、Kotlin言語機能の活用方針が明確になっていること。

## 現在の状態
設計未着手

## 実施済み作業
なし

## 確認済み事実
1. 既存のパッケージ構成案は `.harness/memory/package-proposal.md` に存在（Presentation > Application > Agent > Domain > Work > Infrastructure の6層）
2. 既存の Phase 1 実装済みファイル: RunState.kt, DeltaVisibleContract.kt, RunStateTest.kt
3. AgentEngine の責務: ハーネスループ、イベント契約(AgentEvent)、ストリーミング、ツール実行、コンパクション、システムプロンプト生成
4. RunManager の責務: 実行ライフサイクル、ライブ状態管理、イベント処理、承認/質問解決、巻き戻し/アンドゥ
5. Database.kt の責務: Room DB、エンティティ、DAO、マイグレーション（1ファイルに集中）
6. WorkTimelineRepository の責務: 作業タイムラインCRUD、タスク実行状態、ループ検知、キャッシュ
7. 状態管理が分散: TaskRecord (idle/running/paused/interrupted)、LiveRunState (running/cancelled)、TaskExecutionState (NOT_STARTED/RUNNING/FINISHED/FAILED/...)
8. イベント契約の問題: AgentEvent.Text に visible（累積全文）が渡される可能性（delta/visibleの混同）

## 未確認事項
- 各候補処理の共通化による依存関係変化の詳細
- どのインターフェースを sealed にすべきかの最終判断
- extension function をどこに配置するかの配置方針

## 発生した問題
なし

## 変更対象
なし（設計のみ、ソースコードは変更しない）

## 依存タスク
子タスク1（現状のソース構造調査）が完了していること

## 次に実行する作業
子タスク3（設計思想・アーキテクチャのドキュメント化）に移行する。

## 最終更新日時
2026-11-26

---

# 共通化・責務分離設計書

## 1. Kotlin言語機能の活用方針

| 言語機能 | 活用箇所 | 目的 |
|----------|----------|------|
| sealed interface | AgentEvent | イベント型の網羅的when分岐、型安全なイベント契約 |
| data class | WorkTaskEntity, LiveRunState, AgentEventサブタイプ | 不変データの伝達、copyによる状態更新 |
| interface | LlmProvider, ToolRepository, TaskRepository | 実装と契約の分離、モックによるテスト容易性 |
| object | DeltaVisibleContract, StateTransition, RunState | シングルトン定数・純粋関数、状態なしユーティリティ |
| extension function | String, Flow, List | 型に縛られない汎用ユーティリティ（delta/visible操作等） |
| delegation | RunManager による state 管理の委譲 | ボイラープレート削減、責務の明確化 |
| higher-order function | ストリーム処理、リトライラッパー | 処理共通化、コールバック地獄回避 |
| coroutine共通処理 | channelFlow, Mutex, CancellationException のラッパー | 並行制御・キャンセル伝播の共通パターン |
| sealed class | TaskExecutionState | 実行状態の型安全な表現 |

## 2. 共通化候補一覧

| 候補 | 現在の場所 | 共通化後の場所 | 理由 |
|------|-----------|--------------|------|
| AgentEvent sealed interface | AgentEngine.kt (L165-251) | agent/events/AgentEvent.kt | イベント契約をAgentEngineから分離、RunManagerとAgentEngineで共有 |
| DeltaVisibleContract | 新規作成 | domain/contracts/DeltaVisibleContract.kt | delta/visibleの取り扱い規約を一箇所に集約（既に作成済み） |
| RunState / StateTransition | 新規作成（既存） | domain/execution/RunState.kt | 実行状態と遷移ルールをドメイン層に集約（既に作成済み） |
| LiveRunState | RunManager.kt (L84-129) | domain/state/LiveRunState.kt | ライブ実行状態をRunManagerから抽出、UIとAgent間で共有 |
| DeltaBuffers | RunManager.kt (private class) | agent/streaming/DeltaBuffers.kt | ストリーミングデルタバッファを独立テスト可能に |
| StreamRetrier | agent/StreamRetrier.kt | agent/streaming/StreamRetrier.kt | コルーチンストリーム制御をAgent層に維持（Infrastructureへ移動すると層違反） |
| SystemPromptBuilder | AgentEngine.kt | agent/context/SystemPromptBuilder.kt | システムプロンプト生成をコンテキスト構築に集約 |
| ContextEstimator | AgentEngine.kt | agent/context/ContextEstimator.kt | コンテキスト見積もりを独立 |
| ContextCompactor | AgentEngine.kt | agent/context/ContextCompactor.kt | コンパクションを独立 |
| ToolExecutor | AgentEngine.kt (executeCalls等) | agent/tools/ToolExecutor.kt | ツール実行を独立 |
| ToolPermissionGate | AgentEngine.kt (executeWithPermission等) | agent/tools/ToolPermissionGate.kt | 権限チェックを独立 |
| Database.kt のエンティティ | Database.kt (1ファイル) | infrastructure/database/entities/* | エンティティを個別ファイルに分離 |
| Database.kt のDAO | Database.kt (1ファイル) | infrastructure/database/HarnessDao.kt | DAOインターフェースを独立 |
| WorkTimelineRepository | data/WorkTimelineRepository.kt | work/timeline/WorkTimelineRepository.kt | パッケージ再配置のみ（ロジック変更なし） |
| TaskExecutionGuard | agent/TaskExecutionGuard.kt | work/guard/TaskExecutionGuard.kt | パッケージ再配置のみ |
| WorkResumptionManager | agent/WorkResumptionManager.kt | work/resumption/WorkResumptionManager.kt | パッケージ再配置のみ |

## 3. 共通化する理由

1. **AgentEvent**: AgentEngineとRunManagerの両方が参照するイベント契約。AgentEngineに閉じ込めると、RunManager側での変更時にAgentEngineを修正する必要があり、循環依存のリスクがある。
2. **LiveRunState**: UI（ChatViewModel等）とRunManagerの間で状態を共有するため、ドメイン層に置くことでPresentation層との依存を適切に管理。
3. **DeltaBuffers**: RunManagerのprivateクラスだが、DeltaBuffersTestでスタンドアロンテスト済み。独立ファイルにすることでテスト容易性が向上。
4. **システムプロンプト生成**: AgentEngineの3423行のうち大きな部分を占める。コンテキスト構築の関心として分離することで、プロンプト変更時の影響範囲を限定。
5. **エンティティ/DAO分離**: Database.kt 1940行にエンティティ、DAO、マイグレーションが集中。各テーブルごとにファイルを分けることで、スキーマ変更時の影響範囲を限定。

## 4. 共通化しない処理とその理由

| 処理 | 現在の場所 | 共通化しない理由 |
|------|-----------|----------------|
| AgentEngine の run() メインループ | AgentEngine.kt | AgentEngine固有のハーネスループ。他クラスで再利用する想定がない。分割すると channelFlow の連携が複雑化。 |
| RunManager の startRun/stop | RunManager.kt | アプリケーション層固有のライフサイクル制御。他クラスで再利用しない。 |
| WorkTimelineRepository の recordWorkEvent | WorkTimelineRepository.kt | 作業タイムライン固有のイベント記録。他モジュールで直接使用しない（AgentEngine経由）。 |
| Database のマイグレーション | Database.kt | Room DB固有のマイグレーション定義。他クラスで再利用しない。 |
| UI 固有の ViewModel/Composable | ui/ パッケージ | Presentation層固有。Domain/Application層に依存しないよう分離が既に済んでいる。 |

## 5. 共通化候補の詳細分析表

各共通化候補について、具体的な実装情報とリスクを記載する。

### 5.1 AgentEvent sealed interface

| 項目 | 内容 |
|------|------|
| 現在の実装 | `AgentEngine.kt` L165-251、`sealed interface AgentEvent` と20+のサブタイプ |
| 重複内容 | AgentEvent は AgentEngine で定義され、RunManager.handleEvent() で受信。イベント契約が AgentEngine に閉じ込められている。 |
| 共通化理由 | AgentEngine と RunManager の両方が参照。AgentEngine に閉じ込めると、RunManager 側の変更で AgentEngine を修正する必要があり、循環依存のリスクがある。 |
| 移動・統合先 | `agent/events/AgentEvent.kt` |
| インターフェース | `sealed interface AgentEvent` + サブタイプ（Text, Thinking, ToolStarted, ToolFinished, Error, Finished 等） |
| 呼び出し側 | `RunManager.handleEvent()` (RunManager.kt L920)、`AgentEngine.run()` (AgentEngine.kt L311) |
| テスト | AgentEvent の when 分岐網羅性テスト、シリアライゼーションテスト |
| リスク | AgentEngine と RunManager の両方でインポートパス変更が必要。既存コードのインポート文を更新。 |

### 5.2 LiveRunState data class

| 項目 | 内容 |
|------|------|
| 現在の実装 | `RunManager.kt` L84-129、`data class LiveRunState` |
| 重複内容 | LiveRunState は RunManager に定義。UI（ChatViewModel等）が StateFlow で観察。状態フィールド（running, cancelled, streamingText 等）が RunManager に集中。 |
| 共通化理由 | UI と Agent 間で状態を共有するため、ドメイン層に置くことで Presentation 層との依存を適切に管理。RunManager から抽出することで、状態の所有者を明確にする。 |
| 移動・統合先 | `domain/state/LiveRunState.kt` |
| インターフェース | `data class LiveRunState(sessionId, running, cancelled, streamingText, streamingThinking, runningCalls, error, pendingApproval, pendingQuestion, pendingEnvironment)` |
| 呼び出し側 | `RunManager.handleEvent()`, `RunManager.live()`, Presentation 層（ChatViewModel等） |
| テスト | LiveRunState の state transition テスト、StateFlow 観察テスト |
| リスク | RunManager 内の private フィールドとしてアクセスしている箇所がある場合、アクセス修飾子の変更が必要。 |

### 5.3 DeltaBuffers

| 項目 | 内容 |
|------|------|
| 現在の実装 | `RunManager.kt` 内の private クラス DeltaBuffers |
| 重複内容 | ストリーミングデルタのバッファリング処理。DeltaBuffersTest でスタンドアロンテスト済み。 |
| 共通化理由 | RunManager の private クラスだが、独立テスト可能。独立ファイルにすることでテスト容易性が向上し、RunManager の責務を削減。 |
| 移動・統合先 | `agent/streaming/DeltaBuffers.kt` |
| インターフェース | `class DeltaBuffers` with `text: StringBuilder`, `thinking: StringBuilder`, `dirty: Boolean` |
| 呼び出し側 | `RunManager.handleEvent()`, `RunManager.flushDeltas()` |
| テスト | DeltaBuffersTest（既存、スタンドアロン） |
| リスク | 低。DeltaBuffersTest は既にスタンドアロンでテスト済み。 |

### 5.4 DeltaVisibleContract

| 項目 | 内容 |
|------|------|
| 現在の実装 | `domain/contracts/DeltaVisibleContract.kt`（既に作成済み） |
| 重複内容 | delta/visible の取り扱い規約がドキュメントのみ。コードレベルでの強制がない。 |
| 共通化理由 | AgentEngine の answerText(delta) で visible を渡す問題を防ぐため、コードレベルでの契約強化が必要。 |
| 移動・統合先 | 現状維持（domain/contracts/DeltaVisibleContract.kt） |
| インターフェース | `object DeltaVisibleContract` with `EVENT_DATA_IS_DELTA_ONLY`, `ACCUMULATION_IS_RECEIVER_SIDE` |
| 呼び出し側 | AgentEngine、RunManager（設計上の契約として参照） |
| テスト | 契約遵守の静的チェック、コードレビューチェックリスト |
| リスク | 低。既存ファイルであり、変更不要。 |

### 5.5 RunState / StateTransition

| 項目 | 内容 |
|------|------|
| 現在の実装 | `domain/execution/RunState.kt`（既に作成済み） |
| 重複内容 | 状態遷移ルールがドキュメント化済み。各クラスが独自に状態を変更する可能性がある。 |
| 共通化理由 | 状態遷移の責任を StateTransition に集約し、各クラスが独自判断で状態を変更しない構造を強化。 |
| 移動・統合先 | 現状維持（domain/execution/RunState.kt） |
| インターフェース | `enum class RunState`, `object StateTransition` with `isValidTransition`, `isTerminal`, `isExecutable` |
| 呼び出し側 | 各実行クラス（RunManager, AgentEngine, WorkTimelineRepository 等） |
| テスト | RunStateTest（既存、16ケース） |
| リスク | 低。既存ファイルであり、変更不要。 |

## 6. 分割後のクラス・ファイル構成案

```
com.androidharness.app/
├── presentation/                    # Presentation層
│   ├── chat/                        # ChatViewModel等
│   └── work/                        # 作業タイムライン画面
├── application/                     # Application層
│   ├── execution/
│   │   ├── RunManager.kt            # アプリケーション全スコープでのエージェント実行所有
│   │   ├── RunLifecycle.kt          # 開始・停止・再開ライフサイクル（RunManagerから抽出）
│   │   └── RunEventHandler.kt       # AgentEvent の受信・LiveRunState更新（RunManagerから抽出）
│   ├── lifecycle/
│   │   ├── SessionLifecycle.kt      # セッション生存期間管理
│   │   └── WorkspaceGuard.kt        # ワークスペース排他制御
│   └── orchestration/
│       ├── AgentOrchestrator.kt     # エージェント実行オーケストレーション
│       └── SubagentOrchestrator.kt  # サブエージェント管理
├── agent/                           # Agent層
│   ├── engine/
│   │   ├── AgentEngine.kt           # ハーネスループ（ストリーミング→ツール実行→フィードバック）
│   │   ├── AgentLoop.kt             # メインループ制御（while(true)部分）
│   │   └── AgentContext.kt          # エージェント実行コンテキスト
│   ├── streaming/
│   │   ├── DeltaBuffers.kt          # ストリーミングデルタバッファ
│   │   ├── StreamFlushScheduler.kt  # フラッシャージョブ
│   │   └── StreamTraceLogger.kt     # ストリーミングトレースログ
│   ├── tools/
│   │   ├── ToolExecutor.kt          # ツール実行
│   │   ├── ToolPermissionGate.kt    # 権限ゲート
│   │   └── ToolResultHandler.kt     # ツール結果処理
│   ├── context/
│   │   ├── SystemPromptBuilder.kt   # システムプロンプト生成
│   │   ├── ContextEstimator.kt      # コンテキスト見積もり
│   │   └── ContextCompactor.kt      # コンテキストコンパクション
│   └── events/
│       ├── AgentEvent.kt            # AgentEvent sealed interface
│       ├── AgentEventPublisher.kt   # イベント発行インターフェース
│       └── StreamEvent.kt           # LLMストリーミングイベント
├── domain/                          # Domain層
│   ├── execution/
│   │   ├── RunState.kt              # 実行状態列挙（既存）
│   │   ├── StateTransition.kt       # 状態遷移ルール（既存）
│   │   └── TaskRecord.kt            # タスク実行レコード
│   ├── state/
│   │   └── LiveRunState.kt          # ライブ実行状態
│   └── contracts/
│       └── DeltaVisibleContract.kt  # delta/visible契約（既存）
├── work/                            # Work層
│   ├── timeline/
│   │   └── WorkTimelineRepository.kt
│   ├── guard/
│   │   └── TaskExecutionGuard.kt
│   └── resumption/
│       └── WorkResumptionManager.kt
└── infrastructure/                  # Infrastructure層
    ├── database/
    │   ├── Database.kt              # Room DB
    │   ├── HarnessDao.kt            # DAOインターフェース
    │   └── entities/                # Roomエンティティ（個別ファイル）
    ├── filesystem/
    │   ├── TaskControlStore.kt      # ファイルベースタスク状態永続化
    │   └── WorkspaceFs.kt           # ワークスペースファイルシステム
    ├── network/
    │   ├── LlmProvider.kt           # LLMプロバイダ実装
    │   └── StreamRetrier.kt         # ストリームリトライ
    └── logging/
        └── StreamTraceLogger.kt     # ストリーミングトレースログ
```

## 7. クラス間インターフェース案

### AgentEvent (sealed interface)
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

### LiveRunState (data class)
```kotlin
data class LiveRunState(
    val sessionId: String,
    val running: Boolean = false,
    val cancelled: Boolean = false,
    val streamingText: String? = null,
    val streamingThinking: String? = null,
    val runningCalls: List<ToolCallData> = emptyList(),
    val error: String? = null,
    val pendingApproval: ApprovalRequest? = null,
    val pendingQuestion: QuestionRequest? = null,
    val pendingEnvironment: EnvironmentRequest? = null,
)
```

### RunEventHandler (interface)
```kotlin
interface RunEventHandler {
    suspend fun handleEvent(sessionId: String, event: AgentEvent)
}
```

### AgentEventPublisher (interface)
```kotlin
interface AgentEventPublisher {
    fun emit(event: AgentEvent)
}
```

## 8. 依存方向

```
Presentation > Application > Agent > Domain > Work > Infrastructure
```

上位レイヤーは下位のインターフェースにのみ依存。循環依存を禁止。

## 9. 設計上の制約

- ロジック変更とファイル分割を同時に行わない（既存決定事項）
- 未コミット変更を保全する
- 各段階でコンパイル検証を行う
- 既存のキャンセル伝播・イベント順序を壊さない
- 状態遷移の責任を StateTransition に集約し、各クラスが独自判断で状態を変更しない

## 未確認事項
- 各分割ファイルの正確な行数と依存関係（ソースコード全文未読みのため）
- StreamTraceLogger の配置先（agent/streaming に確定。AgentEngine から使用され、Infrastructure へ移動すると層違反となるため）
- LlmProvider の network への移動が実際に依存関係を単純化するかの検証

## 次に実行する作業
子タスク3（設計思想・アーキテクチャのドキュメント化）に移行する。

## 最終更新日時
2026-11-26
