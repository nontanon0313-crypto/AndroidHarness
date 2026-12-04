# AndroidHarness COMMANDS

実証済みコマンド一覧。未登録コマンドは、存在・パス・権限・依存関係を確認してから実行する。
一度失敗したコマンドを、原因を確認せずに繰り返さない。

---

## 1. 実行前の共通準備

すべての Gradle コマンドは、まず以下の環境変数を設定する必要がある。

```bash
cd /storage/emulated/0/Android/data/com.androidharness.app/files/workspace
export GRADLE_USER_HOME="$PWD/.gradle-home"
export ANDROID_HOME=/data/user/0/com.androidharness.app/files/linux/home/android-sdk
```

`./gradlew` 直接実行では「bad interpreter」エラーになる場合があるため、`bash gradlew` で実行する。

---

## 2. コマンド一覧

### 2.1 環境確認

| 項目 | 内容 |
|---|---|
| 用途 | Gradle と Java のバージョン確認、環境が正しく設定されているか確認 |
| 正確な実行コマンド | `bash gradlew --version` |
| 実行ディレクトリ | プロジェクトルート |
| 必要な環境変数 | `GRADLE_USER_HOME`, `ANDROID_HOME` |
| 前提条件 | `.gradle-home` ディレクトリが存在すること、Android SDK がインストールされていること |
| 成功時の結果 | Gradle 9.7.0、Kotlin 2.4.0、JVM 21.0.13.1 が表示される |
| 失敗時の注意点 | `bad interpreter` エラー → `bash gradlew` で実行。ロックファイルエラー → `GRADLE_USER_HOME` を再設定 |
| 最終確認日時 | 2026-11-25 |

### 2.2 ソース検索

| 項目 | 内容 |
|---|---|
| 用途 | ソースコード内の文字列・正規表現検索（grepタイムアウト回避のためパスを絞る） |
| 正確な実行コマンド | `grep -rn "パターン" app/src/main/java/com/androidharness/app/agent/ --include="*.kt"` |
| 実行ディレクトリ | プロジェクトルート |
| 必要な環境変数 | なし |
| 前提条件 | 検索対象ディレクトリが存在すること |
| 成功時の結果 | 一致する行が `path:line: text` 形式で表示される |
| 失敗時の注意点 | 大規模な再帰検索はタイムアウトする可能性。`--include` とパスを絞る |
| 最終確認日時 | 2026-11-25 |

### 2.3 ファイル読み取り

| 項目 | 内容 |
|---|---|
| 用途 | ソースファイルの内容を読み取る |
| 正確な実行コマンド | `read_file path="app/src/main/java/com/androidharness/app/agent/AgentEngine.kt" offset=1 limit=100` (ハーネスツール) |
| 実行ディレクトリ | プロジェクトルート |
| 必要な環境変数 | なし |
| 前提条件 | 対象ファイルが存在すること |
| 成功時の結果 | ファイル内容が行番号付きで表示される |
| 失敗時の注意点 | ファイルが存在しない場合はエラー。巨大ファイルは `offset`/`limit` で分割読み取り |
| 最終確認日時 | 2026-11-25 |

### 2.4 ビルド（Kotlinコンパイル）

| 項目 | 内容 |
|---|---|
| 用途 | Kotlinソースのコンパイル検証。分割後のコンパイルエラー検出に使用 |
| 正確な実行コマンド | `bash gradlew :app:compileDebugKotlin` |
| 実行ディレクトリ | プロジェクトルート |
| 必要な環境変数 | `GRADLE_USER_HOME`, `ANDROID_HOME` |
| 前提条件 | ソースファイルが変更済みであること、Gradleデーモンが起動可能であること |
| 成功時の結果 | `BUILD SUCCESSFUL` またはコンパイルエラーなし |
| 失敗時の注意点 | メモリ不足でデーモンが停止する可能性。`-Xmx2g` 設定を守る。`ResumptionWorker.kt` の import 漏れ等でエラーになることがある |
| 最終確認日時 | 2026-11-25 |

### 2.5 テスト実行

