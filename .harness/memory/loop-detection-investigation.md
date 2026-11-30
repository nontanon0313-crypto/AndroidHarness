## 調査結果：AIループ検知・時間認識・再試行制御の既存実装

### 既存実装（流用可能）

1. **WorkTimelineRepository** (`app/src/main/java/com/androidharness/app/data/WorkTimelineRepository.kt`)
   - WorkTaskEntity（DB永続化）: id, parentId, sessionId, phase, title, purpose, completionCondition, verificationMethod, progressState（未着手/進行中/完了/中断/失敗）, dependsOn, createdAt, updatedAt, completedAt, retryAfter, retryCount, runState
   - WorkSessionEntity, WorkStateEntity, WorkEventEntity, JudgmentEntity
   - タスク操作: insertWorkTask, getWorkTask, getAllWorkTasks, getUnfinishedWorkTasks, updateWorkTaskProgress, associateWorkTaskSession, claimWorkTask（アトミック実行権取得）, markWorkTaskRunning/clearWorkTaskRunning, saveWorkTaskRetryCount, setWorkTaskRetryAfter, resetStaleInProgress, resetStaleRunning
   - getTimelineTextCached: AIへのコンテキスト注入（作業タイムラインテキストをシステムプロンプトに追加）
   - キャッシュ付き（50エントリLRU、世代番号管理）

2. **TaskControlStore / TaskRecord** (`app/src/main/java/com/androidharness/app/agent/TaskControl.kt`)
   - TaskRecord: status, reason, provider, limits, workspacePath, mode, thinking, maxOutput, maxContext, autoContinue, autoContinueAttempts, autoContinueLimit, completed, usedTokens, usedCost, elapsedMs, queue
   - TaskControlStore: ファイル永続化（task-controls ディレクトリ）、MutableStateFlow、atomic replace

3. **BgProcessStore** (`app/src/main/java/com/androidharness/app/data/BgProcessStore.kt`)
   - BgProcessEntry: id, command, cwd, logPath, pid, source, startedAt, exitCode, exitCodePath, finishedAt, termination, ownerSessionId
   - バックグラウンドプロセスの永続登録・終了コード取得・プロセス終了監視

4. **RunManager** (`app/src/main/java/com/androidharness/app/agent/RunManager.kt`)
   - startRun/startRunLocked: エージェントランの起点、TaskRecord初期化、keepalive取得、メインループ
   - メインループ内でtool call実行・結果回収・AssistantCommitted発行

5. **RetryPolicy** (`app/src/main/java/com/androidharness/app/agent/RetryPolicy.kt`)
   - API呼び出しの再試行：MAX_RETRIES=3、1s/2s/4s指数バックオフ、過渡的エラーのみ再試行

6. **StreamRetrier** (`app/src/main/java/com/androidharness/app/agent/StreamRetrier.kt`)
   - ストリーム停滞検出（stallGuard）、リトライ制御、429検知

7. **ErrorRecordRepository** (`app/src/main/java/com/androidharness/app/data/ErrorRecordRepository.kt`)
   - ErrorRecordEntity: occurredAt, recordAt, taskId, sessionId, errorClass, exitCode, message, stackTrace, logRef, dedupKey, resolvedAt, resolution
   - consecutiveFailureCount: 同一タスク・同一分類の未解決障害数

8. **VerificationEvidence** (`app/src/main/java/com/androidharness/app/agent/VerificationEvidence.kt`)
   - コマンド実行結果の検証：exit code抽出、PASSED/FAILED/UNKNOWN/STALE、編集による無効化

9. **TaskBudget** (`app/src/main/java/com/androidharness/app/agent/TaskControl.kt`)
   - トークン/コスト/時間予算、check()で超過時にTaskPaused例外

10. **JstTimeUtils** (`app/src/main/java/com/androidharness/app/core/JstTimeUtils.kt`)
    - nowEpochMillis(), elapsedMillis(), formatDuration(), elapsedSince(), remainingUntil()
    - システムcurrentTimeMillis（単調増加ではない壁時計）

11. **Test方式**
    - app/src/test/java/ 配下にJUnitテスト
    - HarnessDaoをjava.lang.reflect.Proxyでモック化（WorkTimelineRepositoryTest, WorkRateLimitIntegrityTest）
    - runBlockingでsuspend関数をテスト

### 不足している機能

