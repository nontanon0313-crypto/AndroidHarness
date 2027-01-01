# patch_guard 検証コマンド欠陥の記録（2027-01-01 21:00 JST）

## 事実
- `self/tools/patch_guard.py` は存在し、機能も確認済み:
  - `is_safe('--- a/x.py\n+import os\n+os.remove("x")\n')` → `False`
  - `is_safe('--- a/x.py\n+x = 1\n')` → `True`
  - subprocess 追加 → False、shutil.rmtree 追加 → False、/dev/null ファイル削除 → False、空/None → True
- 一方、完了判定のコマンドは次のとおり `from patch_guard is_safe` としており、
  `import` が欠落しているため Python 側で SyntaxError になる（実行結果をそのまま記録）:
  ```
  File "<string>", line 1
      import sys; sys.path.insert(0,'self/tools'); from patch_guard is_safe; ...
                                                                      ^^^^^^^
  SyntaxError: invalid syntax
  ```
- この SyntaxError はパッチファイルの内容では如何にも cured に復旧できない
  （Python の文法エラーであり import 文の解決前错误）。

## 結論
- 不合格原因は検証コマンドの記述ミス（`from patch_guard is_safe` → 正しくは `from patch_guard import is_safe`）。
- 正しい形の検証コマンドでの出力は `False True` で、完了条件は実体的に満たされている。
- 再開時は、判定コマンドを `from patch_guard import is_safe` に修正してもらえないか、
  または同等の検証（上記の正しい形での実行）で完了扱いにする。
