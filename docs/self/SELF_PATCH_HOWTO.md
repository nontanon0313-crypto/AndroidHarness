# self/ 直しの提案手順（SELF_PATCH_HOWTO）

## 道具の呼び方
`propose_self_patch`

## 引数
- `id`: ブランチ名の識別子（英字・数字・ハイフンのみ）
- `title`: PR タイトル（日本語可）
- `body`: PR 本文。必ず「変わること」と「確かめ方」を含む

## 提出先
- リポジトリ: `nontanon0313-crypto/AndroidHarness`
- ブランチ: `self-patch/<id>`（<id> は引数 id を小文字化してハイフン化したもの）
- ベース: `self/.harness-self.json` の sha を親にしたコミット

## 実行例
```bash
python3 self_tools/propose_self_patch.py --dry-run
```

## 重要な注意
- `propose_self_patch` は本体（mainブランチ）を直接修正しません。self/ 配下で修正し、差分を提出する形です。
- 提案前に必ず `self/.harness-self.json` を確認し、差分が空でないことを検証してください。
- 安全の仕組みや測る仕組み（SAFETY_PATHS など）に触れるファイルは直さないでください。
