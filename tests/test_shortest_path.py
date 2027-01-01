# 役割: shortest_path_typed.py の型ヒント付き最短経路関数の境界条件を unittest で検証する
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from shortest_path_typed import (  # noqa: E402
    all_pairs_shortest_path,
    bfs_shortest_path,
    dijkstra_shortest_path,
)

# 接続された無重みグラフ: 1-2-4-6, 1-3-4, 3-5-6
CONNECTED = {1: [2, 3], 2: [4], 3: [4, 5], 4: [6], 5: [6], 6: []}
# 切断されたグラフ: {1,2} と {3} は分かれている
DISCONNECTED = {1: [2], 2: [1], 3: []}
# 切断された重み付きグラフ: "X" と "Y" は分かれている
WEIGHTED_DISCONNECTED = {"X": [("X2", 1)], "X2": [], "Y": []}
# 重み付きグラフ（Dijkstra の定番例）
WEIGHTED = {
    "A": [("B", 4), ("C", 1)],
    "B": [("E", 5)],
    "C": [("B", 2), ("D", 4)],
    "D": [("E", 1)],
    "E": [],
}


class TestBfsShortestPath(unittest.TestCase):
    def test_basic_path(self):
        path = bfs_shortest_path(CONNECTED, 1, 6)
        self.assertIsNotNone(path)
        assert path is not None
        self.assertEqual(path[0], 1)
        self.assertEqual(path[-1], 6)
        self.assertEqual(len(path), 4)  # 最短は 1->2->4->6 など 3 hops

    def test_start_equals_goal(self):
        self.assertEqual(bfs_shortest_path(CONNECTED, 3, 3), [3])

    def test_disconnected_returns_none(self):
        self.assertIsNone(bfs_shortest_path(DISCONNECTED, 1, 3))

    def test_empty_graph_returns_none(self):
        self.assertIsNone(bfs_shortest_path({}, "a", "b"))

    def test_start_equals_goal_on_empty_graph(self):
        # start==goal なら空グラフでも [start]（到達可能扱い）
        self.assertEqual(bfs_shortest_path({}, "a", "a"), ["a"])

    def test_missing_goal_node(self):
        self.assertIsNone(bfs_shortest_path(CONNECTED, 1, 99))


class TestDijkstraShortestPath(unittest.TestCase):
    def test_basic_cost_and_path(self):
        result = dijkstra_shortest_path(WEIGHTED, "A", "E")
        self.assertIsNotNone(result)
        cost, path = result  # type: ignore[misc]
        self.assertEqual(cost, 6.0)  # A->C->D->E = 1+4+1（A->C->B->E=8 より短い）
        self.assertEqual(path, ["A", "C", "D", "E"])

    def test_start_equals_goal(self):
        self.assertEqual(dijkstra_shortest_path(WEIGHTED, "A", "A"), (0.0, ["A"]))

    def test_disconnected_returns_none(self):
        self.assertIsNone(dijkstra_shortest_path(WEIGHTED_DISCONNECTED, "X", "Y"))

    def test_empty_graph_returns_none(self):
        self.assertIsNone(dijkstra_shortest_path({}, "a", "b"))

    def test_negative_weight_raises(self):
        graph = {"X": [("Y", -1)], "Y": []}
        with self.assertRaises(ValueError):
            dijkstra_shortest_path(graph, "X", "Y")

    def test_self_loop_non_negative_ignored(self):
        # 自己ループ（重み 0）は最短経路に影響しない
        graph = {"A": [("A", 0), ("B", 2)], "B": []}
        result = dijkstra_shortest_path(graph, "A", "B")
        self.assertIsNotNone(result)
        cost, path = result  # type: ignore[misc]
        self.assertEqual(cost, 2.0)
        self.assertEqual(path, ["A", "B"])


class TestAllPairsShortestPath(unittest.TestCase):
    def test_all_pairs_connected(self):
        result = all_pairs_shortest_path(WEIGHTED)
        self.assertEqual(result["A"]["E"], 6.0)  # A->C->D->E = 1+4+1（A->C->B->E=8）
        self.assertIsNone(result["E"]["A"])  # 有向なので逆は到達不能

    def test_all_pairs_empty(self):
        self.assertEqual(all_pairs_shortest_path({}), {})

    def test_all_pairs_disconnected(self):
        result = all_pairs_shortest_path(WEIGHTED_DISCONNECTED)
        self.assertIsNone(result["X"]["Y"])
        self.assertIsNotNone(result["X"]["X2"])


if __name__ == "__main__":
    unittest.main()
