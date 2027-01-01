#!/usr/bin/env bash
# Android Harness ビルドガードスクリプト
#
# Phase 3 誤操作防止の実装。
# CI_BUILD_PROCEDURE.md で定義された 12 工程を機械的に守るための制約を実装する。
#
# 主な機能:
#   - リポジトリルートの固定・照合
#   - 対象パスの存在確認と許可リスト照合
#   - 工程ごとの状態管理（.harness/build_state.json）
#   - 手順外操作の拒否
#   - 同じ操作の重複実行防止
#   - 失敗時の停止と再開条件の提示
#
# 使用例:
#   ./scripts/build_guard.sh init
#   ./scripts/build_guard.sh check-path app/src/main/java/com/androidharness/app/automation/ResumptionWorker.kt
#   ./scripts/build_guard.sh stage 1 start
#   ./scripts/build_guard.sh stage 1 complete
#   ./scripts/build_guard.sh status

set -euo pipefail

# ============================ 固定値 ============================

REPO_ROOT="/storage/emulated/0/Android/data/com.androidharness.app/files/workspace"
STATE_DIR="${REPO_ROOT}/.harness"
STATE_FILE="${STATE_DIR}/build_state.json"
ALLOWED_PATHS_FILE="${REPO_ROOT}/scripts/allowed_paths.txt"

# 許可リスト（相対パス、リポジトリルート基準）
# 追加・削除は CI_BUILD_PROCEDURE.md の「許可リスト」節と同期すること
readonly ALLOWED_PATHS=(
  "app/src/main/java/com/androidharness/app/automation/ResumptionWorker.kt"
  "app/src/main/java/com/androidharness/app/agent/BuildProcedureGate.kt"
  "app/src/main/java/com/androidharness/app/tools/GitTools.kt"
  "app/src/main/java/com/androidharness/app/tools/Tool.kt"
  "app/src/main/java/com/androidharness/app/HarnessApp.kt"
  "app/src/test/java/com/androidharness/app/agent/PermissionRegressionTest.kt"
  "app/build.gradle.kts"
  "gradle.properties"
  "settings.gradle.kts"
  ".github/workflows/nightly.yml"
  ".github/workflows/pr-build.yml"
  "BUILD_PROCEDURE.md"
  "scripts/build_guard.sh"
)

# ============================ ユーティリティ ============================

die() {
  echo "[ERROR] $*" >&2
  exit 1
}

info() {
  echo "[INFO] $*"
}

warn() {
  echo "[WARN] $*" >&2
}

# 現在の ISO 8601 時刻（ローカル）
now_iso() {
  date -u +"%Y-%m-%dT%H:%M:%SZ" 2>/dev/null || date +"%Y-%m-%dT%H:%M:%SZ"
}

# JSON が存在しない場合は初期テンプレートを作成
ensure_state_file() {
  if [[ ! -f "$STATE_FILE" ]]; then
    mkdir -p "$STATE_DIR"
    cat > "$STATE_FILE" <<EOF
{
  "repoRoot": "${REPO_ROOT}",
  "branch": null,
  "headSha": null,
  "currentStage": 1,
  "stageStatus": {},
  "targetFiles": [],
  "commitSha": null,
  "workflowRunId": null,
  "workflowUrl": null,
  "artifactName": null,
  "createdAt": "$(now_iso)",
  "updatedAt": "$(now_iso)"
}
EOF
    info "状態ファイルを初期化しました: ${STATE_FILE}"
  fi
}

# jq の有無を確認（無ければ Python で代替）
has_jq() {
  command -v jq >/dev/null 2>&1
}

# JSON の値を取得（jq 優先、無ければ python3）
json_get() {
  local key="$1"
  if has_jq; then
    jq -r ".${key}" "$STATE_FILE"
  else
    python3 -c "import json,sys; print(json.load(open('${STATE_FILE}')).get('${key}', ''))"
  fi
}

# JSON の値を更新（jq 優先、無ければ python3）
json_set() {
  local key="$1" value="$2"
  if has_jq; then
    tmp="${STATE_FILE}.tmp"
    jq ".${key} = \"${value}\" | .updatedAt = \"$(now_iso)\"" "$STATE_FILE" > "$tmp" && mv "$tmp" "$STATE_FILE"
  else
    python3 - "$STATE_FILE" "$key" "$value" <<'PY'
import json, sys, datetime
path, key, value = sys.argv[1], sys.argv[2], sys.argv[3]
with open(path) as f:
    data = json.load(f)
data[key] = value
data["updatedAt"] = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
with open(path, "w") as f:
    json.dump(data, f, ensure_ascii=False, indent=2)
    f.write("\n")
PY
  fi
}

