# 役割: 自己修正プロセス用の隔離検証環境を作成し、修正候補ファイルとテストコードをコピーして実行するシェルスクリプト（試作）
#
# 使い方:
#   ./test_env_setup.sh setup <コピー元ディレクトリ...>   # 隔離環境を作成してファイルをコピー
#   ./test_env_setup.sh run <テストコマンド...>           # 最新の隔離環境内でテストを実行
#   ./test_env_setup.sh list                              # 隔離環境の一覧を表示
#   ./test_env_setup.sh clean [すべて|古い]                # 隔離環境を削除（デフォルト: 古いもの）
#
# 安全原則:
#   - 検証環境は常にワークスペース内の .sandbox-work/test-env/ 以下に作成する。
#   - 作成後はテスト実行のカレントディレクトリを隔離環境に固定し、
#     元ファイル（ハーネス本体・self/ など）への書き込み行われない。
#   - TMPDIR は .harness-scratch/ に向け、/tmp への書き込みを避ける。
#
# 引数なしで実行すると使い方と自身チェック（dry-run）を表示する。

set -euo pipefail

# --- 設定 ---------------------------------------------------------------

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORKSPACE_ROOT="${TEST_ENV_WORKSPACE:-$SCRIPT_DIR}"
ENV_ROOT="$WORKSPACE_ROOT/.sandbox-work/test-env"
SCRATCH_DIR="$WORKSPACE_ROOT/.harness-scratch"
STAMP_NAME=".test-env-stamp"
# クリーニング対象（この時間より古い隔離環境を 'clean 古い' で削除）
MAX_AGE_HOURS="${TEST_ENV_MAX_AGE_HOURS:-24}"

mkdir -p "$ENV_ROOT" "$SCRATCH_DIR"

log() { printf '[test-env] %s\n' "$*"; }

# --- 内部関数 -----------------------------------------------------------

latest_env() {
  # 最新更新時刻の隔離環境ディレクトリを出力（存在しなければ空）
  local newest="" newest_ts=0 d ts
  for d in "$ENV_ROOT"/*/; do
    [ -d "$d" ] || continue
    ts=0
    if [ -f "$d$STAMP_NAME" ]; then
      ts="$(cat "$d$STAMP_NAME" 2>/dev/null || echo 0)"
    fi
    if [ "$ts" -ge "$newest_ts" ]; then
      newest_ts="$ts"
      newest="${d%/}"
    fi
  done
  printf '%s\n' "$newest"
}

copy_into_env() {
  # $1: 隔離環境パス、$2: コピー元。ディレクトリなら中身を、ファイルならファイルをコピー。
  local env_dir="$1" src="$2" base
  base="$(basename "$src")"
  if [ -d "$src" ]; then
    mkdir -p "$env_dir/$base"
    # .git / キャッシュ類はコピーしない（隔離環境を軽く保つ）
    (cd "$src" && tar --exclude='.git' --exclude='__pycache__' \
        --exclude='*.pyc' --exclude='.harness-scratch' -cf - .) \
      | (cd "$env_dir/$base" && tar -xf -)
  elif [ -f "$src" ]; then
    cp -p "$src" "$env_dir/$base"
  else
    log "警告: コピー元が存在しないためスキップ: $src"
    return 1
  fi
}

cmd_setup() {
  local sources=("$@")
  if [ "${#sources[@]}" -eq 0 ]; then
    # デフォルト: 自己修正関連とされるソース（self/ と tests/）をコピー
    sources=("$WORKSPACE_ROOT/self" "$WORKSPACE_ROOT/tests")
  fi

  local ts env_dir
  ts="$(date +%Y%m%d_%H%M%S)_$$"
  env_dir="$ENV_ROOT/env_$ts"
  mkdir -p "$env_dir"

  # 隔離環境内の実行設定: TMPDIR をscratchに向ける
  cat > "$env_dir/env.sh" <<EOF
# この隔離環境の実行設定（run コマンドが source する）
export TMPDIR="$SCRATCH_DIR"
export TEST_ENV_ISOLATED=1
export TEST_ENV_HOME="$env_dir"
# コピーされたモジュール（直下の各サブディレクトリを含む）から import できるよう検索経路に追加
export PYTHONPATH="$env_dir\${PYTHONPATH:+:\$PYTHONPATH}"
for _d in "\$TEST_ENV_HOME"/*/; do
  [ -d "\$_d" ] && export PYTHONPATH="\$PYTHONPATH:\${_d%/}"
done
unset _d
cd "$env_dir"
EOF

  local copied=0
  for src in "${sources[@]}"; do
    if copy_into_env "$env_dir" "$src"; then
      copied=$((copied + 1))
    fi
  done

  date +%s > "$env_dir/$STAMP_NAME"
  log "隔離検証環境を作成: $env_dir"
  log "コピー元 $copied/${#sources[@]} 件を取り込みました"
  printf '%s\n' "$env_dir"
}

