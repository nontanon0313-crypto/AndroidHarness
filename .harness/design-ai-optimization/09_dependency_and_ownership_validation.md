# 09_dependency_and_ownership_validation.md

## 1. 調査対象

以下のクラス・機構について、実際のソースコードをgrepと部分読み込みで調査した。

| 調査対象 | ファイルパス |
|---------|-------------|
| AgentEngine | app/src/main/java/com/androidharness/app/agent/AgentEngine.kt |
| RunManager | app/src/main/java/com/androidharness/app/agent/RunManager.kt |
| RunState | app/src/main/java/com/androidharness/app/domain/execution/RunState.kt |
| AgentEvent | app/src/main/java/com/androidharness/app/agent/AgentEngine.kt (L165-251) |
| DeltaBuffers | app/src/main/java/com/androidharness/app/agent/RunManager.kt (private class, L124) |
| SystemPromptBuilder | app/src/main/java/com/androidharness/app/agent/AgentEngine.kt (inline methods) |
| RunLifecycle | 未実装（分割予定） |
| RunEventHandler | 未実装（分割予定） |
| Database | app/src/main/java/com/androidharness/app/data/db/Database.kt |
| WorkTimelineRepository | app/src/main/java/com/androidharness/app/data/WorkTimelineRepository.kt |
| TaskExecutionGuard | app/src/main/java/com/androidharness/app/agent/TaskExecutionGuard.kt |
| WorkResumptionManager | app/src/main/java/com/androidharness/app/agent/WorkResumptionManager.kt |

## 2. 実際に確認した依存関係

### 2-1. クラス間の参照関係（現状）

| 依存元 | 依存先 | 種別 | 確認方法 |
|--------|--------|------|---------|
| RunManager | AgentEngine | 直接（コンストラクタ注入） | `private val engine: AgentEngine` (RunManager.kt L61) |
| AgentEngine | WorkTimelineRepository | 直接（コンストラクタ注入） | import (AgentEngine.kt L10) |
| AgentEngine | CheckpointStore | 直接 | import (AgentEngine.kt L8) |
| AgentEngine | ImageStore | 直接 | import (AgentEngine.kt L9) |
| AgentEngine | LlmProvider | 直接 | import (AgentEngine.kt L11) |
| AgentEngine | ToolRegistry | 直接 | import (AgentEngine.kt L18) |
| RunManager | CheckpointStore | 直接 | import (RunManager.kt L12) |
| RunManager | SessionRepository | 直接 | import (RunManager.kt L13) |
| RunManager | WorkTimelineRepository | 直接 | import (RunManager.kt L14) |
| TaskExecutionGuard | WorkTimelineRepository | 直接 | import (TaskExecutionGuard.kt L3) |
| TaskExecutionGuard | BgProcessStore | 直接 | import (TaskExecutionGuard.kt L4) |
| WorkResumptionManager | WorkTimelineRepository | 直接 | import (WorkResumptionManager.kt L7) |
| WorkResumptionManager | ErrorRecordRepository | 直接 | import (WorkResumptionManager.kt L5) |
| WorkTimelineRepository | HarnessDao | 直接 | import (WorkTimelineRepository.kt L3) |
| WorkTimelineRepository | JstTimeUtils | 直接 | import (WorkTimelineRepository.kt L11) |

### 2-2. コンストラクタ注入の方向

すべての依存はコンストラクタ経由で注入される。RunManagerはAgentEngineを受け取り、AgentEngineは各リポジトリ・プロバイダを受け取る。依存方向は常に上位レイヤーから下位レイヤーへ。

### 2-3. interfaceを介した依存関係

| interface | 実装クラス | 依存元 |
|-----------|-----------|--------|
| TaskExecutionGuardApi | TaskExecutionGuard | AgentEngine（間接的にRunManager経由） |
| WorkResumptionDeps | （実装はAppContainer経由） | WorkResumptionManager |

### 2-4. 相互参照の有無

**相互参照は検出されなかった。** すべての依存は一方向。

- RunManager → AgentEngine（一方向）
- AgentEngine → 各データ層クラス（一方向）
- TaskExecutionGuard → 各データ層クラス（一方向）
- WorkResumptionManager → 各データ層クラス（一方向）

### 2-5. 分割後に循環依存が発生する可能性

提案された分割後の依存関係を確認：

| 分割後クラス | 配置 | 依存先 | 依存方向 |
|-------------|------|--------|---------|
| AgentEvent | agent/events/ | core, tools | Agent層内 |
| DeltaBuffers | agent/streaming/ | なし（純粋Kotlin） | 独立 |
| SystemPromptBuilder | agent/context/ | WorkspaceFs, ProviderConfig | Agent → workspace, llm |
| RunLifecycle | application/execution/ | AgentEngine, RunState, LiveRunState | Application → Agent, Domain |
| RunEventHandler | application/execution/ | AgentEvent, LiveRunState, WorkTimelineRepository | Application → Agent, Domain, Work |
| LiveRunState | domain/state/ | なし（純粋データクラス） | 独立 |

**循環依存のリスクは検出されなかった。** すべての依存は上位レイヤーから下位レイヤーへ一方向。

### 2-6. 既存のパッケージ構成との整合性

