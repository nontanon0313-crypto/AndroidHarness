# self/ 配下の Python 構文解析（AST）パターン調査メモ

対象: `self/` 配下の Python ファイル（91 ファイル）。目的は「型ヒントが不足している箇所」や「関数定義部分」を抽出する典型的 AST 探索パターンの整理。

## 1. パーサの選択とインポート

- 標準ライブラリの `ast` のみを使う（第三者依存なし）。`ast.parse(source, filename=path)` で `Module` を得る。
- **注意（既知の罠）**: リポジトリ直下と `self/` に標準 `ast` を再エクスポートする互換シム（self/ast.py, ルート ast.py）があり、`cwd` や `PYTHONPATH=.` を `self/` 相当にすると `import ast` がシムへ寄って挙動が変わる。`self/ast.py` には `_load_stdlib_ast()`（sysconfig の stdlib パスから明示ロード）があるので、確実に標準 ast を使いたいときはそれを使うか、`import ast as _ast` と alias を付けてシムを避ける。
- ファイルの読み込みは `open(path, "r", encoding="utf-8")`。パース失敗は `SyntaxError`/`OSError`/`ValueError` を捕捉して「スキップ」として扱う（`self/tools/extract_missing_hints.py` の `scan_file` が範例）。

## 2. 木の走査パターン

- 関数定義の列挙は `ast.walk(tree)` + `isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef))` フィルタ。
  - 参考: `self/tools/extract_missing_hints.py`（ast.walk + isinstance + 欠落判定）
  - 参考: `self/core/ast_finder.py`（find_functions。クラス内メソッドの kind 判定のために親ノード情報も見る）
- 直下の子だけ欲しい場合は `ast.iter_child_nodes(node)`（`self/tools/visualize_ast.py` の `ast_to_dict` が範例）。`ast.walk` との使い分け: 全関数を集めるなら walk、1 ノードの構造だけなら iter_child_nodes。
- `ast.walk` は Jupyter/既存テストで無関係行を誤認しない（文字列中の `def` やコメントを誤検出しない）点が重要。コメントや文字列リテラルからは関数を拾わない。

## 3. 関数定義の抽出

```python
for node in ast.walk(tree):
    if not isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
        continue
    kind = "async def" if isinstance(node, ast.AsyncFunctionDef) else "def"
    name = node.name
    lineno = node.lineno
    decorators = [d for d in node.decorator_list]
    for param in collect_all_params(node.args):   # 下記参照
        ...
    returns = node.returns                          # None なら戻り値未注釈
```

- 引数の全種を宣言順で集める（`self/tools/extract_missing_hints.py` の `collect_all_params`）:
  1. `args.posonlyargs`（Python 3.8+）
  2. `args.args`
  3. `args.vararg`（存在すれば `*` 付き）
  4. `args.kwonlyargs`
  5. `args.kwarg`（存在すれば `**` 付き）
  - デフォルト値やノーフォーマルパラメータは `param.arg` / `param.annotation` / `param.default_value` から取る。

## 4. 型ヒント欠落の検出

- パラメータ欠落: `param.annotation is None`
- 戻り値欠落: `node.returns is None`
- 完全注釈済み関数はスキップ: `if not missing_params and not missing_returns: continue`
- 結果のソートは `lineno` 昇順で安定表示（extract_missing_hints.py の `sort(key=...)`）。

## 5. 注釈の文字列化

- 第一選択: `ast.unparse(node)`（Python 3.9+; 3.8 にはない）。
- フォールバック: 例外時に `node` の型を見て短い文字列にする。**重要（過去の学び）**: `ast.Constant`（`None`/文字列注釈）の分岐を追加しないと単体テストで失敗する。`ast.unparse` に頼れないケースや `Constant` のみを拾うケースでは `repr(node.value)` を使う。
- `ast.Name` / `ast.Attribute` 等の個別ノード種別だけを処理すると落ちるので、基本は `ast.unparse` + Constant 分岐の保険。

## 6. 行番号・範囲

- 通常ノードは `node.lineno` / `node.end_lineno`。
- `ast.Module` は `lineno` を持たない（子供から範囲を計算する: `visualize_ast.py` の `_line_range`）。
- `end_lineno` は常に存在しないことがあるので `getattr(node, "end_lineno", None) or node.lineno` の保険。

## 7. 走査のスキップルール

- ディレクトリ走査は `os.walk` + `dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]` で `__pycache__`・`.git`・`logs`・`.harness-scratch` 等を除外。
- `.py` 拡張子のみ対象（`fn.endswith(".py")`）。
- スキャン対象が `__file__` 自身の場合は除外し自己スキャンを避ける（extract_missing_hints.py の main 参照）。

## 8. 安全フィルタの典型例（ hint_filter.py ）

- 候補の安全性判定: ① 既注釈 ② 戻り値注釈済み ③ `*args`/`**kwargs` ④ デフォルト値が複雑（Call/ListComp/List/Dict/Set/Lambda/BinOp 等は除外。リテラル定数は可） ⑤ デコレータ付き ⑥ 関数/引数見当たりません ⑦ 引数名が `self`。
- ルール化して `(ok: bool, reason: str)` を返す: `is_safe(source_code, func_name, arg_name)`。

## 9. よくある落とし穴

- `cwd`/`sys.path` 依存で `import ast` がシムへ寄る → 明示ロード or alias で回避。
- `ast.unparse` に頼れない環境では `Constant` 分岐を追加。
- `Module` を `walk` の対象に含めたり、`end_lineno` 非存在を前提にしない。
- 文字列・コメント中の `def` を拾わないため、必ず AST 節点を見る（正規表現や文字列一致はしない）。

## 参考ファイル

- `self/tools/extract_missing_hints.py` — 型ヒント欠落抽出の範例（walk + パラメータ収集 + 注釈文字列化）
- `self/core/ast_finder.py` — 関数定義抽出エンジン
- `self/tools/visualize_ast.py` — iter_child_nodes / ast_to_dict
- `self/hint_filter.py` — 候補安全フィルタ
- `self/test_ast_func_search.py` — AST 検索の単体テスト例
- `self/ast.py` — 標準 ast 互換シム（必要に応じた stdlib 明示ロード）
