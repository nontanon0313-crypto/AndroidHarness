# 役割: self/ast_visualizer.py へのインポート互換 shim（ワークスペース直下からの `from ast_visualizer import dump_ast` 用）
"""self/ast_visualizer.py の実体をファイルパス経由で読み込んで再エクスポートする。"""

import importlib.util as _ilu
import os as _os

_HERE = _os.path.dirname(_os.path.abspath(__file__))
_SPEC = _ilu.spec_from_file_location(
    "_ast_visualizer_impl", _os.path.join(_HERE, "self", "ast_visualizer.py")
)
_impl = _ilu.module_from_spec(_SPEC)
_SPEC.loader.exec_module(_impl)

dump_ast = _impl.dump_ast
format_ast = _impl.format_ast
main = _impl.main

__all__ = ["dump_ast", "format_ast", "main"]
