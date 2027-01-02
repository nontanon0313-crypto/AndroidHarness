package com.androidharness.app.automation

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first

import android.content.Context
import android.os.BatteryManager
import com.androidharness.app.HarnessApp
import com.androidharness.app.agent.TaskFiles
import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.TaskMetaEntity
import com.androidharness.app.data.db.WorkTaskEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * 次世代 E：やることを自分で見つける（発見）・目標の階層・優先順位。
 *
 * 目標の階層（12/17 利用者の決定）：
 * - 長期目標（GOAL_LONG）：利用者が決める／承認する。最初の長期目標は「人間のように自発的に考え、最終的に RSI を実現する」。
 * - 中期目標（GOAL_MID）：ハーネスが提案し、利用者の承認（通知の 承認／却下）を待つ。承認されるまで子は作らない。
 * - 短期のタスク（TASK・LEARNING・IMPROVEMENT）：承認なしで作り、すぐ動かす。
 * 目標そのもの（長期・中期）は phase を持たず、自動再開の対象にならない（子タスクの入れ物）。
 *
 * 発見：1 日 1 回と、目標の下の作業が全部終わって手が空いたときに、観測した事実（目標・その下の作業の結果・自己点検・
 * 最近の失敗）を入れてモデルに 1 回だけ候補を出させ、アプリが検査して登録する。
 * 歯止め（コードで強制）：
 * - 件数の上限は設けない（利用者の決定）。代わりに端末の負荷で抑える：電池 30% 未満で充電していない、
 *   または自分で作った未完了のタスクが [MAX_OPEN] 件以上なら、発見しない。
 * - 指紋（題名の正規化）が既存・過去 30 日の却下と同じものは登録しない。題名が似すぎる（2 文字組 0.6 以上）ものも。
 * - value×(1−risk) が [MIN_WORTH] 未満は登録しない。確認（checks）の無い候補は登録しない（完了を判定できないため）。
 * - 親は承認済みの目標だけ。ハーネスのプログラムの変更は、隔離した作業場所と ai/ ブランチ→プルリクエスト→レビュー→
 *   利用者のマージでしか本体に入らない（道具の許可リストで強制済み）。
 */
class Discovery(private val app: HarnessApp) {
    private val context: Context get() = app
    private fun prefs() = context.getSharedPreferences("discovery", Context.MODE_PRIVATE)

