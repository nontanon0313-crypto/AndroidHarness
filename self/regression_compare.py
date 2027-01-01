#!/usr/bin/env python3
# regression_compare: 修正前後のテスト結果記録を比べ、坏けた項目と新しく増えた落ちた項目を分けて表示する回帰検出ツール
"""修正前後のテスト結果記録（同じ形式のテキスト）を比べる回帰検出スクリプト。

テスト結果の記録形式（1 行 1 項目、空行と # コメント行は無視）:
  test_name: PASS        # コロン区切り
  test_name FAIL         # 空白区切り
  test_name PASSED [ 50%]  # pytest 風（進捗 % は無視）
  test_name (...) ... ok    # unittest 風（「...」の後ろが状態）
状態の言い換え: PASS/PASSED/OK/SUCCESS → 通過、FAIL/FAILED/ERROR → 失败、
SKIP/SKIPPED/XFAIL → 除外（比較対象外）。

使い方:
  python3 self/regression_compare.py BEFORE.txt AFTER.txt  # 二つの記録を比べる
      差がなければ「差なし: そのまま通す」と exit 0。
      坏けた項目（回帰）または新しく増えた落ちた項目があれば exit 1。
  python3 self/regression_compare.py --self-test           # 見本二つを比べ、REG_OK を印字
"""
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
    # pytest 風の進捗 "[ 50%]" などを除去
    while "]" in text and "[" in text:
        i, j = text.index("["), text.rindex("]")
        seg = text[i + 1:j].strip()
        if seg.endswith("%") and seg[:-1].replace(".", "").isdigit():
            text = (text[:i] + text[j + 1:]).strip()
        else:
            break
    if not text:
        return None

    # unittest 風: 「...」の後ろが状態
    if "..." in text:
        head, _, tail = text.rpartition("...")
        status = normalize_status(tail)
        if status and head.strip():
            return head.strip(), status

    # コロン区切り: 「name: STATUS」
    if ":" in text:
        name, _, rest = text.partition(":")
        status = normalize_status(rest)
        if status and name.strip():
            return name.strip(), status

    # 空白区切り: 「name STATUS」または「STATUS name」（pytest 風）
    tokens = text.split()
    for idx in (len(tokens) - 1, 0):
        if idx < len(tokens):
            status = normalize_status(tokens[idx])
            if status:
                name = " ".join(
                    tokens[:idx] if idx == len(tokens) - 1 else tokens[idx + 1:]
                ).strip()
                if name:
                    return name, status
    return None


def parse_result(text):
    """記録テキスト全体を {項目名: 状態} と解析不能行のリストに分けて返す。"""
    results = {}
    unparsed = []
    for raw in text.splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        parsed = parse_line(line)
        if parsed is None:
            unparsed.append(line)
        else:
            results[parsed[0]] = parsed[1]
    return results, unparsed


def compare(before, after):
    """before/after の辞書（項目名→pass/fail/skip）を比べる。

    返り値のキー:
      regressed    前まで通っていたのに今度は落ちた項目（回帰）
      new_failures 前にはなく、今回は落ちた項目（新しく増えた落ちたもの）
      fixed        前まで落ちっていたのに今度は通った項目
      still_failing 前からも今も落ちている項目（既存の失败）
      removed      前にはあったが今 missing の項目（前通过していたもののみ）
    """
    out = {k: [] for k in
           ("regressed", "new_failures", "fixed", "still_failing", "removed")}
    for name in sorted(after):
        st_after = after[name]
        if st_after == "skip":
            continue
        st_before = before.get(name)
        if st_before is None:
            if st_after == "fail":
                out["new_failures"].append(name)
        else:
            if st_before == "skip" or st_after == "skip":
                continue
            if st_before == "pass" and st_after == "fail":
                out["regressed"].append(name)
            elif st_before == "fail" and st_after == "pass":
                out["fixed"].append(name)
            elif st_before == "fail" and st_after == "fail":
                out["still_failing"].append(name)
    for name in sorted(before):
        if name not in after and before[name] == "pass":
            out["removed"].append(name)
    return out


