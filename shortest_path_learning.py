# 最短経路を求めるグラフ探索アルゴリズム（BFS/Dijkstra）の学習用スクリプト
"""グラフ探索アルゴリズムの学習スクリプト。

BFS（幅優先探索）と Dijkstra 法で最短経路を求める関数を提供する。
"""

import heapq
from collections import deque


def shortest_path_bfs(graph, start, goal):
    """無重みグラフで start から goal への最短経路を BFS で求める。

    graph: dict[int, list[int]]  隣接リスト
    戻り値: 経路のリスト（経路がない場合は None）
    """
    if start == goal:
        return [start]
    visited = {start}
    queue = deque([(start, [start])])
    while queue:
        node, path = queue.popleft()
        for nxt in graph.get(node, []):
            if nxt == goal:
                return path + [nxt]
            if nxt not in visited:
                visited.add(nxt)
                queue.append((nxt, path + [nxt]))
    return None


def shortest_path_dijkstra(graph, start, goal):
    """重み付きグラフで start から goal への最短経路を Dijkstra 法で求める。

    graph: dict[node, list[(node, weight)]]  隣接リスト（重み付き）
    戻り値: (コスト, 経路のリスト)。経路がない場合は (inf, None)
    """
    dist = {start: 0}
    prev = {}
    heap = [(0, start)]
    visited = set()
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
        return float("inf"), None
    path = [goal]
    while path[-1] != start:
        path.append(prev[path[-1]])
    path.reverse()
    return dist[goal], path


def main():
    # 無重みグラフの例
    unweighted = {
        1: [2, 3],
        2: [4],
        3: [4, 5],
        4: [6],
        5: [6],
        6: [],
    }
    path = shortest_path_bfs(unweighted, 1, 6)
    print(f"BFS での最短経路（1 -> 6）: {path}")
    print(f"BFS 最短経路の長さ: {len(path) - 1}")

    # 重み付きグラフの例
    weighted = {
        "A": [("B", 4), ("C", 1)],
        "B": [("E", 5)],
        "C": [("B", 2), ("D", 4)],
        "D": [("E", 1)],
        "E": [],
    }
    cost, wpath = shortest_path_dijkstra(weighted, "A", "E")
    print(f"Dijkstra での最短経路（A -> E）: {wpath}")
    print(f"Dijkstra 最短経路のコスト: {cost}")

    # 経路が存在しない場合
    none_path = shortest_path_bfs(unweighted, 1, 99)
    print(f"経路が存在しない場合の戻り値: {none_path}")

    print("最短経路学習スクリプトのテスト完了")


if __name__ == "__main__":
    main()
