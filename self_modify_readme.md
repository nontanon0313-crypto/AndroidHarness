<!-- 役割: 自己修正ハンドブック一式の入口 README（構成・命名規則・提出フロー・記入例） -->
# 自己修正ハンドブック README（self_modify_readme.md）

このファイルは、自己修正ハンドブック（Self-Modify Handbook）一式の**入口**です。
ハンドブックの置き場所・各ファイルの役割・命名規則・新規ハンドブックの提出フローを 1 か所にまとめ、
初めて触る作業者が迷わず着手できるようにします。

---

## 1. ハンドブックのレイアウト（置き場所とファイル一覧）

```
ワークスペース直下
├── self_modify_readme.md          ← この README（入口）
├── self_modify_process.md         ← 全ハンドブック共通テンプレート（雛形）
├── generate_handbook.py           ← テンプレートからハンドブックを生成する CLI
└── templates/
    └── handbook_template.md       ← 汎用ハンドブックテンプレート（NAME/STEPS 置換用）

self/docs/autonomy/
├── SELF_MODIFY_GUIDE.md           ← 手順書（読む → 直す → 出す の基本手順）
├── self_modify_failure_map.md     ← 失敗の型と手順の不足の対応表
├── self_modify_glossary.md        ← 用語集
├── self_modify_log_guide.md       ← ログの読み方早見表
├── self_modify_record_sample.md   ← 修正記録の記入例（実例 1 件）
└── self_modify_scope.md           ← 自己修正の適用範囲

self/
├── 失敗記録の形式.md               ← 失敗記録の 3 項目フォーマット
├── 安全な修正対象一覧.md           ← 修正対象として認められるファイルの一覧
├── validate_result.py            ← 結果検証スクリプト（_checker_ の一種）
└── flaky_check.py                ← 不安定テスト検出スクリプト（_checker_ の一種）
```

---

## 2. 各ファイルの目的

| ファイル | 目的 |
|---|---|
| `self_modify_readme.md`（本ファイル） | ハンドブック一式の入口。レイアウト・命名規則・フロー・記入例をまとめる。 |
| `self_modify_process.md` | 自己修正ハンドブックの**共通テンプレート**。全ハンドブックは「読む／直す／出す」の 3 セクション構成を必ず守る。 |
| `templates/handbook_template.md` | 汎用ハンドブックの雛形。`{{NAME}}` / `{{DATE}}` / `{{STEPS}}` を埋めて使う。 |
| `generate_handbook.py` | 名前と手順の説明からテンプレートをレンダリングして `<slug>_handbook.md` を生成する CLI。 |
| `SELF_MODIFY_GUIDE.md` | 読む → 直す → 出す の基本手順と各手順の詳細ルール。 |
| `self_modify_failure_map.md` | 失敗パターンごとの対応手順を引く対応表。 |
| `self_modify_glossary.md` | ハンドブック内で使う用語の定義集。 |
| `self_modify_log_guide.md` | 失敗ログ・検証ログの読み方早見表。 |
| `self_modify_record_sample.md` | 修正記録の実際の記入例（SYNTAX_ERROR の実例）。 |
| `self_modify_scope.md` | 自己修正が適用される範囲・除外範囲。 |
| `self/失敗記録の形式.md` | 失敗記録のフォーマット（コマンド・時間・失敗の 3 項目）。 |
| `self/安全な修正対象一覧.md` | 修正してよいファイルの許可リスト。 |

---

## 3. 命名規則

1. **ドキュメント**: `self_modify_<内容>.md`（英小文字・アンダースコア区切り）。
   例: `self_modify_glossary.md`、`self_modify_log_guide.md`。
2. **生成されたハンドブック**: `generate_handbook.py` が出力する `<スラッグ>_handbook.md` 形式。
   スラッグは英数字とハイフンにサニタイズされる。
3. **保存先**: ドキュメントは `self/docs/autonomy/`、テンプレートと生成 CLI はワークスペース直下、
   汎用テンプレートは `templates/` に置く。
