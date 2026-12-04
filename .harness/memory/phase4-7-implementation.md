## 工程4〜7: タスク中断・再開機構の改善実装（2026-12-07）

### 変更ファイルと概要

1. **app/src/main/java/com/androidharness/app/data/db/Database.kt**
   - `HarnessDao` に Lease制御クエリを追加: `acquireLease`, `releaseLease`, `extendLease`, `reclaimExpiredLeases`, `setResumptionInProgress`, `clearResumptionFlags`, `resetStaleResumptionInProgress`
   - `HarnessDao` に `getWorkTaskBySessionId` を追加（RunFollowUpsとのsessionId→taskId解決用）
   - `HarnessDao` に `setWorkTaskResumptionAttemptCount`, `setWorkTaskResumptionCircuitBreaker` を追加
   - `WorkTaskEntity` は既に v35 で `leaseOwnerId`, `leaseExpiresAt`, `resumptionInProgress`, `resumptionAttemptCount`, `resumptionCircuitBreaker` 等12カラムを持つ（重複追加なし）

2. **app/src/main/java/com/androidharness/app/data/WorkTimelineRepository.kt**
   - `class` → `open class` に変更（テスト用モック化のため）
   - `getWorkTaskBySessionId`, `saveWorkTaskRetryCount` に `open` を追加
   - Lease制御メソッドを追加: `acquireLease`, `releaseLease`, `extendLease`, `reclaimExpiredLeases`, `setResumptionInProgress`, `resetStaleResumptionInProgress`, `clearResumptionFlags`
   - 再開試行回数・サーキットブレーカー永続化メソッド: `getResumptionAttemptCount`, `saveResumptionAttemptCount`, `getResumptionCircuitBreaker`, `saveResumptionCircuitBreaker`
   - `acquireLease` は `progressState` も同時に「進行中」に遷移（Leaseと状態の不整合防止）

3. **app/src/main/java/com/androidharness/app/agent/WorkResumptionManager.kt**
   - `WorkResumptionDeps` に Lease制御メソッド（`acquireLease`, `releaseLease`, `setResumptionInProgress`, `getResumptionAttemptCount`, `saveResumptionAttemptCount`, `getCircuitBreaker`, `saveCircuitBreaker`, `reclaimExpiredLeases`, `resetStaleResumptionInProgress`）を追加
   - `ContainerDeps` で WorkTimelineRepository の Leaseメソッドをデレゲート
   - `ownerId` フィールド（UUID）を追加（Lease所有者識別用）
   - `detectAndResume` で: サーキットブレーカーDB参照、resumptionAttemptCount上限チェック、Lease取得、resumptionInProgress設定、解放を実装
   - `recoverProcessState` で `reclaimExpiredLeases` + `resetStaleResumptionInProgress` を追加（プロセス終了後復旧）
   - `retryCount` は `RunFollowUps` 用、`resumptionAttemptCount` は `WorkResumptionManager` 用として分離（二重加算防止）

4. **app/src/main/java/com/androidharness/app/agent/RunFollowUps.kt**
   - コンストラクタに `WorkTimelineRepository?`（デフォルト null）を追加
   - `next()` を `suspend` 関数に変更。**Mutexと@Synchronizedの混在を解消し、すべてsynchronized(this)に統一**
   - `work_tasks.retryCount` を唯一の正として `autoContinueAttempts` と同期
   - DB の `retryCount` と `TaskControlStore.autoContinueAttempts` の最大値を基準に次回回数を決定（二重加算防止）
   - 上限到達後は自動継続停止、DB 更新なし
   - `next()` の `runs` マップ操作は `synchronized(this)` で保護。`synchronized` ブロック内では `suspend` 関数を呼ばない。
   - DB アクセス（`suspend`）は `synchronized` ブロックの外で実行。
   - `runs.remove(sessionId)` は現在登録されている Run が処理対象と同一の場合に限って実行。
   - 例外発生時に `handled` フラグをリセットし、後続の `next()` が実行可能にする。

