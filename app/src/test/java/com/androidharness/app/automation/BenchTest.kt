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
}
