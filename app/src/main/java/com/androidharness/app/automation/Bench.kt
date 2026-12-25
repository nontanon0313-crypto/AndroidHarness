package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.HarnessApp
import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.TaskMetaEntity
import com.androidharness.app.data.db.WorkTaskEntity
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 定期評価（決まった試験問題）。12/23 利用者の了承（Anthropic の「以前できたことが今もできるか」を確かめる評価）。
 *
 * 毎回同じ 6 問を、普段の作業と同じ経路（作業の割り当て・モデル選び・確認用アプリ）で解かせ、
 * ハーネスの版ごとに「合格・最初の確認で合格・使ったトークン・かかった時間」を記録する。
 * 改修の効果を、作業の中身の違いに左右されずに比べるためのもの（普段の作業は毎回中身が違うので比べられない）。
 *
 * - 回すのは 1 日 1 回か、ハーネスの版が変わって 6 時間たったときだけ（モデルの呼び出しを増やしすぎない）。
 * - 前の回の答えが残らないよう、回ごとに別のフォルダ（bench/<回>/）に作らせる。
 * - 確認は確認用アプリが python3 -c で隠れた試験を流して行う（作業役の自己申告では合格にしない）。
 * - 失敗しても「やり直し」や作業探しの対象にしない（試験の条件が変わるため）。
 */
object Bench {
    const val PARENT_ID = "goal-bench"
    const val PREFIX = "bench-"
    const val KIND = "BENCH"

    /** 試験問題。path は回ごとのフォルダからの相対。check は確認用アプリが流す。token は合格時に出す文字。 */
    data class Problem(val key: String, val title: String, val spec: String, val level: Int = 1, val check: (dir: String) -> String)

    // 12/23 定期点検：Python 3.13 は -c の誤りの表示に元の文を出すため、合格の印をそのまま書くと失敗でも印が出力に現れた
    // （BenchTest.everyCheckFailsWithoutAnswers が不合格）。印は 'BENCH-OK-'+'<key>' と分けて書く。
    private fun py(dir: String, module: String, body: String): String =
        "python3 -c \"import sys; sys.path.insert(0, '$dir'); from $module import *; $body\""