5. **app/src/main/java/com/androidharness/app/automation/ResumptionWorker.kt**
   - `recoverProcessState()` を `doWork()` の先頭で呼び出し（期限切れ Lease・resumptionInProgress の回収）
   - `Result.retry()` を無条件に返さず `Result.failure()` に変更（WorkManager 再試行と DB の `resumptionAttemptCount` の二重加算防止）
   - WorkManager は `OneTimeWorkRequest` で登録され、`setBackoffCriteria` 未設定のため `Result.failure()` は再試行されない（HarnessApp.kt確認済み）

### 追加調査の結果（最終確認）

- **RunManager.invokeOnCompletion の suspend コンテキスト**: `job.invokeOnCompletion { ... }` 内の `appScope.launch(start = CoroutineStart.LAZY) { ... }` ラムダ内（行831-860）で `followUps.next(ended)` を呼び出し。このラムダは `suspend` コルーチンなので、`suspend` 関数 `next()` を呼び出せる。コルーチン起動により元のジョブ完了処理との実行順序は変わらない（`CoroutineStart.LAZY` + `successor.start()` は元と同じ）。
- **RunFollowUps の同期方式**: `Mutex` と `@Synchronized` の混在を解消。`begin/advance/isCurrent/stop/stopAll` は `@Synchronized` を維持し、`next` から `@Synchronized` を削除し `synchronized(this)` に統一。

### テスト追加

6. **app/src/test/java/com/androidharness/app/data/WorkTimelineRepositoryTest.kt**
   - `mockDao` / `newRepository` に `tasks` マップを追加
   - Lease制御の DAO モックを追加
   - 12テストケース追加: Lease取得/重複防止/期限切れ回収/所有者外解放不可/resumptionInProgress設定/retryAfterガード/延長/ステールフラグリセット

7. **app/src/test/java/com/androidharness/app/agent/WorkResumptionManagerTest.kt**
   - `FakeDeps` に Lease/サーキットブレーカー/再開試行回数フェイクを追加
   - `task()` ヘルパーに Lease/サーキットブレーカー/再開試行回数パラメータを追加
   - `manager()` に `ownerId` パラメータを追加
   - 8テストケース追加: Lease取得失敗時スキップ、所有者外解放不可、サーキットブレーカーOPEN抑止、resumptionAttemptCount上限、プロセス終了後Lease回収、プロセス終了後フラグリセット、ユーザー一時停止抑止、正常再開後Lease解放、永続管理

8. **app/src/test/java/com/androidharness/app/agent/RunFollowUpsTest.kt**
   - 全テストを `runBlocking` で囲み（`next()` が `suspend` になったため）
   - `WorkTimelineRepository` モックを追加（`getWorkTaskBySessionId`, `saveWorkTaskRetryCount`、`throwOnSave` フラグ）
   - 必須検証テスト5件追加: DBアクセス中の新しいRun保護、DB例外後のhandledリセット、next()重複実行防止、stop()/next()競合、二重加算防止

### 未解決事項

1. **Gradle ビルド未実行（制約により）。コンパイルエラーの有無は未確認。**
   - `RunManager.kt` 行839 の `followUps.next(ended)` は `suspend` コンテキスト内で呼ばれることを確認済み。
   - `WorkTimelineRepository` を `open class` に変更した影響は最小限と見込む。

2. **テストは Gradle ビルドなしでは実行不可。** テスト追加は完了、テスト実行は未完了。

3. `WorkTimelineRepository.kt` に未使用定数 `LEASE_REFRESH_INTERVAL_MS` がある（コンパイルエラーにはならないが、不要な場合は削除検討）。

### 完了条件の照合

- 工程4: Lease排他制御、所有者外操作禁止、期限切れ回収、プロセス終了後回収、既存状態管理と互換、テスト存在 → 実装完了
- 工程5: 重複再開防止、無制限再試行防止、サーキットブレーカーDB保存、プロセス終了後復旧、ユーザー一時停止保護 → 実装完了
- 工程6: DBと自動継続の回数整合、二重加算防止、上限後停止、通常会話副作用なし → 実装完了
- 工程7: 再試行可能エラーのみ再試行、サーキットブレーカーOPEN時抑止、WorkManager/DBカウンタ不整合防止、元タスク状態不適切完了防止、無限ループ防止 → 実装完了

### Git 状態
- ブランチ: main（origin/main より ahead 2）
- 未コミット変更: 8ファイル（変更済み、未コミット）
- `.harness/` は untracked