def report(diff, before_unparsed=(), after_unparsed=()):
    """比較結果を表示する。坏けた項目と増えた項目を分けて並べる。

    差がなければ True（そのまま通す）。差があれば False を返す。
    """
    no_diff = not (diff["regressed"] or diff["new_failures"]
                   or diff["removed"])
    print("=== 回帰検出レポート（修正前 → 修正後）===")
    print()
    print("坏けた項目（前まで通っていたのに今度は落ちた）:")
    if diff["regressed"]:
        for name in diff["regressed"]:
            print(f"  - {name}")
    else:
        print("  （なし）")
    print()
    print("新しく増えた落ちた項目（前にはなく、今度は落ちた）:")
    if diff["new_failures"]:
        for name in diff["new_failures"]:
            print(f"  - {name}")
    else:
        print("  （なし）")
    print()
    print("参考情報:")
    if diff["fixed"]:
        print("  直った項目: " + ", ".join(diff["fixed"]))
    if diff["still_failing"]:
        print("  既存のまま落ちている項目: " + ", ".join(diff["still_failing"]))
    if diff["removed"]:
        print("  記録から消えた（前まで通っていた）項目: " + ", ".join(diff["removed"]))
    for label, unparsed in (("前", before_unparsed), ("後", after_unparsed)):
        if unparsed:
            print(f"  {label}の記録で解析できない行 {len(unparsed)} 行: "
                  + "; ".join(unparsed[:3]))
    print()
    if no_diff:
        print("差なし: そのまま通す。")
        return True
    print(f"差あり: 坏けた {len(diff['regressed'])} 件、"
          f"新しく増えた落ちた {len(diff['new_failures'])} 件。")
    return False


def compare_texts(before_text, after_text):
    before, unp_b = parse_result(before_text)
    after, unp_a = parse_result(after_text)
    return compare(before, after), unp_b, unp_a


SAMPLE_BEFORE = """# 修正前のテスト結果
test_alpha: PASS
test_beta: PASS
test_gamma: FAIL
test_delta: PASS
test_skipme: SKIP
"""

SAMPLE_AFTER = """# 修正後のテスト結果
test_alpha: FAIL
test_beta: PASS
test_gamma: FAIL
test_delta: PASS
test_epsilon: FAIL
"""


def self_test():
    """見本二つを比べ、分類が予想と一致するかを確認して REG_OK を印字する。"""
    failures = []

    def check(label, ok):
        print(f"[{label}] {'PASS' if ok else 'FAIL'}")
        if not ok:
            failures.append(label)

    # ケース1: 坏けた項目と増えた項目が分かれること
    diff, unp_b, unp_a = compare_texts(SAMPLE_BEFORE, SAMPLE_AFTER)
    check("解析不可行なし", not unp_b and not unp_a)
    check("坏けた=test_alpha", diff["regressed"] == ["test_alpha"])
    check("増えた=test_epsilon", diff["new_failures"] == ["test_epsilon"])
    check("既存=test_gamma", diff["still_failing"] == ["test_gamma"])
    check("直ったなし", diff["fixed"] == [])
    check("skip は対象外", "test_skipme" not in diff["regressed"])
    report(diff)

    # ケース2: 差がない場合はそのまま通す
    diff2, _, _ = compare_texts(SAMPLE_BEFORE, SAMPLE_BEFORE)
    ok2 = report(diff2)
    check("同一記録は差なし",
          ok2 and not (diff2["regressed"] or diff2["new_failures"]
                       or diff2["removed"]))

    # ケース3: 解析できない行や unittest/pytest 形式も読めること
    before3, _ = parse_result("test_a ... ok\ntest_b ... FAIL\n# comment\n")
    after3, unp3 = parse_result("test_a PASSED [100%]\nfoo bar\nbroken line here: maybe\n")
    check("unittest 形式", before3.get("test_a") == "pass"
          and before3.get("test_b") == "fail")
    check("pytest 形式", after3.get("test_a") == "pass")
    check("解析不能行を収集", len(unp3) == 2)

    print()
    n = 10  # check() を呼んだ回数分
    if failures:
        print(f"SELF-TEST FAIL: {len(failures)}/{n} 失敗: {', '.join(failures)}")
        print("REG_FAIL")
        return 1
    print(f"PASS {n}/{n}")
    print("REG_OK")
    return 0


def main(argv):
    if len(argv) >= 2 and argv[1] == "--self-test":
        return self_test()
    if len(argv) != 3:
        print(__doc__.strip())
        print()
        print("使い方: python3 self/regression_compare.py BEFORE.txt AFTER.txt")
        print("        python3 self/regression_compare.py --self-test")
        return 2
    try:
        before_text = open(argv[1], encoding="utf-8").read()
        after_text = open(argv[2], encoding="utf-8").read()
    except OSError as e:
        print(f"ファイルを読み込めません: {e}", file=sys.stderr)
        return 2
    diff, unp_b, unp_a = compare_texts(before_text, after_text)
    return 0 if report(diff, unp_b, unp_a) else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
