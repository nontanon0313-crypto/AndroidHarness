# 役割: 型ヒント付きの最短経路関数（BFS と Dijkstra）と境界条件の処理を提供する
"""型ヒント付き最短経路関数の学習用モジュール。

BFS（無重み）と Dijkstra（重み付き）で最短経路を求める。
エッジケース（開始=終点、経路なし、空グラフ、負の重み）を安全に扱う。
"""

import heapq
from collections import deque
from typing import Dict, List, Optional, Tuple

Node = str
Weight = float


def bfs_shortest_path(
    graph: Dict[Node, List[Node]], start: Node, goal: Node
) -> Optional[List[Node]]:
    """無重みグラフで start から goal への最短経路を BFS で求める。

    graph: 隣接リスト {ノード: [隣接ノード, ...]}
    戻り値: 経路のノードリスト。経路が存在しない場合は None。
    境界条件:
      - start == goal のときは [start] を返す。
      - start / goal がグラフに存在しなくても探索は行い、経路がなければ None。
      - graph が空でも例外を投げず None を返す。
    """
    if start == goal:
        return [start]
    visited: set = {start}
    queue: deque = deque([(start, [start])])
    while queue:
        node, path = queue.popleft()
        for nxt in graph.get(node, []):
            if nxt == goal:
                return path + [nxt]
            if nxt not in visited:
                visited.add(nxt)
                queue.append((nxt, path + [nxt]))
    return None


def dijkstra_shortest_path(
    graph: Dict[Node, List[Tuple[Node, Weight]]], start: Node, goal: Node
) -> Optional[Tuple[Weight, List[Node]]]:
    """重み付きグラフで start から goal への最短経路を Dijkstra 法で求める。

    graph: 隣接リスト {ノード: [(隣接ノード, 重み), ...]}
    戻り値: (コスト, 経路のノードリスト)。経路が存在しない場合は None。
    境界条件:
      - start == goal のときは (0.0, [start]) を返す。
      - グラフが切断されており経路がない場合は None（inf ではない）。
      - 負の重みの辺が見つかったら ValueError（Dijkstra は非負重みが前提）。
      - graph が空でも例外を投げず None を返す。
    """
    for node, edges in graph.items():
        for _, w in edges:
            if w < 0:
                raise ValueError(
                    f"negative weight {w} on edge from {node!r}: "
                    "Dijkstra requires non-negative weights"
                )
    if start == goal:
        return (0.0, [start])
    dist: Dict[Node, Weight] = {start: 0.0}
    prev: Dict[Node, Node] = {}
    heap: List[Tuple[Weight, Node]] = [(0.0, start)]
    visited: set = set()
    while heap:
        d, node = heapq.heappop(heap)
        if node in visited:
            continue
        visited.add(node)
        if node == goal:
            break
        for nxt, w in graph.get(node, []):
            nd = d + w
            if nd < dist.get(nxt, float("inf")):
                dist[nxt] = nd
                prev[nxt] = node
                heapq.heappush(heap, (nd, nxt))
    if goal not in dist:
        return None
    path: List[Node] = [goal]
    while path[-1] != start:
        path.append(prev[path[-1]])
    path.reverse()
    return (dist[goal], path)


def all_pairs_shortest_path(
    graph: Dict[Node, List[Tuple[Node, Weight]]],
) -> Dict[Node, Dict[Node, Optional[Weight]]]:
    """全ノードペアの最短コストを求める。到達不能なペアは None。

    空グラフなら空の dict を返す（境界条件）。
    """
    result: Dict[Node, Dict[Node, Optional[Weight]]] = {}
    for node in graph:
        row: Dict[Node, Optional[Weight]] = {}
        for target in graph:
            found = dijkstra_shortest_path(graph, node, target)
            row[target] = found[0] if found is not None else None
        result[node] = row
    return result
