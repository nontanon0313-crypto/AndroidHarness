# AndroidHarness 新パッケージ構成案（設計段階）

## 1. 設計方針

- **原則1（責務の分離）**: 1クラスに複数の異なる責務を集中させない。AIリクエスト、ストリーミング、ツール実行、コンテキスト構築、実行制御、停止判定、状態管理、作業履歴管理、データ永続化、UIイベント通知を区別する。
- **原則2（依存方向の統一）**: Presentation > Application > Domain > Infrastructure の単方向依存。循環依存禁止。
- **原則3（状態管理の一元化）**: 実行単位の状態と遷移ルールを明確に定義し、状態遷移の責務を明確にする。
- **原則4（イベント契約の統一）**: イベント名、データの意味、発行者、受信者、処理方法を統一。deltaとvisibleを混同しない。
- **原則5（テスト可能性）**: DeltaBuffers、停止判定、イベント変換、状態遷移、実行ループ制御、Guard判定、再開判定を独立してテスト可能にする。

- **制約**: 既存のアーキテクチャを無視して機械的にファイルを移動しない。ロジック変更とファイル分割を同時に行わない。小さな単位で移動し、分割単位ごとにコンパイル検証する。

---

## 2. 現在のクラスと責務の一覧

### agent/ ディレクトリ（主要クラス）

| クラス | ファイル | 行数 | 主要責務 |
|---|---|---|---|
| AgentEngine | AgentEngine.kt | 3423 | ハーネスループ、イベント契約(AgentEvent)、ストリーミング、ツール実行、コンパクション、システムプロンプト生成 |
| RunManager | RunManager.kt | 1868 | 実行ライフサイクル、LiveRunState、イベント処理(handleEvent)、承認/質問解決、巻き戻し/アンドゥ |
| TaskControl | TaskControl.kt | 208 | タスク記録(TaskRecord)、ファイル永続化(TaskControlStore)、予算(TaskBudget)、復旧(RunRecovery)、二重実行防止(RecoveryLedger) |
| TaskExecutionGuard | TaskExecutionGuard.kt | 171 | ツール実行前ガード、ループ検知、再実行制御、重複起動防止 |
| WorkResumptionManager | WorkResumptionManager.kt | 383 | 未完了タスクの自律再開、二層の二重再開防止、回路遮断器 |
| RecoveryPolicy | RecoveryPolicy.kt | - | 障害分類ごとの自動復旧方針、回路遮断器 |
| RequestMetrics | RequestMetrics.kt | - | APIリクエスト・トークン消費の計測、累積カウンタ |
| StreamRetrier | StreamRetrier.kt | - | ストリーム型LLMリクエストの共通リトライラッパー |
| HistoryCompactor | HistoryCompactor.kt | - | コンテキストコンパクション（履歴要約） |
| AutoCompaction | AutoCompaction.kt | - | 自動コンパクション閾値判定 |
| StreamTraceLogger | workspace/StreamTraceLogger.kt | - | ストリーミングトレースログ |

### data/ ディレクトリ（主要クラス）

| クラス | ファイル | 行数 | 主要責務 |
|---|---|---|---|
| WorkTimelineRepository | data/WorkTimelineRepository.kt | 1476 | 作業タイムラインCRUD、タスク実行状態、ループ検知、キャッシュ |
| Database | data/db/Database.kt | 1940 | Room DB、エンティティ、DAO、マイグレーション |
| BgProcessStore | data/BgProcessStore.kt | - | バックグラウンドプロセス永続登録・終了コード取得 |
| ErrorRecordRepository | data/ErrorRecordRepository.kt | - | 障害記録、回路遮断器 |
| SessionRepository | data/SessionRepository.kt | - | チャットセッション管理、メッセージ永続化 |
| CheckpointStore | data/CheckpointStore.kt | - | チェックポイント管理 |

### その他

| クラス | ファイル | 主要責務 |
|---|---|---|
| ChatMessage | core/Models.kt | チャットメッセージモデル |
| Role | core/Models.kt | メッセージロール列挙 |
| ToolCallData | core/Models.kt | ツール呼び出しデータ |
| ToolRegistry | tools/ToolRegistry.kt | ツールレジストリ |
| ToolResult | tools/ToolResult.kt | ツール実行結果 |
| LlmProvider | llm/LlmProvider.kt | LLMプロバイダインターフェース |
| StreamEvent | llm/ | LLMストリーミングイベント |
| ProviderConfig | llm/ | プロバイダ設定 |

