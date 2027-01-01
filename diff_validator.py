# 後方互換用シム。実装は self/diff_validator.py にある。
import importlib.util as _ilu
import os as _os

_self_dir = _os.path.join(_os.path.dirname(_os.path.abspath(__file__)), "self")
_spec = _ilu.spec_from_file_location("_diff_validator_impl", _os.path.join(_self_dir, "diff_validator.py"))
_mod = _ilu.module_from_spec(_spec)
_spec.loader.exec_module(_mod)

validate = _mod.validate

__all__ = ["validate"]
