# 子タスク3: 設計思想・アーキテクチャのドキュメント化

## タスクID
`ai-optimization-child-003`

## 親タスクID
`ai-optimization-parent-001`

## 目的
AIがソースコードを読む前に、設計思想を理解できるドキュメント体系を設計する。設計判断は「なぜその設計にしたのか」を含めて記録する。

## 背景
設計思想や過去の判断が永続化されておらず、コンテキストが切り替わるとAIが設計意図を失う。これを防ぐため、アーキテクチャ設計書・設計原則・モジュール責務一覧・依存関係図・設計判断記録・仕様と実装の対応表を作成する。

## 完了条件
以下の成果物がすべて保存されていること。
1. アーキテクチャ設計書
2. 設計原則
3. モジュール責務一覧
4. 依存関係図
5. 設計判断記録
6. 仕様と実装の対応表

## 調査終了条件
上記6項目の設計ドキュメントが `.harness/design-ai-optimization/` 配下に保存され、親タスクから参照可能であること。

## 現在の状態
設計未着手

## 実施済み作業
なし

## 確認済み事実
1. 既存の ARCHITECTURE.md は `.harness/ARCHITECTURE.md` に存在（5原則、レイヤー構造、パッケージ構成、依存関係マッピング、状態管理、イベント契約、設計目標、テスト構造）
2. 既存の package-proposal.md は `.harness/memory/package-proposal.md` に存在（新パッケージ構成案、Phase 1-5の移行計画、状態管理・イベント契約設計、テスト戦略、各段階の完了条件、AI向け情報構造）
3. 既存の決定記録は `.harness/decisions/2026-11-25-code-restructure.md` に存在（パッケージ構成案採用、移行順序、ロジック変更とファイル分離の分離、イベント契約のdelta/visible分離、AI向け情報構造の配置場所、未コミット変更の保全）
4. Phase 1（状態・イベント契約）は実装済み：RunState.kt, DeltaVisibleContract.kt, RunStateTest.kt
5. 既存の PROECT_INDEX.md は `.harness/PROJECT_INDEX.md` に存在（全体索引、ドキュメント一覧、調査レポート、コード構造要約、禁止事項）

## 未確認事項
- 各モジュールの詳細な責務境界（ソース全文未読みのため）
- データフローの詳細な経路（部分読み取りのみのため）

## 発生した問題
なし

## 変更対象
なし（ドキュメント作成のみ、ソースコードは変更しない）

## 依存タスク
子タスク1、子タスク2が完了していること

## 次に実行する作業
子タスク4（AI向け検索・索引設計）に移行する。

## 最終更新日時
2026-11-26

---

# アーキテクチャ設計書

## 1. システム全体の構成

AndroidHarnessは、AIエージェントがユーザーの要求に基づいてコードを読み・書き・実行・デバッグするAndroidアプリである。アーキテクチャは6つのレイヤーに分層され、依存は常に上位から下位へ一方向。

```
┌─────────────────────────────────────────┐
│  Presentation (ui/chat, ui/work)        │  ← 画面表示・ユーザー操作
└──────────────────┬──────────────────────┘
                   ↓ 依存
┌─────────────────────────────────────────┐
│  Application (execution, lifecycle,     │  ← 実行計画・実行管理・停止・再開
│   orchestration)                        │
└──────────────────┬──────────────────────┘
                   ↓ 依存
┌─────────────────────────────────────────┐
│  Agent (engine, streaming, tools,       │  ← AIリクエスト・ストリーミング・
│   context, events)                      │     ツール実行・コンテキスト構築
└──────────────────┬──────────────────────┘
                   ↓ 依存
┌─────────────────────────────────────────┐
│  Domain (execution, state, contracts)   │  ← 状態・ルール・イベント契約
└──────────────────┬──────────────────────┘
                   ↓ 依存
┌─────────────────────────────────────────┐
│  Work (timeline, task, guard,           │  ← 作業履歴管理
│   resumption)                          │
└──────────────────┬──────────────────────┘
                   ↓ 依存
┌─────────────────────────────────────────┐
│  Infrastructure (database,              │  ← DB・ファイル・API・外部ツール
│   filesystem, network, logging)         │
└─────────────────────────────────────────┘
```

