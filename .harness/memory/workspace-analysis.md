# AndroidHarness コードベース調査レポート（2026-11-25）

## 1. 概要

- ワークスペース: `/storage/emulated/0/Android/data/com.androidharness.app/files/workspace`
- メインブランチ: `main` (origin/main より ahead 2)
- 未コミット変更: 21ファイル（変更14 + 新規7）
- 主要言語: Kotlin (Jetpack Compose), ビルド: Gradle 9.7.0, JDK 21

## 2. 巨大ファイルと責務の集中

| ファイル | 行数 | サイズ | 主要責務 |
|---|---|---|---|
| `app/src/main/java/com/androidharness/app/agent/AgentEngine.kt` | 3423 | 217KB | ハーネスループ、イベント契約(AgentEvent)、ストリーミング、ツール実行、コンパクション、システムプロンプト生成 |
| `app/src/main/java/com/androidharness/app/agent/RunManager.kt` | 1868 | 107KB | 実行ライフサイクル、LiveRunState、イベント処理(handleEvent)、承認/質問解決、巻き戻し/アンドゥ |
| `app/src/main/java/com/androidharness/app/data/db/Database.kt` | 1940 | 95KB | Room DB、エンティティ、DAO、マイグレーション |
| `app/src/main/java/com/androidharness/app/data/WorkTimelineRepository.kt` | 1476 | 66KB | 作業タイムラインCRUD、タスク実行状態、ループ検知、キャッシュ |

### AgentEngine.kt の内部構造

| セクション | 行 | 内容 |
|---|---|---|
| 定数・リクエストクラス | 1-120 | ApprovalRequest, QuestionRequest, EnvironmentRequest, HEADLINE_TOOL_BINARIES |
| AgentEvent sealed interface | 164-251 | 20+ のイベントサブタイプ (Text, Thinking, ToolStarted, ToolFinished, Error, Finished 等) |
| AgentEngine クラス定義 | 257-290 | コンストラクタパラメータ (providerFactory, registry, checkpointer, imageStore, linuxEnv, shizuku, skills, todoStore, repoMap, cavemanSettings, configuredSubagent, prepareGitHub, deviceAccess, universalMemory, chatOnlyTools, remindersEnabled, resolveConfiguration, pluginHooks, markBufferedToolCalls, markFileBlocksDeclined, learnContextLimit, workTimelineRepository, taskExecutionGuard, metrics, appPrivateRoot) |
| run() メインループ | 310-~800 | channelFlow, while(true) ループ, answerText, streamEventHandler, executeCalls |
| 補助メソッド | ~800-3423 | roundRequest, executeCalls, executeWithPermission, performWithPermission, runSubagent, compact, estimateContext, chatSystemPrompt, systemPrompt, runtimeEnvironment |

### RunManager.kt の内部構造

| セクション | 行 | 内容 |
|---|---|---|
| コンストラクタ・プロパティ | 66-90 | context, engine, sessions, checkpoints, workspace, linuxEnv, settings, todoStore, providers, mcp, repoMap, chatModels, canRun, errorRecorder |
| LiveRunState | 91-129 | ライブ実行状態 (running, cancelled, streamingText, streamingThinking, runningCalls, codeDrafts, pendingApproval, pendingQuestion, pendingEnvironment, error 等) |
| InterruptedState | 132-139 | 中断状態のシリアライズ形式 |
| DeltaBuffers | 142-146 | ストリーミングデルタバッファ (text, thinking StringBuilder, dirty flag) |
| startRun / startRunLocked | 469-~800 | 実行開始、TaskRecord初期化、engine.run().collect(), handleEvent, フラッシャージョブ |
| handleEvent | 936-1195 | AgentEvent の受信・LiveRunState更新・DB永続化 |
| 承認/質問/環境解決 | 1201-1280 | approve, deny, answerQuestion, approveEnvironmentInstall |
| 巻き戻し/アンドゥ | 1527-1660 | rewindAndTruncate, rewindFromTurn, undoSelection |

## 3. クラス間の依存関係

```
AgentEngine
  → WorkTimelineRepository (作業タイムライン、レート制限)
  → TaskExecutionGuard (実行前ガード)
  → RequestMetricsAccumulator (メトリクス)
  → StreamRetrier (ストリームリトライ)
  → LlmProvider, ToolRegistry, CheckpointStore, ImageStore, SkillStore, RepoMapCache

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

TaskControl
  → TaskControlStore (ファイルベースタスク状態)
  → RecoveryLedger (二重実行防止)
```

## 4. イベント契約

### AgentEvent (AgentEngine.kt L164-251)

発行者: `AgentEngine.run()` (emit)
受信者: `RunManager.handleEvent()` (when分岐)

主要イベント:
- `Text(delta: String)` - ストリーミングテキスト差分
- `Thinking(delta: String)` - 思考ストリーミング差分
- `ToolStarted(call: ToolCallData)` - ツール実行開始
- `ToolFinished(callId, result: ToolResult)` - ツール実行終了
- `AssistantCommitted(message: ChatMessage)` - アシスタントメッセージ確定
- `ToolMessageCommitted(message: ChatMessage)` - ツール結果メッセージ確定
- `ApprovalNeeded(request)` - 承認リクエスト
- `QuestionNeeded(request)` - 質問リクエスト
- `EnvironmentNeeded(request)` - 環境インストール/修復リクエスト
- `Usage(...)` - トークン使用量
- `Error(message, recoverable)` - エラー
- `Finished(reason?)` - ラン終了

### delta/visible の扱い (既知の問題)

