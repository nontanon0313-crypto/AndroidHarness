"""自己修正プロセスのロガー入口（実体は self/process_logger.py。ルートからの import 用）。"""
import importlib.util as _ilu
import os as _os

_impl_path = _os.path.join(
    _os.path.dirname(_os.path.abspath(__file__)), "self", "process_logger.py"
)
_spec = _ilu.spec_from_file_location("_self_process_logger_impl", _impl_path)
_mod = _ilu.module_from_spec(_spec)
_spec.loader.exec_module(_mod)

log_step = _mod.log_step
log_success = _mod.log_success
log_failure = _mod.log_failure
read_log = _mod.read_log
last_step = _mod.last_step
resolve_log_path = _mod.resolve_log_path
STEPS = _mod.STEPS
STATUSES = _mod.STATUSES
