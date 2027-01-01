# AST解析用最小パーサー：Pythonソースから関数定義と行番号を抽出する
import ast
import json
import sys

def parse_functions(filepath):
    """ファイル内の関数定義を抽出し、JSON形式で返す"""
    with open(filepath, "r", encoding="utf-8") as f:
        tree = ast.parse(f.read())

    functions = []
    for node in ast.walk(tree):
        if isinstance(node, ast.FunctionDef):
            # 関数の終了行番号を計算するための簡易ロジック
            # (astでは通常終了行がないため、子ノードの最大行番号などを考慮する必要があるが、
            #  今回は最小実装としてノードが存在する行範囲をベースにする)
            start_lineno = node.lineno
            end_lineno = node.end_lineno if hasattr(node, 'end_lineno') else node.lineno
            
            functions.append({
                "name": node.name,
                "start_lineno": start_lineno,
                "end_lineno": end_lineno
            })
    return json.dumps(functions, indent=2)

if __name__ == "__main__":
    if len(sys.argv) > 1:
        print(parse_functions(sys.argv[1]))
    else:
        # 自己テスト用: このファイル自体をパースする
        print(parse_functions(__file__))