`AgentEngine.kt` L682-699 `answerText(delta: String)`:
- 受け取った `delta` を `fileBlocks?.feed(delta)` で処理し、結果を `visible` として `AgentEvent.Text(visible)` に渡す
- `text.append(visible)` で累積全文を保持
- つまり `AgentEvent.Text` には「今回のチャンク(delta)」ではなく「累積全文(visible)」が渡される可能性がある
- `RunManager.handleEvent()` L941-962: `buf.text.append(event.delta)` で蓄積 → `flushDeltas()` で `LiveRunState.streamingText` に追加
- 結果として `streamingText` は二重に累積される可能性がある（設計上の契約不一致）

## 5. 状態管理

### TaskControl.kt (TaskRecord)
- ステータス: `"idle"`, `"running"`, `"paused"`, `"interrupted"`
- `resumable` プロパティで running/paused/interrupted の場合 true
- ファイルベース永続化 (task-controls ディレクトリ)

### RunManager.kt (LiveRunState)
- `running: Boolean`, `cancelled: Boolean`, `streamingText: String?`, `streamingThinking: String?`
- `runningCalls: List<ToolCallData>`, `error: String?`, `pendingApproval`, `pendingQuestion`, `pendingEnvironment`
- `StateFlow<LiveRunState>` としてUIに公開

### WorkTimelineRepository.kt
- `TASK_STATE_*`: NOT_STARTED/未着手, IN_PROGRESS/進行中, COMPLETED/完了, PAUSED/中断, FAILED/失敗
- `TaskExecutionState`: NOT_STARTED, RUNNING, FINISHED, FAILED, EXIT_UNKNOWN, PROCESS_UNKNOWN, BLOCKED
- `TaskExecutionStateInfo`: 実行状態詳細 (exitCode, startedAt, lastOutputAt, finishedAt, elapsedTimeMs, silentDurationMs, retryCount, blockedReason, nextAction 等)

### TaskExecutionGuard.kt
- `CheckResult(taskExecutionId, blockedReason, nextAction, existingExecution)`
- `checkBeforeExecute()`, `recordExecutionEnd()`, `recordExecutionOutput()`, `recordExecutionFailure()`, `recordExecutionBlock()`
- 実行状態を `TaskExecutionState` で遷移

### WorkResumptionManager.kt
- `ResumeOutcome`: COMPLETED / PAUSED / FAILED
- `InterruptionReason`: CONTEXT_LIMIT, API_QUOTA, NETWORK_ERROR, MODEL_PROVIDER_ERROR, PROCESS_DEATH, USER_PAUSED, UNEXPECTED_FAILURE
- 2層の二重再開防止 (プロセス内 lock/resuming セット + DB claim/markRunning)

## 6. 問題点と設計とのギャップ

### 原則1（責務の分離）
- AgentEngine: ストリーミング、ツール実行、コンパクション、システムプロンプト生成、イベント契約定義がすべて1クラスに集中 (3423行)
- RunManager: 実行ライフサイクル、ライブ状態管理、イベント処理、承認解決、巻き戻しが集中 (1868行)
- Database.kt: エンティティ、DAO、マイグレーションが1ファイル (1940行)

### 原則2（依存方向の統一）
- AgentEngine → WorkTimelineRepository → (データ層) だが、RunManager → AgentEngine → WorkTimelineRepository と複雑
- 循環依存の有無は未確認

### 原則3（状態管理の一元化）
- TaskRecord (idle/running/paused/interrupted) と LiveRunState (running/cancelled) と TaskExecutionState (NOT_STARTED/RUNNING/FINISHED/FAILED/...) が分散
- 状態遷移の責任が TaskControl, RunManager, TaskExecutionGuard, WorkTimelineRepository に分散

### 原則4（イベント契約の統一）
- `AgentEvent.Text` に `visible` (累積全文) が渡される可能性がある（deltaとvisibleの混同）
- イベント契約が AgentEngine.kt 内にのみ定義され、ドメイン層から分離されていない

### 原則5（テスト可能性）
- DeltaBuffers は RunManager 内の private class だが、DeltaBuffersTest ではスタンドアロンヘルパーでテスト済み（良い例）
- AgentEngine 全体を生成しないとテストできない部分が多い

## 7. テスト構造

| ディレクトリ | 主要テスト |
|---|---|
| `app/src/test/java/com/androidharness/app/agent/` | DeltaBuffersTest, WorkResumptionManagerTest, RequestMetricsTest, StreamRetrierTest, TaskControlTest, RetryPolicyTest, HistoryCompactorTest, AutoCompactionTest 等 (40+ファイル) |
| `app/src/test/java/com/androidharness/app/data/` | WorkTimelineRepositoryTest, CheckpointStoreTest, SessionRepositoryTest, WorkRateLimitIntegrityTest 等 (20+ファイル) |

テストは個別クラス単位で独立実行可能。

## 8. 環境情報

- Gradle: `org.gradle.jvmargs=-Xmx2g -XX:MaxMetaspaceSize=512m`, `kotlin.daemon.jvmargs=-Xmx2g`, `parallel=false`, `configuration-cache=true`
- Android SDK: API 37 (compileSdk)
- デバイス: Android 17, API 37, MemTotal 11.6GB, MemAvailable 約4.2GB

## 9. 次のステップ

1. 設計思想と現状の比較に基づき、新パッケージ構成を策定
2. 移行順序と段階別ビルド・テスト計画を設計
3. AI向け情報構造 (PROJECT_INDEX.md 等) を設計
4. 最終的な移行計画を作成
