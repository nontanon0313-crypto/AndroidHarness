# AndroidHarness ARCHITECTURE

アーキテクチャと依存関係の設計書。

このファイルは、コードベースの構造とクラス間の依存方向を定義し、
AIが影響範囲を正確に把握するための参考資料です。

---

## 1. 設計原則（5原則）

| 原則 | 内容 |
|---|---|
| **P1 責務の分離** | 1クラスに複数の異なる責務を集中させない |
| **P2 依存方向の統一** | Presentation > Application > Domain > Infrastructure の単方向依存 |
| **P3 状態管理の一元化** | 実行単位の状態と遷移ルールを明確に定義 |
| **P4 イベント契約の統一** | deltaとvisibleを混同しない、イベント名・データ・発行者・受信者を統一 |
| **P5 テスト可能性** | 複雑なクラス全体を生成しなければテストできない構造を避ける |

---

## 2. レイヤー構造（設計目標）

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

---

## 3. 現在のパッケージ構成（現状）

```
com.androidharness.app/
├── agent/              # エージェント実行エンジン（巨大クラス集中）
├── data/               # データリポジトリ、DB、Roomエンティティ
├── tools/              # ツール
├── ui/                 # Jetpack Compose UI
├── core/               # コアモデル
├── llm/                # LLMプロバイダ
├── workspace/          # ワークスペースファイルシステム
├── automation/         # 自動化ワーカー
├── browser/            # ブラウザ自動化
├── chatgpt/            # ChatGPTプロバイダ
├── config/             # 設定・プラグインフック
├── github/             # GitHub連携
├── local/              # ローカルモデルカタログ
├── plugins/            # プラグイン
├── reminders/          # リマインダー
├── repomap/            # リポジトリマップ
├── router/             # ルーター
├── skills/             # スキル
├── telegram/           # Telegram連携
└── terminal/           # ターミナル
```

---

## 4. 主要クラスと責務（現状）

### AgentEngine.kt (3423行)

| 責務 | 内容 |
|---|---|
| ハーネスループ | モデルストリーミング → ツール実行 → 結果フィードバックの繰り返し |
| イベント契約 | `AgentEvent` sealed interface の定義（20+サブタイプ） |
| ストリーミング | `answerText(delta)`, `streamEventHandler`, `fileBlocks` 処理 |
| ツール実行 | `executeCalls`, `executeWithPermission`, `performWithPermission` |
| コンパクション | `compact`, `estimateContext` |
| システムプロンプト | `chatSystemPrompt`, `systemPrompt` |

### RunManager.kt (1868行)

| 責務 | 内容 |
|---|---|
| 実行ライフサイクル | `startRun`, `startRunLocked`, `stop`, `resumeTask` |
| ライブ状態 | `LiveRunState` (running, cancelled, streamingText, error 等) |
| イベント処理 | `handleEvent` (AgentEvent → LiveRunState更新・DB永続化) |
| 承認・質問解決 | `approve`, `deny`, `answerQuestion`, `approveEnvironmentInstall` |
| 巻き戻し・アンドゥ | `rewindAndTruncate`, `rewindFromTurn`, `undoSelection` |

### WorkTimelineRepository.kt (1476行)

| 責務 | 内容 |
|---|---|
| 作業タイムラインCRUD | `insertWorkTask`, `getWorkTask`, `updateWorkTaskProgress` |
| タスク実行状態 | `createTaskExecution`, `updateTaskExecutionState` |
| ループ検知 | `LoopDetectionResult`, `ReexecutionDecision` |
| キャッシュ | `TimelineCache` (50エントリLRU、世代番号管理) |

### Database.kt (1940行)

| 責務 | 内容 |
|---|---|
| Room DB | エンティティ、DAO、マイグレーション (v4→v29) |
| エンティティ | WorkTaskEntity, WorkSessionEntity, WorkStateEntity, WorkEventEntity, JudgmentEntity, TaskExecutionEntity, ExecutionEventEntity |

---

## 5. 依存関係マッピング（現状）

