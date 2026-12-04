# AndroidHarness BUILD_RULES

ビルド方法と制約。実際に確認した環境に基づき記載。

---

## 1. ビルドコマンド

### 1.1 Kotlinコンパイル検証

```bash
cd /storage/emulated/0/Android/data/com.androidharness.app/files/workspace
export GRADLE_USER_HOME="$PWD/.gradle-home"
export ANDROID_HOME=/data/user/0/com.androidharness.app/files/linux/home/android-sdk
bash gradlew :app:compileDebugKotlin
```

### 1.2 APK生成（デバッグ）

```bash
bash gradlew :app:assembleDebug
```

### 1.3 全ビルド（リリース）

```bash
bash gradlew :app:assembleRelease
```

---

## 2. 実行前の共通準備

すべての Gradle コマンドは、まず以下の環境変数を設定する必要がある。

```bash
export GRADLE_USER_HOME="$PWD/.gradle-home"
export ANDROID_HOME=/data/user/0/com.androidharness.app/files/linux/home/android-sdk
```

`./gradlew` 直接実行では「bad interpreter」エラーになる場合があるため、`bash gradlew` で実行する。

---

## 3. Gradle 設定（gradle.properties）

| 設定 | 値 | 備考 |
|---|---|---|
| org.gradle.jvmargs | `-Xmx2g -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8` | メモリ制約 |
| kotlin.daemon.jvmargs | `-Xmx2g` | デーモンメモリ |
| org.gradle.parallel | `false` | 並列ビルド無効 |
| org.gradle.caching | `true` | ビルドキャッシュ有効 |
| org.gradle.configuration-cache | `true` | 設定キャッシュ有効 |
| android.suppressUnsupportedCompileSdk | `37` | API 37 を使用 |

※ `.harness/memory.md` には `-Xmx4g` と記載があるが、実際の `gradle.properties` は `-Xmx2g`。gradle.properties を優先し、メモリ設定は変更しない。

---

## 4. 制約事項

| 制約 | 内容 |
|---|---|
| メモリ | MemAvailable 約4.2GB。`-Xmx2g` を超える設定は行わない |
| 並列ビルド | 無効。`parallel=true` に変更しない |
| NDK | ネイティブコードは `hasNdk` フラグで制御。NDK不足時はネイティブビルドをスキップ |
| 実行ユーザー | app UID。root/shizuku は未確認・未許可 |
| ビルド時間 | デバイス上のビルドは時間がかかる場合がある。コンパイル検証のみなら `:app:compileDebugKotlin` で十分 |

---

## 5. 既知のビルドエラー

| エラー | 原因 | 対処 |
|---|---|---|
| `ResumptionWorker.kt`: `Unresolved reference 'Result'` | `import androidx.work.*` がなく、`kotlin.Result` と `androidx.work.ListenableWorker.Result` が競合 | `import androidx.work.*` に統一 |
| `bad interpreter` | `./gradlew` 直接実行 | `bash gradlew` で実行 |
| ロックファイル作成失敗 | `GRADLE_USER_HOME` 未設定 | `export GRADLE_USER_HOME="$PWD/.gradle-home"` |

---

## 6. ビルド成果物の出力先

| 成果物 | パス |
|---|---|
| デバッグAPK | `app/build/outputs/apk/debug/app-debug.apk` |
| リリースAPK | `app/build/outputs/apk/release/app-release.apk` |
| コンパイルログ | `compile.log`, `compile_debug_kotlin.log` 等 |

---

## 7. ビルド検証のチェックリスト

- [ ] `GRADLE_USER_HOME` と `ANDROID_HOME` を設定した
- [ ] `bash gradlew` で実行した
- [ ] `:app:compileDebugKotlin` が成功した
- [ ] エラーが既知のエラーと一致するか確認した
- [ ] 新規エラーが導入されていないか確認した

---

**最終更新**: 2026-11-25
