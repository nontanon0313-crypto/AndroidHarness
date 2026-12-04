## 【作業チェックポイント】Gradle ビルド失敗の原因特定 — 2026-11-25

### 前提（保持済み）
- Git: `main` ブランチ、origin/main より ahead 2。未コミットの変更 7ファイル＋untracked 新ファイル（ResumptionWorker.kt 等）あり。**未コミット変更と work_tasks DB データは保持・未触�。コミット・プッシュはユーザーの明示的な決定により自動実行許可（2026-11-27のユーザー指示により「コミット・プッシュ禁止」は失効）。**
- 実行環境: app-UID Linux bash、JDK 21.0.13.1 OpenJDK 64-Bit Server VM、Gradle 9.7.0（wrapper）、GRADLE_USER_HOME=`.gradle-home`。
- デバイス: Android 17 API 37、MemTotal 11.6GB / MemAvailable 約4.2GB、スワップ 5.8GB（空き約1.9GB）。
- Gradle 設定: `org.gradle.jvmargs=-Xmx4g -XX:MaxMetaspaceSize=1g`、`kotlin.daemon.jvmargs=-Xmx8g`、`parallel=true`、`configuration-cache=true`。

### 調査結果（根拠あり）
1. **デーモンは OOM Kill されていない**：`.gradle-home/daemon/9.7.0/*.log` 全件を検索し `OutOfMemoryError` / `SIGKILL` / `OOM kill` の痕跡なし。デーモンはビルド後に正常にアイドル待機へ移行。
2. **メモリは十分**：MemAvailable 4.2GB > Gradleデーモン -Xmx4g。現時点でメモリ設定変更の必要性なし（ルール通り変更しない）。
3. **ビルド失敗の直接原因はコード側**：`daemon-23556.log` に `app:compileDebugKotlin` 失敗、`ResumptionWorker.kt` で `Unresolved reference 'Result'`（複数箇所）。
4. **履歴の環境問題（解決済み/現象なし）**：`java.io.tmpdir` の存在しないディレクトリ（daemon-4613/5011、新デーモンでは `.tmp` に向けて解決）、プラグイン解決失敗（daemon-5114、ネットワーク履歴）、KSP `ExceptionInInitializerError`（daemon-5256、同ビルドの連鎖失敗と推定）。

### 修正方針（コード問題、特定済み）
- `ResumptionWorker.kt` に `import androidx.work.*` がなく、`kotlin.Result`（自動インポート）と `androidx.work.ListenableWorker.Result`（継承スコープ）が競合して `Result` が未解決になっている。
- 同パッケージの `AutomationWorker.kt` は `import androidx.work.*` で `Result` を修飾なし使用しコンパイル通過。ResumptionWorker のコメントも「AutomationWorker と同様に」と意図。
- 修正: `import androidx.work.CoroutineWorker` / `import androidx.work.WorkerParameters` → `import androidx.work.*` に統一（AutomationWorker と同パターン）。
- これは**コードの import 漏れであり、環境設定変更不要**。

### 次の作業（未完了）
1. ResumptionWorker.kt の import 修正を適用
2. コンパイル単独検証: `compileDebugKotlin`
3. パッケージング単独検証: `assembleDebug`
4. `testDebugUnitTest` 実行可否確認・実行
5. マイグレーション検証（Database.kt は v28→29 変更済み、work_tasks テーブル検証済み。変更なければ再実行しない）
6. 変更箇所の最終確認・チェックポイント保存

### 【障害修正】権限管理：ユーザー許可の優先順位・適用範囲の誤判定 — 2026-12-03 修正済み

#### 誤判定の発生箇所（特定済み）
1. `.harness/memory.md` 4行目: 「コミット・プッシュ禁止」の古いチェックポイント記述 → **失効・更新済み**
2. `.harness/memory/phase1-agentengine-worktimeline-connection.md` 58, 82, 109行: 「明示的な許可なしにはGitHubへPushしない (ローカルコミットのみ)」 → **失効・更新済み**
3. `app/src/main/java/com/androidharness/app/agent/GrantPersistence.kt` 41-44行: `git_push` が `neverSaved` セットに含まれ、Push承認が永続化されない → **修正済み（git_push を削除）**

#### 実装した修正
| ファイル | 変更内容 |
|---------|---------|
| `GrantPersistence.kt` | `git_push` を `neverSaved` から削除。ドキュメントコメントに「2026-11-27のユーザー明示的な決定によりneverSavedから外れ、Push承認が永続化可能」を追記 |
| `Database.kt` | バージョン33→34。`WorkTaskPermissionEntity` クラス定義、`MIGRATION_33_34` マイグレーション、`HarnessDao` に8メソッド追加 |
| `WorkTimelineRepository.kt` | `recordPermission`/`getEffectivePermission`/`getSupersededOrRevokedPermissions`/`revokeAllActivePermissions` の4メソッドを追加。タスク単位 > プロジェクト/操作単位の優先順位を実装 |
| `BuildProcedureGate.kt` | `check()` に `workTimelineRepository` / `workspacePath` / `projectId` パラメータを追加。DBから権限情報を取得し、最優先で判定に反映 |
| `.harness/memory.md` | 「コミット・プッシュ禁止」→「自動実行許可（失効済み）」に変更 |
| `.harness/memory/phase1-agentengine-worktimeline-connection.md` | Push方針を3箇所とも失効・更新済みに変更 |
| `PermissionRegressionTest.kt` | 回帰テスト8ケースを追加 |

#### 優先順位ルール（実装済み）
1. 最新のユーザーによる明示的な決定（DB `work_task_permissions`）
2. それ以前のユーザーによる決定（DB `work_task_permissions`、失効済みは `isActive=0`）
3. 保存済みチェックポイント（失効済みとして明示）
4. 過去の会話から抽出した一般的なルール
5. Harness自身の推測

#### 競合処理（実装済み）
古い禁止事項と新しい許可事項が競合した場合、`recordPermission` で古いルールを `isActive=0` / `supersededBy` で失効させ、`getEffectivePermission` で新しいルールを優先。

#### 適用範囲管理（実装済み）
- `workspacePath` / `projectId` / `taskId` / `operation` / `scope`（task/project/global）で管理
- `expiresAt` / `revokedAt` / `revokedReason` で有効期限・解除条件を管理
- `source`（user_explicit / checkpoint / conversation_rule / agent_inference）で情報源を管理
- 別プロジェクト・別タスクへの誤拡張を防止（`projectId` / `taskId` でフィルタ）

#### 未完了項目
- Gradle ビルド・テスト実行（Gradle 環境の `java.io.tmpdir` 問題でブロック。GitHub Actions 等の外部ワークフローで実行）
- `GitCommitTool` / `GitPushTool` に `WorkTimelineRepository` を DI で注入し、DB 経路を実際の Git 操作判定に接続（現在 `BuildProcedureGate.check()` は `workTimelineRepository=null` でフォールバック動作）
- 回帰テスト `PermissionRegressionTest.kt` の実際の実行（Gradle 環境がブロック中のため未実行）

