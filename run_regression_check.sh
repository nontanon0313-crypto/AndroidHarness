#!/usr/bin/env bash
# run_regression_check.sh: 修正前後のテスト結果記録を比べ、回帰（以前は動いていた機能が動かなくなること）を検出するスクリプト（完了時に regression_checked を出力）
#
# 使い方:
#   bash run_regression_check.sh                       # 検出ロジックの動作確認（自己テスト＋回帰検出デモ）
#   bash run_regression_check.sh BEFORE.txt AFTER.txt  # 実データで比較。回帰があればレポートして exit 1
#
# 比較対象の記録形式（1 行 1 項目、空行と # コメント行は無視）:
#   test_name: PASS / test_name FAIL / test_name PASSED [ 50%] / test_name ... ok
set -u

ROOT="$(cd "$(dirname "$0")" && pwd)"
SCRATCH="$ROOT/.harness-scratch"
TOOL="$ROOT/self/regression_compare.py"
mkdir -p "$SCRATCH"
CORE="$SCRATCH/regress_core.py"

fail() {
  echo "FAIL: $*" >&2
  exit 1
}

command -v python3 >/dev/null 2>&1 || fail "python3 が見つかりません"

# ---------------------------------------------------------------------------
# 組み込みの回帰比較コア（self/regression_compare.py が無い環境向けに常時同梱）
# ---------------------------------------------------------------------------
cat >"$CORE" <<'PYEOF'
#!/usr/bin/env python3
# regress_core: 修正前後のテスト結果記録を比べ、回帰・新規失敗・修正済み項目を報告する（run_regression_check.sh から組み込みで利用）
import sys

PASS_WORDS = {"PASS", "PASSED", "OK", "SUCCESS", "GREEN"}
FAIL_WORDS = {"FAIL", "FAILED", "ERROR", "ERRORED", "RED"}
SKIP_WORDS = {"SKIP", "SKIPPED", "XFAIL"}


def normalize_status(token):
    """状態トークンを pass/fail/skip に正規化する。該当しなければ None。"""
    t = token.strip().upper().rstrip(".")
    if t in PASS_WORDS:
        return "pass"
    if t in FAIL_WORDS:
        return "fail"
    if t in SKIP_WORDS:
        return "skip"
    return None


def parse_line(line):
    """1 行を (項目名, 状態) にパースする。パースできなければ None。"""
    text = line.strip()
    while "]" in text and "[" in text:  # pytest 風の "[ 50%]" を除去
        i, j = text.index("["), text.rindex("]")
        seg = text[i + 1:j].strip()
        if seg.endswith("%") and seg[:-1].replace(".", "").isdigit():
            text = (text[:i] + text[j + 1:]).strip()
        else:
            break
    if not text:
        return None
    if "..." in text:  # unittest 風: 「...」の後ろが状態
        head, _, tail = text.rpartition("...")
        status = normalize_status(tail)
        if status and head.strip():
            return head.strip(), status
    for sep in (":", " "):  # "name: STATUS" または "name STATUS"
        if sep in text:
            head, _, tail = text.partition(sep)
            status = normalize_status(tail)
            if status and head.strip():
                return head.strip(), status
    return None


def parse_result(text):
    """記録テキスト全体を {項目名: 状態} と解析不能行のリストに分ける。"""
    results, unparsed = {}, []
    for line in text.splitlines():
        stripped = line.strip()
        if not stripped or stripped.startswith("#"):
            continue
        parsed = parse_line(stripped)
        if parsed:
            results[parsed[0]] = parsed[1]
        else:
            unparsed.append(stripped)
    return results, unparsed


def compare(before, after):
    """before/after の辞書を比べ、回帰・新規失敗・修正済み・消えた項目を分類する。"""
    diff = {"regressed": [], "new_failures": [], "fixed": [], "removed": []}
    for name, state in before.items():
        new = after.get(name)
        if state == "pass" and new == "fail":
            diff["regressed"].append(name)
        elif state == "fail" and new == "pass":
            diff["fixed"].append(name)
        elif new is None and state in ("pass", "fail"):
            diff["removed"].append(name)
    for name, state in after.items():
        if name not in before and state == "fail":
            diff["new_failures"].append(name)
    return diff


def report(diff, before, after, unp_b, unp_a):
    """比較結果を表示する。回帰または新規失敗があれば False を返す。"""
    print("=== 回帰検出レポート（修正前 → 修正後）===")
    print(f"項目数: 修正前 {len(before)} / 修正後 {len(after)}")
    for label, key in (("坏けた項目（回帰）", "regressed"),
                       ("新しく増えた落ちた項目", "new_failures"),
                       ("直った項目", "fixed"),
                       ("記録から消えた項目", "removed")):
        items = sorted(diff[key])
        if items:
            print(f"{label}: {len(items)} 件 -> " + ", ".join(items))
        else:
            print(f"{label}: なし")
    if unp_b or unp_a:
        print(f"解析不能行: 修正前 {len(unp_b)} / 修正後 {len(unp_a)}（比較対象外）")
    bad = diff["regressed"] or diff["new_failures"]
    if bad:
        print("判定: REGRESSION（回帰あり）")
        return False
    print("判定: 差なし（回帰なし。そのまま通してよい）")
    return True


