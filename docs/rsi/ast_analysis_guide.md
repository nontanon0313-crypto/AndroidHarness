# AST を用いた自分のコード解析ガイド

- 役割: Python 標準 `ast` モジュールを使って自分のコードを実行せずに解析し、修正すべき箇所を特定する手順をまとめたガイド（RSI 用）。

## 1. 目的

自律的な自己修正（RSI）では、対象コードを**実行せずに**静的解析し、
「どの関数に何が足りないか（型ヒント欠落・未使用import・行範囲など）」を
特定するのが第一歩。本ガイドはその全体手順を整理する。

## 2. 基本方針：パースのみで解析し、コードは実行しない

コアは **source を `ast.parse()` に通すだけ** で、対象モジュールを
`import` / `exec` しないこと。これにより次のリスクを排除できる。

- モジュールレベルのコード実行（副作用・ネットワーク・ファイル書き込み）
- インポート時の例外による解析の中断
- 解析は構文木変換のみで決定的

```python
import ast
src = open(path, encoding="utf-8").read()
tree = ast.parse(src, filename=path)   # 実行しない。SyntaxError になれば修正対象
```

注：self/ 配下に標準ライブラリ名と同名のファイル（例: `self/ast.py`）がある場合、
`sys.path` の先頭に入ると標準 `ast` が shadow される。`os.path` 経由で
標準ファイルを直接ロードする手法（例は `self/tools/ast_inspect.py` 参照）か、
パース対象を subprocess で隔離するのが安全。

## 3. 解析ステップ（手順）

1. **パース**：`ast.parse(source, filename=path)` で `Module` を得る。
   SyntaxError は「修正すべき対象」として記録する。
2. **ノード収集**：`ast.walk(tree)` で全ノードをたどり、目的に応じて型で絞る。
   - 関数定義: `ast.FunctionDef` / `ast.AsyncFunctionDef`
   - クラス定義: `ast.ClassDef`
   - import: `ast.Import` / `ast.ImportFrom`
   - 修正箇所特定: 関数名 → `node.lineno` / `node.end_lineno`（Python 3.8+）
3. **位置情報で修正範囲を決める**：
   - 修正対象関数の行範囲は `node.lineno`〜`node.end_lineno`
   - 修正範囲の置き換えは行単位の差分として扱う（実測例: `ast_range_study.py`）
4. **欠落情報の列挙**：ノード属性から「不足」を抽出する（§4）。
5. **レポート化**：`{ファイル, 関数名, 行範囲, 欠落種別}` の一覧を JSON/Markdown で出す。

## 4. 修正すべき箇所の特定例

### 4.1 型ヒント欠落

関数ノードの型ヒントは次のフィールドに現れる。

| 対象 | ノード | 判定 |
|---|---|---|
| posonly/通常/kw-only 引数 | `node.args.posonlyargs / args / kwonlyargs` 各 `arg.annotation` | `None` なら欠落 |
| *args | `node.args.vararg`（None の可能性あり） | 同上 |
| **kwargs | `node.args.kwarg` | 同上 |
| 戻り値 | `node.returns` | `None` なら欠落 |

```python
for node in ast.walk(tree):
    if not isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
        continue
    a = node.args
    missing = [arg.arg for arg in list(a.posonlyargs) + list(a.args) + list(a.kwonlyargs)
               if arg.annotation is None]
    if node.returns is None:
        missing.append("<returns>")
    # self/cls はヒント必須としないなどのルールを加える
```

実測（2027-01-01）：
```
bar lines 3 - 4 欠落引数: ['self'] 戻り値ヒント: False
baz lines 5 - 6 欠落引数: ['self'] 戻り値ヒント: True
```
→ クラスメソッドの先頭 `self` は対象外にするルールを入れるのが有用。

### 4.2 未使用 import の候補特定

`ast.Import` / `ast.ImportFrom` ノードで import 名を列挙し、
`ast.Name` / `ast.Attribute` で参照されているかを全ノード walk で数える。
参照カウント 0 の import は修正候補。

### 4.3 行範囲で修正対象を特定

```python
for node in ast.walk(tree):
    if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
        print(node.name, node.lineno, "-", node.end_lineno)
```
→ 関数全体の行範囲が分かり、差分適用時の「どこからどこまで書き換えるか」が決まる。

## 5. 安全上の注意

- `ast.parse` のみ。対象コードの `import` / `exec` は禁止。
- 標準ライブラリ `ast` が shadow されないよう import 方法を検証する。
- 解析結果は信頼できない場合（古い Python で end_lineno が無い等）フォールバックする。
- 書き換えは AST 内容に基づいて**行単位の差分**を作る（AST から再構築して
  書き戻すのはコードの意味/書式を壊すリスクがある）。

## 6. 既存の実装・参考

- `self/tools/ast_inspect.py` … 型ヒント欠落の列挙（最小パーサー）
- `self/docs/research/ast_analysis_study.md` … 調査メモ（型ヒント判定の詳細）
- `ast_range_study.py` … 関数名 → 開始/終了行の特定調査スクリプト
- `self/core/ast_finder.py` … 関数定義の分類（kind: function / method / async）

## 7. まとめ

手順: ① `ast.parse` で実行せずに解析 → ② `ast.walk` で目的ノードを型で絞る →
③ `lineno` / `end_lineno` と属性（args/returns/import 参照）で「修正箇所」を特定 →
④ 結果を行範囲付きでレポート → ⑤ 修正は行単位の差分としてApply。