**ルール**: 上位レイヤーは下位のインターフェースにのみ依存する。循環依存を禁止。

## 2. 各モジュールの責務

### Presentation層
| パッケージ | 主要クラス | 責務 |
|-----------|-----------|------|
| presentation/chat | ChatViewModel等 | チャット画面表示、ユーザー入力処理、イベント表示 |
| presentation/work | 作業タイムライン画面 | 作業履歴の表示、タスク進捗の可視化 |

### Application層
| パッケージ | 主要クラス | 責務 |
|-----------|-----------|------|
| application/execution | RunManager | アプリケーション全スコープでのエージェント実行所有、ライフサイクル管理 |
| application/execution | RunLifecycle | 開始・停止・再開のライフサイクル制御 |
| application/execution | RunEventHandler | AgentEvent の受信・LiveRunState更新・DB永続化 |
| application/lifecycle | SessionLifecycle | セッション生存期間管理 |
| application/lifecycle | WorkspaceGuard | ワークスペース排他制御（Mutex） |
| application/orchestration | AgentOrchestrator | エージェント実行オーケストレーション |
| application/orchestration | SubagentOrchestrator | サブエージェント管理 |

### Agent層
| パッケージ | 主要クラス | 責務 |
|-----------|-----------|------|
| agent/engine | AgentEngine | ハーネスループ（ストリーミング→ツール実行→フィードバック） |
| agent/engine | AgentLoop | メインループ制御（while(true)部分） |
| agent/engine | AgentContext | エージェント実行コンテキスト |
| agent/streaming | DeltaBuffers | ストリーミングデルタバッファ |
| agent/streaming | StreamFlushScheduler | フラッシャージョブ |
| agent/tools | ToolExecutor | ツール実行 |
| agent/tools | ToolPermissionGate | 権限ゲート（実行前チェック） |
| agent/tools | ToolResultHandler | ツール結果処理 |
| agent/context | SystemPromptBuilder | システムプロンプト生成 |
| agent/context | ContextEstimator | コンテキスト見積もり |
| agent/context | ContextCompactor | コンテキストコンパクション |
| agent/events | AgentEvent | イベント契約（sealed interface） |
| agent/events | AgentEventPublisher | イベント発行インターフェース |

### Domain層
| パッケージ | 主要クラス | 責務 |
|-----------|-----------|------|
| domain/execution | RunState | 実行状態列挙（CREATED, RUNNING, STOP_REQUESTED, COMPLETED, FAILED, BLOCKED） |
| domain/execution | StateTransition | 状態遷移ルール（純粋関数） |
| domain/execution | TaskRecord | タスク実行レコード |
| domain/state | LiveRunState | ライブ実行状態（UIへ公開されるStateFlowの状態） |
| domain/contracts | DeltaVisibleContract | delta/visibleの取り扱い規約 |

### Work層
| パッケージ | 主要クラス | 責務 |
|-----------|-----------|------|
| work/timeline | WorkTimelineRepository | 作業タイムラインCRUD、タスク実行状態、ループ検知、キャッシュ |
| work/guard | TaskExecutionGuard | ツール実行前ガード、ループ検知、再実行制御 |
| work/resumption | WorkResumptionManager | 未完了タスクの自律再開、二層の二重再開防止、回路遮断器 |

