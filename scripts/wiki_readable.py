#!/usr/bin/env python3
"""仕様サイトが利用者に読める日本語で書かれているかを確かめる。違和感 wiki_unreadable（anomalies.py）の元。
2027-01-03 利用者「wikiのページ、項目名だけ書いてあって意味がわからない。wikiには説明文を書くべき」「ファイル名を英語で書かれても、
日本語じゃないと読むことができない」「説明も英語が混じっている」「これらは私にとって何の役に立つのか？を考えた上で日本語で清書して」。

確かめること：
  1. 仕様のページ（docs/wiki/pages/）に about（このページで分かること）と forYou（あなたにとって）がある
  2. ページの files のファイルに日本語の名前（docs/wiki/file_names.json）がある
  3. 本文（細かい変更の記録・コードの囲み以外）に、読めない英字の語（変数名・クラス名など）が無い（固有名詞は KEEP）
  4. ハーネスが作ったもののサイトのページに「このページで分かること」があり、道具の目標の名前に英語だけのものが無い
使い方: python3 scripts/wiki_readable.py（問題を 1 行ずつ出す。0 件なら何も出さない）
"""
import glob
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
KEEP = {"GitHub", "Android", "AndroidHarness", "Claude", "Groq", "Gemini", "NVIDIA", "Actions", "Google", "Git", "Python", "Slack", "Discord",
        "Termux", "ChatGPT", "OpenAI", "Anthropic", "Cerebras", "OpenRouter", "Mistral", "Grok"}
MERMAID_WORDS = {"flowchart", "subgraph", "end", "participant", "loop", "else", "state", "sequenceDiagram", "stateDiagram", "erDiagram",
                 "mermaid", "alt", "note", "over", "right", "left", "of", "as", "TD", "LR", "TB", "RL", "BT", "class", "style", "graph"}


def english_words(body):
    body = re.sub(r"\]\([^)]*\)", "", body)              # リンクの先
    body = re.sub(r"`[^`\n]*`", "", body)                 # 行の中のコード
    body = re.sub(r"<details>.*?</details>", "", body, flags=re.S)
    ws = re.findall(r"(?<![\w/.-])[A-Za-z][A-Za-z0-9_]{3,}(?![\w/.-])", body)
    return sorted({w for w in ws if w not in KEEP and w not in MERMAID_WORDS and not re.fullmatch(r"v?\d+\w*", w)})


def check():
    probs = []
    names = json.load(open(os.path.join(ROOT, "docs/wiki/file_names.json"), encoding="utf-8"))
    for p in sorted(glob.glob(os.path.join(ROOT, "docs/wiki/pages/*.md"))):
        s = open(p, encoding="utf-8").read()
        if not s.startswith("---\n"):
            continue
        end = s.index("\n---\n", 4)
        fm, body = s[4:end], s[end + 5:]
        page = os.path.basename(p)
        for k, label in (("about", "このページで分かること"), ("forYou", "あなたにとって")):
            if not re.search(rf"^{k}:\s*\S", fm, re.M):
                probs.append(f"{page}：「{label}」（{k}）が無い")
        m = re.search(r"^files:\s*\[(.*?)\]", fm, re.M)
        for f in (m.group(1).split(",") if m else []):
            b = f.strip().rsplit("/", 1)[-1]
            if b and b not in names:
                probs.append(f"{page}：関係するプログラム {b} に日本語の名前が無い（docs/wiki/file_names.json）")
        en = english_words(body)
        if en:
            probs.append(f"{page}：本文に読めない英字の語 {len(en)} 個（{'・'.join(en[:6])}）")
    for p in sorted(glob.glob(os.path.join(ROOT, "docs/wiki/products/*/pages/*.md"))):
        s = open(p, encoding="utf-8").read()
        rel = os.path.relpath(p, os.path.join(ROOT, "docs/wiki/products"))
        if "このページで分かること" not in s and "このサイトで分かること" not in s:
            probs.append(f"{rel}：「このページで分かること」が無い")
        if rel.endswith("01-overview.md"):
            for line in s.splitlines():
                if line.startswith("- ") and not re.search(r"[ぁ-んァ-ン一-龥]", line):
                    probs.append(f"{rel}：目標の名前が英語だけ（{line[2:40]}。themes.json の names に日本語を足す）")
        if rel.endswith("02-parts.md"):
            m = re.search(r"作った作業の題名も英語のものが (\d+) 件", s)
            if m and int(m.group(1)) > 5:
                probs.append(f"{rel}：日本語の名前の無い道具が {m.group(1)} 件（themes.json の names に足すか、ハーネスに説明を書かせる）")
    return probs


if __name__ == "__main__":
    ps = check()
    for x in ps:
        print(x)
    sys.exit(1 if ps else 0)
