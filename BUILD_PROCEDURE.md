# Android Harness ビルド・GitHub Actions 連携 正式手順書

本書は Android Harness アプリのビルドに関する作業を、以下の 12 工程に従って標準化・自動化するための手順書です。

Harness（エージェント）が機械的に参照・実行できる構成をとり、Phase 3 では手順外操作の拒否・パス照合・状態管理をプログラム上で実施します。

## 前提・固定値

| 項目 | 値 | 備考 |
|------|-----|------|
| リポジトリ絶対パス | `/storage/emulated/0/Android/data/com.androidharness.app/files/workspace` | `git rev-parse --show-toplevel` で確定 |
| 作業ブランチ | `main` | `git rev-parse --abbrev-ref HEAD` で確認 |
| リモート | `origin` | `git remote -v` で確認 |
| Gradle ラッパー | `./gradlew` | リポジトリルート直下 |
| ビルド対象タスク | `:app:testDebugUnitTest` → `:app:assembleDebug` | GitHub Actions ワークフローと同一 |
| デバッグ APK 生成先 | `app/build/outputs/apk/debug/app-debug.apk` | assembleDebug 出力 |
| Artifact アップロード先 | `dist/*`（nightly.yml） | `AndroidHarness-<YYYYMMDD-HHMM>-<shortSHA>-debug.apk` |
| Artifact 保持期間 | 30 日 | nightly.yml `retention-days: 30` |
| GitHub Actions ワークフロー | `.github/workflows/nightly.yml` | push to main / schedule / workflow_dispatch |
| 許可リスト（操作対象パス） | リポジトリルート直下のソース・設定ファイルのみ | 詳細は「許可リスト」節 |

## 12 工程一覧

| 工程 | 名称 | 開始条件 | 成功判定 |
|------|------|----------|----------|
| 1 | 作業対象リポジトリとブランチの特定 | 手順開始 | リポジトリ絶対パス・ブランチ・HEAD が確定し、リモート origin が存在する |
| 2 | 対象ファイル・対象パスの確認 | 工程 1 完了 | 対象ファイルの絶対パスと実在を確認し、相対パス基準を明確にする |
| 3 | 必要な修正の実施 | 工程 2 完了 | 対象ファイルのみが変更され、コンパイルエラーがない |
| 4 | 修正内容の検証 | 工程 3 完了 | 対象ファイルの構文・ロジックが期待通りである |
| 5 | Git 差分の確認 | 工程 4 完了 | `git diff --stat` で対象ファイルのみが変更済みであること |
| 6 | コミット | 工程 5 完了 | `git log -1` で HEAD が新規コミットに進み、差分がコミット済み |
| 7 | GitHub への Push | 工程 6 完了 | `git push origin main` が成功し、リモートが最新コミットを反映 |
| 8 | GitHub Actions ワークフローの実行確認 | 工程 7 完了 | `nightly.yml` が push によりトリガーされ、実行中または完了 |
| 9 | ワークフローの完了確認 | 工程 8 完了 | ワークフローが `success` で完了 |
| 10 | 成果物の取得・確認 | 工程 9 完了 | Artifact がダウンロード可能で、APK が存在する |
| 11 | 対象コミットと成果物の対応確認 | 工程 10 完了 | Artifact 名・スタンプに対象コミット SHA が含まれる |
| 12 | 完了報告 | 工程 11 完了 | 各工程の検証結果を提示 |

## 各工程の詳細

### 工程 1：作業対象リポジトリとブランチの特定

**開始条件**: 手順開始時。

**実行コマンド**:
```sh
cd /storage/emulated/0/Android/data/com.androidharness.app/files/workspace
git rev-parse --show-toplevel
git rev-parse --abbrev-ref HEAD
git rev-parse HEAD
git remote -v
git status --short --branch
git diff --name-only HEAD
git ls-files --others --exclude-standard
```

**許可される操作**: `git` によるリポジトリ状態確認のみ。ファイル作成・変更・削除は禁止。

**成功判定**:
- `git rev-parse --show-toplevel` が `/storage/emulated/0/Android/data/com.androidharness.app/files/workspace` を返す
- `git rev-parse --abbrev-ref HEAD` が `main` を返す
- `git remote -v` に `origin` が含まれる
- `git status` が実行可能
- 未コミット変更・未追跡ファイルが存在する場合、その旨を記録する（勝手に初期化・破棄しない）

