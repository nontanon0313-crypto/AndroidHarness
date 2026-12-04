# AndroidHarness TROUBLESHOOTING

既知の問題と解決方法。実際に確認した事象に基づき記載。

---

## 1. ビルド関連

### 1.1 ResumptionWorker.kt: `Unresolved reference 'Result'`

**現象**: `app:compileDebugKotlin` 失敗。`ResumptionWorker.kt` で `Result` が未解決。

**原因**: `import androidx.work.*` がなく、`kotlin.Result`（自動インポート）と `androidx.work.ListenableWorker.Result`（継承スコープ）が競合している。

**対処**: `import androidx.work.CoroutineWorker` / `import androidx.work.WorkerParameters` → `import androidx.work.*` に統一（`AutomationWorker.kt` と同じパターン）。

**状態**: 未コミット変更として存在。修正未適用。

### 1.2 KSP タスク失敗（`:app:kspDebugKotlin`）

**現象**: `:app:kspDebugKotlin` が失敗し、`:app:compileDebugKotlin` に到達できない。

**原因**: 環境/ビルド設定の問題（Kotlin Symbol Processing の初期化失敗）。コード変更によるものではない。

**対処**: 環境問題として記録。コード修正では解決しない。

**ベースライン**: Phase 1 開始時点（2026-11-25）で既に発生。

### 1.3 `java.io.tmpdir` 存在しないディレクトリ

**現象**: Gradle 起動時に `java.io.tmpdir` が存在しないディレクトリを参照。

**原因**: `/data/data/com.termux/files/usr/tmp` が存在しない。

**対処**: `export JAVA_TOOL_OPTIONS="-Djava.io.tmpdir=$PWD/.gradle-home/.tmp"` を設定。

**状態**: `.gradle-home/.tmp` ディレクトリは存在するため、環境変数で回避可能。

---

### 1.2 `./gradlew` 直接実行で「bad interpreter」エラー

**現象**: `./gradlew --version` で `/bin/sh: bad interpreter: Permission denied`。

**原因**: gradlew スクリプトのシェバインタープリタ問題。

**対処**: `bash gradlew` で実行する。

---

### 1.3 Gradle ロックファイル作成失敗

**現象**: `Could not create parent directory for lock file .../gradle-9.7.0-bin.zip.lck`。

**原因**: `GRADLE_USER_HOME` が設定されておらず、デフォルトの `/data/data/com.termux/files/home/.gradle` にアクセスできない。

**対処**: `export GRADLE_USER_HOME="$PWD/.gradle-home"` を設定してから実行。

---

## 2. テスト関連

### 2.1 テスト実行に時間がかかる

**現象**: `:app:testDebugUnitTest` が長時間実行される。

**原因**: デバイス上でのテスト実行、全テストクラスの実行。

**対処**: 特定のテストクラスのみ実行する。例：
```bash
bash gradlew :app:testDebugUnitTest --tests "com.androidharness.app.agent.DeltaBuffersTest"
```

---

## 3. 環境関連

### 3.1 メモリ不足で Gradle デーモンが停止

**現象**: ビルド中に Gradle デーモンが停止する。

**原因**: `-Xmx4g` 等のメモリ設定が大きすぎる。

**対処**: `gradle.properties` の `org.gradle.jvmargs=-Xmx2g` を守る。MemAvailable 約4.2GB の範囲内で設定する。

---

## 4. コード構造に関する既知の問題

### 4.1 AgentEvent.Text に delta ではなく visible（累積全文）が渡される

**現象**: `AgentEngine.kt` L682-699 `answerText(delta: String)` で、`fileBlocks?.feed(delta)` の結果を `visible` として `AgentEvent.Text(visible)` に渡す。

**影響**: `RunManager.handleEvent()` で `buf.text.append(event.delta)` により二重累積の可能性。

**対処**: イベント契約の統一（原則4）。`AgentEvent.Text` には今回のチャンク（delta）のみを渡し、累積全文は `LiveRunState` 側で管理する。

### 4.2 巨大クラスによる責務の集中

**現象**: `AgentEngine.kt` (3423行)、`RunManager.kt` (1868行) に複数の責務が集中。

**影響**: 変更による副作用の範囲が大きく、テストが困難。

**対処**: 責務の分離（原則1）。段階的なクラス分割を実行。

### 4.3 状態管理の分散

**現象**: `TaskRecord` (idle/running/paused/interrupted)、`LiveRunState` (running/cancelled)、`TaskExecutionState` (NOT_STARTED/RUNNING/FINISHED/FAILED/...) が分散。

**影響**: 状態遷移の責任が不明確。

**対処**: 状態管理の一元化（原則3）。`domain/execution/RunState.kt` 等で統一。

---

## 5. トラブルシューティング手順

問題が発生した場合：

1. **TROUBLESHOOTING.md** で既知の問題か確認する
2. **ENVIRONMENT.md** で環境変数・パスを確認する
3. **COMMANDS.md** で正しい実行コマンドを確認する
4. エラーメッセージを確認し、既知エラーと比較する
5. 未知のエラーの場合、影響範囲を特定してから修正する
6. 修正後は必ず `:app:compileDebugKotlin` と対象テストを実行する

---

**最終更新**: 2026-11-25
