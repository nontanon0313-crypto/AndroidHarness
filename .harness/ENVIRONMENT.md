# AndroidHarness ENVIRONMENT

開発環境情報。すべて実際に確認した値に基づき記載。
推測で記載した値は含めない。未確認の値は「未確認」と明記する。

---

## 1. 端末・OS環境

| 項目 | 値 | 確認方法 |
|---|---|---|
| OS | Android 17 (API 37) | `getprop` / 環境情報 |
| ABI | arm64-v8a | 環境情報 |
| App UID | 10468 | 環境情報 |
| MemTotal | 11.6GB | 環境情報 |
| MemAvailable | 約4.2GB | 環境情報 |
| スワップ | 5.8GB（空き約1.9GB） | 環境情報 |

---

## 2. プロジェクトルート

| 項目 | 値 |
|---|---|
| プロジェクトルート | `/storage/emulated/0/Android/data/com.androidharness.app/files/workspace` |
| Gradleラッパー | `gradlew` (プロジェクトルート) |
| Gradle User Home | `.gradle-home` (プロジェクトルート直下) |

---

## 3. 開発ツール（実際に確認済み）

| ツール | バージョン | 確認方法 | パス |
|---|---|---|---|
| Java (OpenJDK) | 21.0.13.1 | `java -version` | `/data/data/com.androidharness.app/files/linux/lib/jvm/java-21-openjdk` |
| Gradle | 9.7.0 (wrapper) | `bash gradlew --version` | プロジェクトルート/`gradlew` |
| Kotlin | 2.4.0 | Gradle出力より | バンドル |

---

## 4. Android SDK

| 項目 | 値 | 確認方法 |
|---|---|---|
| SDK パス | `/data/user/0/com.androidharness.app/files/linux/home/android-sdk` | `local.properties` の `sdk.dir` |
| compileSdk | 37 | `gradle.properties` の `android.suppressUnsupportedCompileSdk=37` |
| インストール済みコンポーネント | build-tools, licenses, platform-tools, platforms | `ls <sdk-path>/` |

---

## 5. 環境変数

| 変数 | 値 | 設定場所 |
|---|---|---|
| GRADLE_USER_HOME | `<workspace>/.gradle-home` | 実行時に `export` が必要 |
| ANDROID_HOME | `<sdk-path>` | 実行時に `export` が必要 |
| JAVA_HOME | 未確認 | 未確認 |

---

## 6. Gradle 設定（gradle.properties）

| 設定 | 値 |
|---|---|
| org.gradle.jvmargs | `-Xmx2g -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8` |
| kotlin.daemon.jvmargs | `-Xmx2g` |
| org.gradle.parallel | `false` |
| org.gradle.caching | `true` |
| org.gradle.configuration-cache | `true` |
| android.useAndroidX | `true` |
| android.nonTransitiveRClass | `true` |
| android.suppressUnsupportedCompileSdk | `37` |
| android.builtInKotlin | `false` |
| android.newDsl | `false` |
| kotlin.code.style | `official` |

※ `.harness/memory.md` には `-Xmx4g` と記載があるが、実際の `gradle.properties` は `-Xmx2g`。gradle.properties を優先。

---

## 7. Gradle 実行方法

```bash
cd /storage/emulated/0/Android/data/com.androidharness.app/files/workspace
export GRADLE_USER_HOME="$PWD/.gradle-home"
export ANDROID_HOME=/data/user/0/com.androidharness.app/files/linux/home/android-sdk
bash gradlew --version
```

**注意**: `./gradlew` 直接実行では「bad interpreter」エラーになる場合がある。`bash gradlew` で実行する。

---

## 8. 利用可能なコマンド

| コマンド | 用途 | 実行例 |
|---|---|---|
| `bash gradlew :app:compileDebugKotlin` | Kotlinコンパイル検証 | 上記環境変数設定後 |
| `bash gradlew :app:testDebugUnitTest` | ユニットテスト実行 | 上記環境変数設定後 |
| `bash gradlew :app:assembleDebug` | APK生成 | 上記環境変数設定後 |
| `java -version` | Javaバージョン確認 | 単体実行可能 |
| `bash gradlew --version` | Gradleバージョン確認 | 環境変数設定後 |

---

## 9. 制約事項

| 項目 | 内容 |
|---|---|
| Gradle並列ビルド | 無効 (`parallel=false`) |
| メモリ制約 | `-Xmx2g`、MemAvailable 4.2GB |
| 実行ユーザー | app UID (通常)、root/shizuku は未確認・未許可 |
| ファイル編集 | ワークスペース内のみ可能 |
| ビルド失歴 | `ResumptionWorker.kt` の import 漏れ (`Result` 未解決) が既知 |

---

## 10. 未確認項目

| 項目 | 状態 |
|---|---|
| JAVA_HOME の実際のパス | 未確認 |
| adb の利用可否 | 未確認 |
| Shizuku 接続状態 | 未確認 |
| root 権限の有無 | 未確認 (temporary, App session; root allowed for this project/chat: false) |

---

**最終更新**: 2026-11-25