---

## 3. 新しいパッケージ構成案

```
com.androidharness.app/
│
├── presentation/                    # Presentation層：画面表示・ユーザー操作
│   ├── chat/                        # チャット画面（ChatViewModel等）
│   └── work/                        # 作業タイムライン画面
│
├── application/                     # Application層：実行計画・実行管理・停止・再開
│   ├── execution/                   # 実行ループ制御
│   │   ├── RunManager.kt            # アプリケーション全スコープでのエージェント実行所有
│   │   ├── RunLifecycle.kt          # 開始・停止・再開ライフサイクル
│   │   └── RunEventHandler.kt       # AgentEvent の受信・LiveRunState更新
│   │
│   ├── lifecycle/                   # ライフサイクル管理
│   │   ├── SessionLifecycle.kt      # セッション生存期間管理
│   │   └── WorkspaceGuard.kt        # ワークスペース排他制御
│   │
│   └── orchestration/               # オーケストレーション
│       ├── AgentOrchestrator.kt     # エージェント実行オーケストレーション（AgentEngineから抽出）
│       └── SubagentOrchestrator.kt  # サブエージェント管理
│
├── agent/                           # Agent層：AIリクエスト・ストリーミング・ツール実行・コンテキスト構築
│   ├── engine/                      # エンジン本体
│   │   ├── AgentEngine.kt           # ハーネスループ（ストリーミング→ツール実行→フィードバック）
│   │   ├── AgentLoop.kt             # メインループ制御（while(true)部分）
│   │   └── AgentContext.kt          # エージェント実行コンテキスト
│   │
│   ├── streaming/                   # ストリーミング処理
│   │   ├── DeltaBuffers.kt          # ストリーミングデルタバッファ（RunManagerから抽出）
│   │   ├── StreamFlushScheduler.kt  # フラッシャージョブ
│   │   └── StreamTraceLogger.kt     # ストリーミングトレースログ（workspaceから移動）
│   │
│   ├── tools/                       # ツール実行
│   │   ├── ToolExecutor.kt          # ツール実行（AgentEngineから抽出）
│   │   ├── ToolPermissionGate.kt    # 権限ゲート（executeWithPermission等）
│   │   └── ToolResultHandler.kt     # ツール結果処理
│   │
│   ├── context/                     # コンテキスト構築
│   │   ├── SystemPromptBuilder.kt   # システムプロンプト生成（chatSystemPrompt, systemPrompt）
│   │   ├── ContextEstimator.kt      # コンテキスト見積もり（estimateContext）
│   │   └── ContextCompactor.kt      # コンテキストコンパクション（compact）
│   │
│   └── events/                      # イベント契約
│       ├── AgentEvent.kt            # AgentEvent sealed interface（AgentEngineから抽出）
│       ├── AgentEventPublisher.kt   # イベント発行インターフェース
│       └── StreamEvent.kt           # LLMストリーミングイベント（llmから移動、または型エイリアス）
│
├── domain/                          # Domain層：状態・ルール・イベント契約
│   ├── execution/                   # 実行状態・ルール
│   │   ├── RunState.kt              # 実行状態列挙（CREATED, RUNNING, STOP_REQUESTED, COMPLETED, FAILED, BLOCKED）
│   │   ├── StateTransition.kt       # 状態遷移ルール
│   │   └── TaskRecord.kt            # タスク実行レコード（TaskControlから抽出）
│   │
│   ├── state/                       # 状態管理
│   │   ├── LiveRunState.kt          # ライブ実行状態（RunManagerから抽出）
│   │   └── StateStore.kt            # 状態ストアインターフェース
│   │
│   └── contracts/                   # イベント契約
│       ├── EventContract.kt         # イベント名・データ意味の定義
│       └── DeltaVisibleContract.kt  # delta/visibleの取り扱い規約
│
├── work/                            # 作業履歴管理
│   ├── timeline/                    # 作業タイムライン
│   │   ├── WorkTimelineRepository.kt# 作業タイムラインCRUD
│   │   └── WorkTaskEntity.kt        # 作業タスクエンティティ（data/dbから移動、または参照）
│   │
│   ├── task/                        # タスク管理
│   │   ├── WorkTaskManager.kt       # タスクCRUD・進捗管理
│   │   └── TaskExecution.kt         # タスク実行状態（TaskExecutionEntityから移動、または参照）
│   │
│   ├── guard/                       # 実行ガード
│   │   └── TaskExecutionGuard.kt    # ツール実行前ガード（ループ検知・再実行制御）
│   │
│   └── resumption/                  # 再開管理
│       └── WorkResumptionManager.kt # 未完了タスクの自律再開
│
└── infrastructure/                  # Infrastructure層：DB・ファイル・API・外部ツール
    ├── database/                    # データベース
    │   ├── Database.kt              # Room DB（data/dbから移動）
    │   ├── HarnessDao.kt            # DAOインターフェース
    │   └── entities/                # Roomエンティティ
    │       ├── WorkTaskEntity.kt
    │       ├── TaskExecutionEntity.kt
    │       ├── WorkSessionEntity.kt
    │       └── ...
    │
    ├── filesystem/                  # ファイルシステム
    │   ├── TaskControlStore.kt      # ファイルベースタスク状態永続化（TaskControlから抽出）
    │   └── WorkspaceFs.kt           # ワークスペースファイルシステム
    │
    ├── network/                     # ネットワーク・API
    │   ├── LlmProvider.kt           # LLMプロバイダ実装（llmから移動、または参照）
    │   └── StreamRetrier.kt         # ストリームリトライ（agentから移動、または参照）
    │
    └── logging/                     # ロギング
        └── StreamTraceLogger.kt     # ストリーミングトレースログ（agent/streamingから移動、または参照）
```

