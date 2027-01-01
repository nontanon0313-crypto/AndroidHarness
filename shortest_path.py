# 役割: 作業場所の一番上から self/shortest_path.py を読み込むための互換ラッパー
"""作業場所の一番上から `from shortest_path import shortest_path` を通すためのラッパー。

実体は self/shortest_path.py。このファイルはその関数を再エクスポートするだけ。
"""

from self.shortest_path import shortest_path

__all__ = ["shortest_path"]
