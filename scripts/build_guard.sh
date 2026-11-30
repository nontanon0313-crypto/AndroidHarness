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
  local changed
  changed="$(cd "$REPO_ROOT" && git diff --name-only HEAD 2>/dev/null || true)"
  if [[ -n "$changed" ]]; then
    while IFS= read -r f; do
      [[ -z "$f" ]] && continue
      if ! is_allowed "$f"; then
        die "許可リスト外のファイルが変更されています: ${f}"
      fi
    done <<< "$changed"
  fi
  info "Git 差分チェック OK: 変更ファイルは許可リスト内のみ。"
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
    *) usage; die "不明なコマンド: ${cmd}" ;;
  esac
}

main "$@"