def self_test():
    """組み込みコアの簡易自己テスト。全部通れば REG_OK と印字して 0。"""
    failures = []

    def check(name, ok):
        if not ok:
            failures.append(name)

    b, _ = parse_result("test_a: PASS\ntest_b FAIL\ntest_c PASSED [50%]\ntest_d ... ok\n# comment\n")
    check("パース: PASS 表記 4 種類", b.get("test_a") == "pass" and b.get("test_b") == "fail"
          and b.get("test_c") == "pass" and b.get("test_d") == "pass")
    a, _ = parse_result("test_a: FAIL\ntest_b: PASS\ntest_e SKIP\n")
    diff = compare(b, a)
    check("回帰検出: test_a", diff["regressed"] == ["test_a"])
    check("スキップは比較対象外", "test_e" not in diff["new_failures"])
    diff2 = compare(b, b)
    check("同一記録は差なし", not any(diff2.values()))
    b2, unp = parse_result("broken line here\ntest_x ERROR\n")
    check("ERROR は fail", b2.get("test_x") == "fail" and len(unp) == 1)
    if failures:
        print("SELF-TEST FAIL:", ", ".join(failures))
        print("REG_FAIL")
        return 1
    print("SELF-TEST PASS（組み込みコア）")
    print("REG_OK")
    return 0


def main(argv):
    if len(argv) >= 2 and argv[1] == "--self-test":
        return self_test()
    if len(argv) != 3:
        print("使い方: python3 regress_core.py BEFORE.txt AFTER.txt", file=sys.stderr)
        return 2
    try:
        before, unp_b = parse_result(open(argv[1], encoding="utf-8").read())
        after, unp_a = parse_result(open(argv[2], encoding="utf-8").read())
    except OSError as e:
        print(f"ファイルを読み込めません: {e}", file=sys.stderr)
        return 2
    return 0 if report(compare(before, after), before, after, unp_b, unp_a) else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
PYEOF

# self/regression_compare.py があればそちらを優先し、無ければ組み込みコアを使う
if [ -f "$TOOL" ]; then
    CMP="python3 $TOOL"
    echo "比較ツール: $TOOL を使用"
else
    CMP="python3 $CORE"
    echo "比較ツール: 組み込みコア $CORE を使用（self/regression_compare.py は無し）"
fi

echo "=== 回帰チェック開始（$(date '+%Y-%m-%d %H:%M:%S')）==="

# --- 1) 検出ロジックの自己テスト ---
if ! $CMP --self-test >"$SCRATCH/regression_selftest.log" 2>&1; then
    cat "$SCRATCH/regression_selftest.log" >&2
    fail "回帰検出ロジックの自己テストが通りません"
fi
tail -n 1 "$SCRATCH/regression_selftest.log" | grep -q "REG_OK" \
    || fail "自己テスト出力に REG_OK がありません"
echo "[1/3] 自己テスト: OK（状態の分類・回帰判定が正しい）"

# --- 2) 検出デモ: 既知の回帰（test_alpha が pass→fail）入り見本で本当に捕まるか ---
cat >"$SCRATCH/reg_before.txt" <<'EOF'
# 修正前のテスト結果（見本）
test_alpha: PASS
test_beta: PASS
test_gamma: PASS
EOF
cat >"$SCRATCH/reg_after.txt" <<'EOF'
# 修正後のテスト結果（見本）
test_alpha: FAIL
test_beta: PASS
test_gamma: PASS
EOF
rc=0
$CMP "$SCRATCH/reg_before.txt" "$SCRATCH/reg_after.txt" \
    >"$SCRATCH/reg_demo_report.txt" 2>&1 || rc=$?
if [ "$rc" -ne 1 ]; then
    cat "$SCRATCH/reg_demo_report.txt" >&2
    fail "デモ: 既知の回帰を検出できませんでした（期待 exit 1、実際 $rc）"
fi
grep -q "test_alpha" "$SCRATCH/reg_demo_report.txt" \
    || fail "デモ: 回帰した項目 test_alpha が報告されませんでした"
echo "[2/3] 回帰検出デモ: OK（test_alpha の回帰を正しく検出）"
echo "--- 比較結果（修正前 → 修正後・見本）---"
cat "$SCRATCH/reg_demo_report.txt"

# --- 3) 回帰なしのケース: 同一の記録なら差なしとして通ること（exit 0）---
rc=0
$CMP "$SCRATCH/reg_before.txt" "$SCRATCH/reg_before.txt" \
    >"$SCRATCH/reg_clean_report.txt" 2>&1 || rc=$?
if [ "$rc" -ne 0 ]; then
    cat "$SCRATCH/reg_clean_report.txt" >&2
    fail "回帰なしのケースが通いません（期待 exit 0、実際 $rc）"
fi
echo "[3/3] 回帰なしケース: OK（差がなければそのまま通る）"

# --- 実データの比較（ゲートモード）: 引数があれば本物の修正前後記録を比べる ---
BEFORE="${1:-}"
AFTER="${2:-}"
if [ -n "$BEFORE" ] && [ -n "$AFTER" ]; then
    echo "--- 実データ比較: $BEFORE → $AFTER ---"
    rc=0
    $CMP "$BEFORE" "$AFTER" || rc=$?
    if [ "$rc" -eq 1 ]; then
        echo "regression_checked: REGRESSION（回帰あり。上のレポート参照）"
        exit 1
    elif [ "$rc" -ne 0 ]; then
        fail "実データ比較が失敗しました（exit $rc）"
    fi
    echo "regression_checked: OK（実データに回帰なし）"
    exit 0
elif [ -n "$BEFORE" ] || [ -n "$AFTER" ]; then
    fail "ゲートモードには BEFORE.txt AFTER.txt の 2 つの引数が必要です"
fi

echo ""
echo "regression_checked: OK（回帰検出ロジックの動作確認完了。実データで比べるには引数に BEFORE.txt AFTER.txt を渡してください）"
exit 0