**エラー時の停止条件**: 上記いずれかが失敗した場合、直ちに停止し、別のリポジトリへの切り替えは行わない。未コミット変更がある場合、勝手にコミットや破棄は行わず、状況を記録して停止する。

**再開条件**: リポジトリパスとブランチが再確認できた時点で再開。前回の工程状態が `.harness/build_state.json` に保存されている場合、その状態から安全に再開する。

---

### 工程 2：対象ファイル・対象パスの確認

**開始条件**: 工程 1 完了。

**実行対象**: 修正対象ファイルの絶対パスを事前に指定。リポジトリルートを基準とした相対パスと、絶対パスの両方を提示する。

**許可リスト（操作対象パス）**:
以下のパスのみを操作対象とする。それ以外のパスへのファイル作成・変更・削除は禁止。

- `app/src/main/java/com/androidharness/app/automation/ResumptionWorker.kt`
- `app/src/main/java/com/androidharness/app/agent/BuildProcedureGate.kt`
- `app/src/main/java/com/androidharness/app/tools/GitTools.kt`
- `app/src/main/java/com.androidharness/app/tools/Tool.kt`
- `app/src/main/java/com/androidharness/app/HarnessApp.kt`
- `app/src/test/java/com/androidharness/app/agent/PermissionRegressionTest.kt`
- `app/build.gradle.kts`
- `gradle.properties`
- `settings.gradle.kts`
- `.github/workflows/nightly.yml`
- `.github/workflows/pr-build.yml`
- `BUILD_PROCEDURE.md`（本手順書自体）
- `scripts/build_guard.sh`（Phase 3 で作成）

**実行チェック**:
```sh
REPO_ROOT="/storage/emulated/0/Android/data/com.androidharness.app/files/workspace"
TARGET="$REPO_ROOT/app/src/main/java/com/androidharness/app/automation/ResumptionWorker.kt"
test -f "$TARGET" && echo "EXISTS: $TARGET" || echo "MISSING: $TARGET"
realpath --relative-to="$REPO_ROOT" "$TARGET"
```

**成功判定**: 対象ファイルの絶対パスと実在が確認され、相対パス基準（リポジトリルート）が明確である。

**エラー時の停止条件**: 対象ファイルが存在しない、またはパスがリポジトリルート外の場合、直ちに停止。

---

### 工程 3：必要な修正の実施

**開始条件**: 工程 2 完了。

**許可される操作**: 許可リストに含まれるファイルの変更のみ。`git diff` で差分を確認可能。

**禁止操作**:
- 許可リスト外のファイル変更・作成・削除
- 依存関係の追加・変更
- 署名鍵の変更
- APK の手動インストール
- ビルド設定の本質的な変更（AGP バージョン、NDK バージョン等の不必要な変更）

**実行内容**:
- 対象ファイルの変更
- 変更理由の記録（なぜこの変更が必要か）
- 期待する動作の記録（修正によって何が解決するか）
- 既存機能への影響確認（他の機能を壊していないか）

**成功判定**: 対象ファイルが期待通りに変更され、コンパイルエラーがない。

**エラー時の停止条件**: 修正が意図と異なる場合、または許可リスト外の変更を検出したら直ちに停止。

---

### 工程 4：修正内容の検証

**開始条件**: 工程 3 完了。

**実行内容**:
- 対象ファイルの構文チェック（Kotlin ファイルの場合は `kotlinc` または Gradle コンパイルタスク）
- ロジックが期待通りであることの目視確認
- 修正理由と期待動作が達成されているかの確認
- 既存機能に影響を与えていないかの確認

**注意**: Harness 自身に Gradle ビルドを実行させない（制約 4）。ローカルでのコンパイルチェックは軽量な構文チェックに留め、CI 成功の代わりとしない。

**成功判定**: 対象ファイルの修正が意図通りであり、既存機能に影響を与えていない。

**エラー時の停止条件**: 修正が意図と異なる場合、または既存機能に影響が出た場合は直ちに停止。

---

### 工程 5：Git 差分の確認

**開始条件**: 工程 4 完了。