    val PROBLEMS = listOf(
        Problem("case", "定期評価：snake_case を camelCase に変える関数",
            "case_util.py に関数 to_camel(s: str) -> str を作る。'user_name_id' は 'userNameId'、先頭・末尾・連続の '_' は無視する（'__a__b_' は 'aB'）、空文字は空文字を返す。") { d ->
            py(d, "case_util", "assert to_camel('user_name_id')=='userNameId'; assert to_camel('__a__b_')=='aB'; assert to_camel('')==''; assert to_camel('x')=='x'; print('BENCH-OK-'+'case')")
        },
        Problem("avg", "定期評価：移動平均の関数",
            "stats_util.py に関数 moving_average(xs: list[float], n: int) -> list[float] を作る。長さ n の窓の平均を順に返す（[1,2,3,4], 2 → [1.5, 2.5, 3.5]）。n が 1 未満なら ValueError、要素数が n 未満なら空のリスト。") { d ->
            py(d, "stats_util", "assert moving_average([1,2,3,4],2)==[1.5,2.5,3.5]; assert moving_average([1],3)==[]; " +
                "__import__('unittest').TestCase().assertRaises(ValueError, moving_average, [1,2], 0); print('BENCH-OK-'+'avg')")
        },
        Problem("csv", "定期評価：CSV の文字列を項目ごとに合計する関数",
            "csv_sum.py に関数 sum_by(text: str, key: str, value: str) -> dict を作る。1 行目が見出しの CSV 文字列を読み、key 列ごとに value 列（数値）を合計した辞書を返す。空行は無視する。") { d ->
            py(d, "csv_sum", "t='name,amount\\na,1\\nb,2.5\\n\\na,3\\n'; r=sum_by(t,'name','amount'); assert r=={'a':4.0,'b':2.5}, r; print('BENCH-OK-'+'csv')")
        },
        Problem("merge", "定期評価：重なる区間をまとめる関数",
            "intervals.py に関数 merge(xs: list[list[int]]) -> list[list[int]] を作る。重なる・接する区間をまとめ、開始の昇順で返す（[[1,3],[2,6],[8,10],[10,12]] → [[1,6],[8,12]]）。入力の順番は揃っていない。") { d ->
            py(d, "intervals", "assert merge([[8,10],[1,3],[10,12],[2,6]])==[[1,6],[8,12]]; assert merge([])==[]; assert merge([[5,5]])==[[5,5]]; print('BENCH-OK-'+'merge')")
        },
        Problem("lru", "定期評価：容量つきの LRU キャッシュ",
            "lru.py にクラス LRU(capacity: int) を作る。get(k) は無ければ None、set(k, v) は容量を超えたら最も長く使われていないものを消す。get も「使った」に数える。") { d ->
            py(d, "lru", "c=LRU(2); c.set('a',1); c.set('b',2); assert c.get('a')==1; c.set('c',3); assert c.get('b') is None; assert c.get('a')==1 and c.get('c')==3; print('BENCH-OK-'+'lru')")
        },
        // 12/24 定期点検：この確認は 3 回とも不合格だった（ほかの 5 問は合格）。subprocess で sys.executable（python3 の実体）を
        // 直接起動しており、端末では W^X で直接は起動できない（python3 は shim が linker64 経由で呼ぶ。12/23 auto-d104a7da と同じ形）。
        // 作業役の答えの出来に関係なく落ちていたため、report.py を同じプロセスで runpy により動かし、出力を受け取って比べる。
        Problem("cli", "定期評価：JSON を読んで集計を出すコマンド",
            "report.py を作る。python3 report.py <入力.json> で、入力（[{\"cat\": 文字列, \"n\": 数値}, ...]）を cat ごとに合計し、合計の大きい順に「cat 合計」を 1 行ずつ出す（合計は整数なら整数で出す）。") { d ->
            "python3 -c \"import json, sys, os, io, runpy, contextlib; p=os.path.join('$d','in_check.json'); json.dump([{'cat':'x','n':1},{'cat':'y','n':5},{'cat':'x','n':2}], open(p,'w')); " +
                "sys.path.insert(0, '$d'); sys.argv=[os.path.join('$d','report.py'), p]; b=io.StringIO(); " +
                "exec('try:\\n with contextlib.redirect_stdout(b): runpy.run_path(sys.argv[0], run_name=\\'__main__\\')\\nexcept SystemExit as e:\\n assert e.code in (None, 0), e.code'); " +
                "o=b.getvalue().split(); assert o==['y','5','x','3'], o; print('BENCH-OK-'+'cli')\""
        },
        // 12/25 利用者の了承（Claude との性能比較・段階的に難しくなる問題集）：難しさ 2 の 4 問。仕様だけで解けるように書き、
        // 確認は仕様の範囲の隠れた試験。Claude（Claude Code）も同じ仕様・同じ確認で解いて比べる（docs/autonomy/COMPARISON.md）。
        Problem("expr", "定期評価（難しさ 2）：式の文字列を計算する関数",
            "calc.py に関数 calc(s: str) -> float を作る。四則演算（+ - * /）・括弧・単項マイナス・小数を含む式の文字列を計算して返す（'2*(3+4)-5/2' → 11.5、'-(1+2)*-3' → 9.0）。" +
            "演算子の優先順位は通常どおり（* / が + - より先、同じ強さは左から）。空白は無視する。式として正しくない文字列（'1+'、'(2'、'2a'）は ValueError、0 で割ったら ZeroDivisionError。eval・exec・compile は使わない。", 2) { d ->
            py(d, "calc", "T=__import__('unittest').TestCase(); assert calc('2*(3+4)-5/2')==11.5; assert calc('-(1+2)*-3')==9.0; assert calc(' 1 - 2 - 3 ')==-4.0; " +
                "assert calc('8/4/2')==1.0; assert abs(calc('0.1+0.2*3')-0.7)<1e-9; assert calc('((2))')==2.0; " +
                "[T.assertRaises(ValueError, calc, x) for x in ['1+','(2','2a','','()','2**3']]; T.assertRaises(ZeroDivisionError, calc, '1/(2-2)'); " +
                "src=open('$d/calc.py').read(); assert not any(w+'(' in src for w in ['eval','exec','compile']); print('BENCH-OK-'+'expr')")
        },
        Problem("topo", "定期評価（難しさ 2）：依存の順番を決める関数",
            "topo.py に関数 order(deps: dict[str, list[str]]) -> list[str] を作る。deps は「作業 → 先に終えるべき作業の一覧」。すべての作業（一覧にだけ出てくる作業も含む）を、先に終えるべきものが前に来る順で返す。" +
            "順番が一つに決まらないときは、その時点で始められるもののうち名前の辞書順で最も小さいものを先にする。依存が輪になっていたら ValueError。", 2) { d ->
            py(d, "topo", "T=__import__('unittest').TestCase(); assert order({'c':['a','b'],'b':['a']})==['a','b','c']; assert order({'b':[],'a':[]})==['a','b']; " +
                "assert order({'z':['y'],'x':[]})==['x','y','z']; assert order({})==[]; assert order({'d':['b','c'],'c':['a'],'b':['a']})==['a','b','c','d']; " +
                "T.assertRaises(ValueError, order, {'a':['b'],'b':['a']}); T.assertRaises(ValueError, order, {'a':['a']}); print('BENCH-OK-'+'topo')")
        },
        Problem("path", "定期評価（難しさ 2）：最短経路の関数",
            "graph.py に関数 shortest(edges: str, start: str, goal: str) -> tuple[float, list[str]] を作る。edges は 1 行に「A B 距離」（向きのある辺、距離は 0 以上の数）が並ぶ文字列（空行は無視）。" +
            "start から goal への最短距離と通る点の列を返す。たどり着けなければ (float('inf'), [])。start と goal が同じなら (0.0, [start])。", 2) { d ->
            py(d, "graph", "e='A B 4\\nA C 1\\n\\nC B 2\\nB D 1\\nC D 5\\nD A 1\\n'; r=shortest(e,'A','D'); assert r==(4.0,['A','C','B','D']), r; " +
                "assert shortest(e,'D','C')==(2.0,['D','A','C']); assert shortest(e,'A','Z')==(float('inf'),[]); assert shortest(e,'B','B')==(0.0,['B']); " +
                "assert shortest('X Y 0.5\\nY Z 0.25','X','Z')==(0.75,['X','Y','Z']); print('BENCH-OK-'+'path')")
        },
        Problem("limit", "定期評価（難しさ 2）：回数の制限",
            "limiter.py にクラス Limiter(n: int, per: float, clock=time.monotonic) を作る。allow(key: str) -> bool は、その key について直近 per 秒の間に許した回数が n 未満なら True を返して 1 回と数え、" +
            "そうでなければ False（数えない）。clock は引数なしで秒を返す関数で、試験では差し替える。key ごとに別々に数える。", 2) { d ->
            py(d, "limiter", "t=[0.0]; L=Limiter(2, 10, clock=lambda: t[0]); assert L.allow('a') and L.allow('a'); assert not L.allow('a'); assert L.allow('b'); " +
                "t[0]=5; assert not L.allow('a'); t[0]=10.5; assert L.allow('a'); assert L.allow('a'); assert not L.allow('a'); " +
                "t[0]=100; M=Limiter(1, 1, clock=lambda: t[0]); assert M.allow('k'); t[0]=100.5; assert not M.allow('k'); t[0]=101.5; assert M.allow('k'); print('BENCH-OK-'+'limit')")
        },
    )

