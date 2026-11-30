# flow-index.md - データフロー索引

## チャット実行フロー

```
ユーザー入力
    ↓ Presentation層
ChatViewModel / UI
    ↓ Application層
RunManager.startRun(sessionId)
    ↓ Agent層
AgentEngine.run() (channelFlow)
    ↓ イベント発行
AgentEvent (Text, Thinking, ToolStarted, ToolFinished, Error, Finished)
    ↓ イベント処理
RunManager.handleEvent(sessionId, event)
    ↓ 状態更新
LiveRunState (StateFlow) → UI 観察
    ↓ DB永続化
WorkTimelineRepository.recordWorkEvent() → Room DB
```

## エージェント実行フロー

```
AgentEngine.run() (channelFlow)
    │
    ├─▶ systemPrompt 生成
    ├─▶ LLM ストリーミング要求 (LlmProvider.streamChat)
    ├─▶ StreamEvent (TextDelta, ThinkingDelta, ToolCallReady, etc.)
    ├─▶ AgentEvent.Text/Thinking 発行
    ├─▶ ツール実行 (executeCalls)
    │     ├─▶ ToolPermissionGate (実行前チェック)
    │     ├─▶ ToolExecutor (ツール実行)
    │     └─▶ ToolResult → AgentEvent.ToolFinished
    ├─▶ コンパクション (必要に応じて)
    └─▶ AgentEvent.Finished 発行
```

## ツール実行フロー

```
AgentEvent.ToolStarted
    ↓
TaskExecutionGuard.checkBeforeExecute()
    │
    ├─▶ ブロックの場合 → AgentEvent.ToolFinished (エラー)
    └─▶ 許可の場合 → ToolExecutor.execute()
              ↓
          ToolResult
              ↓
      AgentEvent.ToolFinished
              ↓
      WorkTimelineRepository.recordWorkEvent()
```

## イベント配信フロー

```
AgentEngine (emit via channelFlow)
    │
    ├─▶ eventMutex.withLock (シリアライズ)
    │
    ▼
RunManager.handleEvent(sessionId, event)
    │
    ├─▶ LiveRunState 更新 (MutableStateFlow)
    │
    ├─▶ DB 永続化 (WorkTimelineRepository)
    │
    └─▶ UI へ StateFlow で通知
```

## タスク実行フロー

```
WorkTimelineRepository.getUnfinishedWorkTasks()
    ↓
getRunnableWorkTasks() (依存解決済みタスク)
    ↓
WorkResumptionManager.recoverProcessState() (起動時1回)
    ↓
WorkResumptionManager.resumeTask() (二重再開防止：lock + claim)
    ↓
タスク実行（RunManager.startRun）
    ↓
進捗更新 (updateWorkTaskProgress)
    ↓
完了記録 (completedAt, progressState='完了')
```

## タスク再開フロー

```
アプリ起動
    ↓
HarnessApp.onAppStart()
    ↓
WorkResumptionManager.recoverProcessState()
    │
    ├─▶ resetStaleRunning() (実行中マーカー解除)
    ├─▶ resetStaleInProgress() (進行中→中断)
    │
    ▼
getUnfinishedWorkTasks() (未完了タスク取得)
    ↓
getRunnableWorkTasks() (実行可能タスク)
    ↓
claimWorkTask() (原子的実行権取得)
    ↓
RunManager.startRun() (タスク実行)
```

## キャンセル・停止フロー

```
ユーザー停止要求
    ↓
RunManager.stop(sessionId) / stopAllAndJoin() / stopAndJoin(sessionId)
    ↓
Job.cancel() / coroutine キャンセル
    ↓
CancellationException スロー
    ↓
AgentEngine: runContext.stopRequested.get() でチェック
    │
    ├─▶ ストリーミング停止
    ├─▶ ツール実行停止
    └─▶ AgentEvent.Finished 発行
    ↓
LiveRunState.cancelled = true
    ↓
RunManager.stopAndJoin() でジョウ待機
```

## ストリーミング出力フロー

```
LlmProvider.streamChat() → Flow<StreamEvent>
    ↓
StreamRetrier.run() (リトライラッパー)
    │
    ├─▶ stallGuard (無音検知)
    │
    ▼
AgentEngine: streamEventHandler
    │
    ├─▶ TextDelta → AgentEvent.Text(delta)
    ├─▶ ThinkingDelta → AgentEvent.Thinking(delta)
    └─▶ ToolCallReady → AgentEvent.ToolStarted
    ↓
RunManager.handleEvent()
    │
    ├─▶ LiveRunState.streamingText 追加
    └─▶ UI へ StateFlow で通知
```

---

**最終更新日時**: 2026-11-26