**実行コマンド**:
```sh
cd /storage/emulated/0/Android/data/com.androidharness.app/files/workspace
git diff --name-only HEAD          # ワークツリーの変更（ステージ済み・未ステージ済み）
git diff --cached --name-only     # ステージ済みの変更
git ls-files --others --exclude-standard  # 未追跡ファイル
git status --short
```

**成功判定**: `git diff --name-only HEAD`、`git diff --cached --name-only`、`git ls-files --others --exclude-standard` のいずれかに許可リスト外のファイルが含まれていない。

**エラー時の停止条件**: 許可リスト外のファイルが変更されている場合、直ちに停止しコミットしない。

---

### 工程 6：コミット

**開始条件**: 工程 5 完了。

**実行コマンド**:
```sh
cd /storage/emulated/0/Android/data/com.androidharness.app/files/workspace
git add <対象ファイルの相対パス>
git commit -m "fix: <変更内容の概要>"
git log --oneline -3
git status --short --branch
git diff --name-only HEAD~1 HEAD  # コミット対象ファイルの確認
```

**成功判定**: `git log -1` で HEAD が新規コミットに進み、`git status` で変更がない（クリーン）。コミット対象ファイルが期待通りである。

**エラー時の停止条件**: コミット後に未コミットの変更が残っている場合、またはコミット対象ファイルが意図と異なる場合、直ちに停止。

**禁止操作**: 対象ブランチ・対象コミット・変更差分を確認せずにコミットすること。

---

### 工程 7：GitHub への Push

**開始条件**: 工程 6 完了。

**実行コマンド**:
```sh
cd /storage/emulated/0/Android/data/com.androidharness.app/files/workspace
git fetch origin  # リモート最新状態を取得
git rev-parse HEAD          # ローカル HEAD
git rev-parse origin/main   # リモート HEAD
git push origin main
git rev-parse origin/main   # Push 後のリモート HEAD 確認
```

**成功判定**: `git push origin main` が成功し、`origin/main` が最新コミットを反映する。Push 後のリモート HEAD がコミットSHAと一致する。

**禁止操作**: `git push --force` などの履歴書き換え。ローカルとリモートの履歴が分岐している場合、勝手に Force Push や履歴書き換えを行わない。

---

### 工程 8：GitHub Actions ワークフローの実行確認

**開始条件**: 工程 7 完了。

**実行内容**:
- GitHub Actions の `nightly.yml` が push をトリガーしていることの確認
- ワークフロー実行 ID と実行 URL の記録
- 対象コミット SHA に対して既に成功済みのワークフローが存在する場合、重複起動しない

**成功判定**: `nightly.yml` がトリガーされ、実行中または完了。対象コミット SHA に対して対象のワークフロー実行が特定できる。

**エラー時の停止条件**: ワークフローがトリガーされない、または対象コミット SHA と実行されるワークフローの SHA が一致しない場合、直ちに停止する。

---

### 工程 9：ワークフローの完了確認

**開始条件**: 工程 8 完了。

**実行内容**:
- ワークフローのステータスが `success` になるまで待機（最大 60 分）
- 各ステップ（Checkout, JDK 21 セットアップ, Gradle セットアップ, NDK インストール, ユニットテスト, デバッグ APK ビルド, アーティファクトアップロード）が成功
- ワークフローの実行 ID、ステータス、結論、実行 URL の記録

**成功判定**: ワークフロー全体が `success` で完了。

**エラー時の停止条件**: ワークフローが `failure` または `cancelled` または `timeout` の場合、直ちに停止し、勝手な代替操作を実行しない。失敗時のエラー情報を状態ファイルに保存する。

---

### 工程 10：成果物の取得・確認

**開始条件**: 工程 9 完了。

**実行内容**:
- GitHub Actions の「Artifacts」から `dist/*` をダウンロード
- `AndroidHarness-<YYYYMMDD-HHMM>-<shortSHA>-debug.apk` が存在することの確認
- APK サイズが 0 バイトではないことの確認

**成功判定**: アーティファクトがダウンロード可能で、APK ファイルが存在し、サイズが 0 バイトではない。

---

### 工程 11：対象コミットと成果物の対応確認

**開始条件**: 工程 10 完了。