cmd_run() {
  local cmd=("$@")
  local env_dir
  env_dir="$(latest_env)"
  if [ -z "$env_dir" ]; then
    log "エラー: 隔離環境がありません。先に 'setup' を実行してください。"
    exit 1
  fi

  # テスト実行が失敗してもセットアップ自体は成功扱い（退出コードは中継）
  if [ "${#cmd[@]}" -eq 0 ]; then
    cmd=(bash -c 'echo "[test-env] $TEST_ENV_ISOLATED=1 TMPDIR=$TMPDIR"; pwd')
  fi

  log "隔離環境で実行: ${cmd[*]}"
  # shellcheck disable=SC1091
  (
    set +e
    # shellcheck source=/dev/null
    . "$env_dir/env.sh"
    # 隔離環境外（ワークスペース直下など）への書き込みを避けるため、
    # 実行コマンドの作業ディレクトリを隔離内に固定したまま実行する
    "${cmd[@]}"
    rc=$?
    date +%s > "$env_dir/$STAMP_NAME"
    exit $rc
  )
}

cmd_list() {
  local d ts
  shopt -s nullglob
  for d in "$ENV_ROOT"/*/; do
    [ -d "$d" ] || continue
    d="${d%/}"
    ts="?"
    [ -f "$d/$STAMP_NAME" ] && ts="$(cat "$d/$STAMP_NAME")"
    printf '%s  (stamp=%s)\n' "$d" "$ts"
  done
  shopt -u nullglob
}

cmd_clean() {
  local mode="${1:-古い}"
  local now cutoff d ts
  now="$(date +%s)"
  cutoff=$((now - MAX_AGE_HOURS * 3600))
  shopt -s nullglob
  for d in "$ENV_ROOT"/*/; do
    [ -d "$d" ] || continue
    d="${d%/}"
    if [ "$mode" = "すべて" ]; then
      rm -rf "$d"
      log "削除: $d"
      continue
    fi
    ts=0
    [ -f "$d/$STAMP_NAME" ] && ts="$(cat "$d/$STAMP_NAME" 2>/dev/null || echo 0)"
    if [ "$ts" -lt "$cutoff" ]; then
      rm -rf "$d"
      log "削除（$MAX_AGE_HOURS 時間以上前）: $d"
    fi
  done
  shopt -u nullglob
}

usage() {
  cat <<'EOF'
test_env_setup.sh - 自己修正プロセス用の隔離検証環境（試作）

使い方:
  ./test_env_setup.sh setup [コピー元...]  隔離環境を作成してコピー（デフォルト: self/ tests/）
  ./test_env_setup.sh run <コマンド...>    最新の隔離環境内でコマンドを実行
  ./test_env_setup.sh list                 隔離環境の一覧
  ./test_env_setup.sh clean [すべて|古い]  隔離環境の削除（デフォルト: 24時間以上前のもの）

環境変数:
  TEST_ENV_WORKSPACE      ワークスペースのルート（デフォルト: スクリプトのあるディレクトリ）
  TEST_ENV_MAX_AGE_HOURS  'clean 古い' のしきい値時間（デフォルト: 24）
EOF
}

# --- メイン -------------------------------------------------------------

main() {
  local sub="${1:-}"
  shift || true
  case "$sub" in
    setup) cmd_setup "$@" ;;
    run)   cmd_run "$@" ;;
    list)  cmd_list ;;
    clean) cmd_clean "$@" ;;
    ""|--help|-h|help) usage ;;
    *)
      log "不明なサブコマンド: $sub"
      usage
      exit 2
      ;;
  esac
}

main "$@"
