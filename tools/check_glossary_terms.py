# 役割: 手順書本文（SELF_MODIFY_GUIDE.md）の専門用語が用語集（SELF_MODIFY_GLOSSARY.md）に定義付きであるか確かめる道具。
"""手順書の用語検査。

- 用語集は「- **用語**: 定義」の 1 語 1 行形式で解析する。
- TRACKED_TERMS の各語について、手順書本文に出現する場合は用語集に定義が必要。
- 定義抜けが 1 つでもあれば不合格（終了コード 1）。「GLOSSARY FAIL」と不足一覧を出す。

使い方:
    python3 tools/check_glossary_terms.py
    python3 tools/check_glossary_terms.py --glossary PATH --body PATH
"""
import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DEFAULT_GLOSSARY = ROOT / "self" / "docs" / "autonomy" / "SELF_MODIFY_GLOSSARY.md"
DEFAULT_BODY = ROOT / "self" / "docs" / "autonomy" / "SELF_MODIFY_GUIDE.md"

# 手順書で扱う専門用語。本文に出現したら用語集に定義が必要（10 語以上を維持する）。
TRACKED_TERMS = [
    "読む", "直す", "出す", "検証", "提出", "枝",
    "門番", "最小差分", "差分", "打ち切り", "引き継ぎ", "点検表",
    "範囲", "メモ", "失敗記録", "再試行",
]

# 定義行の形: "- **用語**: 定義"（コロンは全角でも可、定義は空でないこと）。
DEF_RE = re.compile(r"^- \*\*(.+?)\*\*[:：]\s*(\S.*)$")


def parse_glossary(text):
    """用語集を解析し {用語: 一行の定義} の dict を返す。定義行以外の行は無視。"""
    terms = {}
    for line in text.splitlines():
        m = DEF_RE.match(line.strip())
        if m:
            term, definition = m.group(1).strip(), m.group(2).strip()
            if term and definition:
                terms[term] = definition
    return terms


def find_used_terms(body, terms=None):
    """本文に出現する用語を登録順の list で返す。"""
    if terms is None:
        terms = TRACKED_TERMS
    return [t for t in terms if t in body]


def check(body, glossary_text, terms=None):
    """本文の用語がすべて用語集に定義付きか確かめ、レポート dict を返す。

    ok: 不足がなければ True。missing: 定義抜けの用語一覧。
    """
    used = find_used_terms(body, terms)
    defined = parse_glossary(glossary_text)
    missing = [t for t in used if not defined.get(t)]
    unused = [t for t in defined if t not in used]  # 本文未使用の追加用語（不合格にしない）
    return {"ok": not missing, "used": used, "missing": missing,
            "defined": defined, "unused": unused}


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="手順書本文の専門用語が用語集に定義付きか検査する")
    parser.add_argument("--glossary", default=str(DEFAULT_GLOSSARY),
                        help="用語集のパス（既定: SELF_MODIFY_GLOSSARY.md）")
    parser.add_argument("--body", default=str(DEFAULT_BODY),
                        help="手順書本文のパス（既定: SELF_MODIFY_GUIDE.md）")
    args = parser.parse_args(argv)
    glossary_text = Path(args.glossary).read_text(encoding="utf-8")
    body = Path(args.body).read_text(encoding="utf-8")
    report = check(body, glossary_text)
    print(f"用語集: {args.glossary}")
    print(f"手順書本文: {args.body}")
    print(f"用語数（登録 {len(report['defined'])} / 本文使用 {len(report['used'])}）")
    if report["unused"]:
        print(f"本文未使用の追加用語（不合格ではない）: {', '.join(report['unused'])}")
    if report["ok"]:
        print(f"GLOSSARY OK: 本文で使用される {len(report['used'])} 語すべてに定義あり")
        return 0
    print(f"GLOSSARY FAIL: 定義抜け: {', '.join(report['missing'])}")
    return 1


if __name__ == "__main__":
    sys.exit(main())