4. **先頭の役割コメント**: すべての Markdown / Python ファイルの先頭に、役割を 1 行書く
   （Markdown は HTML コメント `<!-- 役割: ... -->`、Python は `# <ファイル名>: ...`）。
5. **行数制限**: 1 ファイル 400 行を超えない。超える見込みならファイル分割を検討する。
6. **日付**: 最終更新日は `*最終更新: YYYY-MM-DD*`（JST）で行末に書く。

---

## 4. 新規ハンドブックの提出ワークフロー

1. **下書き生成**: 共通テンプレート `self_modify_process.md` をコピーする。
   あるいは `templates/handbook_template.md` を使う場合は CLI で生成する:
   ```bash
   python3 generate_handbook.py -n "Deploy" -s "手順テキスト" -o handbooks
   ```
2. **記入**: 「読む」「直す」「出す」の 3 セクション見出しは**変更・削除・並べ替えしない**。
   `【プレースホルダー】` の行を内容に置き換える。
3. **自己検証（checker）**:
   - 3 セクション構成と役割コメントがあるか確認する。
   - 記載コマンドを 1 行ずつ実行し、期待結果と一致することを確認する。
   - 必要に応じて `self/validate_result.py` / `self/flaky_check.py` で結果を検証する。
4. **配置**: 命名規則（上記 3 の 1〜3）に従って所定のディレクトリに保存する。
5. **記録**: `self/失敗記録の形式.md` の 3 項目（コマンド・時間・失敗）を遵守し、
   検証で失敗した場合は `fix_history.md` に 1 行以上追記する。
6. **共有**: タスク完了報告に「何を読み、何を直し、何を検証したか」を含める。

### 提出前チェックリスト
- [ ] 役割コメントを 1 行ファイル先頭に書いた
- [ ] 3 セクション（読む／直す／出す）構成が崩れていない
- [ ] 400 行以内である
- [ ] 命名規則と保存先に従っている
- [ ] 記載のコマンドを実際に実行して確認した

---

## 5. 完成ハンドブックの短例

以下は共通テンプレートを埋めた完成例（抜粋）です:

```markdown
<!-- 役割: デプロイ手順ハンドブックの完成例 -->
# ハンドブック: Deploy Guide

## 1. 読む（Read）
- 対象: `deploy.sh` 全体（42 行）
- 確認コマンド: `bash -n deploy.sh` → 構文エラーなし

## 2. 直す（Fix）
- 修正: `set -euo pipefail` を先頭に追加（エラー時の即停止）
- 差分:
  ```diff
  -#!/bin/bash
  +#!/bin/bash
  +set -euo pipefail
  ```
- 検証: `bash deploy.sh --dry-run` → exit=0

## 3. 出す（Deliver）
- 保存先: `result/` ディレクトリ
- チェックリスト: 範囲外未変更 / 検証 PASS / 3 セクション維持
```

実例としての修正記録は `self/docs/autonomy/self_modify_record_sample.md` を参照してください。

---

## 6. リンク一覧

- テンプレート: [`self_modify_process.md`](self_modify_process.md) / [`templates/handbook_template.md`](templates/handbook_template.md)
- 生成スクリプト: [`generate_handbook.py`](generate_handbook.py)
- チェッカー系スクリプト: [`self/validate_result.py`](self/validate_result.py) / [`self/flaky_check.py`](self/flaky_check.py)
- 手順書: [`self/docs/autonomy/SELF_MODIFY_GUIDE.md`](self/docs/autonomy/SELF_MODIFY_GUIDE.md)
- 補助資料: [失敗対応表](self/docs/autonomy/self_modify_failure_map.md) / [用語集](self/docs/autonomy/self_modify_glossary.md) / [ログ早見表](self/docs/autonomy/self_modify_log_guide.md) / [記入例](self/docs/autonomy/self_modify_record_sample.md)

*最終更新: 2027-01-02（README 初版）*