---

## 4. クラス単位の移動・分割計画

### Phase 1: 状態・イベント契約（リスク低、独立性高）

| 作業 | 対象 | 変更内容 | 依存関係 |
|---|---|---|---|
| 1.1 | `domain/execution/RunState.kt` | 実行状態列挙を新規作成 | なし |
| 1.2 | `domain/state/LiveRunState.kt` | RunManagerからLiveRunStateを抽出 | RunState |
| 1.3 | `agent/events/AgentEvent.kt` | AgentEngineからAgentEventを抽出 | なし |
| 1.4 | `domain/contracts/DeltaVisibleContract.kt` | delta/visibleの取り扱い規約を新規作成 | AgentEvent |

### Phase 2: AgentEngineの分割（リスク中）

| 作業 | 対象 | 変更内容 | 依存関係 |
|---|---|---|---|
| 2.1 | `agent/streaming/DeltaBuffers.kt` | RunManagerからDeltaBuffersを抽出 | なし |
| 2.2 | `agent/context/SystemPromptBuilder.kt` | AgentEngineからシステムプロンプト生成を抽出 | なし |
| 2.3 | `agent/context/ContextEstimator.kt` | AgentEngineからコンテキスト見積もりを抽出 | なし |
| 2.4 | `agent/context/ContextCompactor.kt` | AgentEngineからコンパクションを抽出 | なし |

### Phase 3: RunManagerの分割（リスク中）

| 作業 | 対象 | 変更内容 | 依存関係 |
|---|---|---|---|
| 3.1 | `application/execution/RunLifecycle.kt` | RunManagerから開始・停止・再開を抽出 | RunState, LiveRunState |
| 3.2 | `application/execution/RunEventHandler.kt` | RunManagerからhandleEventを抽出 | AgentEvent, LiveRunState |
| 3.3 | `application/lifecycle/WorkspaceGuard.kt` | RunManagerからワークスペースガードを抽出 | なし |

### Phase 4: WorkTimeline関連（リスク中）

| 作業 | 対象 | 変更内容 | 依存関係 |
|---|---|---|---|
| 4.1 | `work/timeline/WorkTimelineRepository.kt` | data/からwork/timeline/へ移動（パッケージ変更のみ） | database entities |
| 4.2 | `work/guard/TaskExecutionGuard.kt` | agent/からwork/guard/へ移動（パッケージ変更のみ） | WorkTimelineRepository, BgProcessStore |
| 4.3 | `work/resumption/WorkResumptionManager.kt` | agent/からwork/resumption/へ移動（パッケージ変更のみ） | WorkTimelineRepository, ErrorRecordRepository |

### Phase 5: その他の巨大ファイル（リスク中〜高）