### Infrastructure層
| パッケージ | 主要クラス | 責務 |
|-----------|-----------|------|
| infrastructure/database | Database | Room DB、エンティティ、DAO、マイグレーション |
| infrastructure/database | HarnessDao | DAOインターフェース |
| infrastructure/database/entities/* | WorkTaskEntity等 | Roomエンティティ（個別ファイル） |
| infrastructure/filesystem | TaskControlStore | ファイルベースタスク状態永続化 |
| infrastructure/filesystem | WorkspaceFs | ワークスペースファイルシステム |
| infrastructure/network | LlmProvider | LLMプロバイダ実装 |
| infrastructure/network | StreamRetrier | ストリームリトライラッパー |
| infrastructure/logging | StreamTraceLogger | ストリーミングトレースログ |

## 3. 依存関係図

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

**上位レイヤーは下位のインターフェースにのみ依存。**
**循環依存を禁止。**

具体的な依存関係（現状確認済み）:
- AgentEngine → WorkTimelineRepository, TaskExecutionGuard, LlmProvider, ToolRegistry, CheckpointStore, ImageStore
- RunManager → AgentEngine, TaskControlStore, ErrorRecordRepository, SessionRepository, CheckpointStore
- TaskExecutionGuard → WorkTimelineRepository, BgProcessStore
- WorkResumptionManager → WorkTimelineRepository, ErrorRecordRepository

## 4. データフロー

1. **ユーザー入力**: Presentation層 → Application層 (RunManager.startRun)
2. **エージェント実行**: Application層 → Agent層 (AgentEngine.run() via channelFlow)
3. **イベント発行**: AgentEngine → AgentEvent (sealed interface)
4. **イベント処理**: AgentEvent → RunManager.handleEvent() → LiveRunState更新 + DB永続化
5. **ツール実行**: AgentEngine → ToolExecutor → ToolPermissionGate → ツール実行 → ToolResult
6. **作業記録**: AgentEvent → WorkTimelineRepository.recordWorkEvent() → Room DB
7. **状態公開**: LiveRunState (StateFlow) → Presentation層 (UI観察)

## 5. 状態の所有者

| 状態 | 所有するクラス | 参照するクラス | 更新するクラス | ライフサイクル |
|------|--------------|--------------|--------------|------------|
| LiveRunState | RunManager | Presentation (UI) | RunManager.handleEvent() | セッション単位（startRunからstopまで） |
| RunState | StateTransition (純粋関数) | 各実行クラス | 各実行クラス (遷移検証経由) | タスク実行単位 |
| WorkTaskEntity | WorkTimelineRepository | WorkTimelineRepository, TaskExecutionGuard | WorkTimelineRepository | 永続（DB） |
| TaskExecutionState | WorkTimelineRepository | TaskExecutionGuard, WorkResumptionManager | WorkTimelineRepository | タスク実行単位 |
| TaskControlStore | TaskControl | TaskControl | TaskControl | ファイルベース、セッション単位 |
| stopRequested (via runContext) | AgentEngine | AgentEngine, RunManager | AgentEngine | タスク実行単位 |
| ConfigRunContext | AgentEngine | AgentEngine | AgentEngine | タスク実行単位 |

## 6. 実行ライフサイクル

1. **CREATED**: タスク作成、実行未開始
2. **RUNNING**: 実行中、AgentEngine.run() がチャネルフローを発行
3. **STOP_REQUESTED**: ユーザー停止要求、runContext.stopRequested が設定
4. **COMPLETED**: 正常完了、Finishedイベント発行
5. **FAILED**: 失敗、Errorイベント発行
6. **BLOCKED**: ガードにより実行停止、TaskExecutionGuardによるブロック

## 7. 例外処理

- CancellationException: コルーチンキャンセル時、catchして再スロー（上位に伝播）
- Tool実行エラー: 単一ツールのブロックではラン全体を stopRequested しない
- ストリームエラー: StreamRetrier によるリトライ、失敗時は Errorイベント
- DBエラー: getTimelineTextCached では空文字列を返し、古いキャッシュを最新情報として扱わない

## 8. キャンセル伝播

- RunManager: appScope (SupervisorJob) + per-session Job, stop() / stopAllAndJoin() / stopAndJoin()
- AgentEngine: channelFlow + Mutex (eventMutex), runContext.stopRequested のチェック
- 各コルーチン: CancellationException を catch して再スロー、上位に伝播
- WorkTimelineRepository: CancellationException を catch してキャッシュをクリア後再スロー

## 9. 設計上の制約

1. ロジック変更とファイル分割を同時に行わない（既存決定）
2. 未コミット変更を保全する
3. 各段階でコンパイル検証を行う
4. 既存のキャンセル伝播・イベント順序を壊さない
5. 状態遷移の責任を StateTransition に集約
6. ファイルの行数だけを基準に分割しない
7. 重複コードを別ファイルへ移動するだけの設計にしない

## 10. 変更してはいけない仕様

- work_tasks テーブルのスキーマ（parentId FK, dependsOn, progressState, runState等）
- WorkTimelineRepository の public API (insertWorkTask, getWorkTask, getUnfinishedWorkTasks, getRunnableWorkTasks, claimWorkTask等)
- AgentEvent のイベント名とデータ構造（delta/visible契約）
- RunState の状態遷移ルール
- LiveRunState のフィールド定義

## 11. 過去の設計判断と理由

| 判断 | 理由 | 参照 |
|------|------|------|
| Presentation > Application > Agent > Domain > Work > Infrastructure の6層分離 | 原則2（依存方向の統一）に基づき、上位レイヤーが下位の実装詳細に過度に依存しない構造が必要 | decisions/2026-11-25-code-restructure.md |
| AgentEvent.Text には delta のみを渡し、visible は LiveRunState で管理 | 原則4（イベント契約の統一）。現状の answerText(delta) で visible を渡していることが契約不一致の原因 | ARCHITECTURE.md L193-198 |
| ロジック変更とファイル分割を同時に行わない | 副作用を最小化し、問題の原因を特定しやすくする | decisions/2026-11-25-code-restructure.md |
| 状態・イベント契約を Domain 層に配置（Phase 1） | 影響が小さく、独立してテストできるものから始める（原則5） | package-proposal.md |
| WorkTimelineRepository に dedupKey による重複防止 | 同一イベントの二重記録を防ぎ、作業履歴の整合性を保つ | WorkTimelineRepository.kt L182-223 |

---

# 仕様と実装の対応表

| 仕様 | 実装場所 | 行数 | 状態 |
|------|---------|------|------|
| 実行状態列挙 (RunState) | domain/execution/RunState.kt | 全文 | 実装済み (Phase 1) |
| 状態遷移ルール (StateTransition) | domain/execution/RunState.kt | 全文 | 実装済み (Phase 1) |
| delta/visible契約 | domain/contracts/DeltaVisibleContract.kt | 全文 | 実装済み (Phase 1) |
| AgentEvent sealed interface | agent/AgentEngine.kt | L165-251 | 現状、抽出予定 |
| LiveRunState | agent/RunManager.kt | L84-129 | 現状、抽出予定 |
| タスクCRUD (work_tasks) | data/db/Database.kt | L150-206 (エンティティ), L1196-1249 (DAO) | 実装済み |
| タスクCRUDリポジトリ | data/WorkTimelineRepository.kt | L580-681 | 実装済み |
| dedupKey重複防止 | data/WorkTimelineRepository.kt | L182-223 | 実装済み |
| キャンセル伝播 | agent/RunManager.kt, agent/AgentEngine.kt | 複数箇所 | 現状 |
| ストリーミング | agent/AgentEngine.kt | L352 (channelFlow) | 現状 |

---

## 未確認事項
- 各モジュールの詳細な責務境界（ソース全文未読みのため）
- データフローの詳細な経路（部分読み取りのみのため）

## 次に実行する作業
子タスク4（AI向け検索・索引設計）に移行する。

## 最終更新日時
2026-11-26