| 項目 | 内容 |
|---|---|
| 用途 | ユニットテストの実行。特定のテストクラスのみ実行することも可能 |
| 正確な実行コマンド | `bash gradlew :app:testDebugUnitTest` または `bash gradlew :app:testDebugUnitTest --tests "com.androidharness.app.agent.DeltaBuffersTest"` |
| 実行ディレクトリ | プロジェクトルート |
| 必要な環境変数 | `GRADLE_USER_HOME`, `ANDROID_HOME` |
| 前提条件 | テストソースがコンパイル可能であること |
| 成功時の結果 | テスト全通過または指定テスト通過 |
| 失敗時の注意点 | テスト実行に時間がかかる場合がある。特定クラスのみ実行すると高速 |
| 最終確認日時 | 2026-11-25 |

### 2.6 APK生成

| 項目 | 内容 |
|---|---|
| 用途 | デバッグAPKの生成。最終的なパッケージング検証に使用 |
| 正確な実行コマンド | `bash gradlew :app:assembleDebug` |
| 実行ディレクトリ | プロジェクトルート |
| 必要な環境変数 | `GRADLE_USER_HOME`, `ANDROID_HOME` |
| 前提条件 | 全ソースがコンパイル可能であること、Android SDK が完全にインストールされていること |
| 成功時の結果 | `app/build/outputs/apk/debug/app-debug.apk` が生成される |
| 失敗時の注意点 | NDK不足でネイティブビルドが失敗する場合がある。`hasNdk` フラグで制御 |
| 最終確認日時 | 2026-11-25 |

### 2.7 Git操作

| 項目 | 内容 |
|---|---|
| 用途 | 変更状態の確認、コミット、ブランチ操作 |
| 正確な実行コマンド | `git status`、`git diff`、`git log --oneline -10` |
| 実行ディレクトリ | プロジェクトルート |
| 必要な環境変数 | なし |
| 前提条件 | Gitリポジトリが初期化されていること |
| 成功時の結果 | 変更ファイル一覧、コミット履歴が表示される |
| 失敗時の注意点 | 未コミット変更がある場合は注意。コミット・プッシュはユーザー指示がない限り行わない |
| 最終確認日時 | 2026-11-25 |

### 2.8 ログ取得

| 項目 | 内容 |
|---|---|
| 用途 | Android ログの取得。クラッシュ調査に使用 |
| 正確な実行コマンド | `read_logcat` (ハーネスツール、tag, level, package_name フィルタ使用) |
| 実行ディレクトリ | なし (デバイス全体) |
| 必要な環境変数 | なし |
| 前提条件 | 読み取り権限があること |
| 成功時の結果 | ログ行が表示される |
| 失敗時の注意点 | デバイス固有のコマンド。Shizuku接続がない場合はアプリログのみ |
| 最終確認日時 | 2026-11-25 |

### 2.9 環境確認

| 項目 | 内容 |
|---|---|
| 用途 | デバイス環境の詳細確認（Shizuku, root, Linuxツールチェーン等） |
| 正確な実行コマンド | `env_status` (ハーネスツール) |
| 実行ディレクトリ | なし |
| 必要な環境変数 | なし |
| 前提条件 | なし |
| 成功時の結果 | 環境状態レポートが表示される |
| 失敗時の注意点 | 特定の機能が利用できない場合がある |
| 最終確認日時 | 2026-11-25 |

---

## 3. 登録済みコマンドの優先順位

登録済みのコマンドを優先して使用する。未登録コマンドは、以下を確認してから実行する：

1. コマンドが存在するか（`which` または `ls` で確認）
2. 実行権限があるか（`ls -la` で確認）
3. 依存関係（Java, Gradle, Android SDK等）が揃っているか
4. 過去に失敗した履歴がないか（TROUBLESHOOTING.md を参照）

---

## 4. 過去の失敗履歴

| コマンド | 失敗内容 | 原因 | 対処 |
|---|---|---|---|
| `./gradlew --version` | bad interpreter | シェルスクリプトのインタープリタ問題 | `bash gradlew` で実行 |
| `bash gradlew --version` (GRADLE_USER_HOME未設定) | ロックファイル作成失敗 | `.gradle-home` がGRADLE_USER_HOMEとして設定されていない | `export GRADLE_USER_HOME="$PWD/.gradle-home"` |

---

**最終更新**: 2026-11-25
