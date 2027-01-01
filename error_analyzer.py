# 役割: 検証失敗メッセージのエラー種別抽出（実体は self/tools/error_analyzer.py）。
#       確認命令が作業場所の一番上から `from error_analyzer import classify_error`
#       で読めるようにするためのラッパ（原本の場所変更なし）。

import importlib.util as _ilu
import sys as _sys
from pathlib import Path as _Path

_IMPL_PATH = _Path(__file__).resolve().parent / "self" / "tools" / "error_analyzer.py"

if not _IMPL_PATH.exists():  # 原本が見つかったら読み込んで再エクスポート
    raise ImportError(f"error_analyzer 実体が見つかりません: {_IMPL_PATH}")

_spec = _ilu.spec_from_file_location("_error_analyzer_impl", _IMPL_PATH)
if _spec is None or _spec.loader is None:
    raise ImportError(f"error_analyzer 実体を読み込めません: {_IMPL_PATH}")
_impl = _ilu.module_from_spec(_spec)
_sys.modules["_error_analyzer_impl"] = _impl
_spec.loader.exec_module(_impl)

# 公開 API をこの名前空間へ再公開
classify_error = _impl.classify_error
match_categories = getattr(_impl, "match_categories", None)
scan_failure_report = _impl.scan_failure_report
get_fix_policy = _impl.get_fix_policy
build_retry_prompt = _impl.build_retry_prompt
CATEGORY_CODE_MAP = _impl.CATEGORY_CODE_MAP
FIX_POLICY = _impl.FIX_POLICY