```
AgentEngine
  → WorkTimelineRepository (作業タイムライン、レート制限)
  → TaskExecutionGuard (実行前ガード)
  → RequestMetricsAccumulator (メトリクス)
  → StreamRetrier (ストリームリトライ)
  → LlmProvider, ToolRegistry, CheckpointStore, ImageStore, WorkspaceFs

RunManager
  → AgentEngine (engine.run() 呼び出し)
  → TaskControlStore (タスク状態永続化)
  → ErrorRecordRepository (障害記録・回路遮断器)
  → SessionRepository, CheckpointStore, WorkspaceManager

TaskExecutionGuard
  → WorkTimelineRepository (タスク実行状態管理)
  → BgProcessStore (バックグラウンドプロセス)

WorkResumptionManager
  → WorkTimelineRepository (タスク取得、状態更新)
  → ErrorRecordRepository (回路遮断器)
  → AppContainer (ContainerDeps 経由)
```

---

## 6. 状態管理（現状）

### TaskControl (TaskRecord)
- ステータス: `"idle"`, `"running"`, `"paused"`, `"interrupted"`
- ファイルベース永続化 (task-controls ディレクトリ)

### RunManager (LiveRunState)
- `running: Boolean`, `cancelled: Boolean`, `streamingText: String?`
- `runningCalls: List<ToolCallData>`, `error: String?`
- `StateFlow<LiveRunState>` としてUIに公開

### WorkTimelineRepository
- `TASK_STATE_*`: NOT_STARTED/未着手, IN_PROGRESS/進行中, COMPLETED/完了, PAUSED/中断, FAILED/失敗
- `TaskExecutionState`: NOT_STARTED, RUNNING, FINISHED, FAILED, EXIT_UNKNOWN, PROCESS_UNKNOWN, BLOCKED

### TaskExecutionGuard
- `CheckResult(taskExecutionId, blockedReason, nextAction, existingExecution)`
- 実行状態を `TaskExecutionState` で遷移

---

## 7. イベント契約（現状）

### AgentEvent (AgentEngine.kt L164-251)

発行者: `AgentEngine.run()` (emit)
受信者: `RunManager.handleEvent()` (when分岐)

| イベント | データ | 意味 |
|---|---|---|
| `Text` | `delta: String` | ストリーミングテキスト差分 |
| `Thinking` | `delta: String` | 思考ストリーミング差分 |
| `ToolStarted` | `call: ToolCallData` | ツール実行開始 |
| `ToolFinished` | `callId, result: ToolResult` | ツール実行終了 |
| `AssistantCommitted` | `message: ChatMessage` | アシスタントメッセージ確定 |
| `Error` | `message, recoverable` | エラー |
| `Finished` | `reason?: String` | ラン終了 |

### 既知の問題（delta/visibleの混同）

`AgentEngine.kt` L682-699 `answerText(delta: String)`:
- 受け取った `delta` を `fileBlocks?.feed(delta)` で処理し、結果を `visible` として `AgentEvent.Text(visible)` に渡す
- つまり `AgentEvent.Text` には「今回のチャンク(delta)」ではなく「累積全文(visible)」が渡される可能性がある
- `RunManager.handleEvent()` で `buf.text.append(event.delta)` で蓄積 → 二重累積の可能性

---

## 8. 設計目標（新パッケージ構成）

詳細は `.harness/memory/package-proposal.md` を参照。

| レイヤー | パッケージ | 主要クラス |
|---|---|---|
| Presentation | `presentation/chat`, `presentation/work` | ChatViewModel等 |
| Application | `application/execution`, `application/lifecycle`, `application/orchestration` | RunManager, RunLifecycle, RunEventHandler |
| Agent | `agent/engine`, `agent/streaming`, `agent/tools`, `agent/context`, `agent/events` | AgentEngine, DeltaBuffers, AgentEvent |
| Domain | `domain/execution`, `domain/state`, `domain/contracts` | RunState, LiveRunState, EventContract |
| Work | `work/timeline`, `work/task`, `work/guard`, `work/resumption` | WorkTimelineRepository, TaskExecutionGuard, WorkResumptionManager |
| Infrastructure | `infrastructure/database`, `infrastructure/filesystem`, `infrastructure/network`, `infrastructure/logging` | Database, TaskControlStore, StreamTraceLogger |

---

## 9. テスト構造

| ディレクトリ | 主要テスト |
|---|---|
| `app/src/test/java/com/androidharness/app/agent/` | DeltaBuffersTest, WorkResumptionManagerTest, RequestMetricsTest, StreamRetrierTest, TaskControlTest, RetryPolicyTest, HistoryCompactorTest 等 |
| `app/src/test/java/com/androidharness/app/data/` | WorkTimelineRepositoryTest, CheckpointStoreTest, SessionRepositoryTest, WorkRateLimitIntegrityTest 等 |

テストは個別クラス単位で独立実行可能。

---

**最終更新**: 2026-11-25