    companion object {
        /**
         * 応答から JSON の配列を切り出す。12/22：出力の上限で途中で切れた応答（閉じの ] が無い）で、作業が 0 件になり止まっていた。
         * 切れていたら、最後まで書けた {…} までで閉じる。
         */
        /** 配列の中の {…} を 1 つずつ読み、読めたものだけ返す。 */
        fun objectsOf(slice: String): List<JsonObject> {
            val out = mutableListOf<JsonObject>()
            var depth = 0; var inStr = false; var esc = false; var start = -1
            for (i in slice.indices) {
                val ch = slice[i]
                if (inStr) { if (esc) esc = false else if (ch == '\\') esc = true else if (ch == '"') inStr = false; continue }
                when (ch) {
                    '"' -> inStr = true
                    '{' -> { if (depth == 0) start = i; depth++ }
                    '}' -> { depth--; if (depth == 0 && start >= 0) { runCatching { Json.parseToJsonElement(slice.substring(start, i + 1)) as? JsonObject }.getOrNull()?.let { out += it }; start = -1 } }
                }
            }
            return out
        }

        fun arraySlice(reply: String): String? {
            val s = reply.indexOf('['); if (s < 0) return null
            val e = reply.lastIndexOf(']')
            if (e > s) {
                val whole = reply.substring(s, e + 1)
                if (runCatching { Json.parseToJsonElement(whole) }.isSuccess) return whole
            }
            var depth = 0; var inStr = false; var esc = false; var lastObjEnd = -1
            for (i in s + 1 until reply.length) {
                val ch = reply[i]
                if (inStr) { if (esc) esc = false else if (ch == '\\') esc = true else if (ch == '"') inStr = false; continue }
                when (ch) { '"' -> inStr = true; '{' -> depth++; '}' -> { depth--; if (depth == 0) lastObjEnd = i } }
            }
            return if (lastObjEnd < 0) null else reply.substring(s, lastObjEnd + 1) + "]"
        }

        const val LONG_GOAL_ID = "goal-rsi"
        /** これ以上使って終わらない作業は分ける（12/23 実測：1 件で 100 万〜150 万トークン使って上限で止まる作業があった）。 */
        /** 1 つの中期目標を分けるときの聞き直しの回数の歯止め（6 件×5 回＝30 件まで 1 回の作業探しで出せる）。 */
        const val MAX_ROUNDS = 5

        /** 12/25 利用者の決定：内容が固まるまで、ハーネスが提案した中期目標は承認を待たずに始め、承認の通知も出さない。 */
        const val AUTO_APPROVE_MID = true

        /** 中期目標の完了確認の作業の id の先頭。 */
        const val GOAL_CHECK_PREFIX = "goalcheck-"

        /** 中期目標の完了確認が不合格のときに作る「確認を通す」作業の id の先頭（12/29 14:32）。 */
        const val GOAL_FIX_PREFIX = "goalfix-"

        /** 「確認を通す」作業が続けてこの件数通らなければ、従来どおり作業探しに分け直させる。 */
        const val GOAL_FIX_MAX = 2

        /** 「確認を通す」作業の目的の文。目標の確認（命令・期待する出力）は変えずに、足りない所を直させる。 */
        fun goalFixPurpose(g: WorkTaskEntity, gap: String): String =
            "中期目標「${g.title}」の完了確認が次の理由で通らなかった：$gap\n" +
                "この作業の確認は目標の確認と同じ。確認の命令と期待する出力は変えず、足りないファイル・読み込み・試験を直して、" +
                "作業場所の一番上で確認の命令を順に動かし、すべて通ることを確かめてから終える。" +
                "読み込めないモジュールは、作業場所の一番上から読める場所に置く（一番上に同じ名前の .py を置き、中で元の場所から読み込むなど）。"

        /** 完了した作業がこの件数を超えたら、残りがあっても完了確認をする（6 時間に 1 回）。 */
        const val GOAL_CHECK_AFTER = 10

        /** 作業探しを端末の中で 1 つずつだけ動かすための鍵。 */
        private val RUN_LOCK = kotlinx.coroutines.sync.Mutex()

        /** 端末の負荷に応じた同時実行の上限（熱いとき 2・充電中 [MAX_OPEN_CHARGING]（少し熱ければ [MAX_OPEN_BUSY]）・電池 50% 以上 [MAX_OPEN_BUSY]・それ以外 [MAX_OPEN]）。 */
        fun limitFor(context: Context): Int = runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            if (android.os.Build.VERSION.SDK_INT >= 29 && pm.currentThermalStatus >= android.os.PowerManager.THERMAL_STATUS_SEVERE) return@runCatching 2
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            // 12/30 利用者「充電中は 20 じゃなくてもっと動かしてもいいのでは」：充電中は 30。ただし少し熱い（MODERATE）ときは 12 に抑える。
            val warm = android.os.Build.VERSION.SDK_INT >= 29 && pm.currentThermalStatus >= android.os.PowerManager.THERMAL_STATUS_MODERATE
            if (bm.isCharging) (if (warm) MAX_OPEN_BUSY else MAX_OPEN_CHARGING)
            else if (bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) >= 50) MAX_OPEN_BUSY else MAX_OPEN
        }.getOrDefault(MAX_OPEN)
        /**
         * 12/28 00:32 定期点検：夜に始められる作業が 16 件あるのに 3 件しか動かず 22 分始まらなかった。上限が
         * [limitFor] のどの分かれ（高温・充電中・電池 50% 以上・50% 未満）で決まったかを見回りごとに数える（記録だけ）。
         */
        fun limitReason(context: Context): String = runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            if (android.os.Build.VERSION.SDK_INT >= 29 && pm.currentThermalStatus >= android.os.PowerManager.THERMAL_STATUS_SEVERE) return@runCatching "hot"
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val warm = android.os.Build.VERSION.SDK_INT >= 29 && pm.currentThermalStatus >= android.os.PowerManager.THERMAL_STATUS_MODERATE
            if (bm.isCharging && warm) "chargingWarm"
            else if (bm.isCharging) "charging"
            else if (bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) >= 50) "battery50" else "batterylow"
        }.getOrDefault("unknown")
        const val SPLIT_TOKENS = 800_000L
        const val MAX_OPEN = 3
        /** 端末に余裕があるときの、同時に抱える自分の作業の数。 */
        const val MAX_OPEN_BUSY = 12
        /** 12/30 利用者の提案で 20→30（20 で頭打ちの回は 12/29 で 36/217 回）。少し熱いときは [MAX_OPEN_BUSY]。 */
        const val MAX_OPEN_CHARGING = 30
        /** 前もって用意しておく、すぐ動ける自分の作業の数。 */
        const val READY_TARGET = 2
        const val MIN_WORTH = 0.2
        /**
         * 12/30 12:32：作業探しが同じファイル（string_patterns.py 10 件・readme.md など）を直す作業を大量に出し、
         * 再開の回で「同じファイル」で始めなかった数が 12/29 の 36 回→12/30 は半日で 263 回、空き「同じファイルの作業待ち」平均 2.1 枠になった。
         * 未完了の作業がこの数以上あるファイルを直す候補は登録しない。
         */
        const val FILE_OPEN_CAP = 3

        /** 候補のファイルのうち、未完了の作業（[open]、作業ごとのファイル名の集合）が [cap] 件以上あるものを 1 つ返す。無ければ null。 */
        fun crowdedFile(candidate: Set<String>, open: List<Set<String>>, cap: Int = FILE_OPEN_CAP): String? =
            candidate.firstOrNull { f -> open.count { f in it } >= cap }
        val DONE = setOf(WorkTimelineRepository.TASK_STATE_COMPLETED, WorkTimelineRepository.TASK_STATE_FAILED,
            WorkTimelineRepository.TASK_STATE_REJECTED)

        /**
         * 確認用アプリで必ず不合格になる command（12/21 定期点検）。
         * - python3 -c で print も sys.stdout も無い：成功しても何も出ず、text が出力に現れない（auto-f3270942・auto-89aae317）。
         * - ./x.sh の直接実行：作業場所の写しに実行権が付かず exit 126（auto-3198b315・auto-0d6f676c）。
         * - python3 -m unittest discover にファイル（.py）を渡す：discover はフォルダしか受けず ImportError（auto-86e07072）。
         * - /tmp を使う：確認用アプリでは /tmp に書けず PermissionError（auto-a808f91d・auto-7a4e0f73）。
         * - grep -c：件数が出るので text の数字と合わない（text「1」に出力「5」：auto-4541476b）。
         */
        /**
         * 中期目標の確認に残る「./x.sh」を「bash x.sh」に直す（12/25 20:40 定期点検）。完了確認は目標の確認をそのまま写すので、
         * 登録の決まり（unusableCommand）より前に作られた目標の「./run_ci.sh」が写しの実行権なしで毎回 exit 126 になり、
         * goalcheck-873d7287 は 8 回目まで不合格→足りない作業の出し直しを繰り返していた。直した数と確認の JSON を返す。
         */
        /**
         * 12/27 04:32 定期点検（反省と改善「中期目標の完了確認を小さくする」）：完了確認の目的が「小さければ直す」だったので、
         * 中で直しに入って大きくなり（3 日で 73 件・大きい 16・上限で止まった 14 回・1 件 70.9 万トークン）、上限で止まっていた。
         * 完了確認は確認を動かして結果を報告するだけにし、直さない。足りない所は不合格の文として残り、作業探しが分け直すときに渡す（[lastGoalCheckGap]）。
         */
        fun goalCheckPurpose(g: WorkTaskEntity): String =
            "中期目標「${g.title}」の確認（承認済み）が、ここまでの作業の成果で通るかを確かめるだけの作業。ファイルを作ったり直したりしない。" +
                "確認のコマンドを順に動かし、通らなかった確認ごとに何が足りないか（無いファイル・失敗した試験・期待と違う出力）を 1〜3 行で答えに書いて終える。" +
                "足りない所は、あとで別の作業として出し直す。目的：${g.purpose.orEmpty().take(300)}"

        /** 中期目標の直近の完了確認が不合格なら、その不合格の文（足りない所）を返す。無ければ null。 */
        fun lastGoalCheckGap(goalId: String, tasks: List<WorkTaskEntity>): String? {
            val last = tasks.filter { it.parentId == goalId && it.id.startsWith(GOAL_CHECK_PREFIX) }.maxByOrNull { it.createdAt } ?: return null
            if (last.progressState != WorkTimelineRepository.TASK_STATE_FAILED) return null
            return (last.lastError ?: last.interruptionReason)?.substringAfter("」: ")?.take(400)?.takeIf { it.isNotBlank() }
        }

        fun runnableGoalChecks(verificationMethod: String?): Pair<String?, Int> {
            val root = runCatching { Json.parseToJsonElement(verificationMethod.orEmpty()) as JsonObject }.getOrNull()
                ?: return verificationMethod to 0
            val checks = root["checks"] as? JsonArray ?: return verificationMethod to 0
            var fixed = 0
            // 01/01 21:40：ハーネスの中の道具をコマンドとして動かす確認（callsInAppTool）は必ず不合格なので、ほかの確認が残るときは写しから外す。
            val kept = checks.filterNot { el ->
                val c = el as? JsonObject
                c?.get("type")?.jsonPrimitive?.contentOrNull == "command" && c["command"]?.jsonPrimitive?.contentOrNull.orEmpty().let { cmd ->
                    callsInAppTool(cmd) || needsNetwork(cmd) || gitCleanTreeCheck(cmd, c["text"]?.jsonPrimitive?.contentOrNull.orEmpty()) }
            }.takeIf { it.isNotEmpty() } ?: checks
            fixed += checks.size - kept.size
            val out = kept.map { el ->
                val c = el as? JsonObject ?: return@map el
                val cmd = c["command"]?.jsonPrimitive?.contentOrNull
                if (c["type"]?.jsonPrimitive?.contentOrNull != "command" || cmd == null) return@map el
                val rewritten = lsDirFix(Regex("(^|[;&|]\\s*)\\./([\\w./-]+\\.sh)\\b").replace(cmd.trim()) { m -> m.groupValues[1] + "bash " + m.groupValues[2] },
                    c["text"]?.jsonPrimitive?.contentOrNull.orEmpty())
                if (rewritten == cmd.trim()) el else { fixed++; JsonObject(c + ("command" to kotlinx.serialization.json.JsonPrimitive(rewritten))) }
            }
            if (fixed == 0) return verificationMethod to 0
            return JsonObject(root + ("checks" to JsonArray(out))).toString() to fixed
        }

        /**
         * 01/01 20:32 定期点検：確認「ls self/」の出力に「self/」を求める形は、ls がフォルダの中身だけを出しフォルダの名前を出さないので、
         * 作業の出来と関係なく必ず不合格（24h で EXCEPTION 4 作業のうち 2 作業「selfフォルダのファイル一覧を取得する」など）。
         * 「ls フォルダ」で text がそのフォルダ名なら「ls -d フォルダ」に直す（フォルダがあれば名前が出て、無ければ失敗する：確かめる中身は同じ）。
         */
        fun lsDirFix(command: String, text: String): String {
            val m = Regex("^ls((?:\\s+-[A-Za-z]+)*)\\s+(\\S+)\\s*$").matchEntire(command.trim()) ?: return command
            val flags = m.groupValues[1]; val arg = m.groupValues[2]
            if (flags.contains("d")) return command
            val t = text.trim().trimEnd('/'); val a = arg.trimEnd('/')
            if (t.isEmpty() || t != a) return command
            FeatureUsage.hit(FeatureUsage.LS_DIR_FIXED)
            return "ls -d$flags $arg".replace("-d -", "-d")
        }

        /**
         * 01/01 21:40 定期点検：中期目標の確認に、ハーネスの中の道具（propose_self_patch など）をシェルのコマンドとして動かす形が入り、
         * 確認用アプリに無いので「No such file or directory: 'propose_self_patch'」で必ず不合格だった（24h 3 作業「中期目標の完了確認：自己リポジトリ読解・差分生成エンジンの実装」）。
         * 道具を呼んだことは確認ではなく completion の文で書く（LongGoalStages）。名前がコマンドの頭か subprocess の引数の頭にある形だけを見る（grep で名前を探すのは通す）。
         */
        fun callsInAppTool(command: String): Boolean {
            val names = com.androidharness.app.agent.ToolLedger.TRACKED.filter { it.contains('_') }.joinToString("|") { Regex.escape(it) }
            if (names.isEmpty()) return false
            // 01/02 16:32 定期点検：shutil.which('propose_self_patch')・os.path.exists('propose_self_patch') のように道具がファイルとしてあるかを見る形も、
            // 確認用アプリには無いので出力が False で必ず不合格だった（24h「期待した出力が出ない」18 回のうち例 2 件）。
            return Regex("(^|[;&|]\\s*)($names)\\b|\\[\\s*['\"]($names)['\"]|(which|exists|isfile|access)\\(\\s*['\"]($names)['\"]").containsMatchIn(command.trim())
        }

        /**
         * 01/02 17:32 定期点検：確認「gh workflow run auto_revert.yml …」（24h 1 作業・194 万トークン・61 分）は、確認用アプリに gh が無く通信も遮断なので必ず不合格。
         * GitHub への操作（gh・git push）は判定側だけができる（ResultsReporter・SelfPatchProposer）。
         */
        fun needsNetwork(command: String): Boolean =
            Regex("(^|[;&|]\\s*|\\[\\s*['\"])(gh|git['\"]?\\s*,?\\s*['\"]?push)\\b").containsMatchIn(command.trim()) ||
                Regex("(^|[;&|]\\s*)git\\s+(-C\\s+\\S+\\s+)?push\\b").containsMatchIn(command.trim())

        /**
         * 01/02 17:32 定期点検：確認「git status」の出力に「nothing to commit」を求める形（24h 3 作業「プルリクエストを提出する」など・75 万トークン・278 分）は、
         * 作業場所を同時に動く他の作業も書くので、作業の出来と関係なくほぼ必ず不合格（出力に他の作業のファイルが出る）。
         */
        fun gitCleanTreeCheck(command: String, text: String): Boolean =
            Regex("\\bgit\\s+(-C\\s+\\S+\\s+)?status\\b").containsMatchIn(command) &&
                Regex("nothing to commit|working tree clean|nothing added to commit", RegexOption.IGNORE_CASE).containsMatchIn(text)

        fun unusableCommand(command: String): Boolean {
            val c = command.trim()
            if (c.startsWith("./")) return true
            if (callsInAppTool(c)) return true
            if (needsNetwork(c)) return true
            // 標準ライブラリに無い道具（mypy など）は確認用アプリに無く exit 127 で必ず不合格（12/23 auto-a27dc820「mypy emotion_state.py」）。
            if (Regex("(^|[;&|]\\s*)(python3?\\s+-m\\s+)?(mypy|flake8|pylint|black|ruff|isort|pyright)\\b").containsMatchIn(c)) return true
            // Python のファイルを bash で動かすと「import: command not found」で必ず不合格（12/22 auto-2c9d4e00）。
            if (Regex("(^|[;&|]\\s*)(ba)?sh\\s+\\S+\\.py\\b").containsMatchIn(c)) return true
            if (Regex("unittest\\s+discover\\s+(-s\\s+)?\\S+\\.py\\b").containsMatchIn(c)) return true
            if (Regex("(^|[\\s'\"=(])/tmp(/|\\s|$|['\"])").containsMatchIn(c)) return true
            // 12/29 23:32 定期点検：「echo … > /tmp_cli_test.txt」のように一番上（/）の直下へ書く確認も、確認用アプリでは書けず必ず不合格。
            if (Regex(">>?\\s*/(?!dev/)[^\\s/'\"]+(\\s|$|['\"])").containsMatchIn(c)) return true
            if (Regex("\\bgrep\\s+(-\\w*\\s+)*-\\w*c\\w*\\b").containsMatchIn(c)) return true
            // 12/24 auto-a6d8f036・auto-00de1d93：コードの無い「python3 -c」は「Argument expected for the -c option」で必ず不合格。
            if (Regex("^python3?\\s+-c\\s*$").matches(c)) return true
            val py = Regex("^python3?\\s+-c\\s").containsMatchIn(c)
            // 12/24 auto-8592cb52・auto-3c8797a9：関数をその場で定義する python3 -c（import も open も無い）は作業場所を見ず、
            // 作業の出来と関係なく結果が決まる（「def f(v): return …; print(…)」は print が関数の中に入り何も出ない）。
            if (py && !Regex("[&|;]\\s*\\S").containsMatchIn(c.substringAfterLast('"').substringAfterLast('\'')) &&
                !Regex("\\bimport\\b|\\bopen\\s*\\(|\\bexec\\s*\\(|\\bos\\.|pathlib|glob").containsMatchIn(c)) return true
            return py && !c.contains("print") && !c.contains("sys.stdout") && !Regex("\\b(echo|printf)\\b").containsMatchIn(c)
        }

        /**
         * 出力が件数（数字）だけなのに text が数字でない command（12/22 auto-93eaa076：print(len(d['checks'])) の出力「13」に text「checks」）。
         */
        fun countOnlyMismatch(command: String, text: String): Boolean {
            val c = command.trim()
            if (!Regex("^python3?\\s+-c\\s").containsMatchIn(c)) return false
            if (c.contains("sys.stdout") || Regex("\\b(echo|printf)\\b").containsMatchIn(c)) return false
            val prints = Regex("\\bprint\\s*\\(\\s*([a-z_]*)\\s*\\(").findAll(c).toList()
            if (prints.isEmpty() || Regex("\\bprint\\s*\\(").findAll(c).count() != prints.size) return false
            return prints.all { it.groupValues[1] in setOf("len", "sum", "int") } && !Regex("^\\d+$").matches(text.trim())
        }

        /**
         * フォルダを指すファイルの確認（12/23 auto-b7873776「reports」と「reports/analysis.md」・auto-df033499「logs」）。
         * 確認はファイルしか読まないので、フォルダの path は中身があっても必ず「ファイルがありません」になる。
         * 末尾が「/」か、ほかの確認の path の親フォルダになっている path を返す。
         */
        fun directoryPaths(paths: List<String>): Set<String> {
            val all = paths.map { it.trim() }.filter { it.isNotEmpty() }
            return all.filter { p ->
                p.endsWith("/") || all.any { other -> other != p && other.startsWith(p.trimEnd('/') + "/") }
            }.toSet()
        }

        /**
         * 作業場所の外を指すファイルの確認（12/23 auto-fefa05a1「/tmp/sample_logs/test1.csv」）。
         * 確認は作業場所の写しの中しか読まないので、絶対パス・「~」・「..」で外に出る path は必ず「ファイルがありません」になる。
         */
        fun outsideWorkspacePath(path: String): Boolean {
            val p = path.trim()
            return p.startsWith("/") || p.startsWith("~") || p.split('/').any { it == ".." }
        }

        /**
         * unittest は成功すると「OK」（大文字）を出すのに text が小文字などの「ok」（12/22 auto-5f7a5d3b：照合は大文字小文字を区別するので必ず不合格）。
         */
        fun unittestCaseMismatch(command: String, text: String): Boolean {
            val c = command.trim(); val t = text.trim()
            if (!Regex("\\bunittest\\b").containsMatchIn(c) || Regex("\\b(echo|printf|print)\\b").containsMatchIn(c)) return false
            return t.equals("ok", ignoreCase = true) && t != "OK"
        }

        /**
         * すぐ動ける（または 5 分以内に動ける）作業か。長く待つ中断（上限の 6 時間待ちなど）は数えない。
         * 12/21 利用者：止まっている時間を減らしたい。1 件が待っている間も、ほかの作業を作って進める。
         */
        fun readySoon(t: WorkTaskEntity, now: Long): Boolean = t.phase != null && when (t.progressState) {
            WorkTimelineRepository.TASK_STATE_NOT_STARTED, WorkTimelineRepository.TASK_STATE_IN_PROGRESS -> true
            WorkTimelineRepository.TASK_STATE_PAUSED -> (t.retryAfter ?: 0L) <= now + 5 * 60_000L
            else -> false
        }

        /**
         * すぐ動けない待ちの作業か（12/29 22:32）：中断で再開の時刻が 5 分より先、または依存先に完了していない作業がある。
         * 作業探しの件数の上限から外す（空いた枠を埋める作業を探せるように）。
         */
        fun waitingNotReady(t: WorkTaskEntity, all: List<WorkTaskEntity>, now: Long): Boolean {
            if (t.progressState == WorkTimelineRepository.TASK_STATE_IN_PROGRESS) return false
            if (!readySoon(t, now)) return true
            val deps = t.dependsOn?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            if (deps.isEmpty()) return false
            val state = all.associate { it.id to it.progressState }
            return deps.any { d -> state[d] != null && state[d] != WorkTimelineRepository.TASK_STATE_COMPLETED }
        }

        fun containment(a: String, b: String): Double {
            fun grams(s: String) = s.lowercase().filterNot { it.isWhitespace() }.windowed(2).toSet()
            val x = grams(a); val y = grams(b)
            if (x.isEmpty() || y.isEmpty()) return 0.0
            return (x intersect y).size.toDouble() / minOf(x.size, y.size)
        }

        fun fingerprint(title: String) = title.lowercase().replace(Regex("[\\s\\p{Punct}「」（）、。・：:]"), "")
            .replace(Regex("[0-9]+"), "#").take(60)

        /** 優先順位の式（設計 §4-6）。すべて 0〜1。 */
        fun score(m: TaskMetaEntity?, underGoal: Boolean, successProb: Double = 0.8): Double {
            if (m == null) return 0.5
            return 0.35 * m.value + 0.25 * m.urgency + 0.15 * (if (underGoal) 1.0 else 0.0) + 0.1 * successProb -
                0.1 * m.cost - 0.05 * m.risk
        }
    }

    /** 最初の長期目標を登録する（12/17 に利用者が決めたもの。承認済みとして入れる）。 */
    suspend fun ensureLongGoal() {
        val dao = app.container.dao
        if (dao.getWorkTask(LONG_GOAL_ID) != null) return
        val now = System.currentTimeMillis()
        dao.insertWorkTaskIfAbsent(WorkTaskEntity(id = LONG_GOAL_ID, parentId = TaskInbox.DEFAULT_PARENT, phase = null,
            title = "長期目標：人間のように自発的に考え、最終的に再帰的自己改善（RSI）を実現する",
            purpose = "12/17 利用者が決めた最初の長期目標。将来の期待：自分で仮想世界を作り、そこで生活し、すべての行動を自分で考えて動くシミュレーションを行う AI。" +
                "ハーネス自身のプログラムを変える改善は、プルリクエスト＋自動レビュー＋利用者のマージを通す。",
            completionCondition = "利用者が達成と判断すること（長期目標なので自動では完了にしない）",
            verificationMethod = null, progressState = WorkTimelineRepository.TASK_STATE_IN_PROGRESS, dependsOn = null,
            createdAt = now, updatedAt = now))
        dao.upsertTaskMeta(TaskMetaEntity(LONG_GOAL_ID, "GOAL_LONG", "USER", 1.0, 0.5, 1.0, 0.5, fingerprint("rsi"), now))
        Decisions.record("長期目標の登録", "人間のように自発的に考え、最終的に RSI を実現する", emptyList(),
            "12/17 利用者の決定", "中期は承認、短期は承認なし、件数の上限なし（端末の負荷で抑える）", validDays = 3650, subject = LONG_GOAL_ID)
    }

    /**
     * 12/24 実測：作業探しが定期処理・再開・自己診断から同時に呼ばれ、同じ中期目標「シミュレーション用イベントバス」を
     * 05:17〜05:19 に 3 回分けて（17・15・18 件）重なった作業を登録した。作業探しは端末の中で 1 つずつだけ動かす（動いていれば今回は見送る）。
     */
    suspend fun maybeRun(force: Boolean = false) {
        if (com.androidharness.app.agent.BatteryGate.paused()) return // 12/28：電池 20% 以下で充電していない間は作業を探さない
        if (!RUN_LOCK.tryLock()) return
        try { runOnce(force) } finally { RUN_LOCK.unlock() }
    }

    private suspend fun runOnce(force: Boolean) {
        val now = System.currentTimeMillis()
        val dao = app.container.dao
        // 12/23：定期評価（決まった試験問題）を 1 日 1 回・版が変わったら登録する。
        runCatching { Bench.maybeSchedule(context, now) }
        runCatching { Bench.maybeScheduleMulti(context, now) }
        val tasks = dao.getAllWorkTasks()
        // 本文を押せるようにした版で、承認待ちの中期目標の通知を 1 回だけ出し直す（12/19）。
        if (!prefs().getBoolean("reposted_v2", false)) {
            for (t in tasks.filter { it.progressState == WorkTimelineRepository.TASK_STATE_AWAITING_CHECK_APPROVAL && dao.taskMeta(it.id)?.kind == "GOAL_MID" }) {
                val checks = runCatching { ((Json.parseToJsonElement(t.verificationMethod.orEmpty()) as JsonObject)["checks"] as JsonArray).map { it as JsonObject } }
                    .getOrDefault(emptyList())
                ApprovalPolicy.post(context, t.id, t.title, checks, t.purpose.orEmpty())
            }
            prefs().edit().putBoolean("reposted_v2", true).apply()
        }
        // 12/22：承認待ちの中期目標のうち、やり方の改善でしかないものは承認を求めず、自己改善の作業として始める。
        for (t in tasks.filter { it.progressState == WorkTimelineRepository.TASK_STATE_AWAITING_CHECK_APPROVAL && dao.taskMeta(it.id)?.kind == "GOAL_MID" }) {
            // 12/25 利用者「承認の通知が来るけど、まだ内容がどうでもいいので承認は要らない」：中期目標は承認を待たずに始める（通知も出さない）。
            if (AUTO_APPROVE_MID) {
                dao.insertWorkTask(t.copy(progressState = WorkTimelineRepository.TASK_STATE_NOT_STARTED, updatedAt = now))
                context.getSystemService(android.app.NotificationManager::class.java)?.cancel(GoalApproval.notificationId(t.id))
                runCatching { Decisions.record("目標の確認の承認", "自動で承認", listOf("利用者の承認を待つ"),
                    "12/25 利用者の決定：内容が固まるまで中期目標の承認は要らない", "目標「${t.title.take(60)}」の確認の方法", validDays = 3650, subject = t.id) }
                note("中期目標「${t.title.take(30)}」を承認を待たずに始める（12/25 利用者の決定）")
                continue
            }
            if (ApprovalPolicy.needsApproval(t.title, t.purpose.orEmpty())) continue
            dao.taskMeta(t.id)?.let { m -> dao.upsertTaskMeta(m.copy(kind = "IMPROVEMENT")) }
            dao.insertWorkTask(t.copy(phase = 9, progressState = WorkTimelineRepository.TASK_STATE_NOT_STARTED, updatedAt = now))
            context.getSystemService(android.app.NotificationManager::class.java)?.cancel(GoalApproval.notificationId(t.id))
            note("「${t.title.take(30)}」はやり方の改善なので承認待ちをやめ、自己改善の作業として始める")
        }
        val goals = tasks.filter { it.phase == null && it.progressState !in DONE &&
            dao.taskMeta(it.id)?.kind in setOf("GOAL_LONG", "GOAL_MID") && it.progressState != WorkTimelineRepository.TASK_STATE_AWAITING_CHECK_APPROVAL }
        if (goals.isEmpty()) return
        // 12/24：依存先が失敗・却下になった作業と、依存が輪になった作業は永久に動かなかった。前者は却下（理由を残す。必要なら作業探しが
        // 出し直す）、後者は依存を外して動けるようにする。
        runCatching {
            val plan = Prioritizer.plan(tasks, dao.allTaskMeta().associateBy { it.taskId }, now)
            for (b in plan.blocked.filter { it.task.phase != null && it.task.progressState in setOf(WorkTimelineRepository.TASK_STATE_NOT_STARTED, WorkTimelineRepository.TASK_STATE_PAUSED) }) {
                if (b.deadDependency) {
                    dao.insertWorkTask(b.task.copy(progressState = WorkTimelineRepository.TASK_STATE_REJECTED, interruptionReason = b.reason, updatedAt = now))
                    note("「${b.task.title.take(30)}」は${b.reason}なので却下した")
                } else if (b.cycle) {
                    dao.insertWorkTask(b.task.copy(dependsOn = null, updatedAt = now))
                    note("「${b.task.title.take(30)}」の依存が輪になっていたので外した")
                }
            }
        }
        // 12/23 利用者「トークンを多く使う・上限を超えた作業は分割すべき」：大きすぎて止まった作業を小さく分ける（1 回に 1 件）。
        runCatching { dedupeConcurrent1224(tasks, now) }
        runCatching { goalLifecycle(tasks, now) }
        runCatching { splitHeavy(tasks, goals, now) }.getOrNull()?.let { return }
        val mine = tasks.filter { t -> t.progressState !in DONE && dao.taskMeta(t.id)?.origin == "DISCOVERY" && t.phase != null }
        // 手が空いた＝すぐ動ける自分の作業が無い（待っている中断だけなら空いているとみなす。件数の上限 MAX_OPEN はそのまま）。
        // 12/21：次の作業を前もって用意しておく（すぐ動ける自分の作業が 2 件未満なら探す）。今の作業が終わった瞬間に
        // 次が始められるので、手の空く時間が無くなる。
        val idle = mine.count { readySoon(it, now) } < readyTarget()
        val daily = now - prefs().getLong("last_run", 0L) > 24 * 60 * 60_000L
        // 手が空いたとき（自分で作った作業が全部終わった）は、すぐ発見する（12/20：2 時間あけていたので、作業の間が
        // 1〜2 時間空いた）。ただし前回の発見で 1 件も登録できなかったら、10→20→40→80→120 分と間をあけて
        // モデルの呼び出しを抑える（12/21：止まる時間を減らすため 5→10→20→30 分に縮めた。登録できたら 5 分に戻す）。
        // 12/23 利用者「絶対に止まらないように」：すぐ動ける作業が 1 件も無いときは間をあけず 2 分ごとに探す（今日は止まり 241 分）。
        val nothing = mine.none { readySoon(it, now) || it.progressState == WorkTimelineRepository.TASK_STATE_IN_PROGRESS }
        // 01/02 12:32 定期点検（止まり 22→39 分）：すぐ動ける作業が無いとき「2 分ごとに探す」はずが、作業が全部終わると
        // 再開の判定を呼ぶものが 15 分の見回りしか無く、12:11→12:21→12:36 と 10〜15 分あいた。作業が無い間は 2 分後に
        // 再開の判定（ここを呼ぶ）を予約する（何も動いていないときだけ・同じ分の予約は 1 つにまとまる）。
        if (nothing && tasks.none { it.progressState == WorkTimelineRepository.TASK_STATE_IN_PROGRESS }) { FeatureUsage.hit("discoveryIdleWake"); ResumptionWorker.scheduleWake(context, 2 * 60_000L + 5_000L) }
        val wait = if (nothing) 2 * 60_000L else (5L shl prefs().getInt("empty_runs", 0).coerceAtMost(3)).coerceAtMost(30L) * 60_000L
        // 12/24 利用者「先にタスクを見積もりきってから着手する」：まだ分けていない中期目標があれば、手の空き具合・未完了の件数に関係なく分ける
        // （同時に動かす数は再開の側で上限をかける）。
        val pendingSplit = tasks.any { g -> g.phase == null && g.progressState !in DONE && dao.taskMeta(g.id)?.kind == "GOAL_MID" &&
            g.progressState != WorkTimelineRepository.TASK_STATE_AWAITING_CHECK_APPROVAL && g.id !in prefs().getStringSet("decomposed", emptySet()).orEmpty() }
        if (!force && !daily && !pendingSplit && !(idle && now - prefs().getLong("last_run", 0L) > wait)) return
        val maxOpen = maxOpen()
        // 12/29 22:32 定期点検：利用者の判断待ち（毎回 2 件）・時刻待ち・依存先の完了待ちの作業も件数に入れていたので、
        // 動ける作業が無いのに「上限 20 件」で作業探しが止まり、見回りの空き「再開待ちだけ」が平均 3.6 枠残っていた
        // （12/29 の作業探しの記録 30 件中 19 件が「発見しない」）。すぐ動けない待ちの作業は上限の件数から外す。
        // 待ちが溜まりすぎないよう、待ちも含めた件数は上限の 2 倍までにする。
        val waiting = mine.count { waitingNotReady(it, tasks, now) }
        val counted = mine.size - waiting
        if ((counted >= maxOpen || mine.size >= maxOpen * 2) && !pendingSplit)
            return note("負荷：自分で作った未完了の作業が ${mine.size} 件（すぐ動けない待ち $waiting 件を除いて $counted 件・いまの上限 $maxOpen）あるので発見しない")
        if (waiting > 0 && mine.size >= maxOpen) FeatureUsage.hit(FeatureUsage.DISCOVERY_WAIT_EXCLUDED)
        if (lowBattery()) return note("負荷：電池が少なく充電していないので発見しない")
        prefs().edit().putLong("last_run", now).apply()
        // 12/21：前回までに 2 回続けて 1 件も登録できなかったら、目標の下の作業は出尽くしている。探す向きを変えて、
        // 長期目標の下の学習・自己改善（承認なしで動ける）と、次の中期目標の提案（承認待ち）を求める。
        // 12/23：作業の無い承認済みの中期目標が 12 件あるのに、全部の目標を並べた広い問いでは候補が重複・失敗の出し直しばかりで、
        // 1 件も登録できず止まった。前回 0 件なら、作業の無い中期目標を 1 つだけ選び、その下の最初の作業だけを聞く（順番に回す）。
        // 12/23：広い問いは重複ばかりになる。前回 0 件か、手が空いているときは、中期目標を 1 つずつ順に選び、その下の作業だけを聞く
        // （作業の無い目標、未完了の作業が少ない目標から）。
        // 12/24：分け終えた目標は、その下の作業が全部終わるまで聞き直さない。分けていない目標から順に。
        val decomposed = prefs().getStringSet("decomposed", emptySet()).orEmpty()
        val mids = goals.filter { g -> dao.taskMeta(g.id)?.kind == "GOAL_MID" }
            .filter { g -> g.id !in decomposed }
            .sortedWith(compareBy<WorkTaskEntity>({ it.id in decomposed }, { g -> tasks.count { it.parentId == g.id && it.progressState !in DONE } }, { it.createdAt }))
        val undone = mids.filter { it.id !in decomposed }
        val focus = if (undone.isNotEmpty()) undone.first() else if (mids.isNotEmpty() && (prefs().getInt("empty_runs", 0) >= 1 || idle)) {
            val i = prefs().getInt("focus_idx", 0); prefs().edit().putInt("focus_idx", i + 1).apply()
            mids.take(6)[i % mids.take(6).size]
        } else null
        val widen = focus == null && prefs().getInt("empty_runs", 0) >= 2
        val made = mutableListOf<String>()
        val reply = if (focus != null) { made += decompose(focus, goals, now); "[]" } else
            app.container.learner.ask(maxOutputTokens = 8192, accept = { arraySlice(it) != null }, prompt = prompt(goals, tasks, widen, null)) ?: return note("モデルが使えず発見できなかった")
        if (focus == null) made += register(reply, goals, tasks, now)
        // 12/24 実測：応答が最初の候補の途中で切れる（短い出力上限のモデル）か、道具の呼び出しの形で返り、1 件も読めなかった。
        // 読める候補が 0 件で、応答に完全な候補が 1 つも無いときは、件数と長さを絞って別のモデルに 1 回だけ聞き直す。
        if (made.isEmpty() && arraySlice(reply) == null) {
            val shortAsk = prompt(if (focus != null) goals.filter { it.id == focus.id || dao.taskMeta(it.id)?.kind == "GOAL_LONG" } else goals, tasks, widen, focus) +
                "\n\n重要：前の応答は途中で切れて読めなかった。候補は 2 件まで、purpose は 200 字まで、道具は呼ばずに JSON の配列だけを返す。"
            app.container.learner.ask(shortAsk, accept = { arraySlice(it) != null })?.let { r2 -> val m2 = register(r2, goals, tasks, now); made += m2; note("短くして聞き直した：${m2.size} 件") }
        }
        // 12/24 利用者「より多くのモデルを同時に動かし、早く消化してほしい」：実測では同時に動く作業は平均 2.4 件で、
        // 上限（12）ではなく作業の供給が足りなかった（作業探しは 15 分ごとに 1 回・1 回 0〜2 件）。
        // すぐ動ける作業が目標より 2 件以上足りないときは、別の中期目標を最大 3 つ選び、同時に（別々のモデルで）聞いて足す。
        val readyNow = dao.getAllWorkTasks().count { t -> t.progressState !in DONE && dao.taskMeta(t.id)?.origin == "DISCOVERY" && t.phase != null && readySoon(t, now) }
        val deficit = readyTarget() - readyNow
        // 12/24：まだ分けていない目標があれば、足りる足りないに関係なく先に全部分ける（同時に聞くのは充電中 5・それ以外 3 つまで）。
        val undoneRest = undone.filter { it.id != focus?.id }
        if (undoneRest.isNotEmpty() || (deficit >= 2 && mids.size > 1)) {
            val width = if (charging()) 5 else 3
            val extra = if (undoneRest.isNotEmpty()) undoneRest.take(width) else
                mids.filter { it.id != focus?.id }.let { l -> val i = prefs().getInt("focus_idx", 0); (l.drop(i % l.size) + l.take(i % l.size)) }.take(minOf(width, deficit))
            prefs().edit().putInt("focus_idx", prefs().getInt("focus_idx", 0) + extra.size).apply()
            val results = kotlinx.coroutines.coroutineScope { extra.map { m -> async { m to decompose(m, goals, now) } }.awaitAll() }
            for ((m, more) in results) { if (more.isNotEmpty()) note("同時の作業探し「${m.title.take(20)}」：${more.size} 件"); made += more }
        }
        prefs().edit().putInt("empty_runs", if (made.isEmpty()) prefs().getInt("empty_runs", 0) + 1 else 0).apply()
        if (made.isEmpty() && nothing) retryFailed(tasks, now)?.let { note("作業が無いので、失敗した作業「${it.take(30)}」を強いモデルでやり直す") }
        note("発見：候補から ${made.size} 件を登録（${made.joinToString("・") { it.take(30) }}）")
        if (made.isNotEmpty()) ResumptionWorker.scheduleNow(context)
    }

    /**
     * 12/24 利用者「タスクが終わったら進まないとおかしい」：中期目標を完了にする仕組みが無く、下の作業が 50〜90 件終わっても
     * 19 個の中期目標はすべて「未着手」のままで、作業探しが同じ目標の作業を足し続けていた。
     * 目標ごとに「完了確認」の作業（承認済みの目標の確認と同じ内容）を作り、通常の作業と同じ検証（別アプリの検証役）で合格したら
     * 目標を完了にする。完了した目標の残りの未着手・中断の作業は「目標達成済み」で却下する。
     * 完了確認を作るのは、①分け終わって残りの作業が無いとき、②完了した作業が [GOAL_CHECK_AFTER] 件以上あり、前回の確認から 6 時間たったとき。
     * 完了確認が不合格で残りの作業が無ければ「分け終わり」を外し、作業探しが足りない作業を出し直す。モデルは使わない。
     */
    private suspend fun goalLifecycle(tasks: List<WorkTaskEntity>, now: Long) {
        val dao = app.container.dao
        val decomposed = prefs().getStringSet("decomposed", emptySet()).orEmpty()
        val open = setOf(WorkTimelineRepository.TASK_STATE_NOT_STARTED, WorkTimelineRepository.TASK_STATE_PAUSED, WorkTimelineRepository.TASK_STATE_IN_PROGRESS)
        for (g in tasks.filter { it.phase == null && it.progressState !in DONE && it.progressState != WorkTimelineRepository.TASK_STATE_AWAITING_CHECK_APPROVAL &&
                dao.taskMeta(it.id)?.kind == "GOAL_MID" }) {
            val kids = tasks.filter { it.parentId == g.id }
            val checks = kids.filter { it.id.startsWith(GOAL_CHECK_PREFIX) }.sortedBy { it.createdAt }
            val work = kids.filter { !it.id.startsWith(GOAL_CHECK_PREFIX) }
            val last = checks.lastOrNull()
            if (last?.progressState == WorkTimelineRepository.TASK_STATE_COMPLETED) {
                dao.insertWorkTask(g.copy(progressState = WorkTimelineRepository.TASK_STATE_COMPLETED, updatedAt = now))
                val rest = work.filter { it.progressState in setOf(WorkTimelineRepository.TASK_STATE_NOT_STARTED, WorkTimelineRepository.TASK_STATE_PAUSED) }
                for (t in rest) dao.insertWorkTask(t.copy(progressState = WorkTimelineRepository.TASK_STATE_REJECTED, retryAfter = null,
                    interruptionReason = "目標達成済み（中期目標の完了確認に合格）", updatedAt = now))
                note("中期目標「${g.title.take(30)}」の完了確認に合格したので完了にした（下の作業 完了 ${work.count { it.progressState == WorkTimelineRepository.TASK_STATE_COMPLETED }} 件・残り ${rest.size} 件は却下）")
                continue
            }
            if (last != null && last.progressState in open) continue // 確認中
            val openWork = work.count { it.progressState in open }
            val doneWork = work.count { it.progressState == WorkTimelineRepository.TASK_STATE_COMPLETED }
            if (last?.progressState == WorkTimelineRepository.TASK_STATE_FAILED && openWork == 0 && g.id in decomposed) {
                // 12/29 14:32：不合格の後の分け直しが確認の命令を通す作業を出さず、goalcheck-197bd772 は 8 時間で 11 回・
                // ba83fcee は 8 回・b65818ca は 7 回不合格だった（24h 625 分）。分け直す前に、目標の確認そのものを確認にした
                // 「確認を通す」作業を決まった形で 1 件作る（モデルを使わない）。それが 2 件続けて通らなければ従来どおり分け直す。
                val fixes = work.filter { it.id.startsWith(GOAL_FIX_PREFIX) }
                val fixFailedRun = fixes.sortedBy { it.createdAt }.takeLastWhile { it.progressState != WorkTimelineRepository.TASK_STATE_COMPLETED }.size
                val gap = lastGoalCheckGap(g.id, tasks)
                val fixChecks = runnableGoalChecks(g.verificationMethod).first
                if (fixFailedRun < GOAL_FIX_MAX && gap != null && !fixChecks.isNullOrBlank()) {
                    val fid = "$GOAL_FIX_PREFIX${g.id.removePrefix("goal-mid-")}-${checks.size}-${fixes.size + 1}"
                    val ftitle = "目標の確認を通す：${g.title}".take(60)
                    dao.insertWorkTaskIfAbsent(WorkTaskEntity(id = fid, parentId = g.id, phase = 9, title = ftitle,
                        purpose = goalFixPurpose(g, gap),
                        completionCondition = "中期目標の確認がすべて通ること", verificationMethod = fixChecks,
                        progressState = WorkTimelineRepository.TASK_STATE_NOT_STARTED, dependsOn = null, createdAt = now, updatedAt = now))
                    dao.upsertTaskMeta(TaskMetaEntity(fid, "TASK", "DISCOVERY", 1.0, 1.0, 0.2, 0.0, fingerprint(ftitle), now))
                    FeatureUsage.hit(FeatureUsage.GOAL_FIX_MADE)
                    note("中期目標「${g.title.take(30)}」の完了確認が不合格なので、目標の確認を通す作業を作った（${checks.size} 回目の不合格）")
                    continue
                }
                prefs().edit().putStringSet("decomposed", decomposed - g.id).apply()
                note("中期目標「${g.title.take(30)}」の完了確認が不合格で残りの作業が無いので、足りない作業を出し直す")
            }
            val due = (g.id in decomposed && openWork == 0) || (doneWork >= GOAL_CHECK_AFTER && now - (last?.createdAt ?: 0L) >= 6 * 60 * 60_000L)
            if (!due) continue
            if (g.verificationMethod.isNullOrBlank() || "\"checks\":[]" in g.verificationMethod.orEmpty()) { note("中期目標「${g.title.take(30)}」に確認の方法が無く、完了を確かめられない"); continue }
            val (goalChecks, rewrittenChecks) = runnableGoalChecks(g.verificationMethod)
            if (rewrittenChecks > 0) {
                repeat(rewrittenChecks) { FeatureUsage.hit(FeatureUsage.GOAL_CHECK_SH_REWRITTEN) }
                note("中期目標「${g.title.take(30)}」の確認の「./〜.sh」$rewrittenChecks 件を「bash 〜.sh」にして完了確認を作る（写しには実行権が付かない）")
            }
            val id = "$GOAL_CHECK_PREFIX${g.id.removePrefix("goal-mid-")}-${checks.size + 1}"
            val title = "中期目標の完了確認：${g.title}".take(60)
            dao.insertWorkTaskIfAbsent(WorkTaskEntity(id = id, parentId = g.id, phase = 9, title = title,
                purpose = goalCheckPurpose(g),
                completionCondition = g.completionCondition ?: "確認がすべて通ること", verificationMethod = goalChecks,
                progressState = WorkTimelineRepository.TASK_STATE_NOT_STARTED, dependsOn = null, createdAt = now, updatedAt = now))
            dao.upsertTaskMeta(TaskMetaEntity(id, "TASK", "DISCOVERY", 1.0, 1.0, 0.2, 0.0, fingerprint(title), now))
            note("中期目標「${g.title.take(30)}」の完了確認を作った（下の作業 完了 $doneWork 件・残り $openWork 件）")
        }
    }

    /**
     * 12/24 一度だけ：作業探しが同時に動いていた 04:14〜05:58（4d6b9cb・b613af9）に、同じ中期目標を重ねて分けた分を却下する。
     * 記録：「シミュレーション用イベントバス」を 05:16・05:17・05:17・05:19 に（23・17・15・18 件）、「自動テスト CI スクリプト作成」を
     * 04:57 に 2 回（5・9 件）。1 回の作業探しで登録した作業は登録時刻（その回の開始時刻）が同じなので、目標ごとに登録時刻でまとめ、
     * 前のまとまりから 10 分以内に始まった 5 件以上のまとまりを「同時の重複」とみなす（正しい続きの分け直しは 30 分以上あいていた）。
     * 却下するのは未着手・中断のものだけ（進行中・完了は残す）。重複の側の作業に依存する作業も同じまとまりの中にしか無い。
     */
    private suspend fun dedupeConcurrent1224(tasks: List<WorkTaskEntity>, now: Long) {
        if (prefs().getBoolean("dedupe_1224", false)) return
        val dao = app.container.dao
        val from = 1798052400000L; val to = 1798059600000L // 12/24 04:00〜06:00（日本時間）
        val mine = tasks.filter { it.phase != null && it.createdAt in from until to && it.parentId != null && dao.taskMeta(it.id)?.origin == "DISCOVERY" }
        var rejected = 0; val where = mutableListOf<String>()
        for ((parent, ts) in mine.groupBy { it.parentId!! }) {
            var keptAt = -1L
            for ((at, group) in ts.groupBy { it.createdAt }.toSortedMap()) {
                if (keptAt >= 0 && at - keptAt <= 10 * 60_000L && group.size >= 5) {
                    val drop = group.filter { it.progressState in setOf(WorkTimelineRepository.TASK_STATE_NOT_STARTED, WorkTimelineRepository.TASK_STATE_PAUSED) }
                    for (t in drop) dao.insertWorkTask(t.copy(progressState = WorkTimelineRepository.TASK_STATE_REJECTED, retryAfter = null,
                        interruptionReason = "重複：作業探しが同時に動き、同じ目標を重ねて分けた分（12/24 の修正で却下）", updatedAt = now))
                    rejected += drop.size
                    if (drop.isNotEmpty()) where += "${tasks.firstOrNull { it.id == parent }?.title?.take(20) ?: parent} ${drop.size} 件"
                } else keptAt = at
            }
        }
        prefs().edit().putBoolean("dedupe_1224", true).apply()
        note("同時の作業探しで重ねて登録した作業を却下：$rejected 件（${where.joinToString("・").ifEmpty { "なし" }}）")
    }

    /**
     * 12/24 利用者「先にタスクを見積もりきってから着手するのが仕事の流れ」：中期目標を、完了までに要る短期の作業へ最初に全部分ける。
     * 件数の上限は設けない。1 回の返事は出力の長さで切れるので、「まだ出していない残り」を聞き直し、モデルが [] と答えたら分け終わり。
     * 聞き直しは [MAX_ROUNDS] 回まで（同じ問いを延々と繰り返さないための歯止め。件数の制限ではない）。分け終えた目標は記録する。
     */
    private suspend fun decompose(mid: WorkTaskEntity, goals: List<WorkTaskEntity>, now: Long): List<String> {
        val dao = app.container.dao
        val made = mutableListOf<String>()
        val scope = goals.filter { it.id == mid.id || dao.taskMeta(it.id)?.kind == "GOAL_LONG" }
        for (round in 1..MAX_ROUNDS) {
            val reply = app.container.learner.ask(maxOutputTokens = 8192, accept = { arraySlice(it) != null },
                prompt = prompt(scope, dao.getAllWorkTasks(), false, mid, round > 1)) ?: break
            val arr = arraySlice(reply)?.let { runCatching { Json.parseToJsonElement(it) as? JsonArray }.getOrNull() }
            if (arr != null && arr.isEmpty()) { markDecomposed(mid.id); break }
            val more = register(reply, goals, dao.getAllWorkTasks(), now)
            made += more
            if (more.isEmpty()) { if (round > 1) markDecomposed(mid.id); break } // 出てきた候補が全部既にある＝出し尽くした
        }
        note("中期目標「${mid.title.take(20)}」を分けた：${made.size} 件" + if (mid.id in prefs().getStringSet("decomposed", emptySet()).orEmpty()) "（分け終わり）" else "（続きは次回）")
        return made
    }

    private fun markDecomposed(id: String) {
        val cur = prefs().getStringSet("decomposed", emptySet()).orEmpty()
        prefs().edit().putStringSet("decomposed", cur + id).apply()
    }

    /**
     * 12/23 利用者：使用量の上限で止まった作業、または 1 件で [SPLIT_TOKENS] トークン以上を使って終わっていない作業を、
     * 2〜4 件の小さな作業に分ける。分けた元の作業は「却下（分割済み）」にして、同じ大きさで出し直さない。
     * 分けるのは作業探しと同じ決まり（確認の方法が要る・重複しない）で登録できたときだけ。分けられなければ元のまま。
     * 分割したら作業の名前を返す（その回の作業探しはそれで終わり）。
     */
    private suspend fun splitHeavy(tasks: List<WorkTaskEntity>, goals: List<WorkTaskEntity>, now: Long): String? {
        val dao = app.container.dao
        val done = prefs().getStringSet("split", emptySet()).orEmpty()
        val cand = tasks.filter { t -> t.phase != null && t.progressState == WorkTimelineRepository.TASK_STATE_PAUSED && t.id !in done &&
            !t.id.startsWith(Bench.PREFIX) && goals.any { it.id == t.parentId } }
            .map { t -> t to (t.sessionId?.let { sid -> runCatching { dao.usageEventsForSession(sid).first() }.getOrDefault(emptyList()).sumOf { it.inputTokens + it.outputTokens } } ?: 0L) }
            .firstOrNull { (t, tok) -> "Token limit" in t.interruptionReason.orEmpty() || "使用量の上限" in t.interruptionReason.orEmpty() || tok >= SPLIT_TOKENS }
            ?: return null
        val (t, tok) = cand
        val parent = goals.first { it.id == t.parentId }
        prefs().edit().putStringSet("split", (done + t.id).toList().takeLast(300).toSet()).apply()
        val others = tasks.filter { it.id != t.id }
        val base = prompt(goals.filter { it.id == parent.id || dao.taskMeta(it.id)?.kind == "GOAL_LONG" }, others, false, null)
        val handoff = t.sessionId?.let { sid -> runCatching { com.androidharness.app.agent.Handoff.build(dao.messages(sid).map { m ->
            com.androidharness.app.agent.Handoff.Msg(m.role, m.text, m.toolCallsJson, m.toolCallId, m.toolName, m.isError) }) }.getOrNull() }.orEmpty()
        if (handoff.isNotBlank()) FeatureUsage.hit(FeatureUsage.HANDOFF_SPLIT)
        val ask = base.replace("# 出力（これ以外は書かない）", "# 今回の向き（作業の分割）\n作業「${t.title}」は大きすぎて、${tok / 1000}k トークンを使っても終わらなかった" +
            "（${t.interruptionReason.orEmpty().take(120)}）。目的：${t.purpose.orEmpty().take(400)}\n" +
            (if (handoff.isNotBlank()) "ここまでの作業：\n$handoff\n" else "") +
            "この作業を、1 件が数十分・数万トークンで終わる 2〜4 件の短期の作業（level=SHORT, parent=${parent.id}）に分けて出してください。" +
            "ここまでに書いたファイルは活かし、残りの部分だけを分ける。順番に進める必要があるものは、前の作業の成果を前提として書く。\n\n# 出力（これ以外は書かない）")
        val reply = app.container.learner.ask(ask) ?: run { note("作業「${t.title.take(30)}」を分けようとしたが、モデルが使えなかった"); return null }
        val made = register(reply, goals, others, now)
        if (made.isEmpty()) { note("作業「${t.title.take(30)}」を分けられなかった（候補が登録の決まりを満たさない）。元のまま続ける"); return null }
        dao.insertWorkTask(t.copy(progressState = WorkTimelineRepository.TASK_STATE_REJECTED, retryAfter = null, updatedAt = now,
            interruptionReason = "大きすぎたので ${made.size} 件に分割した（${made.joinToString("・") { it.take(20) }}）"))
        note("大きすぎた作業「${t.title.take(30)}」（${tok / 1000}k トークン）を ${made.size} 件に分けた：${made.joinToString("・") { it.take(25) }}")
        ResumptionWorker.scheduleNow(context)
        return t.title
    }

    /**
     * 12/23 利用者「絶対に止まらないように。動かせるだけ動かして」：作業探しが 1 件も作れず手が空いたときの予備。
     * 直近 3 日に失敗した作業（確認の方法がある・まだやり直していない）を 1 件、新しい作業として作り直す。
     * 前の回で失敗しているので、作業選びは強いモデルが空くのを待って割り当てる（ModelAssignment の「難しい作業」）。
     */
    private suspend fun retryFailed(tasks: List<WorkTaskEntity>, now: Long): String? {
        val dao = app.container.dao
        val done = prefs().getStringSet("retried", emptySet()).orEmpty()
        val t = tasks.filter { it.progressState == WorkTimelineRepository.TASK_STATE_FAILED && now - it.updatedAt < 3 * 86_400_000L &&
            it.id !in done && !it.id.startsWith("retry-") && !it.id.startsWith(Bench.PREFIX) && !it.verificationMethod.isNullOrBlank() && it.phase != null }
            .maxByOrNull { it.updatedAt } ?: return null
        val id = "retry-" + java.util.UUID.randomUUID().toString().take(8)
        dao.insertWorkTaskIfAbsent(t.copy(id = id, title = ("やり直し：" + t.title).take(60), progressState = WorkTimelineRepository.TASK_STATE_NOT_STARTED,
            sessionId = null, retryAfter = null, interruptionReason = null, interruptionCause = null, lastError = null, completedAt = null, retryCount = 1,
            runState = null, leaseOwnerId = null, leaseExpiresAt = null, resumptionInProgress = 0, resumptionAttemptCount = 0, resumptionCircuitBreaker = null,
            createdAt = now, updatedAt = now))
        dao.taskMeta(t.id)?.let { m -> dao.upsertTaskMeta(m.copy(taskId = id)) }
        prefs().edit().putStringSet("retried", done + t.id).apply()
        ResumptionWorker.scheduleNow(context)
        return t.title
    }

    /**
     * 12/21 利用者：マルチタスクで沢山回して早く終わらせる。同時に抱える自分の作業の数を、端末の負荷で決める
     * （利用者の決定「上限は端末の負荷次第」）：充電中か電池 50% 以上で、本体が熱くなければ 8、そうでなければ 3、熱いときは 2（12/23 利用者の了承で 8→12）。
     * 実行用アプリは 3 つなので、4 件目からは同じ実行用アプリを分け合う（作業どうしの隔離は弱まるが、判定側・ネットワークからの
     * 隔離は変わらない）。
     */
    fun maxOpen(): Int = limitFor(context)


    /** 前もって用意しておく、すぐ動ける作業の数（上限の半分）。 */
    fun readyTarget(): Int = if (charging()) maxOpen() else (maxOpen() / 2).coerceAtLeast(READY_TARGET)

    /** 充電中なら、すぐ動ける作業を上限いっぱいまで用意する（12/24 利用者）。 */
    private fun charging(): Boolean = runCatching { (context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager).isCharging }.getOrDefault(false)

    private fun lowBattery(): Boolean = runCatching {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) in 0..29 && !bm.isCharging
    }.getOrDefault(false)

    /**
     * 12/25 利用者の決定（新しい課題を思いつかない問題の対策 1「弱点から課題を作る」）：直近 24 時間の失敗の理由・中断の理由の上位を
     * 作業探しに渡し、新しい目標・作業はそれを減らすものを優先させる。数字が残る限り課題が尽きない。モデルは使わない（集計だけ）。
     */
    private suspend fun weaknessBrief(): String {
        val dao = app.container.dao
        val since = System.currentTimeMillis() - 24 * 60 * 60_000L
        val ex = dao.recentExperiences(1500).filter { it.createdAt >= since }
        val er = dao.errorRecordsSince(since)
        // 01/01 19:45：ハーネスの記録の問題（CursorWindow）は作業で直せないので弱点に入れない（作業探しが回避のラッパーを作り続けていた）
        val failPairs = Evaluation.failReasons(ex, er).mapNotNull { it as? JsonObject }.map { o ->
            "失敗：${(o["reason"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull}" to
                ((o["tasks"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0)
        }.filterNot { harnessInternal(it.first) }.take(5)
        val pausePairs = dao.runEventsSince(since).filter { it.status != "completed" }
            .filterNot { harnessInternal(it.reason.orEmpty()) }
            .groupBy { (it.reason ?: "理由なし").replace(Regex("\\d+"), "#").take(60) }.entries.sortedByDescending { it.value.size }.take(5)
            .map { (k, v) -> "中断：$k" to v.size }
        val fails = failPairs.map { (k, n) -> "$k $n 件" }
        val pauses = pausePairs.map { (k, n) -> "$k $n 回" }
        val firstPass = if (ex.isEmpty()) null else 100 * ex.count { it.outcome == "SUCCESS" && it.verifyPassedFirst } / ex.size
        val bench = runCatching { Bench.weakProblems(dao) }.getOrDefault(emptyList()).take(4)
        if (fails.isEmpty() && pauses.isEmpty() && bench.isEmpty()) { FeatureUsage.hit(FeatureUsage.WEAKNESS_BRIEF_EMPTY); return "" }
        val now = System.currentTimeMillis()
        prefs().edit().putLong("weakness_brief_at", now)
            .putString("weakness_trend", WeaknessTrend.update(prefs().getString("weakness_trend", "").orEmpty(), failPairs + pausePairs, now)).apply()
        FeatureUsage.hit(FeatureUsage.WEAKNESS_BRIEF_GIVEN)
        return "# 今の弱点（直近 24 時間の記録。新しい中期目標・学習・自己改善の作業は、これを減らすものを優先する）\n" +
            (firstPass?.let { "- 1 回目で合格した作業の割合 約 $it%\n" } ?: "") + (fails + pauses).joinToString("\n") { "- $it" } + "\n" +
            (if (bench.isEmpty()) "" else { FeatureUsage.hit(FeatureUsage.BENCH_WEAK_GIVEN)
                "# 問題集（定期評価）で解けなかった・1 回目の確認で落ちた問題（直近 3 回。その力を伸ばす学習・自己改善の作業を出す。問題そのものを解き直す作業は出さない）\n" +
                    bench.joinToString("\n") { "- $it" } + "\n" }) + "\n"
    }

    private suspend fun prompt(goals: List<WorkTaskEntity>, tasks: List<WorkTaskEntity>, widen: Boolean = false, focus: WorkTaskEntity? = null, cont: Boolean = false): String {
        val dao = app.container.dao
        val selfModel = SelfModel.compute(dao).joinToString("\n") { "- " + SelfModel.format(it).take(200) }
        val check = SelfCheck(app).lastReport().orEmpty()
        return buildString {
            append("あなたは自律エージェント（Android 上のハーネス）の計画係です。最終目標を前に進めるために、今すぐ着手できることを 4〜8 件提案してください（互いに独立して同時に進められるものを多めに。進行中の作業や他の候補と同じファイルを直す候補は、順番待ちになり同時に進まないので避け、別のファイル・別の目標の作業を選ぶ）。" +
                "順番の次の一歩だけでなく、前の作業の完了を待たずに並行して進められる独立した作業（調査・試作・評価の仕組み・基盤・道具づくり）も出してください。\n\n")
            append("# 目標（承認済み）\n")
            for (g in goals) {
                val kind = dao.taskMeta(g.id)?.kind
                append("- id=").append(g.id).append(" [").append(if (kind == "GOAL_LONG") "長期" else "中期").append("] ").append(g.title).append("\n  ")
                    .append(g.purpose.orEmpty().take(300)).append("\n")
                val children = tasks.filter { it.parentId == g.id }.sortedByDescending { it.updatedAt }.take(20)
                val done = children.filter { it.progressState == WorkTimelineRepository.TASK_STATE_COMPLETED }
                val other = children - done.toSet()
                if (done.isNotEmpty()) append("  - 完了済み（同じものや言い換えを出さない。これらの次の段階を出す）：")
                    .append(done.joinToString("・") { it.title.take(40) }).append("\n")
                for (c in other) append("  - 下の作業：").append(c.title.take(60)).append("（").append(c.progressState).append("）\n")
            }
            val emptyMids = goals.filter { g -> dao.taskMeta(g.id)?.kind == "GOAL_MID" && tasks.none { it.parentId == g.id } }
            if (emptyMids.isNotEmpty()) {
                append("\n# 作業がまだ 1 つも無い承認済みの中期目標（最優先：まずこの下に短期の作業 level=SHORT を出す。新しい中期目標は出さない）\n")
                for (m in emptyMids.take(8)) append("- id=").append(m.id).append(" ").append(m.title.take(60)).append("\n")
            }
            val waiting = tasks.filter { it.progressState == WorkTimelineRepository.TASK_STATE_AWAITING_CHECK_APPROVAL && dao.taskMeta(it.id)?.kind == "GOAL_MID" }
            if (waiting.isNotEmpty()) {
                append("\n# 利用者の承認待ちの中期目標（これと同じ・似た目標は出さない）\n")
                for (w in waiting) append("- ").append(w.title.take(60)).append("\n")
            }
            append("\n# 自分の成績\n").append(selfModel.ifEmpty { "なし" })
            append("\n\n# 自己点検\n").append(check.ifEmpty { "なし" })
            val failedRecent = tasks.filter { it.progressState == WorkTimelineRepository.TASK_STATE_FAILED &&
                System.currentTimeMillis() - it.updatedAt < 48 * 60 * 60_000L }
                .filterNot { f -> harnessInternal(runCatching { dao.getErrorRecordsByTask(f.id) }.getOrDefault(emptyList()).lastOrNull()?.message.orEmpty()) }
                .take(6)
            if (failedRecent.isNotEmpty()) {
                append("\n\n# 最近失敗した作業（同じ大きさ・同じやり方で出し直さない。小さく分けるか、別の方法にする）\n")
                for (f in failedRecent) {
                    val why = runCatching { dao.getErrorRecordsByTask(f.id) }.getOrDefault(emptyList()).lastOrNull()?.message.orEmpty()
                    append("- ").append(f.title.take(50)).append("：").append(why.substringAfter("」: ").take(100)).append("\n")
                }
            }
            append("\n\n# 決まり\n")
            append("- 長期目標の直下には「中期目標」（level=MID）を提案できる。中期目標は利用者の承認を待つ。中期目標は、数日〜数週で達成を確かめられる具体的なもの。" +
                "中期目標にするのは、ハーネスが進む方向を変えるもの（新しい能力・新しい分野）だけ。確認の書き方・手順・規格・テンプレート・設定・環境の整備のような、やり方の改善は中期目標にせず、短期の自己改善（level=SHORT, kind=IMPROVEMENT）にする（承認は要らない）。" +
                "中期目標には ask を付ける：{\"what\":\"承認すると何が始まるか\",\"why\":\"なぜ利用者の判断が要るか\",\"ifNo\":\"却下するとどうなるか\"}。それぞれ 1〜2 文で、ファイル名・コマンド・英語の専門用語を使わず、初めて読む人に分かる言葉で書く。\n")
            append("- 承認済みの中期目標の下、または長期目標の直下に「短期の作業」（level=SHORT）を提案できる。長期目標の直下には、最終目標に直接役立つ調査・試作・学習・自己改善を置ける。短期の作業はすぐ実行される。1 回の作業（数十分）で終わる大きさにする。" +
                "ファイルは 1〜2 個・各 100 行以内、確認は 1〜2 個で済む大きさ。大きい機能は、最初の小さな一歩だけを出す。\n")
            append("- 作業はスマートフォン上の隔離した作業場所で、Python・シェル・調査・Git（ai/ ブランチへの送信とプルリクエストまで）でできることだけ。ハーネス本体のプログラムは、プルリクエストを出すところまで（取り込みは利用者）。\n")
            append("- 既にある作業と同じものは出さない。完了済みの作業で中期目標が十分に進んだと考えるなら、その目標の残りの段階（統合・動作確認・次の機能）を出す。\n")
            prefs().getString("last_rejected", null)?.let { append("- 前回「似た作業がある」で断った候補（出し直さない）：").append(it).append("\n") }
            prefs().getString("last_crowded", null)?.let { append("- 次のファイルは未完了の作業が既に多く、同時に進まないので、このファイルを直す候補は出さない：").append(it).append("\n") }
            append("- checks は完了を機械で確かめる方法：{\"type\":\"file_exists\",\"path\":\"…\"} か {\"type\":\"file_contains\",\"path\":\"…\",\"text\":\"…\"} か {\"type\":\"command\",\"command\":\"…\",\"text\":\"…\"}。必ず 1 つ以上。" +
                "command の確認は別の確認用アプリで Python の標準ライブラリだけで動く（pytest・mypy・flake8 などは無い）。テストは python3 -m unittest か python3 -c で書く（1 ファイルなら python3 -m unittest tests/test_x.py。discover にはフォルダだけを渡す）。text はその出力にそのまま現れる文字（説明文ではない。例：ls -l agents.py なら agents.py）なので、grep -q や > /dev/null で出力を消さない。python3 -c で text を見るなら print で出す。python3 -c は作業で作ったファイルを import か open して確かめる（その場で関数を定義して試すだけの確認は作業の出来を見ない）。シェルスクリプトは ./x.sh ではなく bash x.sh で動かす（写しに実行権は付かない）。Python のファイルは bash ではなく python3 x.py で動かす。/tmp には書けないので出力先は作業場所の中にする。grep -c は件数が変わるので使わない。print(len(...)) のように数字だけを出すなら text はその数字にする。text は大文字小文字も区別する（unittest の成功は「OK」）。file_exists・file_contains の path はファイルにする（フォルダは確かめられない）。\n")
            append("- value（目標への価値）・urgency（急ぎ）・cost（手間）・risk（失敗や害の恐れ）は 0〜1。\n\n")
            // 12/24 利用者「大量にタスクが残っているのに、用意する作業が少ないのが問題」：目標ごとに次の 3〜5 件だけ聞いていたのを、
            // 目標を完了させるまでの短期の作業を一度に全部（最大 8 件・順番は dependsOn）出させる。並行で進められるよう、別のファイルを直す作業に分ける。
            if (focus != null) append("# 今回の向き\n中期目標 id=${focus.id}「${focus.title}」を完了させるまでに必要な短期の作業（level=SHORT, parent=${focus.id}）を、まだ無いものは全部出してください。" +
                "1 回の返事が長くなりすぎて途中で切れないよう、1 回は 6 件までにし、残りは次に聞かれたときに出す。もう要る作業が無ければ [] だけを返す。" +
                (if (cont) "これは続きの問いです。上の作業一覧にある（今回登録した）ものは出さず、残りだけを出す。" else "") +
                "同時に進められるよう、なるべく別々のファイルを作る・直す作業に分け、前の作業の成果が要るものだけ dependsOn で順番を示す。purpose は 200 字以内。" +
                "上に書いた完了済み・進行中・未着手の作業と重ならないもの。1 件は数十分で終わる大きさ。cost にはかかる見積もり（0〜1）を入れる。中期目標（level=MID）は出さない。\n" +
                (lastGoalCheckGap(focus.id, tasks)?.let { gap -> FeatureUsage.hit(FeatureUsage.GOAL_CHECK_GAP_GIVEN)
                    "前回の完了確認は次の理由で不合格だった。まずこの不足を埋める作業を出す（確認のコマンドが通るようにする）：$gap\n" } ?: "") + "\n")
            // 12/29 利用者の決定：中期目標は長期目標までの今の段階に近づけるものだけ（LongGoalStages）。
            if (focus == null) LongGoalStages.brief(app)?.let { FeatureUsage.hit("stageBrief"); append(it) }
            if (focus == null) runCatching { weaknessBrief() }.getOrNull()?.takeIf { it.isNotBlank() }?.let { append(it) }
            // 12/28 15:32：最後の中期目標が 15:15 に完了し、進めている中期目標が 0 件になった（違和感 goal_empty）。次の中期目標は
            // widen（直近 2 回 0 件登録）のときしか求めないが、長期目標の直下の作業は毎回登録できるので widen にならず、中期目標が出ないままになる。
            // 進めている中期目標が無いときは、widen でなくても次の中期目標を 1〜2 件必ず含めさせる（12/25 利用者の決定で承認は自動）。
            if (focus == null && !widen && goals.none { dao.taskMeta(it.id)?.kind == "GOAL_MID" }) {
                FeatureUsage.hit(FeatureUsage.NO_MID_ASK_MID)
                append("# 進めている中期目標がありません\n今回は必ず、次の中期目標（level=MID, parent=長期目標の id）を 1〜2 件含めてください。" +
                    "完了済みの作業の上に立つ、数日で達成を確かめられる次の段階の目標にする。\n\n")
            }
            if (widen) append("# 今回の向き\n中期目標の下の作業は出尽くしています（直近 2 回の提案がすべて重複）。今回は次の 2 種類だけを出してください。\n" +
                "1) 長期目標の直下の学習・自己改善（level=SHORT, kind=LEARNING か IMPROVEMENT）：自分の失敗の記録・作業の流れ・知識を調べて、" +
                "作業の進め方や確認の作り方を良くする小さな作業。\n2) 次の中期目標（level=MID）：完了済みの作業の上に立つ、次の段階の目標（利用者の承認待ちになる）。\n\n")
            append("# 出力（これ以外は書かない）\nJSON の配列だけ：[{\"level\":\"MID|SHORT\",\"parent\":\"目標の id\",\"kind\":\"TASK|LEARNING|IMPROVEMENT\",")
            append("\"title\":\"…（40 字まで）\",\"purpose\":\"…（具体的な手順。400 字まで）\",\"completion\":\"…\",\"checks\":[…],")
            append("\"value\":0.0,\"urgency\":0.0,\"cost\":0.0,\"risk\":0.0,\"after\":[\"この中の先に終える作業の title\"],\"ask\":{…中期目標だけ},\"change\":\"…中期目標だけ\",\"verify\":\"…中期目標だけ\"}]。after は前の作業の成果が要るときだけ。" +
                "中期目標（level=MID）は change（変わること：ハーネス本体・仮想世界・段階の数字のどれが、どう変わるか）と verify（確かめ方：どの数字・記録で確かめるか）を必ず書く（無い中期目標は登録しない）。提案が無ければ []。")
        }
    }

    private suspend fun register(reply: String, goals: List<WorkTaskEntity>, tasks: List<WorkTaskEntity>, now: Long): List<String> {
        val dao = app.container.dao
        val slice = arraySlice(reply)
        if (slice == null) { note("発見の応答の形が違う: ${reply.take(100)}"); return emptyList() }
        // 12/23：配列全体が読めない（引用符の漏れ等）と 1 件も登録できず作業が止まった。読める {…} だけ拾う。
        val arr = runCatching { Json.parseToJsonElement(slice) as? JsonArray }.getOrNull()
            ?: objectsOf(slice).takeIf { it.isNotEmpty() }?.let { JsonArray(it) }?.also { note("発見の応答の一部が読めないため、読める ${it.size} 件だけ使う") }
            ?: run { note("発見の応答を読めない: ${reply.take(100)}"); return emptyList() }
        val rejected = tasks.filter { it.progressState == WorkTimelineRepository.TASK_STATE_REJECTED && now - it.updatedAt < 30 * 86_400_000L }
        val failed = tasks.filter { it.progressState == WorkTimelineRepository.TASK_STATE_FAILED }
        val live = tasks - failed.toSet()
        val made = mutableListOf<String>()
        val madeIds = HashMap<String, String>() // 同じ返事の中で先に登録した作業の title → id（after による順番に使う）
        val rejectedNow = mutableListOf<String>()
        // 中期目標どうしは言い回しの違い（「〜エンジンの基盤構築」と「〜基盤の構築」）で Jaccard が 0.6 を下回るので、包含でも見る（12/19）。
        // 12/23：承認済みの中期目標が 12 件も作業なしのまま、発見が中期目標ばかり出して作業が止まった。
        val emptyMidCount = goals.count { g -> dao.taskMeta(g.id)?.kind == "GOAL_MID" && tasks.none { it.parentId == g.id } }
        val midGoalTitles = tasks.filter { it.progressState != WorkTimelineRepository.TASK_STATE_REJECTED && dao.taskMeta(it.id)?.kind == "GOAL_MID" }.map { it.title }
        val noOpenMid = goals.none { g -> dao.taskMeta(g.id)?.kind == "GOAL_MID" }
        val openFiles = tasks.filter { it.phase != null && it.progressState !in DONE }.map { TaskFiles.of(it) }.toMutableList()
        val crowdedNow = linkedSetOf<String>()
        for (el in arr.take(20)) {
            val o = el as? JsonObject ?: continue
            fun str(k: String) = o[k]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            fun num(k: String) = (o[k]?.jsonPrimitive?.doubleOrNull ?: 0.5).coerceIn(0.0, 1.0)
            var level = str("level").uppercase(); val parent = goals.firstOrNull { it.id == str("parent") } ?: continue
            val parentKind = dao.taskMeta(parent.id)?.kind
            val kind = str("kind").uppercase().takeIf { it in setOf("TASK", "LEARNING", "IMPROVEMENT") } ?: "TASK"
            val title = str("title").take(60)
            // 01/02 13:32：中期目標の候補が purpose に「変わること：・確かめ方：」を書かず 12:36〜13:04 に 14 件断られ、中期目標 0 件が続いた
            // （出力の形の purpose が「具体的な手順」と書いてあり、段階の説明の形より後ろで優先された）。別の欄 change・verify で受け、purpose に足す。
            val purpose = KnowledgeBase.redact(LongGoalStages.withChange(str("purpose"), str("change"), str("verify"))).take(1200)
            // 12/22：やり方の改善は承認を求めず、長期目標の直下の自己改善の作業にする。
            var kindNow = kind
            // 12/28 19:32：進めている中期目標が 0 件で次の中期目標を求めたのに、「住人の個別設定保存機能」が「設定」の言葉だけで
            // やり方の改善にされ、中期目標が 0 件のままだった（違和感 goal_empty）。中期目標が無いときは、求めた中期目標を言葉で落とさない。
            if (level == "MID" && noOpenMid && !ApprovalPolicy.needsApproval(title, purpose)) {
                FeatureUsage.hit(FeatureUsage.NO_MID_KEPT_MID); note("「${title.take(30)}」は進めている中期目標が無いので、中期目標のまま登録する")
            } else if (level == "MID" && !ApprovalPolicy.needsApproval(title, purpose)) {
                note("「${title.take(30)}」はやり方の改善なので、承認を求めず自己改善の作業にする"); level = "SHORT"; kindNow = "IMPROVEMENT"
            }
            val checks = (o["checks"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.map { c ->
                val cmd = c["command"]?.jsonPrimitive?.contentOrNull
                if (c["type"]?.jsonPrimitive?.contentOrNull != "command" || cmd == null) c
                else lsDirFix(cmd, c["text"]?.jsonPrimitive?.contentOrNull.orEmpty()).let { f ->
                    if (f == cmd) c else JsonObject(c + ("command" to kotlinx.serialization.json.JsonPrimitive(f))) }
            }.filter { c ->
                when (c["type"]?.jsonPrimitive?.contentOrNull) {
                    "file_exists" -> !c["path"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()
                    "file_contains", "command" -> !c["text"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() &&
                        !(c["path"] ?: c["command"])?.jsonPrimitive?.contentOrNull.isNullOrBlank() &&
                        // 確認用アプリに pytest は無く exit 127 で必ず不合格になる（12/20 auto-4c92208e）。
                        !(c["type"]?.jsonPrimitive?.contentOrNull == "command" &&
                            Regex("^\\s*(python3?\\s+-m\\s+)?(py\\.test|pytest)\\b").containsMatchIn(c["command"]?.jsonPrimitive?.contentOrNull.orEmpty())) &&
                        // 出力を消す書き方（grep -q・> /dev/null）では text が出力に現れず、exit 0 でも必ず不合格になる（12/21 auto-594b4b35）。
                        !(c["type"]?.jsonPrimitive?.contentOrNull == "command" &&
                            Regex("\\bgrep\\s+(-\\w*q\\w*|--quiet|--silent)\\b|(?<![2&])>\\s*/dev/null\\s*$").containsMatchIn(c["command"]?.jsonPrimitive?.contentOrNull.orEmpty())) &&
                        !(c["type"]?.jsonPrimitive?.contentOrNull == "command" && unusableCommand(c["command"]?.jsonPrimitive?.contentOrNull.orEmpty())) &&
                        !(c["type"]?.jsonPrimitive?.contentOrNull == "command" && countOnlyMismatch(c["command"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                            c["text"]?.jsonPrimitive?.contentOrNull.orEmpty())) &&
                        !(c["type"]?.jsonPrimitive?.contentOrNull == "command" && gitCleanTreeCheck(c["command"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                            c["text"]?.jsonPrimitive?.contentOrNull.orEmpty())) &&
                        !(c["type"]?.jsonPrimitive?.contentOrNull == "command" && unittestCaseMismatch(c["command"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                            c["text"]?.jsonPrimitive?.contentOrNull.orEmpty()))
                    else -> false
                }
            }.let { list ->
                val dirs = directoryPaths(list.filter { it["type"]?.jsonPrimitive?.contentOrNull != "command" }
                    .mapNotNull { it["path"]?.jsonPrimitive?.contentOrNull })
                list.filter { c -> c["type"]?.jsonPrimitive?.contentOrNull == "command" ||
                    (c["path"]?.jsonPrimitive?.contentOrNull?.trim() !in dirs && !outsideWorkspacePath(c["path"]?.jsonPrimitive?.contentOrNull.orEmpty())) }
            }
            val candFiles = TaskFiles.ofParts(checks.filter { it["type"]?.jsonPrimitive?.contentOrNull != "command" }
                .mapNotNull { it["path"]?.jsonPrimitive?.contentOrNull }, title)
            val reason = when {
                title.length < 4 || purpose.length < 10 -> "題名か目的が短い"
                level !in setOf("MID", "SHORT") -> "level が不正"
                level == "MID" && parentKind != "GOAL_LONG" -> "中期目標の親は長期目標だけ"
                level == "MID" && emptyMidCount >= 2 -> "作業の無い中期目標が $emptyMidCount 件あるので、新しい中期目標は出さない"
                checks.isEmpty() -> "確認の方法が無い"
                // 01/01 23:32（E-1h-4）：実行の後に読めない確認（型の違う値など）は登録しない（必ず「検証仕様がない」で失敗する）。
                com.androidharness.app.agent.CompletionVerifier.parse("""{"checks":${JsonArray(checks)}}""") == null ->
                    "確認の形が読めない".also { FeatureUsage.hit(FeatureUsage.SPEC_UNREADABLE_REJECTED) }
                num("value") * (1 - num("risk")) < MIN_WORTH -> "価値が低い"
                // 失敗した作業は 1 回だけ出し直せる（12/21：確認の不具合で落ちた作業がすべて「重複」で弾かれ、2 時間以上手が止まった）。
                failed.count { Learner.similarity(it.title, title) >= 0.6 } >= 2 -> "同じ作業が 2 回失敗"
                (live.map { it.title } + made).any { fingerprint(it) == fingerprint(title) } ||
                    rejected.any { Learner.similarity(it.title, title) >= 0.6 } -> "重複"
                (live.map { it.title } + made).any { Learner.similarity(it, title) >= 0.6 } -> "似た作業がある"
                level == "MID" && (midGoalTitles + made).any { containment(it, title) >= 0.8 } -> "似た中期目標がある"
                // 12/30 利用者「同じようなタスクを何回も実施していて進んでるのかわからない。これで何がどうなるか分からない」：
                // 中期目標は「変わること（ハーネス本体・仮想世界・段階の数字のどれがどう変わるか）」と「確かめ方」を書いたものだけ。
                level == "MID" && !LongGoalStages.statesChange(purpose) -> "何が変わるか（変わること：・確かめ方：）が書かれていない"
                level == "SHORT" && crowdedFile(candFiles, openFiles) != null ->
                    "同じファイル（${crowdedFile(candFiles, openFiles)}）の未完了の作業が $FILE_OPEN_CAP 件以上ある"
                else -> null
            }
            if (reason != null && reason.startsWith("同じファイル")) {
                FeatureUsage.hit(FeatureUsage.DISCOVERY_FILE_CROWDED); crowdedFile(candFiles, openFiles)?.let { crowdedNow += it }
            }
            if (reason != null) {
                note("候補「${title.take(30)}」を登録しない：$reason" + (if (reason.startsWith("何が変わるか")) "（目的の頭：${purpose.take(60)}）" else ""))
                if (reason == "似た作業がある" || reason == "重複") rejectedNow += title.take(40)
                continue
            }
            val id = (if (level == "MID") "goal-mid-" else "auto-") + java.util.UUID.randomUUID().toString().take(8)
            // 12/24：同じ返事の中の先の作業（title）を after で指していれば、その完了を待つ（依存）。見つからない名前は無視する。
            val after = ((o["after"] as? JsonArray)?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim() } ?: emptyList())
                .mapNotNull { t -> madeIds[t] ?: madeIds.entries.firstOrNull { Learner.similarity(it.key, t) >= 0.8 }?.value }.distinct()
            val checksJson = """{"checks":${JsonArray(checks)}}"""
            dao.insertWorkTaskIfAbsent(WorkTaskEntity(id = id, parentId = parent.id, phase = if (level == "MID") null else 9,
                title = title, purpose = purpose, completionCondition = str("completion").take(400).ifEmpty { "確認がすべて通ること" },
                verificationMethod = checksJson,
                progressState = if (level == "MID") WorkTimelineRepository.TASK_STATE_AWAITING_CHECK_APPROVAL else WorkTimelineRepository.TASK_STATE_NOT_STARTED,
                dependsOn = after.joinToString(",").ifEmpty { null }, createdAt = now, updatedAt = now))
            dao.upsertTaskMeta(TaskMetaEntity(id, if (level == "MID") "GOAL_MID" else kindNow, "DISCOVERY", num("value"), num("urgency"),
                num("cost"), num("risk"), fingerprint(title), now))
            if (level == "MID") {
                val a = o["ask"] as? JsonObject
                fun ak(k: String) = (a?.get(k) as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.let { ApprovalPolicy.plain(it) }?.takeIf { it.length >= 8 }
                val fb = ApprovalPolicy.fallback(title)
                ApprovalPolicy.save(context, id, ApprovalPolicy.Ask(ak("what") ?: fb.what, ak("why") ?: fb.why, ak("ifNo") ?: fb.ifNo))
                if (!AUTO_APPROVE_MID) ApprovalPolicy.post(context, id, title, checks, purpose)
            }
            if (level == "SHORT" && purpose.startsWith(SelfPatchTool.MARKER)) FeatureUsage.hit("discoverySelfPatch")
            made += title
            madeIds[title] = id
            if (level == "SHORT") openFiles += candFiles
        }
        prefs().edit().putString("last_rejected", rejectedNow.joinToString("・").ifEmpty { null })
            .putString("last_crowded", crowdedNow.take(8).joinToString("・").ifEmpty { null }).apply()
        return made
    }

    fun note(text: String) {
        val p = prefs()
        val list = p.getString("log", "").orEmpty().split('\n').filter { it.isNotBlank() }
        val line = "${java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.JAPAN).format(java.util.Date())} $text"
        p.edit().putString("log", (list + line).takeLast(30).joinToString("\n")).apply()
    }

    /** 作業では直せないハーネスの記録の問題（CursorWindow・切った大きすぎる欄の印）。01/01 19:45。 */
    internal fun harnessInternal(text: String): Boolean =
        com.androidharness.app.data.db.OversizedRowHealer.isOversizedRowText(text)

    /** 弱点ごとの前後の回数（書き戻しの weaknessEffect）。 */
    fun weaknessEffect(): List<String> = WeaknessTrend.report(prefs().getString("weakness_trend", "").orEmpty())

    fun log(): List<String> = prefs().getString("log", "").orEmpty().split('\n').filter { it.isNotBlank() }
}