1. **commandFingerprint**: コマンドの同一性判定情報（引数・作業対象・目的・直前の実行結果を含むフィンガープリント）— 未実装
2. **executionCount / lastOutputAt / elapsedTime / silentDuration**: コマンド実行回数・最終出力時刻・経過時間・無出力時間 — 未実装
3. **lastResult / lastFailureReason / retryReason / nextAction / blockedReason**: 実行結果・失敗理由・再試行根拠・次アクション・ブロック理由 — 未実装
4. **exitCodeの未取得と成功の区別**: BgProcessStoreにexitCode: Int?はあるが、タスク単位の明確な区別とAIへの提示は未実装
5. **ループ検知**: 同一コマンド繰り返し・同じエラーへの同じ修正繰り返し・結果未取得の再実行・進展なし作業・前回調査結果を無視した再調査 — 未実装（Work Resumption ManagerのclaimWorkTaskによる二重起動防止はあるが、ループ検知はなし）
6. **時間認識**: AIモデルへの経過時間・無出力時間・タイムアウト残り時間の構造化提示 — 未実装（WorkTimelineのgetTimelineTextCachedで生テキスト注入はあるが、構造化された時間情報ではない）
7. **再実行制御**: 結果未確定タスクの再実行防止・同じ失敗の繰り返しブロック・正当な再実行の許可 — Work Resumption Managerで部分的（claimWorkTaskによる二重起動防止、resetStaleInProgressによる復旧）だが、ループ検知に基づくブロックはなし

### ループを防止できない具体的な原因

1. WorkTaskEntityにcommandFingerprint、executionCount、lastOutputAt、silentDuration、exitCode（未取得区別）、lastResult、lastFailureReason、retryReason、nextAction、blockedReasonが無い
2. claimWorkTaskはprogressStateのみで二重起動を防ぐが、同一コマンドの連続実行や同じエラーの繰り返しを検知しない
3. WorkTimelineのgetTimelineTextCachedは生テキストをAIに渡すだけで、機械判定済みの構造化状態情報ではない
4. 無出力時間（silentDuration）とプロセス終了の区別が行われていない（BgProcessStoreのtermination: String?はあるがタスク統合されていない）
5. AIが「前回と今回の実行条件に違いがあるか」を判断できる情報がコンテキストに含まれていない

### 時間情報をAIが認識できない具体的な原因

1. JstTimeUtilsは壁時計（System.currentTimeMillis）のみで、単調増加時計（SystemClock.elapsedRealtime / System.nanoTime）の経過時間計測がタスク単位で記録されていない
2. コマンド開始時刻・最終出力時刻・経過時間・無出力時間がWorkTaskEntityに保存されていない
3. AIへのコンテキスト（systemPrompt）に構造化された時間情報が含まれていない—生テキストのタイムラインのみ
4. タイムアウトまでの残り時間が計算・提示されていない

### 実装方針

既存のWorkTimelineRepository + WorkTaskEntity + BgProcessStore + ErrorRecordRepositoryを拡張し、新たに「タスク実行状態管理」層を追加する。重複実装を避けるため：

1. WorkTaskEntityに追加フィールド（commandFingerprint, executionCount, lastOutputAt, startedAt, finishedAt, exitCode, lastResult, lastFailureReason, retryReason, nextAction, blockedReason, silentDuration）を追加
2. WorkTimelineRepositoryにタスク状態取得・ループ検知メソッドを追加（既存のCRUDパターンに従う）
3. AgentEngineのsystemPrompt構築部分（AgentEngine.kt ~3113付近）に構造化タスク状態ブロックを追加
4. RunManagerのstartRunLocked/メインループに実行前チェック（重複起動防止・結果未確定防止・ループ検知）を追加
5. テストはapp/src/test/java/com/androidharness/app/data/ のWorkTimelineRepositoryTestパターン（ProxyモックDA）に従い追加

### 変更対象ファイルと変更内容

1. **app/src/main/java/com/androidharness/app/data/db/Database.kt**: WorkTaskEntityに追加フィールド、DAOメソッド追加、マイグレーション追加
2. **app/src/main/java/com/androidharness/app/data/WorkTimelineRepository.kt**: タスク状態取得・ループ検知・時間情報メソッド追加
3. **app/src/main/java/com/androidharness/app/agent/AgentEngine.kt**: systemPromptに構造化タスク状態ブロックを追加
4. **app/src/main/java/com/androidharness/app/agent/RunManager.kt**: 実行前チェック・ループ検知・時間更新をメインループに追加
5. **app/src/main/java/com/androidharness/app/data/BgProcessStore.kt**: プロセス状態とタスク状態の紐付け強化（任意）
6. **app/src/test/java/com/androidharness/app/data/WorkTimelineRepositoryTest.kt**: ループ検知・時間情報・再実行制御のテスト追加

### テスト方法と既存機能への影響

- テスト: WorkTimelineRepositoryTestパターンでProxyモックDAを使用。同一コマンド連続実行検知、異なるコマンド正常実行、重複起動防止、結果未確定再実行防止、終了コード未取得vs成功区別、同じ失敗繰り返し停止、コード変更後正当な再実行、長時間実行経過時間更新、無出力vsプロセス終了区別、再起動後状態復元、AI状態提示正確性、停止後明示的再開
- 既存機能への影響: WorkTaskEntityへのフィールド追加はマイグレーションが必要。既存のWork Timeline機能、Work Resumption Manager、ErrorRecordRepositoryとは互換を保つ。TaskControlStore（task-controlsファイル）とは別管理で重複しない。
