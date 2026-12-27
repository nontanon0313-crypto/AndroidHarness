package com.androidharness.app.automation

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** 定期評価の確認コマンドが、正しい答えに対して合格の文字を出すこと（試験そのものの誤りを CI で見つける）。 */
class BenchTest {
    private val answers = mapOf(
        "case_util.py" to """def to_camel(s):
    p=[x for x in s.split('_') if x]
    return (p[0]+''.join(w.capitalize() for w in p[1:])) if p else ''
""",
        "csv_sum.py" to """def sum_by(text,key,value):
    lines=[l for l in text.splitlines() if l.strip()];h=lines[0].split(',');r={}
    for l in lines[1:]:
        c=dict(zip(h,l.split(',')));r[c[key]]=r.get(c[key],0.0)+float(c[value])
    return r
""",
        "intervals.py" to """def merge(xs):
    out=[]
    for a,b in sorted(xs):
        if out and a<=out[-1][1]: out[-1][1]=max(out[-1][1],b)
        else: out.append([a,b])
    return out
""",
        "lru.py" to """from collections import OrderedDict
class LRU:
    def __init__(s,c): s.c=c; s.d=OrderedDict()
    def get(s,k):
        if k not in s.d: return None
        s.d.move_to_end(k); return s.d[k]
    def set(s,k,v):
        s.d[k]=v; s.d.move_to_end(k)
        if len(s.d)>s.c: s.d.popitem(last=False)
""",
        "report.py" to """import json,sys
t={}
for e in json.load(open(sys.argv[1])): t[e['cat']]=t.get(e['cat'],0)+e['n']
for k,v in sorted(t.items(),key=lambda x:-x[1]): print(k, int(v) if float(v).is_integer() else v)
""",
        "calc.py" to """def calc(s: str) -> float:
    toks = []
    i = 0
    s = s.replace(' ', '').replace('\t', '')
    while i < len(s):
        c = s[i]
        if c.isdigit() or c == '.':
            j = i
            while j < len(s) and (s[j].isdigit() or s[j] == '.'):
                j += 1
            num = s[i:j]
            if num.count('.') > 1 or num == '.':
                raise ValueError(num)
            toks.append(float(num)); i = j
        elif c in '+-*/()':
            toks.append(c); i += 1
        else:
            raise ValueError(c)
    pos = 0
    def peek():
        return toks[pos] if pos < len(toks) else None
    def take():
        nonlocal pos
        t = peek(); pos += 1; return t
    def expr():
        v = term()
        while peek() in ('+', '-'):
            op = take(); r = term()
            v = v + r if op == '+' else v - r
        return v
    def term():
        v = factor()
        while peek() in ('*', '/'):
            op = take(); r = factor()
            if op == '*': v = v * r
            else:
                if r == 0: raise ZeroDivisionError
                v = v / r
        return v
    def factor():
        t = peek()
        if t == '-': take(); return -factor()
        if t == '+': take(); return factor()
        if t == '(':
            take(); v = expr()
            if take() != ')': raise ValueError('paren')
            return v
        if isinstance(t, float): take(); return t
        raise ValueError('unexpected')
    if not toks: raise ValueError('empty')
    v = expr()
    if pos != len(toks): raise ValueError('trailing')
    return float(v)
""",
        "topo.py" to """import heapq
def order(deps):
    nodes = set(deps)
    for v in deps.values(): nodes.update(v)
    indeg = {n: 0 for n in nodes}; out = {n: [] for n in nodes}
    for k, pre in deps.items():
        for p in set(pre):
            out[p].append(k); indeg[k] += 1
    h = [n for n in nodes if indeg[n] == 0]; heapq.heapify(h); res = []
    while h:
        n = heapq.heappop(h); res.append(n)
        for m in out[n]:
            indeg[m] -= 1
            if indeg[m] == 0: heapq.heappush(h, m)
    if len(res) != len(nodes): raise ValueError('cycle')
    return res
""",
        "graph.py" to """import heapq
def shortest(edges, start, goal):
    g = {}
    for line in edges.splitlines():
        p = line.split()
        if not p: continue
        a, b, w = p[0], p[1], float(p[2])
        g.setdefault(a, []).append((b, w))
    if start == goal: return (0.0, [start])
    dist = {start: 0.0}; prev = {}; h = [(0.0, start)]; seen = set()
    while h:
        d, u = heapq.heappop(h)
        if u in seen: continue
        seen.add(u)
        if u == goal: break
        for v, w in g.get(u, []):
            nd = d + w
            if nd < dist.get(v, float('inf')):
                dist[v] = nd; prev[v] = u; heapq.heappush(h, (nd, v))
    if goal not in dist: return (float('inf'), [])
    path = [goal]
    while path[-1] != start: path.append(prev[path[-1]])
    return (dist[goal], path[::-1])
""",
        "limiter.py" to """import time
from collections import defaultdict, deque
class Limiter:
    def __init__(self, n, per, clock=time.monotonic):
        self.n, self.per, self.clock = n, per, clock
        self.hits = defaultdict(deque)
    def allow(self, key):
        now = self.clock(); q = self.hits[key]
        while q and q[0] <= now - self.per: q.popleft()
        if len(q) < self.n:
            q.append(now); return True
        return False
""",
        "rx.py" to """def match(pattern: str, text: str) -> bool:
    toks = []
    for ch in pattern:
        if ch in '*+?':
            if not toks or toks[-1][1] is not None: raise ValueError('bad quantifier')
            toks[-1] = (toks[-1][0], ch)
        else:
            toks.append((ch, None))
    from functools import lru_cache
    @lru_cache(None)
    def m(i, j):
        if i == len(toks): return j == len(text)
        c, q = toks[i]
        ok = j < len(text) and (c == '.' or c == text[j])
        if q is None: return ok and m(i + 1, j + 1)
        if q == '?': return m(i + 1, j) or (ok and m(i + 1, j + 1))
        if q == '*': return m(i + 1, j) or (ok and m(i, j + 1))
        if q == '+': return ok and (m(i + 1, j + 1) or m(i, j + 1))
    return m(0, 0)
""",
        "jobs.py" to """from functools import lru_cache
import bisect
def best(jobs):
    js = sorted(jobs, key=lambda j: (j[1], j[2], j[0]))
    starts = [j[1] for j in js]
    @lru_cache(None)
    def f(i):
        if i >= len(js): return (0, ())
        skip = f(i + 1)
        n, s, e, p = js[i]
        k = bisect.bisect_left(starts, e, i + 1)
        t = f(k); take = (t[0] + p, (n,) + t[1])
        if take[0] != skip[0]: return take if take[0] > skip[0] else skip
        return take if list(take[1]) < list(skip[1]) else skip
    tot, names = f(0)
    return (tot, list(names))
""",
        "sudoku.py" to """def solve(grid):
    g = [row[:] for row in grid]
    if len(g) != 9 or any(len(r) != 9 for r in g): return None
    rows = [set() for _ in range(9)]; cols = [set() for _ in range(9)]; boxes = [set() for _ in range(9)]
    empty = []
    for r in range(9):
        for c in range(9):
            v = g[r][c]
            if v == 0: empty.append((r, c)); continue
            b = (r // 3) * 3 + c // 3
            if not (1 <= v <= 9) or v in rows[r] or v in cols[c] or v in boxes[b]: return None
            rows[r].add(v); cols[c].add(v); boxes[b].add(v)
    def bt():
        if not empty: return True
        best_i, best_opts = None, None
        for i, (r, c) in enumerate(empty):
            opts = [v for v in range(1, 10) if v not in rows[r] and v not in cols[c] and v not in boxes[(r // 3) * 3 + c // 3]]
            if best_opts is None or len(opts) < len(best_opts):
                best_i, best_opts = i, opts
                if not opts: return False
        r, c = empty.pop(best_i); b = (r // 3) * 3 + c // 3
        for v in best_opts:
            g[r][c] = v; rows[r].add(v); cols[c].add(v); boxes[b].add(v)
            if bt(): return True
            rows[r].discard(v); cols[c].discard(v); boxes[b].discard(v)
        g[r][c] = 0; empty.insert(best_i, (r, c))
        return False
    return g if bt() else None
""",
        "r_kotlin.txt" to "2026-06-03\nhttps://kotlinlang.org/docs/releases.html\n",
        "r_sqlite.txt" to "32766\nhttps://www.sqlite.org/limits.html\n",
        "r_http.txt" to "Misdirected Request\nhttps://www.rfc-editor.org/rfc/rfc9110.html\n",
        "stats_util.py" to """def moving_average(xs,n):
    if n<1: raise ValueError
    return [sum(xs[i:i+n])/n for i in range(len(xs)-n+1)] if len(xs)>=n else []
""",
    )