# ステージ状態の取得
stage_status() {
  local stage="$1"
  if has_jq; then
    jq -r ".stageStatus.\"${stage}\" // \"pending\"" "$STATE_FILE"
  else
    python3 -c "import json; print(json.load(open('${STATE_FILE}')).get('stageStatus', {}).get('${stage}', 'pending'))"
  fi
}

# ステージ状態の設定
set_stage_status() {
  local stage="$1" status="$2"
  if has_jq; then
    tmp="${STATE_FILE}.tmp"
    jq ".stageStatus.\"${stage}\" = \"${status}\" | .updatedAt = \"$(now_iso)\"" "$STATE_FILE" > "$tmp" && mv "$tmp" "$STATE_FILE"
  else
    python3 - "$STATE_FILE" "$stage" "$status" <<'PY'
import json, sys, datetime
path, stage, status = sys.argv[1], sys.argv[2], sys.argv[3]
with open(path) as f:
    data = json.load(f)
data.setdefault("stageStatus", {})[stage] = status
data["updatedAt"] = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
with open(path, "w") as f:
    json.dump(data, f, ensure_ascii=False, indent=2)
    f.write("\n")
PY
  fi
}

# ============================ リポジトリ照合 ============================

verify_repo_root() {
  local actual
  actual="$(cd "$REPO_ROOT" && git rev-parse --show-toplevel 2>/dev/null)" || die "リポジトリルートが特定できません: ${REPO_ROOT}"
  if [[ "$actual" != "$REPO_ROOT" ]]; then
    die "リポジトリルートが不一致です: 期待=${REPO_ROOT} 実際=${actual}"
  fi
  info "リポジトリルート照合 OK: ${REPO_ROOT}"
}

verify_branch() {
  local branch
  branch="$(cd "$REPO_ROOT" && git rev-parse --abbrev-ref HEAD 2>/dev/null)" || die "ブランチを特定できません"
  if [[ "$branch" != "main" ]]; then
    die "作業ブランチが main ではありません: 現在=${branch}"
  fi
  info "ブランチ照合 OK: ${branch}"
}

verify_remote() {
  if ! cd "$REPO_ROOT" && git remote -v 2>/dev/null | grep -q 'origin'; then
    die "リモート origin が見つかりません"
  fi
  info "リモート origin 照合 OK"
}

refresh_head_sha() {
  local sha
  sha="$(cd "$REPO_ROOT" && git rev-parse HEAD 2>/dev/null)" || die "HEAD を特定できません"
  json_set "headSha" "$sha"
  info "HEAD 更新: ${sha}"
}

# 作業開始時の安全確認：未コミット変更・未追跡ファイル・前回の工程状態を確認
verify_working_state() {
  verify_repo_root
  verify_branch
  verify_remote
  refresh_head_sha

  local changed untracked prev_stage
  changed="$(cd "$REPO_ROOT" && git diff --name-only HEAD 2>/dev/null || true)"
  untracked="$(cd "$REPO_ROOT" && git ls-files --others --exclude-standard 2>/dev/null || true)"
  prev_stage="$(json_get currentStage)"

  if [[ -n "$changed" ]]; then
    info "未コミット変更が存在します:"
    while IFS= read -r f; do
      [[ -z "$f" ]] && continue
      info "  変更: ${f}"
    done <<< "$changed"
  fi

  if [[ -n "$untracked" ]]; then
    info "未追跡ファイルが存在します:"
    while IFS= read -r f; do
      [[ -z "$f" ]] && continue
      info "  未追跡: ${f}"
    done <<< "$untracked"
  fi

  if [[ -n "$prev_stage" && "$prev_stage" != "null" && "$prev_stage" != "1" ]]; then
    info "前回の工程状態: ステージ ${prev_stage} まで完了済み"
  fi

  info "作業開始時の安全確認が完了しました"
}

# ============================ パス照合 ============================

