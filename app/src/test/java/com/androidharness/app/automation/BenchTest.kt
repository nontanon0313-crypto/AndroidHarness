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