    @Test fun everyCheckPassesWithReferenceAnswers() {
        assumeTrue(runCatching { ProcessBuilder("python3", "--version").start().waitFor() == 0 }.getOrDefault(false))
        val root = kotlin.io.path.createTempDirectory("bench").toFile()
        val dir = File(root, "bench/r").apply { mkdirs() }
        answers.forEach { (name, code) -> File(dir, name).writeText(code) }
        for (p in Bench.PROBLEMS) {
            val proc = ProcessBuilder("bash", "-c", p.check("bench/r")).directory(root).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText(); val code = proc.waitFor()
            assertTrue("${p.key}: exit=$code $out", code == 0 && out.contains("BENCH-OK-${p.key}"))
        }
        root.deleteRecursively()
    }

    @Test fun everyCheckFailsWithoutAnswers() {
        assumeTrue(runCatching { ProcessBuilder("python3", "--version").start().waitFor() == 0 }.getOrDefault(false))
        val root = kotlin.io.path.createTempDirectory("bench0").toFile()
        File(root, "bench/r").mkdirs()
        for (p in Bench.PROBLEMS) {
            val proc = ProcessBuilder("bash", "-c", p.check("bench/r")).directory(root).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText(); val code = proc.waitFor()
            // 確認用アプリは「終了コード 0 かつ出力に文字を含む」で合格にする。Python 3.13 以降は誤りの表示に -c のコード
            // （合格の文字を含む）を出すので、文字だけでなく終了コードで不合格を確かめる。
            assertTrue("${p.key}: exit=$code $out", code != 0)
        }
        root.deleteRecursively()
    }