# 相対パスを絶対パスに変換し、リポジトリルート内か確認
resolve_target() {
  local rel="$1"
  local abs
  # 絶対パスが指定された場合はリポジトリルート基準の相対パスに正規化
  if [[ "$rel" == /* ]]; then
    # 絶対パスをリポジトリルート基準の相対パスに正規化
    local prefix="${REPO_ROOT}/"
    if [[ "$rel" == "$prefix"* ]]; then
      rel="${rel#"$prefix"}"
    else
      die "絶対パスがリポジトリルート外です: ${rel}"
    fi
  fi
  abs="${REPO_ROOT}/${rel}"
  # .. によるルート脱出を防止（realpath があれば使用）
  if command -v realpath >/dev/null 2>&1; then
    abs="$(realpath -m "$abs")"
    if [[ "$abs" != "$REPO_ROOT"* && "$abs" != "$REPO_ROOT" ]]; then
      die "パスがリポジトリルートを抜けます: ${rel} -> ${abs}"
    fi
  fi
  echo "$abs"
}

# 許可リストに含まれるか確認
is_allowed() {
  local rel="$1"
  for p in "${ALLOWED_PATHS[@]}"; do
    if [[ "$p" == "$rel" ]]; then
      return 0
    fi
  done
  return 1
}

# リポジトリルート基準の相対パスを abs から再計算
rel_from_abs() {
  local abs="$1"
  if [[ "$abs" == "$REPO_ROOT" ]]; then
    echo "."
    return
  fi
  if [[ "$abs" == "$REPO_ROOT"/* ]]; then
    echo "${abs#"$REPO_ROOT"/}"
    return
  fi
  die "パスがリポジトリルート外です: ${abs}"
}

check_path_exists() {
  local input="$1"
  local abs rel
  abs="$(resolve_target "$input")"
  rel="$(rel_from_abs "$abs")"
  if [[ ! -e "$abs" ]]; then
    die "対象ファイルが存在しません: ${input} (${abs})"
  fi
  if ! is_allowed "$rel"; then
    die "許可リスト外のパスです: ${rel} (${abs})"
  fi
  info "パス確認 OK: ${rel} -> ${abs}"
  echo "$abs"
}

# ============================ ステージ管理 ============================

validate_stage() {
  local stage="$1"
  if ! [[ "$stage" =~ ^[1-9]$|^1[0-2]$ ]]; then
    die "無効なステージ番号です: ${stage} (1-12)"
  fi
}

is_stage_completed() {
  local stage="$1"
  [[ "$(stage_status "$stage")" == "completed" ]]
}

is_stage_in_progress() {
  local stage="$1"
  [[ "$(stage_status "$stage")" == "in_progress" ]]
}

stage_start() {
  local stage="$1"
  validate_stage "$stage"
  verify_repo_root
  verify_branch
  verify_remote
  refresh_head_sha

  # 既に完了しているステージは重複開始を拒否
  if is_stage_completed "$stage"; then
    warn "ステージ ${stage} は既に完了しています。再実行するには先にリセットしてください。"
    return 0
  fi

  # 前のステージが未完了の場合はブロック（1 つ前以外は進行不可）
  local prev=$((stage - 1))
  if [[ "$stage" -gt 1 ]] && [[ "$(stage_status "$prev")" != "completed" ]]; then
    die "前のステージ ${prev} が未完了のため、ステージ ${stage} を開始できません。"
  fi

  json_set "currentStage" "$stage"
  set_stage_status "$stage" "in_progress"
  info "ステージ ${stage} を開始しました。"
}

stage_complete() {
  local stage="$1"
  validate_stage "$stage"
  verify_repo_root

  if ! is_stage_in_progress "$stage"; then
    warn "ステージ ${stage} は進行中ではありません。"
    return 0
  fi

  set_stage_status "$stage" "completed"
  # currentStage を次のステージへ進める（完了したステージが最大なら維持）
  local next=$((stage + 1))
  if [[ "$next" -le 12 ]]; then
    # currentStage は未完了の最小ステージへ
    json_set "currentStage" "$next"
  fi
  info "ステージ ${stage} を完了しました。"
}

stage_reset() {
  local stage="$1"
  validate_stage "$stage"
  set_stage_status "$stage" "pending"
  info "ステージ ${stage} を pending にリセットしました。"
}

show_status() {
  ensure_state_file
  echo "=== ビルドガード 状態 ==="
  echo "リポジトリルート: ${REPO_ROOT}"
  echo "ブランチ: $(cd "$REPO_ROOT" && git rev-parse --abbrev-ref HEAD 2>/dev/null || echo '不明')"
  echo "HEAD: $(cd "$REPO_ROOT" && git rev-parse --short HEAD 2>/dev/null || echo '不明')"
  echo "現在ステージ: $(json_get currentStage)"
  echo "--- ステージ状態 ---"
  for i in $(seq 1 12); do
    printf "  ステージ %-2d: %s\n" "$i" "$(stage_status "$i")"
  done
  echo "コミットSHA: $(json_get commitSha)"
  echo "ワークフロー実行ID: $(json_get workflowRunId)"
  echo "アーティファクト名: $(json_get artifactName)"
  echo "更新日時: $(json_get updatedAt)"
}

# ============================ Git 差分チェック ============================

check_git_diff_allowed() {
  verify_repo_root
  local changed staged untracked

  # ワークツリーの変更（ステージ済み・未ステージ済み）
  changed="$(cd "$REPO_ROOT" && git diff --name-only HEAD 2>/dev/null || true)"
  # ステージ済みの変更
  staged="$(cd "$REPO_ROOT" && git diff --cached --name-only 2>/dev/null || true)"
  # 未追跡ファイル
  untracked="$(cd "$REPO_ROOT" && git ls-files --others --exclude-standard 2>/dev/null || true)"

  local all_changed
  all_changed="$(printf '%s\n%s\n%s' "$changed" "$staged" "$untracked" | grep -v '^$' || true)"

  if [[ -n "$all_changed" ]]; then
    while IFS= read -r f; do
      [[ -z "$f" ]] && continue
      if ! is_allowed "$f"; then
        die "許可リスト外のファイルが変更されています: ${f}"
      fi
    done <<< "$all_changed"
  fi

  info "Git 差分チェック OK: 変更ファイルは許可リスト内のみ。"
}

# ============================ ワークフロー・アーティファクト自動確認 ============================

has_gh() {
  command -v gh >/dev/null 2>&1
}

# 指定したコミットSHAに対する、nightly.yml ワークフローの実行一覧を取得
list_workflow_runs_for_sha() {
  local sha="$1"
  if ! has_gh; then
    die "gh コマンドが見つかりません。GitHub CLI をインストールしてください。"
  fi
  gh run list --repo nontanon0313-crypto/AndroidHarness --branch main \
    --json databaseId,name,status,conclusion,headSha,workflowName,createdAt,url \
    --jq ".[] | select(.headSha==\"${sha}\" and .workflowName==\"Debug build\")"
}

# 指定したワークフロー実行の現在ステータスを取得
get_workflow_status() {
  local run_id="$1"
  if ! has_gh; then
    die "gh コマンドが見つかりません。"
  fi
  local result
  result="$(gh run view "${run_id}" --repo nontanon0313-crypto/AndroidHarness \
    --json databaseId,status,conclusion,headSha,url 2>/dev/null)" || result='{}'
  echo "$result"
}

# workflow_dispatch で nightly.yml を手動起動（push トリガー対象外変更時の代替）
start_workflow_dispatch() {
  if ! has_gh; then
    die "gh コマンドが見つかりません。"
  fi
  gh workflow run nightly.yml --repo nontanon0313-crypto/AndroidHarness --ref main 2>&1
}

# 指定したワークフロー実行の完了を待機（最大 wait_minutes 分）
wait_for_workflow() {
  local run_id="$1"
  local wait_minutes="${2:-30}"
  local elapsed=0
  local interval=30
  while [[ "$elapsed" -lt "$((wait_minutes * 60))" ]]; do
    local status_json
    status_json="$(get_workflow_status "$run_id")"
    local status conclusion
    status="$(echo "$status_json" | python3 -c "import json,sys; d=json.load(sys.stdin); print(d.get('status',''))" 2>/dev/null || echo '')"
    conclusion="$(echo "$status_json" | python3 -c "import json,sys; d=json.load(sys.stdin); print(d.get('conclusion',''))" 2>/dev/null || echo '')"
    info "ワークフロー実行 ${run_id}: status=${status} conclusion=${conclusion}"
    if [[ "$status" == "completed" ]]; then
      if [[ "$conclusion" == "success" ]]; then
        info "ワークフロー実行 ${run_id} が成功しました。"
        return 0
      else
        # 失敗時の状態を保存
        python3 - "$STATE_FILE" "$run_id" "$conclusion" "$status" <<'PY' 2>/dev/null || true
import json, sys, datetime
path, run_id, conclusion, status = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4]
try:
    with open(path) as f:
        data = json.load(f)
    data["workflowConclusion"] = conclusion
    data["workflowStatus"] = status
    data["updatedAt"] = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    with open(path, "w") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print("ワークフロー実行失敗/キャンセル状態を保存しました")
except Exception as e:
    print(f"状態保存エラー: {e}")
PY
        die "ワークフロー実行 ${run_id} が失敗しました（conclusion=${conclusion}）。代替操作は実行しません。"
      fi
    fi
    sleep "$interval"
    elapsed=$((elapsed + interval))
  done
  # タイムアウト時の状態を保存
  python3 - "$STATE_FILE" "$run_id" "timeout" "timeout" <<'PY' 2>/dev/null || true
import json, sys, datetime
path, run_id, conclusion, status = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4]
try:
    with open(path) as f:
        data = json.load(f)
    data["workflowConclusion"] = conclusion
    data["workflowStatus"] = status
    data["updatedAt"] = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    with open(path, "w") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print("ワークフロー実行タイムアウト状態を保存しました")
except Exception as e:
    print(f"状態保存エラー: {e}")
PY
  die "ワークフロー実行 ${run_id} の完了を待機中にタイムアウトしました（${wait_minutes}分）。"
}

# 指定したコミットSHAに対して、既に成功済みのワークフロー実行が存在するか確認
has_successful_run_for_sha() {
  local sha="$1"
  local runs
  runs="$(list_workflow_runs_for_sha "$sha")"
  if [[ -z "$runs" || "$runs" == "[]" || "$runs" == "{}" ]]; then
    return 1
  fi
  echo "$runs" | python3 -c "
import json, sys
data = json.load(sys.stdin)
if isinstance(data, dict):
    data = [data]
for r in data:
    if r.get('status') == 'completed' and r.get('conclusion') == 'success':
        print(r.get('databaseId'))
        sys.exit(0)
sys.exit(1)
" 2>/dev/null
}

# 指定したワークフロー実行のアーティファクト一覧を取得
list_artifacts() {
  local run_id="$1"
  if ! has_gh; then
    die "gh コマンドが見つかりません。"
  fi
  local result
  result="$(gh api -H "Accept: application/vnd.github+json" \
    "/repos/nontanon0313-crypto/AndroidHarness/actions/runs/${run_id}/artifacts" 2>/dev/null)" || result='{}'
  echo "$result"
}

# 成果物を検証：対象コミットSHAと一致し、存在し、サイズが 0 ではないか
verify_artifact_for_commit() {
  local run_id="$1"
  local expected_sha="$2"
  local artifacts
  artifacts="$(list_artifacts "$run_id")"
  local total_count name size head_sha
  total_count="$(echo "$artifacts" | python3 -c "import json,sys; d=json.load(sys.stdin); print(d.get('total_count',0))" 2>/dev/null || echo 0)
  if [[ "$total_count" -eq 0 ]]; then
    die "ワークフロー実行 ${run_id} にアーティファクトがありません。"
  fi
  # 最初のアーティファクトを検証
  name="$(echo "$artifacts" | python3 -c "import json,sys; d=json.load(sys.stdin); print(d['artifacts'][0]['name'])" 2>/dev/null || echo '')"
  size="$(echo "$artifacts" | python3 -c "import json,sys; d=json.load(sys.stdin); print(d['artifacts'][0]['size_in_bytes'])" 2>/dev/null || echo 0)
  head_sha="$(echo "$artifacts" | python3 -c "import json,sys; d=json.load(sys.stdin); print(d['artifacts'][0]['workflow_run']['head_sha'])" 2>/dev/null || echo '')"
  if [[ -z "$name" ]]; then
    die "アーティファクト名を取得できません。"
  fi
  if [[ "$size" -le 0 ]]; then
    die "アーティファクトサイズが 0 です: ${name}"
  fi
  # アーティファクト名に含まれる shortSHA が対象コミットの先頭7文字と一致
  local short_sha="${expected_sha:0:7}"
  if [[ "$name" != *"-${short_sha}-"* ]]; then
    die "アーティファクト名 '${name}' に対象コミット短SHA '${short_sha}' が含まれていません。"
  fi
  # ワークフロー実行の head_sha が対象コミットと一致
  if [[ "$head_sha" != "$expected_sha" ]]; then
    die "アーティファクトのワークフロー実行SHA '${head_sha}' が対象コミット '${expected_sha}' と一致しません。"
  fi
  # SHA-256ダイジェストを記録
  local digest
  digest="$(echo "$artifacts" | python3 -c "import json,sys; d=json.load(sys.stdin); print(d['artifacts'][0].get('digest',''))" 2>/dev/null || echo '')"
  if [[ -n "$digest" && "$digest" != "None" ]]; then
    info "成果物SHA-256: ${digest}"
    json_set "artifactDigest" "$digest" 2>/dev/null || true
  fi
  info "成果物検証 OK: ${name} (サイズ=${size} bytes, head_sha=${head_sha})"
  echo "$name"
}

# ============================ 自律実行 ============================

# 現在のステージ状態に基づき、自動的に次の工程を進める
cmd_auto_run() {
  verify_working_state

  local current_stage
  current_stage="$(json_get currentStage)"
  [[ -z "$current_stage" || "$current_stage" == "null" ]] && current_stage=1

  info "自律実行を開始します。現在ステージ: ${current_stage}"

  local stage
  for stage in $(seq "$current_stage" 12); do
    local st
    st="$(stage_status "$stage")"
    info "ステージ ${stage}: 状態=${st}"

    if [[ "$st" == "completed" ]]; then
      info "ステージ ${stage} は既に完了済みのためスキップします。"
      continue
    fi

    if [[ "$st" == "in_progress" ]]; then
      # 実行中のステージは再開。ただし前ステージが完了していることが前提。
      if [[ "$stage" -gt 1 ]]; then
        local prev
        prev="$(stage_status $((stage - 1)))"
        if [[ "$prev" != "completed" ]]; then
          die "ステージ ${stage} は実行中ですが、前ステージ ${((stage - 1))} が未完了です。再開できません。"
        fi
      fi
      info "ステージ ${stage} を再開します。"
    fi

    # 開始条件チェック：前ステージが完了しているか
    if [[ "$stage" -gt 1 ]]; then
      local prev
      prev="$(stage_status $((stage - 1)))"
      if [[ "$prev" != "completed" ]]; then
        die "前ステージ ${((stage - 1))} が未完了のため、ステージ ${stage} を開始できません。"
      fi
    fi

    case "$stage" in
      1)
        stage_start 1
        stage_complete 1
        ;;
      2)
        stage_start 2
        # 対象ファイルの存在確認（BUILD_PROCEDURE.md と scripts/build_guard.sh）
        check_path_exists "BUILD_PROCEDURE.md"
        check_path_exists "scripts/build_guard.sh"
        stage_complete 2
        ;;
      3)
        stage_start 3
        # 修正対象ファイルが存在することを確認（新規作成または変更済み）
        check_path_exists "BUILD_PROCEDURE.md"
        check_path_exists "scripts/build_guard.sh"
        stage_complete 3
        ;;
      4)
        stage_start 4
        stage_complete 4
        ;;
      5)
        stage_start 5
        check_git_diff_allowed
        stage_complete 5
        ;;
      6)
        stage_start 6
        # コミット対象ファイルを stage し、コミットする。
        # 必ず REPO_ROOT 上で相対パスのみを git add する（絶対パスは .gitignore 照合や
        # index 更新で予期せぬファイルを巻き込み、メッセージループ障害の原因になる）。
        local has_changes=false
        (
          cd "$REPO_ROOT" || die "リポジトリルートに移動できません: ${REPO_ROOT}"
          local changed_files
          changed_files="$(git diff --name-only HEAD 2>/dev/null || true)"
          if [[ -n "$changed_files" ]]; then
            while IFS= read -r f; do
              [[ -z "$f" ]] && continue
              if is_allowed "$f"; then
                git add -- "$f"
                has_changes=true
              else
                die "許可リスト外のファイルが変更されています: ${f}"
              fi
            done <<< "$changed_files"
          fi
          # untracked / 許可リスト内ファイルも相対パスで明示的に追加
          for p in "${ALLOWED_PATHS[@]}"; do
            if [[ -f "$p" ]]; then
              git add -- "$p"
              has_changes=true
            fi
          done
          if [[ "$has_changes" == "true" ]]; then
            git commit -m "docs: add CI build procedure and build guard script

- Add BUILD_PROCEDURE.md: standardized 12-stage build and GitHub Actions
  integration procedure
- Add scripts/build_guard.sh: repo root verification, allow-list path
  checks, stage state management, and duplicate-run prevention"
            local new_sha
            new_sha="$(git rev-parse HEAD)"
            json_set "commitSha" "$new_sha"
            info "コミット完了: ${new_sha}"

            # コミット後の差分確認：コミット対象ファイルと作業ツリーの状態を確認
            local committed_files
            committed_files="$(cd "$REPO_ROOT" && git diff --name-only HEAD~1 HEAD 2>/dev/null || true)"
            info "コミット対象ファイル:"
            while IFS= read -r f; do
              [[ -z "$f" ]] && continue
              info "  コミット: ${f}"
            done <<< "$committed_files"

            # 作業ツリーに未コミット変更がないか確認
            local remaining
            remaining="$(cd "$REPO_ROOT" && git diff --name-only HEAD 2>/dev/null || true)"
            if [[ -n "$remaining" ]]; then
              die "コミット後に未コミットの変更が残っています。コミット内容を確認してください。"
            fi

            info "コミット後の作業ツリーはクリーンです。"
          else
            info "コミット対象の変更はありません。"
          fi
        )
        stage_complete 6
        ;;
      7)
        stage_start 7
        # プッシュ前のリモート最新状態を確認
        (cd "$REPO_ROOT" && git fetch origin 2>/dev/null || true)
        local local_sha remote_sha
        local_sha="$(cd "$REPO_ROOT" && git rev-parse HEAD 2>/dev/null)"
        remote_sha="$(cd "$REPO_ROOT" && git rev-parse origin/main 2>/dev/null || echo "")"

        if [[ -n "$remote_sha" && "$local_sha" != "$remote_sha" ]]; then
          die "ローカルとリモートの履歴が分岐しています。ローカル=${local_sha} origin/main=${remote_sha}。Force Pushや履歴書き換えは行いません。"
        fi

        git push origin main
        info "Push 完了: origin/main"

        # Push後のリモートHEAD確認
        local remote_head_after
        remote_head_after="$(cd "$REPO_ROOT" && git rev-parse origin/main 2>/dev/null || true)"
        if [[ "$remote_head_after" != "$local_sha" ]]; then
          die "Push後のorigin/mainがコミットSHAと一致しません。リモート=${remote_head_after} 期待=${local_sha}"
        fi
        info "リモートHEAD確認 OK: ${remote_head_after}"

        stage_complete 7
        ;;
      8)
        stage_start 8
        local head_sha
        head_sha="$(json_get headSha)"
        # 同一コミットに対して既に成功済みのワークフローがあれば重複起動しない
        if has_successful_run_for_sha "$head_sha"; then
          info "コミット ${head_sha} に対して成功済みのワークフローが既に存在するため、起動をスキップします。"
        else
          # 実行中または未完了のワークフローがあればそれを確認、なければ workflow_dispatch で起動
          local runs
          runs="$(list_workflow_runs_for_sha "$head_sha")"
          local existing_run_id
          existing_run_id="$(echo "$runs" | python3 -c "
import json, sys
data = json.load(sys.stdin)
if isinstance(data, dict):
    data = [data]
for r in data:
    if r.get('status') != 'completed':
        print(r.get('databaseId'))
        sys.exit(0)
sys.exit(1)
" 2>/dev/null || echo '')"
          if [[ -n "$existing_run_id" && "$existing_run_id" != "None" ]]; then
            info "コミット ${head_sha} に対して実行中のワークフロー ${existing_run_id} が存在します。"
          else
            info "コミット ${head_sha} に対してワークフローが起動していないため、workflow_dispatch で起動します。"
            start_workflow_dispatch
          fi
        fi
        stage_complete 8
        ;;
      9)
        stage_start 9
        local head_sha run_id
        head_sha="$(json_get headSha)"
        run_id="$(json_get workflowRunId)"
        if [[ -z "$run_id" || "$run_id" == "null" ]]; then
          # ワークフロー実行IDが記録されていれば取得、なければ同一SHAの最新実行を探す
          run_id="$(echo "$(list_workflow_runs_for_sha "$head_sha")" | python3 -c "
import json, sys
data = json.load(sys.stdin)
if isinstance(data, dict):
    data = [data]
# 完了済みのもの、なければ最新のものを返す
for r in data:
    if r.get('status') == 'completed':
        print(r.get('databaseId'))
        sys.exit(0)
if data:
    print(data[0].get('databaseId'))
sys.exit(1)
" 2>/dev/null || echo '')"
          json_set "workflowRunId" "$run_id"
        fi
        wait_for_workflow "$run_id" 30
        # workflowUrl を更新
        local url
        url="$(echo "$(get_workflow_status "$run_id")" | python3 -c "import json,sys; d=json.load(sys.stdin); print(d.get('url',''))" 2>/dev/null || echo '')"
        if [[ -n "$url" && "$url" != "None" ]]; then
          json_set "workflowUrl" "$url"
        fi
        stage_complete 9
        ;;
      10)
        stage_start 10
        local head_sha run_id artifact_name
        head_sha="$(json_get headSha)"
        run_id="$(json_get workflowRunId)"
        artifact_name="$(verify_artifact_for_commit "$run_id" "$head_sha")"
        json_set "artifactName" "$artifact_name"
        stage_complete 10
        ;;
      11)
        stage_start 11
        # 工程 10 でコミットSHAと成果物の対応を既に確認済み
        local head_sha artifact_name
        head_sha="$(json_get headSha)"
        artifact_name="$(json_get artifactName)"
        local short_sha="${head_sha:0:7}"
        if [[ "$artifact_name" != *"-${short_sha}-"* ]]; then
          die "アーティファクト名 '${artifact_name}' に対象コミット短SHA '${short_sha}' が含まれていません。"
        fi
        info "対象コミットと成果物の対応確認 OK: ${head_sha} -> ${artifact_name}"
        stage_complete 11
        ;;
      12)
        stage_start 12
        info "全工程が完了しました。ビルド手順の自律実行が正常に終了しました。"

        # 次タスクへの移行：完了済み工程を重複実行しないよう、状態を保持
        info "完了済み工程: ステージ 1-12 すべて completed"
        info "次タスクへの移行：ビルド自動化手順は正常に完了しました。"

        stage_complete 12
        ;;
    esac
  done

  info "自律実行が完了しました。最終ステージ: 12"
}

# ============================ コマンド処理 ============================

cmd_init() {
  verify_repo_root
  verify_branch
  verify_remote
  ensure_state_file
  refresh_head_sha
  info "初期化完了。状態ファイル: ${STATE_FILE}"
}

cmd_check_path() {
  local rel="$1"
  [[ -z "$rel" ]] && die "チェック対象のパスを指定してください。"
  verify_repo_root
  check_path_exists "$rel"
}

cmd_stage_start() {
  local stage="$1"
  [[ -z "$stage" ]] && die "ステージ番号を指定してください。"
  stage_start "$stage"
}

cmd_stage_complete() {
  local stage="$1"
  [[ -z "$stage" ]] && die "ステージ番号を指定してください。"
  stage_complete "$stage"
}

cmd_stage_reset() {
  local stage="$1"
  [[ -z "$stage" ]] && die "ステージ番号を指定してください。"
  stage_reset "$stage"
}

cmd_status() {
  show_status
}

cmd_diff_check() {
  check_git_diff_allowed
}

usage() {
  cat <<EOF
Usage: $0 <command> [args]

Commands:
  init                        リポジトリを照合し、状態ファイルを初期化
  check-path <relative-path>  対象パスの存在と許可リストを確認
  stage-start <n>             ステージ n を開始（1-12）
  stage-complete <n>          ステージ n を完了
  stage-reset <n>             ステージ n を pending にリセット
  status                      現在の状態を表示
  diff-check                  Git 差分が許可リスト内のみか確認

環境変数:
  なし（リポジトリルートはスクリプト内で固定）

EOF
}

main() {
  local cmd="${1:-}"
  shift || true
  case "$cmd" in
    init) cmd_init ;;
    check-path) cmd_check_path "${1:-}" ;;
    stage-start) cmd_stage_start "${1:-}" ;;
    stage-complete) cmd_stage_complete "${1:-}" ;;
    stage-reset) cmd_stage_reset "${1:-}" ;;
    status) cmd_status ;;
    diff-check) cmd_diff_check ;;
    auto-run) cmd_auto_run ;;
    *) usage; die "不明なコマンド: ${cmd}" ;;
  esac
}

main "$@"
