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

    /** 調べる問題の確認：1 行目が答え（大文字小文字・前後の空白は無視）、2 行目からに決めた公式の場所の URL がある。 */
    private fun research(dir: String, file: String, answer: String, domains: List<String>, key: String): String =
        "python3 -c \"L=open('$dir/$file',encoding='utf-8').read().strip().split(chr(10)); assert L[0].strip().lower()=='${answer.lowercase()}', L[0]; " +
            "s=chr(10).join(L[1:]).lower(); assert any(x in s for x in ${domains.joinToString(",", "[", "]") { "'$it'" }}); print('BENCH-OK-'+'$key')\""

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
        // 12/25 利用者の了承「どれだけハーネスを動かせば Claude と同じになるか」：難しさ 3 の 3 問（Claude でも差が出る程度）。
        Problem("regex", "定期評価（難しさ 3）：簡単な正規表現の一致",
            "rx.py に関数 match(pattern: str, text: str) -> bool を作る。pattern が text 全体に一致すれば True。使える記号は「.」（任意の 1 文字）、「*」（直前の 1 文字か「.」の 0 回以上）、「+」（1 回以上）、「?」（0 回か 1 回）だけで、ほかの文字はその文字自身に一致する。re モジュールは使わない。pattern の先頭が * + ? のような正しくない pattern は ValueError。", 3) { d ->
            py(d, "rx", "T=__import__('unittest').TestCase(); assert match('a.c','abc') and not match('a.c','ac'); assert match('ab*c','ac') and match('ab*c','abbbc'); assert match('ab+c','abbc') and not match('ab+c','ac'); assert match('colou?r','color') and match('colou?r','colour') and not match('colou?r','colouur'); assert match('.*','') and match('.*x','abcx') and not match('a','aa'); assert match('a*a','aaa'); assert match('.+','z') and not match('.+',''); T.assertRaises(ValueError, match,'*a','a'); T.assertRaises(ValueError, match,'a**','a'); t0=__import__('time').time(); assert not match('a*'*20+'b','a'*40); assert __import__('time').time()-t0<5; src=open('$d/rx.py').read(); assert 'import re' not in src and 'from re' not in src; print('BENCH-OK-'+'regex')")
        },
        Problem("jobs", "定期評価（難しさ 3）：利益が最大になる仕事の組み合わせ",
            "jobs.py に関数 best(jobs: list[tuple[str, int, int, int]]) -> tuple[int, list[str]] を作る。各要素は (名前, 開始, 終了, 利益)。時間の重ならない（終了と開始が同じ時刻なら重ならないとみなす）仕事の組み合わせのうち、利益の合計が最大のものを選び、(合計, 名前の一覧を開始時刻の順) を返す。合計が同じ組み合わせが複数あるときは、名前の一覧（開始時刻の順）を辞書順で比べて最も小さいものを返す。空なら (0, [])。", 3) { d ->
            py(d, "jobs", "assert best([])==(0,[]); assert best([('a',1,3,5),('b',2,5,6),('c',3,6,5)])==(10,['a','c']); assert best([('x',0,10,7),('y',0,5,3),('z',5,10,4)])==(7,['x']); assert best([('b',0,1,1),('a',0,1,1)])==(1,['a']); assert best([('p',1,2,2),('q',2,3,2),('r',1,3,4)])==(4,['p','q']); print('BENCH-OK-'+'jobs')")
        },
        Problem("sudoku", "定期評価（難しさ 3）：数独を解く",
            "sudoku.py に関数 solve(grid: list[list[int]]) -> list[list[int]] | None を作る。9×9 の数独（0 は空き）を解いた新しい盤を返す（元の盤は変えない）。解が無い・最初から矛盾している（同じ行・列・3×3 に同じ数字）なら None。解が複数あるときはどれか 1 つ。どんな盤でも 10 秒以内に答える。", 3) { d ->
            py(d, "sudoku", "h=[[8,0,0,0,0,0,0,0,0],[0,0,3,6,0,0,0,0,0],[0,7,0,0,9,0,2,0,0],[0,5,0,0,0,7,0,0,0],[0,0,0,0,4,5,7,0,0],[0,0,0,1,0,0,0,3,0],[0,0,1,0,0,0,0,6,8],[0,0,8,5,0,0,0,1,0],[0,9,0,0,0,0,4,0,0]]; import time; t0=time.time(); r=solve(h); el=time.time()-t0; N=list(range(1,10)); assert r and all(sorted(x)==N for x in r) and all(sorted(c)==N for c in zip(*r)) and all(sorted(r[a+i][b+j] for i in range(3) for j in range(3))==N for a in (0,3,6) for b in (0,3,6)); assert all(h[i][j] in (0,r[i][j]) for i in range(9) for j in range(9)) and h[0][1]==0 and el<10; b=[x[:] for x in h]; b[0][1]=8; assert solve(b) is None; print('BENCH-OK-'+'sudoku')")
        },
        // 12/28 利用者「自律的な進化には世の中の情報を収集する能力も必要。情報収集能力も鍛えたい」：難しさ 4（調べる）の 3 問。
        // 答えは公式の文書で 12/28 に確かめた。web_search・web_fetch で調べ、1 行目に答え、2 行目から読んだページの URL を書く。
        // 古い学習のモデルが知らない新しい事実（Kotlin 2.4.0 は 2026/06/03）を混ぜ、調べずに当てられないようにする。
        Problem("rkotlin", "定期評価（難しさ 4・調べる）：Kotlin 2.4.0 の公開日",
            "Kotlin の公式の文書（kotlinlang.org）か公式の GitHub（github.com/JetBrains/kotlin）で、Kotlin 2.4.0 が公開された日を調べる。r_kotlin.txt の 1 行目に YYYY-MM-DD の形で日付だけを書き、2 行目から読んだページの URL を 1 行に 1 つ書く。", 4) { d ->
            research(d, "r_kotlin.txt", "2026-06-03", listOf("kotlinlang.org", "github.com/jetbrains/kotlin"), "rkotlin")
        },
        Problem("rsqlite", "定期評価（難しさ 4・調べる）：SQLite の変数の数の上限",
            "SQLite の公式の文書（sqlite.org）で、バージョン 3.32.0 以降の SQLITE_MAX_VARIABLE_NUMBER の既定値を調べる。r_sqlite.txt の 1 行目に数字だけを書き、2 行目から読んだページの URL を 1 行に 1 つ書く。", 4) { d ->
            research(d, "r_sqlite.txt", "32766", listOf("sqlite.org"), "rsqlite")
        },
        Problem("rhttp", "定期評価（難しさ 4・調べる）：HTTP 421 の名前",
            "HTTP の仕様 RFC 9110 で、状態コード 421 の名前（英語）を調べる。r_http.txt の 1 行目に名前だけ（例：Not Found）を書き、2 行目から読んだページの URL（rfc-editor.org・ietf.org・httpwg.org のどれか）を 1 行に 1 つ書く。", 4) { d ->
            research(d, "r_http.txt", "misdirected request", listOf("rfc-editor.org", "ietf.org", "httpwg.org"), "rhttp")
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

    /** 多モデルの回で、1 問を何個のモデルで解かせるか。 */
    const val MULTI_K = 3
    private const val MULTI_EVERY_MS = 48 * 60 * 60_000L

    /**
     * 12/25 利用者の了承「どれだけハーネスを動かせば Claude と同じパフォーマンスになるか（複数モデルを使ってよい）」：
     * 2 日に 1 回、全問を [MULTI_K] 個の別々のモデル（別々の提供元から、切り替え先の並びの上から）で 1 回ずつ解かせ、
     * 問題ごとに「k 個のモデルで試せば 1 つ以上合格する割合（pass@k）」を出す。回ごとに別のフォルダ（bench/<回>-<i>/）。
     * どのモデルで始めるかは [forcedModel] で決め、普段の作業のモデル選びには関わらない。
     */
    suspend fun maybeScheduleMulti(context: Context, now: Long = System.currentTimeMillis()) {
        val app = context.applicationContext as HarnessApp
        val dao = app.container.dao
        if (dao.getAllWorkTasks().any { it.id.startsWith(PREFIX) && it.progressState !in FINISHED }) {
            runCatching { reassignStuck(context, now) }
            return
        }
        val p = prefs(context)
        if (now - p.getLong("last_multi", 0L) < MULTI_EVERY_MS || dao.getWorkTask(PARENT_ID) == null) return
        val s = app.container.settings.settings.first()
        val configs = app.container.providers.providers.first()
        val picks = buildList {
            val seen = HashSet<String>()
            val order = (listOfNotNull(s.activeProviderId?.let { a -> s.activeModel?.let { a to it } }) + s.fallbackPolicy.targets.map { it.providerId to it.model }).distinct()
            for ((pid, model) in order) {
                if (size >= MULTI_K || pid in seen) continue
                if (configs.none { it.id == pid && it.enabled } || app.container.providers.apiKey(pid).isNullOrBlank() && pid != com.androidharness.app.llm.HarnessProvider.ID) continue
                if (com.androidharness.app.llm.ModelCooldown.isCooling(pid, model)) continue
                seen += pid; add(pid to model)
            }
        }
        if (picks.size < 2) return
        val run = "m" + java.text.SimpleDateFormat("yyMMddHHmm", java.util.Locale.JAPAN).format(java.util.Date(now))
        val force = p.edit()
        for ((i, pm) in picks.withIndex()) for (pr in PROBLEMS) {
            val dir = "bench/$run-$i"
            val id = "$PREFIX$run-${pr.key}-$i"
            val checks = buildJsonObject { put("checks", buildJsonArray {
                add(buildJsonObject { put("type", "command"); put("command", pr.check(dir)); put("text", "BENCH-OK-${pr.key}") }) }) }
            dao.insertWorkTaskIfAbsent(WorkTaskEntity(id = id, parentId = PARENT_ID, phase = 9, title = pr.title + "（多モデル ${i + 1}）",
                purpose = "定期評価の問題。作業フォルダの $dir/ に作る（他の場所は触らない）。${pr.spec}",
                completionCondition = "$dir/ の中に作り、確認がすべて通ること", verificationMethod = checks.toString(),
                progressState = WorkTimelineRepository.TASK_STATE_NOT_STARTED, dependsOn = null, createdAt = now, updatedAt = now))
            dao.upsertTaskMeta(TaskMetaEntity(id, KIND, KIND, 0.5, 0.3, 0.3, 0.1, null, now))
            force.putString("force_$id", "${pm.first}|${pm.second}")
        }
        val runs = (p.getString("runs", "").orEmpty().split(',').filter { it.isNotBlank() } + "$run:${com.androidharness.app.BuildConfig.GIT_SHA}").takeLast(60)
        force.putLong("last_multi", now).putString("runs", runs.joinToString(",")).putString("multi_models_$run", picks.joinToString(",") { "${it.first}|${it.second}" }).apply()
        ResumptionWorker.scheduleNow(context)
    }

    /**
     * 12/28：多モデルの回で、決めたモデルが休み中のまま回の作成から [STUCK_MS] たち、その番の問題が 1 つも終わっていなければ、
     * その番（bench/<回>-<i>/）の残りを、この回で使っていない提供元の休んでいないモデルに替える。
     * 12/28 00:30 の回は 1 番目のモデルが 9 時間休みになり、回が 6 時間終わらず比べる数字が止まった。
     * 番の途中で混ざらないよう、1 つでも終わった番は番のモデルを替えない。替えたら multi_models_<回> も書き換え、featureUsage の benchReassign に数える。
     * 1 つでも終わった番は、残りの問題で決めたモデルが休み中のものだけを使っていない提供元のモデルに替え、benchReassignTask に数える。
     */
    suspend fun reassignStuck(context: Context, now: Long = System.currentTimeMillis()) {
        val app = context.applicationContext as HarnessApp
        val dao = app.container.dao
        val p = prefs(context)
        val run = p.getString("runs", "").orEmpty().split(',').lastOrNull { it.startsWith("m") }?.substringBefore(':') ?: return
        val picks = p.getString("multi_models_$run", "").orEmpty().split(',').filter { it.isNotBlank() }.toMutableList()
        if (picks.isEmpty()) return
        val tasks = dao.getAllWorkTasks().filter { it.id.startsWith("$PREFIX$run-") }
        val started = tasks.minOfOrNull { it.createdAt } ?: return
        if (now - started < STUCK_MS) return
        val s = app.container.settings.settings.first()
        val configs = app.container.providers.providers.first()
        val edit = p.edit()
        val pending = HashMap<String, String>()
        var changed = false
        val strong = runCatching { app.container.modelScout.strength() }.getOrNull()
        val order by lazy { usableOrder(app, s, configs).let { l -> if (strong == null) l else l.sortedByDescending { strong(it.second) } } }
        for ((i, pm) in picks.withIndex()) {
            val pid = pm.substringBefore('|'); val model = pm.substringAfter('|')
            val mine = tasks.filter { it.id.endsWith("-$i") }
            val used = picks.map { it.substringBefore('|') }.toSet()
            if (mine.isNotEmpty() && mine.any { it.progressState in FINISHED }) {
                // 12/28 09:32：途中まで終わった番の残り（12/28 00:30 の回は 3 問）が、決めたモデルの休みで 12 時間の期限まで待ち続けた。
                // 番のモデル（models の数字）は替えず、残りの問題だけを使っていない提供元のモデルに替える（問題ごとの pass@k は別々のモデルのまま）。
                for (t in mine.filter { it.progressState !in FINISHED }) {
                    val cur = p.getString("force_${t.id}", pm) ?: pm
                    if (!com.androidharness.app.llm.ModelCooldown.isCooling(cur.substringBefore('|'), cur.substringAfter('|'))) continue
                    // 同じ問題の別の番に替えた提供元も避ける（同じ問題を同じモデルで 2 回解かせない）。
                    val key = t.id.substringBeforeLast('-')
                    val sibling = tasks.filter { it.id != t.id && it.id.substringBeforeLast('-') == key }
                        .mapNotNull { (pending["force_${it.id}"] ?: p.getString("force_${it.id}", null))?.substringBefore('|') }.toSet()
                    // 01/01 05:32 定期点検（E-1g）：替え先を選ばれている順の先頭にしていたので、m2701010101 の rhttp-0 が
                    // 1.7B の小さいモデル（liquid/lfm-3-1.7b）に替わり、調べ物の確認に落ち続けて回が 4.5 時間終わらなかった。
                    // 残りの問題を確実に終わらせるための替えなので、使える中で強さ（ModelScout.strength）の高い順に選ぶ。
                    val alt = order.firstOrNull { it.first !in used && it.first !in sibling } ?: continue
                    pending["force_${t.id}"] = "${alt.first}|${alt.second}"
                    edit.putString("force_${t.id}", "${alt.first}|${alt.second}"); changed = true
                    FeatureUsage.hit("benchReassignTask", now)
                }
                continue
            }
            if (mine.isEmpty() || !com.androidharness.app.llm.ModelCooldown.isCooling(pid, model)) continue
            val next = usableOrder(app, s, configs).firstOrNull { it.first !in used } ?: continue
            val v = "${next.first}|${next.second}"
            for (t in mine) edit.putString("force_${t.id}", v)
            picks[i] = v; changed = true
            FeatureUsage.hit("benchReassign", now)
        }
        if (changed) edit.putString("multi_models_$run", picks.joinToString(",")).apply()
    }

    private const val STUCK_MS = 3 * 60 * 60_000L

    /** 選ばれているモデル→切り替え先の順で、有効・キーあり・休んでいないもの（提供元|モデル）。 */
    private fun usableOrder(app: HarnessApp, s: com.androidharness.app.data.AppSettings,
                            configs: List<com.androidharness.app.llm.ProviderConfig>): List<Pair<String, String>> =
        (listOfNotNull(s.activeProviderId?.let { a -> s.activeModel?.let { a to it } }) + s.fallbackPolicy.targets.map { it.providerId to it.model }).distinct()
            .filter { (pid, model) ->
                configs.any { it.id == pid && it.enabled } &&
                    (pid == com.androidharness.app.llm.HarnessProvider.ID || !app.container.providers.apiKey(pid).isNullOrBlank()) &&
                    !com.androidharness.app.llm.ModelCooldown.isCooling(pid, model)
            }

    /**
     * 多モデルの回の問題なら、決めたモデル（提供元|モデル）を返す。作られて 12 時間たったら決めない（休み続けるモデルで止まらないよう）。
     * 12/30 04:32：作られて [STUCK_MS] たっても決めたモデルが休み中なら決めない（いつもの選び方で動かす）。12/30 00:31 の回の最後の 1 問
     * （expr-1）が、替え先（benchReassignTask 33 回）も次々休みになって 3.9 時間終わらず、比べる数字が止まっていた。使ったモデルは
     * featureUsage の benchForceReleased に数える。
     */
    fun forcedModel(context: Context, task: WorkTaskEntity, now: Long = System.currentTimeMillis()): Pair<String, String>? {
        if (!task.id.startsWith(PREFIX + "m") || now - task.createdAt > 12 * 60 * 60_000L) return null
        val v = prefs(context).getString("force_${task.id}", null) ?: return null
        val pm = v.substringBefore('|') to v.substringAfter('|')
        if (now - task.createdAt >= STUCK_MS && runCatching { com.androidharness.app.llm.ModelCooldown.isCooling(pm.first, pm.second) }.getOrDefault(false)) {
            FeatureUsage.hit("benchForceReleased", now)
            return null
        }
        return pm
    }

    /** k 個で試して 1 つ以上合格する割合の不偏推定（n 個中 c 個合格）。 */
    fun passAtK(n: Int, c: Int, k: Int): Double {
        if (n - c < k) return 1.0
        var r = 1.0
        for (i in n - c + 1..n) r *= 1.0 - k.toDouble() / i
        return 1.0 - r
    }

    /**
     * 12/26 フェーズ 9「段階的に難しくなる問題集」の子 3（解けなかった問題を課題にする）：直近 [runsBack] 回の問題集で、
     * 失敗した・1 回目の確認で落ちた問題を、落ちた回数の多い順に返す（モデルを使わない集計）。作業探しの弱点に足し、
     * その力を伸ばす学習・自己改善の作業を出させる。rows は (作業の id, 状態, 1 回目の確認に合格したか)。
     */
    fun weakProblems(rows: List<Triple<String, String, Boolean?>>, runsBack: Int = 3): List<String> {
        val byRun = rows.filter { it.first.startsWith(PREFIX) }.groupBy { it.first.removePrefix(PREFIX).substringBefore('-') }
        val recent = byRun.keys.sortedByDescending { it.removePrefix("m") }.take(runsBack)
        val fail = HashMap<String, Int>(); val notFirst = HashMap<String, Int>(); val tried = HashMap<String, Int>()
        for (run in recent) for ((id, state, first) in byRun.getValue(run)) {
            val rest = id.removePrefix(PREFIX + run + "-")
            val key = if (run.startsWith("m")) rest.substringBeforeLast('-') else rest
            if (state != WorkTimelineRepository.TASK_STATE_COMPLETED && state != WorkTimelineRepository.TASK_STATE_FAILED) continue
            tried[key] = (tried[key] ?: 0) + 1
            if (state == WorkTimelineRepository.TASK_STATE_FAILED) fail[key] = (fail[key] ?: 0) + 1
            else if (first == false) notFirst[key] = (notFirst[key] ?: 0) + 1
        }
        return tried.keys.filter { (fail[it] ?: 0) + (notFirst[it] ?: 0) > 0 }
            .sortedWith(compareByDescending<String> { 2 * (fail[it] ?: 0) + (notFirst[it] ?: 0) }.thenBy { it })
            .map { k ->
                val pr = PROBLEMS.firstOrNull { it.key == k }
                "${pr?.title?.substringAfter("：") ?: k}（難しさ ${pr?.level ?: "?"}）：${tried[k]} 回中 失敗 ${fail[k] ?: 0}・1 回目で不合格 ${notFirst[k] ?: 0}"
            }
    }

    /** [weakProblems] を端末の記録から作る。 */
    suspend fun weakProblems(dao: com.androidharness.app.data.db.HarnessDao): List<String> {
        val tasks = dao.getAllWorkTasks().filter { it.id.startsWith(PREFIX) }
        if (tasks.isEmpty()) return emptyList()
        val first = runCatching { dao.outcomeEventsSince(0L) }.getOrDefault(emptyList()).filter { it.taskId.startsWith(PREFIX) }
            .groupBy { it.taskId }.mapValues { (_, v) -> v.minByOrNull { it.at }?.verified }
        return weakProblems(tasks.map { Triple(it.id, it.progressState, first[it.id]) })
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
                    put("detail", buildJsonArray { ts.sortedBy { it.id }.forEach { t -> add(JsonPrimitive("${t.id.removePrefix(PREFIX + run + "-")}=${t.progressState}")) } })
                    // 12/30 04:32：終わっていない問題の決めたモデル・休み中か・中断の理由（回が終わらない原因を記録で分けるため）。
                    put("pending", buildJsonArray { ts.filter { it.progressState !in FINISHED }.sortedBy { it.id }.take(10).forEach { t ->
                        val f = prefs(context).getString("force_${t.id}", null)
                        val cool = f?.let { runCatching { com.androidharness.app.llm.ModelCooldown.isCooling(it.substringBefore('|'), it.substringAfter('|')) }.getOrNull() }
                        add(JsonPrimitive("${t.id.removePrefix(PREFIX + run + "-")}=${t.progressState}・決めたモデル ${f?.substringAfter('|') ?: "なし"}" +
                            (if (cool == true) "（休み中）" else "") + "・作成から ${(System.currentTimeMillis() - t.createdAt) / 60_000} 分" +
                            (t.interruptionReason?.let { "・中断の理由 ${it.take(60)}" } ?: ""))) } })
                    if (run.startsWith("m")) {
                        // 多モデルの回：モデルごとの合格数と、問題ごとの pass@k（k=1..使ったモデルの数）。
                        val models = prefs(context).getString("multi_models_$run", "").orEmpty().split(',').filter { it.isNotBlank() }
                        put("models", buildJsonArray { models.withIndex().forEach { (i, m) -> add(buildJsonObject {
                            put("model", m); put("passed", ts.count { it.id.endsWith("-$i") && it.progressState == WorkTimelineRepository.TASK_STATE_COMPLETED })
                            put("finished", ts.count { it.id.endsWith("-$i") && it.progressState in FINISHED }) }) } })
                        val byKey = ts.groupBy { it.id.removePrefix(PREFIX + run + "-").substringBeforeLast('-') }
                        put("passAtK", buildJsonObject { for (k in 1..models.size.coerceAtLeast(1)) {
                            val vals = byKey.values.filter { g -> g.all { it.progressState in FINISHED } }.map { g ->
                                passAtK(g.size, g.count { it.progressState == WorkTimelineRepository.TASK_STATE_COMPLETED }, k) }
                            if (vals.isNotEmpty()) put("k$k", Math.round(vals.average() * 1000) / 10.0)
                        } })
                        put("levels", buildJsonObject { PROBLEMS.groupBy { it.level }.forEach { (lv, ps) ->
                            val g = ps.mapNotNull { p -> byKey[p.key] }.filter { it.all { t -> t.progressState in FINISHED } }
                            put("L$lv", "${g.count { x -> x.any { it.progressState == WorkTimelineRepository.TASK_STATE_COMPLETED } }}/${g.size} 問（どれかのモデルで合格）") } })
                    } else put("levels", buildJsonObject { PROBLEMS.groupBy { it.level }.forEach { (lv, ps) ->
                        val g = ts.filter { t -> ps.any { t.id.endsWith("-" + it.key) } }
                        put("L$lv", "${g.count { it.progressState == WorkTimelineRepository.TASK_STATE_COMPLETED }}/${g.size}") } })
                })
            }
        }
    }
}