    @Test fun passAtKEstimates() {
        org.junit.Assert.assertEquals(1.0, Bench.passAtK(3, 3, 1), 1e-9)
        org.junit.Assert.assertEquals(0.0, Bench.passAtK(3, 0, 3), 1e-9)
        org.junit.Assert.assertEquals(1.0 / 3, Bench.passAtK(3, 1, 1), 1e-9)
        org.junit.Assert.assertEquals(1.0, Bench.passAtK(3, 1, 3), 1e-9)
        org.junit.Assert.assertEquals(2.0 / 3, Bench.passAtK(3, 1, 2), 1e-9)
    }

    @Test
    fun weakProblemsListsFailedAndNotFirstPassFromRecentRuns() {
        val ok = "完了"; val ng = "失敗"
        val rows = listOf(
            Triple("bench-2612250000-regex", ng, false),          // 古い回（4 回前）は数えない
            Triple("bench-2612260100-regex", ng, false),
            Triple("bench-2612260100-case", ok, true),
            Triple("bench-2612260200-expr", ok, false),
            Triple("bench-2612260200-regex", ok, true),
            Triple("bench-m2612260300-regex-0", ng, false),
            Triple("bench-m2612260300-regex-1", ok, true),
            Triple("bench-m2612260300-jobs-2", "未着手", null),      // 終わっていない作業は数えない
        )
        val r = Bench.weakProblems(rows, runsBack = 3)
        assertTrue(r.toString(), r.size == 2)
        assertTrue(r[0], r[0].startsWith("簡単な正規表現の一致（難しさ 3）：4 回中 失敗 2・1 回目で不合格 0"))
        assertTrue(r[1], r[1].startsWith("式の文字列を計算する関数（難しさ 2）：1 回中 失敗 0・1 回目で不合格 1"))
    }
}
