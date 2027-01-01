# 役割: 「python3 self/ <ファイル>.py」で self/ 内の任意のツールを実行できるようにするエントリポイント。
import os
import sys

_here = os.path.dirname(os.path.abspath(__file__))

# 空白区切りの引数から .py ファイル名を探す（見つからなければ停止条件カウンタを既定にする）
_target = None
for arg in sys.argv[1:]:
    if arg.endswith(".py"):
        candidate = arg if os.path.isabs(arg) else os.path.join(_here, os.path.basename(arg))
        if os.path.exists(candidate):
            _target = candidate
            break
if _target is None:
    _target = os.path.join(_here, "停止条件カウンタ.py")

sys.argv = [_target]
with open(_target, "r", encoding="utf-8") as f:
    code = f.read()
exec(compile(code, _target, "exec"), {"__name__": "__main__", "__file__": _target})
