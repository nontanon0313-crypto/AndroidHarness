# 役割: PR_BODY_TEMPLATE.md の空欄を埋めて提出文面を組み立て、必須見出しの欠けを検査する道具。
import argparse
import re
import sys
from datetime import date
from pathlib import Path

TEMPLATE_PATH = Path(__file__).resolve().parent.parent / "self" / "docs" / "autonomy" / "PR_BODY_TEMPLATE.md"

# 提出文面に必ず出るべき見出し（この順で埋める）。
REQUIRED_HEADINGS = ["変えた理由", "試したこと", "確かめ方"]

# 変数名 -> 引数名の対応。未指定ならひな型の {{変数}} を残す。
FIELDS = {
    "SUMMARY": "summary",
    "REASON": "reason",
    "TRIED": "tried",
    "VERIFIED": "verified",
    "IMPACT": "impact",
    "REMAINING": "remaining",
    "AUTHOR": "author",
    "DATE": "date",
}


def load_template(path: Path) -> str:
    if not path.exists():
        raise SystemExit(f"テンプレートが見つかりません: {path}")
    return path.read_text(encoding="utf-8")


def fill(template: str, values: dict) -> str:
    def replace(match):
        name = match.group(1)
        if name in FIELDS:
            value = values.get(FIELDS[name])
            if value:
                return value
        return match.group(0)  # 未指定の {{変数}} はそのまま残す

    return re.sub(r"\{\{([A-Z_]+)\}\}", replace, template)


def check_headings(text: str) -> list:
    """必須見出しと、その見出しが現れる行を返す。欠けていれば例外。"""
    missing = []
    found_lines = []
    for heading in REQUIRED_HEADINGS:
        pattern = re.compile(r"^#+\s*.*" + re.escape(heading), re.MULTILINE)
        match = pattern.search(text)
        if match:
            found_lines.append(match.group(0).strip())
        else:
            missing.append(heading)
    if missing:
        raise SystemExit("ひな型に必須見出しがありません: " + "、".join(missing))
    return found_lines


def main():
    parser = argparse.ArgumentParser(description="提出用リクエスト文面を組み立てる")
    parser.add_argument("--summary", required=True, help="直した内容の一言")
    parser.add_argument("--reason", default=None, help="変えた理由")
    parser.add_argument("--tried", default=None, help="試したこと")
    parser.add_argument("--verified", default=None, help="確かめ方")
    parser.add_argument("--impact", default=None, help="影響範囲と注意点")
    parser.add_argument("--remaining", default=None, help="残作業")
    parser.add_argument("--author", default="harness", help="作成者")
    parser.add_argument("--date", default=date.today().isoformat(), help="作成日 (YYYY-MM-DD)")
    parser.add_argument("--template", default=str(TEMPLATE_PATH), help="ひな型パス")
    parser.add_argument("--check-only", action="store_true", help="見出し検査のみ")
    args = parser.parse_args()

    template = load_template(Path(args.template))
    body = fill(template, vars(args))
    found = check_headings(body)

    print("PR_BODY_OK: 必須見出し", " / ".join(found))
    if not args.check_only:
        print(body)


if __name__ == "__main__":
    main()
