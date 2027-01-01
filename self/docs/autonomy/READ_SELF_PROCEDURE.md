# 自分を読む手順書 (READ_SELF_PROCEDURE.md)

このドキュメントは、自律エージェントが自己のコードベースや状態を把握・解析するための手順をまとめたものです。
「自分を読む」とは、単にファイル内容を見るだけでなく、現在のタスク文脈、過去の失敗、依存関係、そして実行環境の状態を包括的に理解することを指します。

## 1. ファイル検索と探索 (File Search & Exploration)

 Exploring the file system is the first step to understanding the current state.

### 1.1 基本的なディレクトリ構造の把握
まず、ワークスペースのルートを確認し、主要なディレクトリを把握します。
- **Workspace Root**: 通常 `.` または指定されたパス。
- **Self Directory**: `self/`。自己修復や自己管理に関連するスクリプト、ドキュメント、設定が格納されている。
- **Docs Directory**: `self/docs/`。設計書、手順書、調査ノートが格納されている。
- **Scripts Directory**: `self/scripts/`。自動化や解析ためのユーティリティスクリプト。

**コマンド例:**
```bash
# 現在のディレクトリツリーを表示（深さ制限付き）
tree -L 2 .

# 特定のパターン（例：Pythonファイル）を検索
find . -name "*.py" -type f

# grep を使った内容検索（例：「依存関係」や「import」を探す）
grep -r "import" self/ --include="*.py"
```

### 1.2 無関係なファイルの除外
探索時は、ビルド生成物や一時ファイルを除外してノイズを減らします。
- 除外パターン: `.git/`, `__pycache__/`, `node_modules/`, `build/`, `.gradle/`

## 2. クラス・関数の抽出 (Extraction of Classes & Functions)

 コードの構造を把握するために、静的解析あるいはテキスト処理を行って定義を抽出します。

### 2.1 Pythonファイルの解析
Pythonのスクリプト（多くが `self/scripts/` にある）は、ドキュメント文字列（docstring）や関数定義を持っています。

**手順:**
1.  **Docstring の確認**: ファイル冒頭の `""" ... """` を読み、そのファイルの役割（Purpose）を確認する。
2.  **関数定義の抽出**: `def ` または `class ` で始まる行を正規表現でマッチさせる。

**実行例 (Shell):**
```bash
# 関数とクラスの定義行を抽出
grep -rE "^(def |class )" self/scripts/*.py
```

**実行例 (Pythonスクリプトを使用する場合):**
`ast` モジュールを使って安全に解析します。
```python
import ast
import os

def extract_definitions(file_path):
    with open(file_path, "r", encoding="utf-8") as f:
        try:
            tree = ast.parse(f.read())
        except SyntaxError:
            return []
    
    definitions = []
    for node in ast.walk(tree):
        if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef, ast.ClassDef)):
            definitions.append(f"{node.__class__.__name__}: {node.name}")
    return definitions

# 使用例
# print(extract_definitions("self/scripts/build_codemap.py"))
```

### 2.2 Kotlin/Javaファイルの解析 (Androidプロジェクトの場合)
`self/app/` 以下にあるAndroidソースコードは、Kotlin/Javaで書かれています。

**手順:**
1.  **CODEMAP.md の参照**: `self/scripts/build_codemap.py` ですでに生成されている `docs/CODEMAP.md` を最初に読む。ここにファイルごとの行数と主な宣言がまとめられている。
2.  **クラス抽出**: `grep -r "class " self/app/src/`

## 3. 依存関係の確認 (Dependency Check)

 自分が依存している外部ライブラリや、内部モジュール間の関係を把握します。

### 3.1 外部ライブラリ (Imports)
コードの先頭にある `import` 文を確認します。

**コマンド例:**
```bash
# .uniqueな import 文を抽出してソート
grep -rh "^import " self/ --include="*.py" | sort -u

# requirements.txt や pyproject.toml の確認（存在する場合）
cat self/requirements.txt 2>/dev/null || echo "No requirements.txt found"
```

### 3.2 内部依存関係 (Internal Dependencies)
あるモジュールがどのモジュールを呼び出しているかを追跡します。

**手順:**
1.  **Impact Analyzer の利用**: `self/scripts/impact_analyzer.py` （存在する場合）を実行し、特定の変更が影響範囲を分析する。
2.  **手動追跡**: 特定の関数名（例: `run_self_patch_pipeline`）で grep をかけ、呼び出し元（Caller）を探す。

```bash
# 例: "sandbox_run" がどこで使われているか
grep -r "sandbox_run" self/
```

## 4. 環境変数と状態の確認 (Environment & State)

 コードだけでなく、実行時の状態や設定も「自分」の一部です。

### 4.1 設定ファイルの読み込み
- `.env` や `config.json`, `.harness-self.json` などの設定ファイルを確認する。
- 環境変数 `HARNESS_SCRATCH`, `TMPDIR` 등이正しく設定されているか shells コマンド `env` で確認する。

### 4.2 ログと履歴の確認
過去の行動を思い出すために、ログディレクトリを確認します。
- `self/reports/`: 生成されたレポート
- `self/logs/`: 実行ログ
- `.harness-scratch/`: 一時ファイル

## 5. 手順の統合ワークフロー (Integrated Workflow)

「自分を読む」タスクを実行する際は、以下の順序で進めます。

1.  **[Context]** タスクの目的（例: "Create READ_SELF_PROCEDURE.md"）を再確認する。
2.  **[Scan]** `tree` や `ls` で関連ディレクトリ (`self/docs`, `self/scripts`) の現状を確認する。
3.  **[Read]** 既存の関連ドキュメント (`CODEMAP.md`, `SELF_MODIFY_GUIDE.md`) を読み、重複や矛盾がないか確認する。
4.  **[Extract]** 必要に応じて `grep` や `ast` を使い、コードの定義や依存関係を抽出する。
5.  **[Draft]** 抽出した情報と既存の知識を統合し、ドキュメントを作成する。
6.  **[Verify]** 作成したファイルの存在確認 (`file_exists`) と内容の妥当性を確認する。

## 6. 注意事项 (Caveats)

- **無限ループの回避**: 同じ `grep` や `ls` を結果が変わらない限り繰り返さない。
- **権限**: 読み取り専用の操作は freely 行うが、書き込み操作はタスクの完了条件に合致する場合のみ実行する。
- **エラー処理**: ファイルが見つからない場合やコマンドが失敗した場合は、無理に進めず、その事実を記録して別の方法（例: `find` の代わりに `search_files` ツール）を試す。

---
*Created by Autonomous Agent for Task: "自分を読む手順書のドラフト作成"*
