# architecture-index.md - システム全体構造索引

## システム全体の構造

AndroidHarnessは、AIエージェントがユーザーの要求に基づいてコードを読み・書き・実行・デバッグするAndroidアプリである。アーキテクチャは6つのレイヤーに分層され、依存は常に上位から下位へ一方向。

```
Presentation > Application > Agent > Domain > Work > Infrastructure
```

## 主要コンポーネント

### Presentation層
| コンポーネント | 責務 |
|-------------|------|
| ui/chat | チャット画面表示・ユーザー入力処理 |
| ui/work | 作業タイムライン画面 |

### Application層
| コンポーネント | 責務 |
|-------------|------|
| RunManager | アプリケーション全スコープでのエージェント実行所有、ライフサイクル管理 |
| (計画中) RunLifecycle | 開始・停止・再開ライフサイクル |
| (計画中) RunEventHandler | AgentEvent受信・LiveRunState更新 |

### Agent層
| コンポーネント | 責務 |
|-------------|------|
| AgentEngine | ハーネスループ（ストリーミング→ツール実行→フィードバック） |
| TaskExecutionGuard | ツール実行前ガード、ループ検知、再実行制御 |
| WorkResumptionManager | 未完了タスクの自律再開 |
| DeltaBuffers | ストリーミングデルタバッファ（RunManager内） |
| StreamRetrier | ストリームリトライ制御 |
| HistoryCompactor | コンテキストコンパクション |
| AutoCompaction | 自動コンパクション閾値判定 |
| RequestMetricsAccumulator | APIリクエストメトリクス累積 |
| RecoveryPolicy | 障害分類ごとの自動復旧方針 |
| ErrorRecordRepository | 障害記録・回路遮断器証拠 |
| TaskControl | タスク記録・ファイル永続化・二重実行防止 |

### Domain層
| コンポーネント | 責務 |
|-------------|------|
| RunState | 実行状態列挙（CREATED, RUNNING, STOP_REQUESTED, COMPLETED, FAILED, BLOCKED） |
| StateTransition | 状態遷移ルール（純粋関数） |
| DeltaVisibleContract | delta/visibleの取り扱い規約 |

### Work層
| コンポーネント | 責務 |
|-------------|------|
| WorkTimelineRepository | 作業タイムラインCRUD、タスク実行状態、ループ検知、キャッシュ |

### Infrastructure層
| コンポーネント | 責務 |
|-------------|------|
| Database (Room) | エンティティ、DAO、マイグレーション |
| BgProcessStore | バックグラウンドプロセス永続登録 |
| SessionRepository | チャットセッション管理、メッセージ永続化 |
| CheckpointStore | チェックポイント管理（巻き戻し用） |
| StreamTraceLogger | ストリーミングトレースログ |

## コンポーネント間の依存関係

```
RunManager
  → AgentEngine (engine.run() 呼び出し)
  → CheckpointStore, SessionRepository, WorkTimelineRepository (データ層)

AgentEngine
  → WorkTimelineRepository (作業タイムライン、レート制限)
  → TaskExecutionGuard (実行前ガード)
  → LlmProvider, ToolRegistry, CheckpointStore, ImageStore
  → StreamRetrier (ストリームリトライ)

TaskExecutionGuard
  → WorkTimelineRepository (タスク実行状態管理)
  → BgProcessStore (バックグラウンドプロセス)

WorkResumptionManager
  → WorkTimelineRepository (タスク取得、状態更新)
  → ErrorRecordRepository (回路遮断器)

WorkTimelineRepository
  → HarnessDao (Room DB)
```

## 主要なデータフロー

1. ユーザー入力 → Presentation → Application (RunManager.startRun)
2. エージェント実行 → Application → Agent (AgentEngine.run() via channelFlow)
3. イベント発行 → AgentEngine → AgentEvent (sealed interface)
4. イベント処理 → AgentEvent → RunManager.handleEvent() → LiveRunState更新 + DB永続化
5. ツール実行 → AgentEngine → ToolExecutor → ToolResult
6. 作業記録 → AgentEvent → WorkTimelineRepository.recordWorkEvent() → Room DB
7. 状態公開 → LiveRunState (StateFlow) → Presentation層 (UI観察)

---

**最終更新日時**: 2026-11-26
