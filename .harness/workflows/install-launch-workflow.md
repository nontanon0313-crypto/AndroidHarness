# AndroidHarness デバッグ版APK インストール・起動 ワークフロー

## 目的
Harness自身がデバッグ版APKを実機にインストールし、起動まで完了する。ユーザーの端末操作を要求しない。

## 対象APK（固定値）
| 項目 | 値 |
|------|-----|
| APKパス | `app/build/outputs/apk/debug/app-debug.apk` |
| コピー先 | `/sdcard/Download/app-debug.apk` |
| パッケージ名 | `com.androidharness.app.debug` |
| versionCode | 40 |
| versionName | 4.0 |
| SHA-256 | `f820501b9375e22606772b6b0b34d72717403e9682995743f1d5a9fa87adc9ad` |
| 署名 | デバッグ署名（Android Debug, V2） |

## 状態管理ファイル
`.harness/workflows/install-launch-state.json`

各工程の完了状態を永続保存。再開時に完了済み工程を再実行しない。

## 工程定義

### 工程1: APK存在・整合性確認
- **入力**: APKパス
- **前提条件**: APKファイルが存在すること
- **実行コマンド**: `ls -la <apk> && sha256sum <apk>`
- **成功判定**: SHA-256が固定値と一致し、ファイルサイズ > 0
- **失敗判定**: ファイル不存在、SHA-256不一致
- **失敗時の処理**: ビルドやり直し（本ワークフロー外）

### 工程2: パッケージ署名確認
- **入力**: APKパス
- **前提条件**: 工程1完了
- **実行コマンド**: `apksigner verify --print-certs <apk>`
- **成功判定**: V2署名、Signer: Android Debug
- **失敗判定**: 署名不正、apksigner未インストール

### 工程3: インストール状態確認
- **入力**: パッケージ名 `com.androidharness.app.debug`
- **前提条件**: 工程1〜2完了
- **実行コマンド**: `pm list packages com.androidharness.app.debug`
- **成功判定**: パッケージが検出され、versionCode=40
- **失敗判定**: パッケージ未検出（インストール未完了）

### 工程4: インストール実行
- **入力**: APKパス（`/sdcard/Download/app-debug.apk`）
- **前提条件**: 工程3でパッケージ未検出
- **実行経路A（特権あり）**: `pm install -r /sdcard/Download/app-debug.apk` → 出力に `Success` が含まれることを確認
- **実行経路B（特権なし）**: Harnessアプリ（`com.androidharness.app`）の `UpdateIntents.installApk()` を経由して `Intent.ACTION_INSTALL_PACKAGE` を発行。ただし、Harnessアプリが起動していない場合はアプリ起動が必要。
- **実行経路C（シェル経由、特権なし）**: `pm install -r <apk>` はSELinux制約によりapp-UIDから実行不可。試行済み、失敗。
- **成功判定**: 工程3でパッケージ検出、versionCode=40
- **失敗判定**: SELinux拒否、SecurityException、パッケージ未検出

### 工程5: バージョン確認
- **入力**: パッケージ名
- **前提条件**: 工程4完了
- **実行コマンド**: `pm list packages com.androidharness.app.debug` または `dumpsys package com.androidharness.app.debug`
- **成功判定**: versionCode=40、versionName=4.0
- **失敗判定**: versionCode不一致、パッケージ未検出

### 工程6: アプリ起動
- **入力**: パッケージ名 `com.androidharness.app.debug`
- **前提条件**: 工程5完了
- **実行経路A（特権あり）**: `monkey -p com.androidharness.app.debug -c android.intent.category.LAUNCHER 1`
- **実行経路B（特権なし）**: `am start -n com.androidharness.app.debug/.MainActivity` はapp-UIDから `SecurityException` でブロック。試行済み、失敗。
- **成功判定**: プロセス起動確認、ログにクラッシュなし、基本画面表示
- **失敗判定**: 起動失敗、クラッシュ、ログにException

### 工程7: 起動・修正反映確認
- **入力**: パッケージ名、ログ
- **前提条件**: 工程6完了
- **実行コマンド**: `read_logcat`（`package_name="com.androidharness.app.debug"`、`level="E"`）
- **成功判定**: クラッシュなし、起動ログ存在、修正内容が反映
- **失敗判定**: クラッシュログ存在、起動ログなし

## 既知の環境制約（Phase 1〜3で確認済み）
1. **Shizuku**: not installed → `pm install -r`（特権経路）不可
2. **root**: 利用不可 → `pm install -r`（root経路）不可
3. **pm install -r**: SELinuxファイルコンテキスト制約によりapp-UIDから失敗（2回試行済み、繰り返し禁止）
4. **am start**: `SecurityException`（`package=com.android.shell does not belong to uid=10468`）でブロック。シェルから他アプリ起動不可。
5. **monkey**: 特権必要、利用不可
6. **UpdateIntents.installApk()**: Harnessアプリ内に実装済み。`Intent.ACTION_INSTALL_PACKAGE` でシステムパッケージインストーラーを開く。ただしHarnessアプリが起動していないと呼べない。
7. **インストール済みパッケージ**: `com.androidharness.app`（リリース版）のみ。`com.androidharness.app.debug` は未インストール。

## 失敗時の処理フロー
- SELinux拒否 → 同じコマンドを繰り返さない。代替経路を探すか、OS側制約として明示。
- SecurityException → 同じコマンドを繰り返さない。アプリ起動経路を探すか、OS側制約として明示。
- パッケージ未検出 → インストール未完了。工程4を再実行。
- versionCode不一致 → 間違ったAPKがインストールされている。アンインストール後、工程4からやり直し。

## 決定論的ルール
- 完了済み工程は再実行しない。
- 同じ失敗原因に対する無意味な再試行を禁止。
- モデルに毎回手順を再考させない。このワークフロー定義に従って実行。
- 例外や未確定事項だけをモデルの判断対象にする。

## 現在の状況
Phase 1〜3: 工程1〜3まで確認完了。工程4（インストール実行）で、Shizuku/rootなし・pm install SELinux拒否・am start SecurityExceptionにより、Harness自身でのインストール経路が見つからず未達。
Phase 4: 本ワークフロー定義を作成。状態管理ファイルを作成し、決定論的な実行構造を構築中。