**実行内容**:
- アーティファクト名に含まれる `shortSHA` が、対象コミットの短い SHA と一致することの確認
- ワークフロー実行のコミット SHA が、プッシュしたコミット SHA と一致することの確認
- 可能であれば APK の SHA-256 ダイジェストを記録する

**成功判定**: 成果物が対象コミットから生成されたことを確認。

---

### 工程 12：完了報告

**開始条件**: 工程 11 完了。

**実行内容**:
- 各工程の完了可否の記録
- 対象コミット SHA の記録
- ワークフロー実行 ID・URL の記録
- アーティファクト名・ダウンロードパス・SHA-256 の記録
- 検証結果のサマリーの記録
- 次タスクへの移行

**成功判定**: 各工程の完了可否、対象コミット SHA、ワークフロー実行 ID、アーティファクト名、検証結果のサマリーが記録され、次タスクへ移行できる。

**エラー時の停止条件**: 各工程の完了が確認できない場合、次タスクへ移行せず停止する。

**再開条件**: コンテキスト中断後は、工程状態ファイル（`.harness/build_state.json`）を参照して安全に再開する。完了済み工程は重複実行しない。

## 許可リスト（操作対象パス）

以下のパスのみを操作対象とする。

```
app/src/main/java/com/androidharness/app/automation/ResumptionWorker.kt
app/src/main/java/com/androidharness/app/agent/BuildProcedureGate.kt
app/src/main/java/com/androidharness/app/tools/GitTools.kt
app/src/main/java/com/androidharness/app/tools/Tool.kt
app/src/main/java/com/androidharness/app/HarnessApp.kt
app/src/test/java/com/androidharness/app/agent/PermissionRegressionTest.kt
app/build.gradle.kts
gradle.properties
settings.gradle.kts
.github/workflows/nightly.yml
.github/workflows/pr-build.yml
BUILD_PROCEDURE.md
scripts/build_guard.sh
```

## 禁止操作

- 許可リスト外のファイルの作成・変更・削除
- Harness 自身による Gradle ビルドの実行（CI 成功の代わりとしない）
- APK の手動インストール
- 署名鍵の変更・診断
- `git push --force` による履歴書き換え
- ワークフロー失敗時の勝手な代替操作
- 対象ブランチ・コミット・差分確認なしのコミット・Push

## エラー時の対応

- どの工程でもエラーが発生した場合、直ちに停止し、エラー内容を記録する。
- 手順外の代替操作は追加しない。
- 不足する手順が判明した場合は、手順の改訂タスクとして記録し、勝手に補完しない。
- コンテキスト中断後は、工程状態ファイル（`.harness/build_state.json`）を参照して安全に再開する。

## 状態管理

作業状態は `.harness/build_state.json` に保存され、工程ごとに更新される。ファイル形式は以下の通り。

```json
{
  "repoRoot": "/storage/emulated/0/Android/data/com.androidharness.app/files/workspace",
  "branch": "main",
  "headSha": "...",
  "currentStage": 1,
  "stageStatus": {
    "1": "completed",
    "2": "pending",
    ...
  },
  "targetFiles": [],
  "commitSha": null,
  "workflowRunId": null,
  "artifactName": null,
  "createdAt": "...",
  "updatedAt": "..."
}
```

## 成果物の検証方法

1. GitHub Actions のアーティファクトページから `dist/*` をダウンロード
2. アーティファクト名 `AndroidHarness-<YYYYMMDD-HHMM>-<shortSHA>-debug.apk` の `<shortSHA>` が対象コミット SHA の先頭 7 文字と一致することを確認
3. APK ファイルが存在し、サイズが 0 ではないことを確認

---

改訂履歴:
- v1.0: 初版（Phase 2 設計）
- v1.1: Phase 4 検証により以下の改訂タスクを特定（未適用）
  - nightly.yml の push トリガーは `app/**` および `.github/workflows/nightly.yml` の変更に限定されるため、それ以外のファイルのみを変更したコミットではワークフローが起動しない。ワークフロー実行を確実に行うには、workflow_dispatch による手動起動を手順に追記するか、対象コミットに app/** への変更を含める必要がある。
  - この改訂は Phase 4 検証時点で判明した不足手順として記録。勝手に手順を補完せず、別の改訂タスクとして適用する。