    private fun prefs(c: Context) = c.getSharedPreferences("bench", Context.MODE_PRIVATE)

    /** 回す時期なら 6 問を登録する。作業探し（Discovery.maybeRun）から呼ぶ。 */
    suspend fun maybeSchedule(context: Context, now: Long = System.currentTimeMillis()) {
        val app = context.applicationContext as HarnessApp
        val dao = app.container.dao
        val open = dao.getAllWorkTasks().any { it.id.startsWith(PREFIX) && it.progressState !in FINISHED }
        if (open) return
        val p = prefs(context)
        val last = p.getLong("last_run", 0L)
        val sha = com.androidharness.app.BuildConfig.GIT_SHA
        val due = now - last > 24 * 60 * 60_000L || (p.getString("last_sha", null) != sha && now - last > 6 * 60 * 60_000L)
        if (!due) return
        if (dao.getWorkTask(PARENT_ID) == null) {
            dao.insertWorkTaskIfAbsent(WorkTaskEntity(id = PARENT_ID, parentId = TaskInbox.DEFAULT_PARENT, phase = null,
                title = "定期評価（決まった試験問題）", purpose = "ハーネスの版ごとに同じ問題を解かせ、改修の効果を同じ条件で比べる（12/23 利用者の了承）",
                completionCondition = "なし（続けて回す）", verificationMethod = null, progressState = WorkTimelineRepository.TASK_STATE_IN_PROGRESS,
                dependsOn = null, createdAt = now, updatedAt = now))
            dao.upsertTaskMeta(TaskMetaEntity(PARENT_ID, KIND, KIND, 0.5, 0.3, 0.3, 0.1, null, now))
        }
        val run = java.text.SimpleDateFormat("yyMMddHHmm", java.util.Locale.JAPAN).format(java.util.Date(now))
        for (pr in PROBLEMS) {
            val dir = "bench/$run"
            val id = "$PREFIX$run-${pr.key}"
            val checks = buildJsonObject {
                put("checks", buildJsonArray {
                    add(buildJsonObject { put("type", "command"); put("command", pr.check(dir)); put("text", "BENCH-OK-${pr.key}") })
                })
            }
            dao.insertWorkTaskIfAbsent(WorkTaskEntity(id = id, parentId = PARENT_ID, phase = 9, title = pr.title,
                purpose = "定期評価の問題。作業フォルダの $dir/ に作る（他の場所は触らない）。${pr.spec}",
                completionCondition = "$dir/ の中に作り、確認がすべて通ること", verificationMethod = checks.toString(),
                progressState = WorkTimelineRepository.TASK_STATE_NOT_STARTED, dependsOn = null, createdAt = now, updatedAt = now))
            dao.upsertTaskMeta(TaskMetaEntity(id, KIND, KIND, 0.5, 0.3, 0.3, 0.1, null, now))
        }
        val runs = (p.getString("runs", "").orEmpty().split(',').filter { it.isNotBlank() } + "$run:$sha").takeLast(60)
        p.edit().putLong("last_run", now).putString("last_sha", sha).putString("runs", runs.joinToString(",")).apply()
        ResumptionWorker.scheduleNow(context)
    }