| 作業 | 対象 | 変更内容 | 依存関係 |
|---|---|---|---|
| 5.1 | `infrastructure/database/Database.kt` | data/db/からinfrastructure/database/へ移動 | entities |
| 5.2 | `agent/engine/ToolExecutor.kt` | AgentEngineからツール実行を抽出 | TaskExecutionGuard |
| 5.3 | `agent/engine/ToolPermissionGate.kt` | AgentEngineから権限ゲートを抽出 | ToolExecutor |

---

## 5. 依存関係の統一方針

```
Presentation (ui/chat, ui/work)
    ↓
Application (application/execution, application/lifecycle, application/orchestration)
    ↓
Agent (agent/engine, agent/streaming, agent/tools, agent/context, agent/events)
    ↓
Domain (domain/execution, domain/state, domain/contracts)
    ↓
Work (work/timeline, work/task, work/guard, work/resumption)
    ↓
Infrastructure (infrastructure/database, infrastructure/filesystem, infrastructure/network, infrastructure/logging)
```

- 上位レイヤーは下位のインターフェースにのみ依存
- 循環依存を禁止（例：DomainがApplicationに依存しない）
- Agent層はDomain層の状態・契約を参照するが、Application層の実装に依存しない

---

## 6. 各段階のビルド・テスト方法

| 段階 | 検証コマンド | 対象テスト | 完了条件 |
|---|---|---|---|
| Phase 1 | `compileDebugKotlin` | DeltaBuffersTest, RequestMetricsTest | コンパイル成功、テスト全通過 |
| Phase 2 | `compileDebugKotlin` | StreamRetrierTest, HistoryCompactorTest | コンパイル成功、テスト全通過 |
| Phase 3 | `compileDebugKotlin` | TaskControlTest | コンパイル成功、テスト全通過 |
| Phase 4 | `compileDebugKotlin` + `testDebugUnitTest` | WorkTimelineRepositoryTest, WorkResumptionManagerTest | コンパイル成功、テスト全通過 |
| Phase 5 | `assembleDebug` | 全ユニットテスト | APK生成成功、全テスト通過 |

---

## 7. 状態管理・イベント契約の設計

### 実行状態（RunState）

```
CREATED       → 作成済み、実行未開始
RUNNING       → 実行中
STOP_REQUESTED → 停止要求あり
COMPLETED     → 正常完了
FAILED        → 失敗
BLOCKED       → ブロック中（ガードによる実行停止）
```

### イベント契約（AgentEvent）

- `Text(delta: String)`: 今回のチャンクのみ（差分）。累積全文はLiveRunState側で管理。
- `Thinking(delta: String)`: 今回のチャンクのみ（差分）。
- `ToolStarted(call: ToolCallData)`: ツール実行開始。
- `ToolFinished(callId, result: ToolResult)`: ツール実行終了。
- `Error(message, recoverable)`: エラー。
- `Finished(reason?)`: ラン終了。

発行者: AgentEngine、受信者: RunEventHandler（RunManagerから抽出）

---

## 8. テスト戦略

| テスト対象 | テストクラス | 独立実行 | 備考 |
|---|---|---|---|
| DeltaBuffers | DeltaBuffersTest | ○ | スタンドアロン |
| RunState遷移 | 新規 | ○ | 純粋関数 |
| イベント変換 | 新規 | ○ | AgentEvent → LiveRunState |
| Guard判定 | TaskControlTest | ○ | TaskExecutionGuard |
| 再開判定 | WorkResumptionManagerTest | ○ | WorkResumptionDepsフェイク |
| ストリームリトライ | StreamRetrierTest | ○ | 純粋ロジック |

---

## 9. 各段階の完了条件

- コンパイルエラーゼロ
- 対象テスト全通過
- 既存機能の動作変更なし（公開API・処理順序を維持）
- 未コミット変更の保全
- 影響範囲を確認できない変更は実行しない

---

## 10. AI向け情報構造（追加設計要件）

設計完了後に作成するドキュメント:

| ドキュメント | 内容 |
|---|---|
| PROJECT_INDEX.md | 全体索引 |
| ARCHITECTURE.md | アーキテクチャと依存関係 |
| SPECIFICATIONS.md | 主要機能の仕様 |
| ENVIRONMENT.md | 開発環境情報 |
| COMMANDS.md | 実証済みコマンド一覧 |
| BUILD_RULES.md | ビルド方法と制約 |
| TEST_RULES.md | テスト方法と制約 |
| TROUBLESHOOTING.md | 既知の問題と解決方法 |
| decisions/ | 設計判断とその理由 |
