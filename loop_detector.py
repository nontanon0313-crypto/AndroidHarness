#!/usr/bin/env python3
"""self/loop_detector.py のインポート用シム(ワークスペースルートから import できるようにする)。"""

import importlib.util
import os

_here = os.path.dirname(os.path.abspath(__file__))
_impl_path = os.path.join(_here, "self", "loop_detector.py")
_spec = importlib.util.spec_from_file_location("_loop_detector_impl", _impl_path)
_mod = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_mod)

globals().update(
    {k: v for k, v in vars(_mod).items() if not k.startswith("__")}
)
