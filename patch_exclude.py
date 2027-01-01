"""patch_exclude のトップレベルエイリアス：self/patch_exclude.py を作業場所の一番上から import 可能にする。"""
from self.patch_exclude import load_excludes, is_excluded  # noqa: F401

__all__ = ["load_excludes", "is_excluded"]