既存の依存方向は agent → data である。提案された分割後も、Application > Agent > Domain > Work > Infrastructure の一方向依存を維持できる。

## 3. 循環依存の検出結果

**循環依存は検出されなかった。**

確認項目：
1. クラス間の参照関係：すべて一方向
2. コンストラクタ注入の方向：上位から下位へ
3. interfaceを介した依存関係：TaskExecutionGuardApi は TaskExecutionGuard が実装、AgentEngine は間接的に依存
4. 相互参照の有無：なし
5. 分割後に循環依存が発生する可能性：なし（提案された分割後も一方向を維持）
6. 既存のパッケージ構成との整合性：整合

## 4. 状態所有者一覧

| 状態・機構 | 生成場所 | 所有者 | 変更を許可される場所 | 参照先 | ライフサイクル | キャンセル時の扱い |
|-----------|---------|-------|-------------------|-------|-------------|----------------|
| LiveRunState | RunManager.kt L84 | RunManager | RunManager.handleEvent() | Presentation (UI) | セッション単位 | stop() で cancelled=true |
| RunState | RunState.kt | StateTransition (純粋関数) | 各実行クラス (isValidTransition経由) | 各実行クラス | タスク実行単位 | 遷移ルールでSTOP_REQUESTED → COMPLETED/FAILED |
| stopRequested (via runContext) | AgentEngine | AgentEngine | AgentEngine | AgentEngine, RunManager | タスク実行単位 | runContext.stopRequested.get() でチェック |
| ConfigRunContext | AgentEngine | AgentEngine | AgentEngine | AgentEngine | タスク実行単位 | キャンセル時に停止 |
| channelFlow | AgentEngine.run() L352 | AgentEngine | AgentEngine | AgentEngine | タスク実行単位 | channelFlow のキャンセルで終了 |
| eventMutex | AgentEngine.run() L385 | AgentEngine | AgentEngine | AgentEngine | タスク実行単位 | キャンセルで解放 |
| CoroutineScope (appScope) | RunManager.kt L134 | RunManager | RunManager | RunManager | アプリ全体 | stopAllAndJoin() でキャンセル |
| workspaceGuard (Mutex) | RunManager.kt L136 | RunManager | RunManager | RunManager | アプリ全体 | - |
| Job (per-session) | RunManager.kt L259 | RunManager | RunManager | RunManager | セッション単位 | stopAndJoin() でキャンセル |
| CancellationException | コルーチンランタイム | - | catchして再スロー | AgentEngine, RunManager, WorkTimelineRepository | - | 上位に伝播 |

## 5. 分割時のリスク

| リスク | 内容 | 対策 |
|--------|------|------|
| LiveRunState の抽出 | RunManager から domain/state/ に移動すると、RunManager 内の private フィールドアクセスが public になる必要がある | アクセス修飾子を適切に設定し、RunManager のみが更新可能にする |
| DeltaBuffers の抽出 | RunManager の private class から agent/streaming/ に移動 | RunManager から DeltaBuffers への依存は Application → Agent（正しい方向） |
| AgentEvent の抽出 | AgentEngine から agent/events/ に移動 | RunManager と AgentEngine の両方でインポートパスを更新 |
| stopRequested の所有 | AgentEngine が所有 | RunManager からAgentEngineへのキャンセル伝播を維持するため、AgentEngine の runContext を経由する |
| channelFlow の分割 | AgentEngine の channelFlow を分割すると、イベント順序が変わる可能性 | channelFlow の構造を維持し、Mutex でシリアライズし続ける |

## 6. 修正が必要な設計書

| 設計書 | 修正箇所 | 修正内容 |
|--------|---------|---------|
| 02_child_task_2_commonization_design.md | StreamRetrier の配置先 | `infrastructure/network/` → `agent/streaming/`（層違反を回避） |
| 02_child_task_2_commonization_design.md | StreamTraceLogger の配置先 | `infrastructure/logging/` → `agent/streaming/`（AgentEngine から使用、Infrastructure 移動は層違反） |
| 03_child_task_3_architecture_docs.md | 状態所有者表 | stopRequested と ConfigRunContext を追加（完了済み） |

## 7. 未確認事項

| 項目 | 状態 |
|------|------|
| AgentEngine の runContext の詳細な定義 | AgentEngine.kt 内の内部クラスとして定義されているが、全貌は未確認 |
| RunManager の stop() が AgentEngine の channelFlow にどう伝播するか | RunManager.kt L1348-1380 で stop メソッドを確認したが、AgentEngine 側での受け取り方は未確認 |
| DeltaBuffers の flushDeltas() の実装詳細 | RunManager.kt の private メソッドとして存在するが、抽出後のインターフェースは未確定 |
| SystemPromptBuilder の実際のメソッドシグネチャ | AgentEngine.kt 内で inline として実装されているが、抽出後のシグネチャは未確定 |

## 8. 調査終了条件

- すべての主要クラスの依存関係が確認済み
- 循環依存が存在しないことが確認済み
- 状態所有者が一意に定義されている
- 分割後の依存方向が層違反を起こさないことが確認済み
- 未確認事項が明記されている

---

**最終更新日時**: 2026-11-26
