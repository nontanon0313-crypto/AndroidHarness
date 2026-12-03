# AndroidHarness — Termux / arm64 標準ビルド手順

このドキュメントは、Android 端末上の Termux / arm64 環境で AndroidHarness の debug APK を生成するための標準手順です。

新しいチャットやコンテキスト再構築後でも、このドキュメントとスクリプトだけで同じビルド工程を再現できることを目的としています。

## A. この環境固有の問題（必読）

Android arm64 環境では、Gradle が Maven から取得した通常の AAPT2（x86-64 バイナリ）が使用できないことがあります。

- Gradle キャッシュ内のバイナリを置き換えるだけでは解決しません。
- Gradle デーモン（JVM）から x86-64 版 AAPT2 を起動すると `AAPT2 daemon startup failed` になります。
- この問題は、`android.aapt2FromMavenOverride` に arm64 版 AAPT2 の絶対パスを指定することで解決しました。

arm64 版 AAPT2 絶対パス：

```
/data/user/0/com.androidharness.app/files/linux/bin/aapt2
```

Gradle 設定（`gradle.properties`）：

```
# local.properties only (do not commit):
# android.aapt2FromMavenOverride=/data/user/0/com.androidharness.app/files/linux/bin/aapt2
# or: -Pandroid.aapt2FromMavenOverride=$(command -v aapt2)
```

「`processDebugResources` が失敗する」「`AAPT2 daemon startup failed` が出る」場合は、まずこの設定が有効か確認してください。環境が不可能と結論づける前に、このドキュメントの手順を試してください。

## B. ビルド前の確認

ビルド実行前に、次の項目を確認してください。

1. プロジェクトルート (`/storage/emulated/0/Android/data/com.androidharness.app/files/workspace`) にいること
2. Gradle Wrapper (`./gradlew`) が存在すること
3. `gradle.properties` に `# local.properties only (do not commit):
# android.aapt2FromMavenOverride=/data/user/0/com.androidharness.app/files/linux/bin/aapt2
# or: -Pandroid.aapt2FromMavenOverride=$(command -v aapt2)` が設定されていること
4. AAPT2 実行ファイル `/data/user/0/com.androidharness.app/files/linux/bin/aapt2` が存在すること
5. AAPT2 に実行権限があること（`ls -l` で `x` ビットがあること）
6. AAPT2 が arm64 用であること（`file` で `arm64` と表示されること）
7. AAPT2 が直接実行できること（`.../aapt2 version` が終了コード 0 でバージョンを出力すること）
8. AGP と Gradle のバージョンが想定と一致すること（AGP 9.3.1 / Gradle 9.7.0）

AAPT2 の存在確認だけで正常と判断しないでください。実際に `version` を実行して終了コードも確認してください。

## C. ビルドコマンド

標準ビルドコマンド：

```bash
./gradlew :app:assembleDebug
```

configuration cache や build cache を最初から無効化する運用にはしません。必要な場合のみ個別に判断して追加オプションを付与してください。

`./gradlew :app:compileDebugKotlin` は Kotlin コンパイルのみの成功であり、**APK 生成成功とはみなしません**。

### KSP タスクの除外について（重要）

この Android arm64 / Termux 環境では、過去に `kspDebugKotlin` タスクが `java.lang.ExceptionInInitializerError` で失敗したため、標準ビルドでは一時的な回避策として `-x kspDebugKotlin` を使用しています。

**適用範囲:**
- KSP によるコード生成を必要としない変更に限り、この回避策を使用してください。
- 例: KSP 対象外の AgentEngine の変更、OutputLoopDetector の変更、その他 KSP 生成コードに影響しない変更。

**除外できない変更:**
- Room の Entity、DAO、Database、その他 KSP によるコード生成対象を変更した場合は、この標準コマンドを無条件で使用してはなりません。
- その場合は `-x kspDebugKotlin` を外して KSP を実行する必要があります。
- KSP が実行できずビルドに失敗した場合は、その事実を明示してください。
- 古い生成コードを使った APK を、最新の変更が反映されたものとして扱わないでください。

## D. ビルド後の確認

ビルド後、次の項目を毎回確認してください。

- Gradle の終了結果（`BUILD SUCCESSFUL`）
- APK の実在（`app/build/outputs/apk/debug/app-debug.apk`）
- APK ファイルサイズ
- 更新日時
- SHA-256（`sha256sum`）
- applicationId（`aapt2 dump badging`）
- versionCode / versionName（`aapt2 dump badging`）
- 署名情報（`apksigner verify --print-certs`）

APK が存在しない場合は、ビルド成功として扱わないでください。

Kotlin コンパイル成功と APK 生成成功を混同しないでください。

## E. 端末への反映（別工程）

APK 生成と端末への反映は別の工程として扱います。

1. APK 生成（本ドキュメント）
2. APK の端末内保存先確認
3. Android UI からのインストール
4. アプリ起動
5. 変更機能の実行時確認

ADB や Shizuku が使用できない場合、Android のファイル管理画面から APK ファイルを開いてインストールできます。

署名が異なる場合は上書きインストールできないケースがあります。既存アプリのアンインストールやデータ削除は、データ消失のリスクがあるため安易に案内しません。

---

生成成功実績（参考：固定値ではなく過去の一例）：

| 項目 | 値 |
|---|---|
| APK ファイル名 | `app-debug.apk` |
| APK 保存先 | `app/build/outputs/apk/debug/app-debug.apk` |
| applicationId | `com.androidharness.app.debug` |
| versionCode | 40 |
| versionName | 4.0 |
| 署名 | デバッグ署名（Android Debug, V2） |

ファイルサイズや SHA-256 はビルドごとに変わるため、固定値として扱いません。