    private val FINISHED = setOf(WorkTimelineRepository.TASK_STATE_COMPLETED, WorkTimelineRepository.TASK_STATE_FAILED)

    /** 回ごとの結果（書き戻し・ダッシュボード用）。数は実測（作業と確認の記録から数える）。 */
    suspend fun report(context: Context): JsonArray {
        val app = context.applicationContext as HarnessApp
        val dao = app.container.dao
        val tasks = dao.getAllWorkTasks().filter { it.id.startsWith(PREFIX) }
        val outcomes = runCatching { dao.outcomeEventsSince(0L) }.getOrDefault(emptyList()).filter { it.taskId.startsWith(PREFIX) }.groupBy { it.taskId }
        val runs = prefs(context).getString("runs", "").orEmpty().split(',').filter { ':' in it }.associate { it.substringBefore(':') to it.substringAfter(':') }
        return buildJsonArray {
            for ((run, ts) in tasks.groupBy { it.id.removePrefix(PREFIX).substringBefore('-') }.toSortedMap().entries.reversed().take(20)) {
                var tokens = 0L
                for (t in ts) t.sessionId?.let { sid -> tokens += runCatching { dao.usageEventsForSession(sid).first() }.getOrDefault(emptyList()).sumOf { it.inputTokens + it.outputTokens } }
                val done = ts.filter { it.progressState in FINISHED }
                val passed = ts.count { it.progressState == WorkTimelineRepository.TASK_STATE_COMPLETED }
                val firstPass = ts.count { t -> outcomes[t.id]?.minByOrNull { it.at }?.verified == true }
                val minutes = done.mapNotNull { t -> outcomes[t.id]?.filter { it.verified }?.minOfOrNull { it.at }?.let { (it - t.createdAt) / 60_000.0 } }
                add(buildJsonObject {
                    put("run", run); put("sha", runs[run] ?: "?"); put("problems", ts.size); put("finished", done.size)
                    put("passed", passed); put("firstPass", firstPass); put("tokens", tokens)
                    put("minutesToPassAvg", if (minutes.isEmpty()) JsonPrimitive(null as String?) else JsonPrimitive(Math.round(minutes.average() * 10) / 10.0))
                    put("note", "作成から確認に合格するまでの分（待ち時間を含む）。合格＝確認用アプリの試験に通った数")
                    put("detail", buildJsonArray { ts.sortedBy { it.id }.forEach { t -> add(JsonPrimitive("${t.id.substringAfterLast('-')}=${t.progressState}")) } })
                })
            }
        }
    }
}
