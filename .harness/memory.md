## 【作業チェックポイント】Gradle ビルド失敗の原因特定 — 2026-11-25

### 前提（保持済み）
- Git: `main` ブランチ、origin/main より ahead 2。未コミットの変更 7ファイル＋untracked 新ファイル（ResumptionWorker.kt 等）あり。**未コミット変更と work_tasks DB データは保持・未触�。コミット・プッシュ禁止。**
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
