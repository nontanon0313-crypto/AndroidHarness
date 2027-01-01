package com.androidharness.app.agent

/**
 * Detects model output loops where the same (or cycling) content is emitted
 * over and over. Designed so that *any* message pattern that floods the
 * stream is stopped, not only a few hard-coded phrases.
 *
 * Covered patterns:
 * 1. Identical line spam ("進捗：…\n" × N)
 * 2. Exact trailing block of any length (no step gaps)
 * 3. Whitespace-normalized trailing block
 * 4. Alternating / longer cycles (A B A B…, A B C … up to period 8)
 * 5. Near-duplicate lines (same after light normalization / shared long prefix)
 * 6. Short-unit runs (micro-stutter, same 4–11 char fragment × many)
 * 7. High density of one line (or shared prefix) in the recent window
 * 8. Low uniqueness ratio on long text (few distinct lines dominate)
 * 9. Large section / paragraph repeat (status reports, markdown blocks >500 chars)
 * 10. Whole-message near-duplicate against a previous answer fingerprint (cross-round; AgentEngine)
 *
 * Not covered (handled elsewhere):
 * - Same tool-call rounds → ProgressTrack / TaskExecutionGuard
 * - Full-document regenerate prefixes → RunManager.isDuplicateStream
 * - Cross-round similar answers → AgentEngine AnswerRepeatGuard
 */
object OutputLoopDetector {

    data class Result(
        val detected: Boolean,
        val repeatCount: Int = 1,
        val unitLength: Int = 0,
        val reason: String = "",
    )

    private const val MIN_UNIT = 12
    private const val MIN_SHORT_UNIT = 4
    /**
     * Upper bound for trailing-block unit search.
     * Was 500: long CI/status reports (1–3KB) repeated 3+ times were invisible to
     * exactTrailingBlock / normalizedTrailingBlock — a root cause of recurring floods.
     */
    private const val MAX_UNIT = 8_000
    private const val MIN_LINE_LEN = 6
    /** [inspectRunaway] の反復回数と行の最小長。 */
    private const val RUNAWAY_REPEATS = 3
    private const val RUNAWAY_MIN_LINE = 20
    /** 離れた位置の同一行は、この回数で暴走とみなす（コードの下書きの正常な重複を避ける）。 */
    private const val RUNAWAY_SCATTERED_REPEATS = 6
    private const val LINE_REPEAT_THRESHOLD = 2
    private const val BLOCK_REPEAT_THRESHOLD = 2
    private const val SHORT_RUN_THRESHOLD = 4
    /** Check cycle periods 2..CYCLE_PERIODS (was 3; longer cycles were missed). */
    private const val CYCLE_PERIODS = 24
    /** Period must complete this many times at the end of the stream. */
    private const val CYCLE_MIN_REPEATS = 2
    /** Was 20/5: planning spam of ~2–4 variants needs a tighter window to fire early. */
    private const val DENSITY_WINDOW = 12
    private const val DENSITY_THRESHOLD = 2
    private const val NEAR_DUP_PREFIX = 12
    /**
     * Was 15/0.35: "I'll check size" loops reach dozens of lines but detection waited too long;
     * already-emitted UI text could not be retracted. Fire earlier.
     */
    private const val UNIQUENESS_MIN_LINES = 4
    /** 低ユニーク長文は内容を問わず止める（文言リスト非依存の最終網）。 */
    private const val UNIQUENESS_RATIO = 0.50
    /** Section/paragraph repeat: min section size and min repeats. */
    private const val SECTION_MIN_CHARS = 80
    private const val SECTION_MIN_REPEATS = 2
    /**
     * 「確認します」「実行します」など意図表明だけの行が直近に密集しているとループ。
     * ツールを呼ばずに同じ宣言を連発する障害（du -sh / AppContainer 探索の無限宣言）向け。
     */
    private const val PLANNING_WINDOW = 24
    private const val PLANNING_MIN_HITS = 2
    /** 同一 planningKey は 2 回で止める（以前は 3。交互言い換えでも早期停止）。 */
    private const val INTENT_KEY_REPEAT_THRESHOLD = 2
    /** 連続する計画宣言行の上限。ツール呼び出しなしの宣言連発を構造的に止める。 */
    private const val CONSECUTIVE_PLANNING_LIMIT = 4
    /** A-B-A-B 形式の交互宣言を検知する最小行数（2周期 = 4行）。 */
    private const val ALTERNATING_MIN_LINES = 4
    /**
     * 形態ベース（特定文言非依存）: 「〜します／する」型の宣言行が連続したら止める。
     * フレーズリストを増やさなくても同型ループを拾う。
     */
    private const val FORM_PLANNING_CONSECUTIVE = 5
    /** 直近ウィンドウで宣言形態行の割合がこれ以上かつ行数が十分なら停止。 */
    private const val FORM_DENSITY_WINDOW = 12
    private const val FORM_DENSITY_MIN_LINES = 6
    private const val FORM_DENSITY_RATIO = 0.70
    /** 決定・結論系の形態が短期間に何度も出たら方針振動とみなす。 */
    private const val DECISION_FORM_HITS = 4

    private val PLANNING_LINE = Regex(
        """(を|の)?(確認|実行|検索|読み込み|検証|調査|探索|取得|作成|修正|更新|待機|スキップ|編集|変更|処理|準備|実装|整理|まとめ|提示|書き直し|書き換え|再作成|検討|判断|決定|見直し)(します|する|中|を続け|のため)|確認。|メソッド確認|を読みます|を読む。|インターフェースを読む|対応可能です|アノテーション|du\s+-sh|grep\s+で|を検索します|git\s+add|HarnessDao|@Database|@SkipQueryVerification|工程\d+|判断を仰ぐ|最終報告|これ以上の実装|調査結果だけで終了|繰り返し要求しない|子タスク定義|マスタープラン|テストファイルを書き直|最終決定|最終判断|方針で進め|CI でテスト|CIでテスト|ユーザーに報告|許可を求め""",
    )


    /**
     * 特定の語彙に依存しない「宣言形態」。
     * 行末が します/しましょう/する。/すべき 等、または行が短い意志表明。
     * 中身のトピックが何であれ、ツールなし宣言の量産を拾う。
     */
    private val DECLARATIVE_FORM = Regex(
        """(?:します[。．]?$|しましょう[。．]?$|してみます[。．]?$|していく[。．]?$|する[。．]$|すべき[。．]?$|必要がある[。．]?$|方針と(?:する|します)|ことに(?:する|します)|方式に(?:変更|する|します)|アプローチで(?:進める|進めます))""",
    )
    /** 決定・結論の形態（語は広く、特定フレーズ固定ではない） */
    private val DECISION_FORM = Regex(
        """(?:最終?決定|最終?判断|方針(?:を|は|で)|結論(?:として|は)|これで(?:進める|確定)|採用する|採用します|に決定|と判断)""",
    )

    /**
     * 暴走（完全一致の反復）だけを検出する。思考（thinking）用（D-23）。
     *
     * 思考は正常でも似た行（箇条書き・場合分け）を多く含むため、[inspect] の類似判定は誤検知する。
     * ここでは「同じ文章をそのまま繰り返している」強い証拠だけで止める:
     * - 末尾の同一ブロック（12 文字以上）が 3 回以上連続
     * - 同一の行（空白を除いて 20 文字以上）が 3 回以上
     * - 複数行の並びが 3 周以上そのまま繰り返す
     */
    fun inspectRunaway(raw: String): Result {
        if (raw.length < MIN_UNIT * RUNAWAY_REPEATS) return Result(false)
        // 末尾ブロックの連続反復
        val maxUnit = minOf(raw.length / RUNAWAY_REPEATS, MAX_UNIT)
        var unitLen = MIN_UNIT
        while (unitLen <= maxUnit) {
            val unit = raw.substring(raw.length - unitLen)
            if (unit.isNotBlank()) {
                var count = 1
                var pos = raw.length - unitLen
                while (pos >= unitLen && raw.substring(pos - unitLen, pos) == unit) {
                    count++
                    pos -= unitLen
                }
                if (count >= RUNAWAY_REPEATS) return Result(true, count, unitLen, "runaway-block x$count len=$unitLen")
            }
            unitLen += step(unitLen)
        }
        val lines = significantLines(raw).map { normalize(it) }
        // 同一行の多発: 連続して 3 回、または離れていても 6 回。
        // 思考の中のコードの下書き（テストの `with self.assertRaises(ValueError):` が 3 か所など）は
        // 離れた同一行を正常に含むので、離れた 3 回では止めない（12/20 auto-e4efacca の誤検知）。
        var runKey = ""
        var run = 0
        for (l in lines) {
            if (l.length >= RUNAWAY_MIN_LINE && l == runKey) run++ else { runKey = l; run = 1 }
            if (run >= RUNAWAY_REPEATS && l.length >= RUNAWAY_MIN_LINE) {
                return Result(true, run, l.length + 1, "runaway-line x$run: ${l.take(60)}")
            }
        }
        lines.filter { it.length >= RUNAWAY_MIN_LINE }.groupBy { it }.maxByOrNull { it.value.size }?.let { (key, hits) ->
            if (hits.size >= RUNAWAY_SCATTERED_REPEATS) return Result(true, hits.size, key.length + 1, "runaway-line x${hits.size}: ${key.take(60)}")
        }
        // 行の並びの周回
        for (period in 2..CYCLE_PERIODS) {
            val need = period * RUNAWAY_REPEATS
            if (lines.size < need) break
            val tail = lines.takeLast(need)
            val pattern = tail.take(period)
            if (pattern.distinct().size < 2 || pattern.any { it.length < MIN_LINE_LEN }) continue
            if ((1 until RUNAWAY_REPEATS).all { rep -> tail.subList(rep * period, (rep + 1) * period) == pattern }) {
                return Result(true, RUNAWAY_REPEATS, pattern.sumOf { it.length + 1 }, "runaway-cycle p=$period x$RUNAWAY_REPEATS")
            }
        }
        return Result(false)
    }

    fun inspect(raw: String): Result {
        if (raw.length < MIN_SHORT_UNIT * 3) return Result(false)

        // 最優先の安全網: 同一行が3回以上 or ユニーク率が低い長文
        rawPhraseRepeat(raw)?.let { return it }
        // 構造的（文言非依存）: 宣言形態の連続・密度・決定振動
        formBasedPlanningSpam(raw)?.let { return it }
        decisionFormOscillation(raw)?.let { return it }
        // 同一技術トークン（識別子）が長文に偏在＝検討ループ（文言非依存）
        identifierClusterSpam(raw)?.let { return it }
        // 方針検討・「書き直します」連発など実行しないメタ思考ループ（補助）
        deliberationSpam(raw)?.let { return it }
        // 連続計画宣言・交互言い換えを最優先で止める（今回の実害ログ対策）
        consecutivePlanningSpam(raw)?.let { return it }
        alternatingPlanningSpam(raw)?.let { return it }
        frequentLineSpam(raw)?.let { return it }
        similarMessageSpam(raw)?.let { return it }
        intentCycleSpam(raw)?.let { return it }
        lineRepeat(raw)?.let { return it }
        exactLineFrequency(raw)?.let { return it }
        paragraphFrequency(raw)?.let { return it }
        lineCycle(raw)?.let { return it }
        lineDensity(raw)?.let { return it }
        prefixDensity(raw)?.let { return it }
        nearDuplicateLines(raw)?.let { return it }
        shortUnitRun(raw)?.let { return it }
        phraseSpam(raw)?.let { return it }
        planningPhraseSpam(raw)?.let { return it }
        sectionRepeat(raw)?.let { return it }
        exactTrailingBlock(raw)?.let { return it }
        normalizedTrailingBlock(raw)?.let { return it }
        uniquenessRatio(raw)?.let { return it }
        growingPrefixRepeat(raw)?.let { return it }
        halfTextRepeat(raw)?.let { return it }
        charNgramSpam(raw)?.let { return it }
        toolishLineSpam(raw)?.let { return it }
        shellCommandSpam(raw)?.let { return it }
        conclusionReportSpam(raw)?.let { return it }
        dominantLineCycle(raw)?.let { return it }

        return Result(false)
    }

    /**
     * Intent-only spam: the model keeps announcing the same next action
     * ("サイズを確認します" / "`du -sh …` を実行します") without progressing.
     * Distinct lines can be 3–5 variants so uniqueness alone is slow; this
     * counts planning-shaped lines in a short trailing window.
     */

    /**
     * 安全網: 正規化後の同一行が3回以上出る、または行数が十分でユニーク率が低い。
     * 宣言ループ / 周期ループのテストと実害パターンを確実に拾う。
     */

    /**
     * 改行の有無に依存しない生テキスト上のフレーズ連発検知。
     * 「実行します。」「確認します」等が本文中に2回以上出たら即停止。
     * 行分割や言い換えをすり抜けても、同じ短句の再出で止める。
     */
    private fun rawPhraseRepeat(raw: String): Result? {
        val norm = normalize(raw)
        if (norm.length < 12) return null
        // 典型的な進行宣言（短く、ループで量産されやすい）
        val phrases = listOf(
            "実行します",
            "これを実行します",
            "シェルで実行します",
            "シェルコマンド",
            "確認します",
            "確認する",
            "読みます",
            "修正します",
            "追加します",
            "実装します",
            "対応します",
            "進めます",
            "再試行します",
            "ステージングします",
            "git add",
            "git commit",
            "git push",
            "edit_file",
            "old_string",
            "new_string",
            "build_guard",
            "BUILD_PROCEDURE",
            "判断を仰ぐ",
            "最終報告",
            "状況を整理",
            "繰り返し要求しない",
            "これ以上の実装は進められません",
            "調査結果だけで終了",
            "マスタープラン",
            "子タスク定義",
            // メタ検討ループ（pasted-text-3: テスト方針を延々と再検討）
            "テストファイルを書き直します",
            "書き直します",
            "最終決定",
            "最終判断",
            "方針で進めます",
            "方針を決定",
            "CI でテストを実行して確認",
            "CIでテストを実行して確認",
            "ユーザーに報告し",
            "許可を求めます",
            "FrameworkSQLiteOpenHelperFactory",
            "null Context",
            "MigrationTestHelper",
            "SupportSQLiteDatabase",
        )
        for (p in phrases) {
            var count = 0
            var idx = 0
            while (idx < norm.length) {
                val i = norm.indexOf(p, idx, ignoreCase = true)
                if (i < 0) break
                count++
                idx = i + p.length
                if (count >= 2) {
                    return Result(true, count, p.length, "raw-phrase x$count: $p")
                }
            }
        }
        // 改行区切り行の完全一致が2回以上（最長行から優先）
        val byLine = raw.split('\n').map { commandNormalize(it) }.filter { it.length >= MIN_LINE_LEN }
        if (byLine.size >= 2) {
            val top = byLine.groupBy { it }.maxByOrNull { it.value.size }
            if (top != null && top.value.size >= 2) {
                return Result(
                    true,
                    top.value.size,
                    (top.key.length + 1).coerceAtLeast(MIN_UNIT),
                    "raw-exact-line x${top.value.size}: ${top.key.take(60)}",
                )
            }
        }
        // 一般: 長さ 8..48 の部分文字列が本文中に3回以上（改行無視）
        // コスト抑制のため末尾 4000 文字だけ、ストライド付き
        val tail = if (norm.length > 4000) norm.takeLast(4000) else norm
        var unitLen = 12
        while (unitLen <= 48) {
            if (tail.length < unitLen * 3) break
            val seen = HashMap<String, Int>()
            var pos = 0
            val step = maxOf(1, unitLen / 4)
            while (pos + unitLen <= tail.length) {
                val unit = tail.substring(pos, pos + unitLen)
                if (unit.any { !it.isWhitespace() }) {
                    val n = (seen[unit] ?: 0) + 1
                    if (n >= 3) {
                        return Result(true, n, unitLen, "raw-unit-repeat x$n len=$unitLen: ${unit.take(40)}")
                    }
                    seen[unit] = n
                }
                pos += step
            }
            unitLen += 4
        }
        return null
    }

    private fun frequentLineSpam(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < 2) return null
        val groups = lines.groupBy { commandNormalize(it) }
        if (groups.isEmpty()) return null
        val (key, hits) = groups.maxBy { it.value.size }
        // 同一行は長さを問わず2回で止める（長文の計画宣言連発も即停止）
        val need = 2
        if (key.length >= MIN_LINE_LEN && hits.size >= need) {
            return Result(
                true,
                hits.size,
                (key.length + 1).coerceAtLeast(MIN_UNIT),
                "freq-line x${hits.size}/${lines.size}: ${key.take(60)}",
            )
        }
        val unique = groups.size
        val ratio = unique.toDouble() / lines.size
        if (lines.size >= 6 && ratio <= UNIQUENESS_RATIO && key.length >= MIN_LINE_LEN) {
            return Result(
                true,
                hits.size,
                (key.length + 1).coerceAtLeast(MIN_UNIT),
                "low-uniqueness unique=$unique/${lines.size} ratio=${"%.2f".format(ratio)} top=${key.take(50)}",
            )
        }
        return null
    }

    /**
     * 言い換えサイクル検知: 同じ意図の文が 2〜16 行周期で繰り返される。
     * 「工程Nの準備として…確認します」系の 10 種類以上の言い回しループを早期に止める。
     * CYCLE_PERIODS を超える長周期でも、planningKey の周期で拾う。
     */
    /**
     * 技術識別子クラスタの偏在（文言リスト非依存）。
     * CamelCase / dotted path / バッククォート識別子が、長文の多くの行に同じものが
     * 繰り返し出る場合、同じ技術トピックの検討ループとみなす。
     * 例: Robolectric / FrameworkSQLite / testDebugUnitTest が数百行にわたって再出。
     */
    private fun identifierClusterSpam(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < 12) return null
        // 識別子抽出: CamelCase, package-like, path-like, backticked
        val idRegex = Regex(
            """`([A-Za-z][A-Za-z0-9_$./:-]{3,})`|\b([A-Z][a-zA-Z0-9]+(?:[A-Z][a-zA-Z0-9]+)+)\b|\b([a-z]+(?:\.[a-zA-Z][a-zA-Z0-9]*){2,})\b""",
        )
        val counts = HashMap<String, Int>()
        val lineHits = HashMap<String, Int>() // identifier -> number of lines containing it
        for (line in lines) {
            val found = mutableSetOf<String>()
            for (m in idRegex.findAll(line)) {
                val id = (m.groupValues[1].ifEmpty { m.groupValues[2].ifEmpty { m.groupValues[3] } })
                    .lowercase()
                if (id.length < 4) continue
                // ありふれた語は除外
                if (id in COMMON_IDS) continue
                counts[id] = (counts[id] ?: 0) + 1
                found.add(id)
            }
            for (id in found) {
                lineHits[id] = (lineHits[id] ?: 0) + 1
            }
        }
        if (counts.isEmpty()) return null
        // 同一識別子が 8 回以上、かつ 6 行以上に出現
        val top = lineHits.entries.maxByOrNull { it.value } ?: return null
        if (top.value >= 6 && (counts[top.key] ?: 0) >= 8) {
            return Result(
                true,
                top.value,
                40,
                "id-cluster ${top.key} lines=${top.value} hits=${counts[top.key]}",
            )
        }
        // 上位3識別子がそれぞれ4行以上 → 同じ技術議論の壁
        val strong = lineHits.entries.filter { it.value >= 4 }.sortedByDescending { it.value }
        if (strong.size >= 3 && lines.size >= 20) {
            val covered = strong.take(3).sumOf { it.value }
            if (covered >= 15) {
                return Result(
                    true,
                    covered,
                    48,
                    "id-cluster-multi top=${strong.take(3).joinToString { it.key }}",
                )
            }
        }
        return null
    }

    private val COMMON_IDS = setOf(
        "string", "list", "map", "unit", "boolean", "int", "long", "file", "path",
        "test", "main", "data", "type", "name", "value", "result", "error", "null",
        "true", "false", "this", "super", "class", "object", "fun", "val", "var",
        "android", "java", "kotlin", "com", "org", "http", "https",
    )

    /**
     * メタ検討ループ: 方針・書き直し・最終決定を何度も言い直すだけで実行しない。
     * pasted-text-3（Room マイグレーションテスト方針）で「テストファイルを書き直します」が
     * 192 回出た実害を直接対象にする。フレーズ密度と行密度の両方で止める。
     */
    private fun deliberationSpam(raw: String): Result? {
        val markers = listOf(
            "テストファイルを書き直します",
            "書き直します",
            "最終決定",
            "最終判断",
            "方針で進めます",
            "方針を決定",
            "方針で進め",
            "CI でテストを実行して確認",
            "CIでテストを実行して確認",
            "ユーザーに報告し",
            "許可を求めます",
            "FrameworkSQLiteOpenHelperFactory",
            "null Context",
            "MigrationTestHelper",
            "SupportSQLiteDatabase",
            "testImplementation",
            "room-runtime",
            "Robolectric",
            "robolectric",
            "testDebugUnitTest",
            "依存関係の追加",
            "依存関係を追加",
            "BUILD_PROCEDURE",
            "RuntimeEnvironment",
        )
        val norm = normalize(raw)
        for (m in markers) {
            var count = 0
            var idx = 0
            while (idx < norm.length) {
                val i = norm.indexOf(m, idx, ignoreCase = true)
                if (i < 0) break
                count++
                idx = i + m.length
                // 同一マーカー 3 回で即停止（短い宣言の量産）
                if (count >= 3) {
                    return Result(true, count, m.length, "deliberation-phrase x$count: $m")
                }
            }
        }
        // 複数の検討マーカーが合計 5 回以上 → 方針振動
        var mix = 0
        val hit = mutableListOf<String>()
        for (m in markers) {
            var c = 0
            var idx = 0
            while (idx < norm.length) {
                val i = norm.indexOf(m, idx, ignoreCase = true)
                if (i < 0) break
                c++
                idx = i + m.length
            }
            if (c >= 1) {
                mix += c
                hit += m
            }
        }
        if (mix >= 5 && hit.distinct().size >= 2) {
            return Result(true, mix, 48, "deliberation-mix x$mix markers=${hit.distinct().size}")
        }
        // 行単位: 「書き直」「最終決定」「方針」を含む行が直近で 4 行以上
        val lines = significantLines(raw)
        val window = lines.takeLast(minOf(20, lines.size))
        val deliberationLines = window.count { line ->
            val n = normalize(line)
            n.contains("書き直") || n.contains("最終決定") || n.contains("最終判断") ||
                n.contains("方針で進め") || n.contains("方針を決定") ||
                n.contains("ci でテスト") || n.contains("ciでテスト") ||
                n.contains("許可を求め") || n.contains("ユーザーに報告")
        }
        if (deliberationLines >= 4) {
            return Result(true, deliberationLines, 48, "deliberation-lines x$deliberationLines")
        }
        return null
    }

    /**
     * 形態ベースの計画スパム（特定フレーズリストに依存しない）。
     * 正常な手順説明（内容の異なる「〜します」が続く）は誤検知しないよう、
     * 連続・密度は意図キーが似ている宣言に限る。
     */
    private fun formBasedPlanningSpam(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < 3) return null
        val window = lines.takeLast(minOf(40, lines.size))

        var run = 0
        var maxRun = 0
        var prevKey: String? = null
        for (line in window) {
            if (!isDeclarativeForm(line)) {
                run = 0
                prevKey = null
                continue
            }
            val key = planningKey(line).ifEmpty { intentFingerprint(line) }
            if (prevKey != null && keysNearlySame(prevKey, key)) {
                run++
            } else {
                run = 1
            }
            prevKey = key
            if (run > maxRun) maxRun = run
        }
        if (maxRun >= FORM_PLANNING_CONSECUTIVE) {
            return Result(true, maxRun, 48, "form-planning-consecutive x$maxRun")
        }

        if (window.size >= FORM_DENSITY_MIN_LINES) {
            val densWindow = window.takeLast(minOf(FORM_DENSITY_WINDOW, window.size))
            val formLines = densWindow.filter { isDeclarativeForm(it) }
            val hits = formLines.size
            val ratio = hits.toDouble() / densWindow.size
            if (hits >= FORM_DENSITY_MIN_LINES && ratio >= FORM_DENSITY_RATIO) {
                val keys = formLines.map { planningKey(it).ifEmpty { intentFingerprint(it) } }
                    .filter { it.length >= 2 }
                val distinct = keys.distinct().size
                // キーが多様なら正常な手順列。偏りがあるときだけループ
                if (distinct in 1..3 && hits >= distinct * 2) {
                    return Result(
                        true,
                        hits,
                        48,
                        "form-planning-density hits=$hits/${densWindow.size} keys=$distinct",
                    )
                }
            }
        }
        return null
    }

    private fun keysNearlySame(a: String, b: String): Boolean {
        if (a == b) return true
        if (a.length >= 4 && b.length >= 4 && (a in b || b in a)) return true
        return false
    }

    /** 行が「これから〜する」型の宣言形態か（語彙固定ではない）。 */
    private fun isDeclarativeForm(line: String): Boolean {
        val t = line.trim()
        if (t.length < 4) return false
        if (PLANNING_LINE.containsMatchIn(t)) return true
        if (DECLARATIVE_FORM.containsMatchIn(t)) return true
        val n = normalize(t)
        if (n.length in 6..120 && (
                n.endsWith("します") || n.endsWith("します。") ||
                    n.endsWith("する") || n.endsWith("する。") ||
                    n.endsWith("していく") || n.endsWith("していく。")
                )
        ) {
            return true
        }
        return false
    }

    /**
     * 決定・方針の形態が短文脈で何度も出る＝結論の振動。
     * 「最終決定」という固定句に限らず、決定を言い直すパターン全般。
     */
    private fun decisionFormOscillation(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < DECISION_FORM_HITS) return null
        val window = lines.takeLast(minOf(24, lines.size))
        val hits = window.filter {
            DECISION_FORM.containsMatchIn(it) || normalize(it).let { n ->
                n.contains("決定") || (n.contains("判断") && (n.contains("最終") || n.contains("方針")))
            }
        }
        if (hits.size >= DECISION_FORM_HITS) {
            return Result(true, hits.size, 40, "decision-form-oscillation x${hits.size}")
        }
        val keys = hits.map { planningKey(it) }.filter { it.length >= 4 }
        if (keys.size >= 3) {
            val top = keys.groupBy { it }.maxByOrNull { it.value.size } ?: return null
            if (top.value.size >= 3) {
                return Result(true, top.value.size, 40, "decision-key-repeat x${top.value.size}")
            }
        }
        return null
    }

    /**
     * ツールを呼ばずに計画宣言だけが連続するパターンを止める。
     * PLANNING_LINE ヒットに限定（あらゆる「します」は formBased 側で類似キー条件付き）。
     * 正常手順文の誤検知を避ける。
     */
    private fun consecutivePlanningSpam(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < CONSECUTIVE_PLANNING_LIMIT) return null
        var run = 0
        var maxRun = 0
        var prevKey: String? = null
        for (line in lines.takeLast(minOf(48, lines.size))) {
            if (!PLANNING_LINE.containsMatchIn(line)) {
                run = 0
                prevKey = null
                continue
            }
            val key = planningKey(line).ifEmpty { intentFingerprint(line) }
            if (prevKey != null && keysNearlySame(prevKey, key)) {
                run++
            } else {
                run = 1
            }
            prevKey = key
            if (run > maxRun) maxRun = run
        }
        if (maxRun >= CONSECUTIVE_PLANNING_LIMIT) {
            return Result(
                true,
                maxRun,
                64,
                "consecutive-planning x$maxRun",
            )
        }
        return null
    }

    /**
     * A-B-A-B 形式の交互宣言を早期に止める。
     * 実害ログ: 2 種類のほぼ同一「grep で検索します」文が数百回交互に出たケース。
     * similarMessage でペアが似ていれば、フィンガープリントが割れていても検知する。
     */
    private fun alternatingPlanningSpam(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < ALTERNATING_MIN_LINES) return null
        val window = lines.takeLast(minOf(24, lines.size))
        // period=2: A B A B ...
        if (window.size >= 4) {
            val a = window[window.size - 4]
            val b = window[window.size - 3]
            val a2 = window[window.size - 2]
            val b2 = window[window.size - 1]
            if (a != b && similarMessage(a, a2) && similarMessage(b, b2) &&
                PLANNING_LINE.containsMatchIn(a) && PLANNING_LINE.containsMatchIn(b)
            ) {
                return Result(
                    true,
                    2,
                    (a.length + b.length + 2).coerceAtLeast(MIN_UNIT),
                    "alternating-planning A/B",
                )
            }
        }
        // より長い tail で period=2 が 2 周期以上成立するか
        for (start in 0..(window.size - 4)) {
            val slice = window.subList(start, window.size)
            if (slice.size < 4) continue
            val period = 2
            val pattern = slice.take(period)
            if (pattern.distinct().size < 2) continue
            if (!pattern.all { PLANNING_LINE.containsMatchIn(it) }) continue
            var ok = true
            var reps = 1
            var i = period
            while (i + period <= slice.size) {
                val next = slice.subList(i, i + period)
                if (!similarMessage(pattern[0], next[0]) || !similarMessage(pattern[1], next[1])) {
                    ok = false
                    break
                }
                reps++
                i += period
            }
            if (ok && reps >= 2) {
                return Result(
                    true,
                    reps,
                    48,
                    "alternating-planning reps=$reps",
                )
            }
        }
        return null
    }

    private fun intentCycleSpam(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < 2) return null
        val keys = lines.map { planningKey(it) }.filter { it.length >= 4 }
        if (keys.size < 2) return null
        // 直近ウィンドウで同一 planningKey が INTENT_KEY_REPEAT_THRESHOLD 回以上
        val window = keys.takeLast(minOf(32, keys.size))
        val top = window.groupBy { it }.maxByOrNull { it.value.size } ?: return null
        if (top.value.size >= INTENT_KEY_REPEAT_THRESHOLD) {
            return Result(
                true,
                top.value.size,
                (top.key.length + 1).coerceAtLeast(MIN_UNIT),
                "intent-key-repeat x${top.value.size}: ${top.key.take(40)}",
            )
        }
        // 周期 2..16: planningKey 列が繰り返される
        for (period in 2..16) {
            val need = period * 2
            if (window.size < need) continue
            val tail = window.takeLast(need)
            val pattern = tail.take(period)
            if (pattern.distinct().size < 2) continue
            var ok = true
            for (rep in 1 until 2) {
                val slice = tail.subList(rep * period, (rep + 1) * period)
                if (slice != pattern) {
                    ok = false
                    break
                }
            }
            if (ok) {
                return Result(
                    true,
                    2,
                    period * 24,
                    "intent-cycle p=$period: ${pattern.first().take(30)}",
                )
            }
        }
        // 同一トピック語が直近に密集 (HarnessDao / 工程 / 確認 / grep)
        val topicHits = lines.takeLast(minOf(24, lines.size)).count { line ->
            val n = normalize(line)
            n.contains("HarnessDao") || n.contains("工程") ||
                n.contains("マスタープラン") || n.contains("判断を仰ぐ") || n.contains("最終報告") ||
                n.contains("子タスク") || n.contains("調査結果だけで終了") ||
                n.contains("grep") || n.contains("検索します") ||
                (n.contains("確認") && (n.contains("メソッド") || n.contains("準備") || n.contains("読み") || n.contains("DAO")))
        }
        if (topicHits >= 4) {
            return Result(true, topicHits, 48, "intent-topic-spam hits=$topicHits/24")
        }
        return null
    }

    private fun planningPhraseSpam(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < PLANNING_MIN_HITS) return null
        val window = lines.takeLast(minOf(PLANNING_WINDOW, lines.size))
        val hits = window.filter { PLANNING_LINE.containsMatchIn(it) }
        if (hits.size < PLANNING_MIN_HITS) return null
        // Require low diversity among planning hits (same announcement family).
        val keys = hits.map { planningKey(it) }.filter { it.isNotEmpty() }
        if (keys.isEmpty()) return null
        val top = keys.groupBy { it }.maxOf { it.value.size }
        // 多様性が高くても同一キーが2回以上あれば宣言ループとみなす
        if (top < 2) return null
        if (top < 3 && keys.distinct().size > 8) return null
        val unitLen = hits.last().length + 1
        return Result(
            true,
            hits.size,
            unitLen.coerceAtLeast(MIN_UNIT),
            "planning-spam hits=${hits.size}/${window.size} variants=${keys.distinct().size}",
        )
    }

    /** Collapse near-identical planning lines for diversity check. */
    private fun planningKey(line: String): String {
        // 識別子・数字・記号を落とし、意図の骨格だけ残す（言い換えでキーが割れないようにする）
        val n = intentFingerprint(line)
        return n.take(48)
    }

    /**
     * 言い換え耐性のある意図フィンガープリント。
     * コード識別子・バッククォート・数字・句読点を除去し、動作語を正規化して連結する。
     * 周期の長さに依存せず「似たメッセージ」を同一クラスタに畳む。
     */
    private fun intentFingerprint(line: String): String {
        var s = normalize(line).lowercase()
        s = s.replace(Regex("`[^`]*`"), " ")
        s = s.replace(Regex("[a-z][a-z0-9_$.]*"), " ") // latin identifiers
        s = s.replace(Regex("\\d+"), " ")
        s = s.replace(Regex("[\\-./:;?!()\\[\\]{}」「『』、。：・…【】]"), " ")
        s = s.replace(Regex("\\s+"), " ").trim()
        // 実害パターン（grep 確認ループ / git add 宣言ループ）を安定キーに潰す
        val hasGrep = s.contains("grep") || s.contains("検索")
        val hasConfirm = s.contains("確認")
        val hasDao = s.contains("dao") || s.contains("メソッド") || s.contains("更新")
        if (hasGrep && hasConfirm) {
            return "plan:confirm-search"
        }
        if (hasConfirm && hasDao) {
            return "plan:confirm-dao"
        }
        if (s.contains("git") && (s.contains("add") || s.contains("ステージ") || s.contains("ステージング"))) {
            return "plan:git-add"
        }
        if (s.contains("実行します") || s.contains("これを実行") || s.contains("シェルで実行")) {
            return "plan:execute"
        }
        if (s.contains("書き直") || s.contains("再作成") || s.contains("書き換え")) {
            return "plan:rewrite"
        }
        if (s.contains("最終決定") || s.contains("最終判断") || s.contains("方針で進め") || s.contains("方針を決定")) {
            return "plan:decide"
        }
        val actions = listOf(
            "確認", "実行", "検索", "読", "検証", "調査", "探索", "取得", "作成",
            "修正", "更新", "待機", "スキップ", "編集", "変更", "処理", "準備", "実装",
            "メソッド", "インターフェ", "定義", "既存", "工程",
        )
        val hits = actions.filter { s.contains(it) }.distinct().sorted()
        if (hits.isNotEmpty()) {
            return hits.joinToString("-")
        }
        // 動作語が無い短文は文字 bigram で近似
        val compact = s.replace(" ", "")
        if (compact.length < 4) return compact
        return compact.take(24)
    }

    private fun bigramSet(s: String): Set<String> {
        val t = intentFingerprint(s).ifEmpty {
            normalize(s).lowercase().replace(Regex("[a-z0-9_`\\s]+"), "")
        }
        if (t.length < 2) return setOf(t)
        return (0 until t.length - 1).map { t.substring(it, it + 2) }.toSet()
    }

    private fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.intersect(b).size.toDouble()
        val union = a.union(b).size.toDouble()
        return if (union == 0.0) 0.0 else inter / union
    }

    /** 内容が実質同じ宣言か（完全一致でなくてもよい）。 */
    private fun similarMessage(a: String, b: String): Boolean {
        if (sameLine(a, b) || nearSame(a, b)) return true
        val fa = intentFingerprint(a)
        val fb = intentFingerprint(b)
        if (fa.length >= 4 && fa == fb) return true
        if (fa.isNotEmpty() && fb.isNotEmpty() && (fa in fb || fb in fa) && minOf(fa.length, fb.length) >= 4) return true
        return jaccard(bigramSet(a), bigramSet(b)) >= 0.45
    }

    /**
     * 一般ルール: 似たメッセージが回数・周期を問わず繰り返されたら止める。
     * - 意図フィンガープリント同一が3回以上
     * - 直近ウィンドウの類似クラスタが支配的
     * - ペア類似度が高い（言い換え密度）
     * 周期上限は設けない。
     */
    private fun similarMessageSpam(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < 5) return null
        val window = lines.takeLast(minOf(40, lines.size))

        // 1) 意図フィンガープリントの頻出
        val fps = window.map { intentFingerprint(it) }.filter { it.length >= 3 }
        if (fps.size >= 5) {
            val top = fps.groupBy { it }.maxByOrNull { it.value.size }
            if (top != null && top.value.size >= 3) {
                return Result(
                    true,
                    top.value.size,
                    (top.key.length + 1).coerceAtLeast(MIN_UNIT),
                    "similar-intent x${top.value.size}/${window.size}: ${top.key.take(40)}",
                )
            }
            // ユニーク意図が少ない（言い換えだらけ）
            val uniqueFp = fps.distinct().size
            val ratio = uniqueFp.toDouble() / fps.size
            if (fps.size >= 8 && ratio <= 0.45) {
                return Result(
                    true,
                    fps.size,
                    48,
                    "similar-intent-diversity unique=$uniqueFp/${fps.size} ratio=${"%.2f".format(ratio)}",
                )
            }
        }

        // 2) 類似メッセージのクラスタサイズ（O(n^2) だが n<=40）
        val assigned = BooleanArray(window.size)
        var largest = 1
        for (i in window.indices) {
            if (assigned[i]) continue
            var size = 1
            assigned[i] = true
            for (j in i + 1 until window.size) {
                if (assigned[j]) continue
                if (similarMessage(window[i], window[j])) {
                    assigned[j] = true
                    size++
                }
            }
            if (size > largest) largest = size
        }
        if (largest >= 3 && window.size >= 5) {
            return Result(
                true,
                largest,
                48,
                "similar-cluster size=$largest/${window.size}",
            )
        }

        // 3) ペア類似密度（言い換えの海）
        if (window.size >= 8) {
            var similarPairs = 0
            var total = 0
            for (i in window.indices) {
                for (j in i + 1 until window.size) {
                    total++
                    if (similarMessage(window[i], window[j])) similarPairs++
                }
            }
            if (total >= 10 && similarPairs * 2 >= total) {
                return Result(
                    true,
                    similarPairs,
                    48,
                    "similar-density pairs=$similarPairs/$total",
                )
            }
        }
        return null
    }

    /**
     * Fingerprint for cross-round answer comparison (AgentEngine).
     * Whitespace-collapsed, lowercased, truncated so minor table formatting does not evade match.
     */
    fun answerFingerprint(text: String): String {
        val n = normalize(text).lowercase().replace(Regex("\\s+"), " ").trim()
        if (n.length < 40) return n
        val markers = listOf(
            "判断を仰ぐ", "最終報告", "マスタープラン", "子タスク", "調査結果",
            "繰り返し要求", "これ以上の実装", "状況を整理", "フェーズ",
        )
        val hit = markers.filter { n.contains(it) }.sorted().joinToString("|")
        if (hit.isNotEmpty()) {
            val toks = n.split(Regex("[\\s、。]+")).filter { it.length >= 3 }.take(12).sorted().joinToString(",")
            return "concl:$hit#$toks"
        }
        return n.take(400) + "#" + n.length
    }

    fun answersSimilar(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        val na = normalize(a).lowercase().replace(Regex("\\s+"), " ").trim()
        val nb = normalize(b).lowercase().replace(Regex("\\s+"), " ").trim()
        if (na == nb) return true
        val shorter = if (na.length <= nb.length) na else nb
        val longer = if (na.length <= nb.length) nb else na
        if (shorter.length >= 24 && longer.startsWith(shorter)) return true
        if (shorter.length >= 24) {
            val n = minOf(shorter.length, 300)
            if (longer.take(n) == shorter.take(n)) return true
        }
        val fa = answerFingerprint(a)
        val fb = answerFingerprint(b)
        if (fa == fb) return true
        val pa = fa.substringBefore("#")
        val pb = fb.substringBefore("#")
        if (pa.length >= 24 && pb.length >= 24) {
            val n = minOf(pa.length, pb.length, 300)
            if (pa.take(n) == pb.take(n)) return true
        }
        val ta = contentTokens(na)
        val tb = contentTokens(nb)
        if (ta.size >= 4 && tb.size >= 4) {
            val inter = ta.intersect(tb).size.toDouble()
            val union = ta.union(tb).size.toDouble()
            if (union > 0 && inter / union >= 0.45) return true
        }
        val markers = listOf("判断を仰ぐ", "最終報告", "マスタープラン", "子タスク", "調査結果だけで終了", "繰り返し要求")
        val ma = markers.filter { na.contains(it) }.toSet()
        val mb = markers.filter { nb.contains(it) }.toSet()
        if (ma.isNotEmpty() && ma == mb && ma.size >= 2) return true
        return false
    }

    private fun contentTokens(s: String): Set<String> =
        s.split(Regex("[\\s、。・「」『』（）()\\[\\]{}]+"))
            .map { it.trim() }
            .filter { it.length >= 2 }
            .toSet()

    fun strip(raw: String, maxRepeats: Int = 2): String {
        val r = inspect(raw)
        if (!r.detected) return raw
        // 行の出現回数を常に maxRepeats 以下にする（inspect が早期 return して
        // repeatCount=2 のままでも、実バッファに 50 行あるケースを潰す）
        val counts = HashMap<String, Int>()
        val out = ArrayList<String>()
        var reduced = false
        for (line in raw.split("\n")) {
            val key = commandNormalize(line)
            if (key.isEmpty()) {
                out.add(line)
                continue
            }
            val c = (counts[key] ?: 0) + 1
            if (c <= maxRepeats) {
                out.add(line)
                counts[key] = c
            } else {
                reduced = true
            }
        }
        if (reduced) return out.joinToString("\n")
        // 行単位で減らせない場合は unitLength ベースで末尾を落とす
        if (r.repeatCount <= maxRepeats || r.unitLength <= 0) return raw
        val drop = r.unitLength * (r.repeatCount - maxRepeats)
        return raw.substring(0, (raw.length - drop).coerceAtLeast(0))
    }
    // --- line patterns ---


    /**
     * 前半と後半がほぼ同じ（一括で同じ塊を2回吐くパターン）。
     * 改行の有無に依存しない。
     */

    /**
     * 結論・最終報告・判断仰ぎの連発（pasted-text-9）。
     * 「進めます」ではなく「もう終了／判断が必要」系の言い換えループ。
     */
    private fun conclusionReportSpam(raw: String): Result? {
        val markers = listOf(
            "判断を仰ぐ",
            "最終報告",
            "状況を整理",
            "繰り返し要求しない",
            "これ以上の実装は進められません",
            "調査結果だけで終了",
            "マスタープランの実装インフラ",
            "子タスク定義がない",
            "フェーズ2",
            "フェーズ2〜8",
        )
        val norm = normalize(raw)
        var hitCount = 0
        val hitMarkers = mutableListOf<String>()
        for (m in markers) {
            var idx = 0
            var c = 0
            while (idx < norm.length) {
                val i = norm.indexOf(m, idx)
                if (i < 0) break
                c++
                idx = i + m.length
            }
            if (c >= 2) {
                return Result(true, c, m.length, "conclusion-phrase x$c: $m")
            }
            if (c >= 1) {
                hitCount += c
                hitMarkers += m
            }
        }
        // 複数マーカーが合計3回以上
        if (hitCount >= 3 && hitMarkers.size >= 2) {
            return Result(true, hitCount, 48, "conclusion-mix x$hitCount markers=${hitMarkers.distinct().size}")
        }
        return null
    }

    /**
     * 少数の行が周期的に支配する（A B C A B C…）。同一行2回未満でも周期2回で止める。
     */
    private fun dominantLineCycle(raw: String): Result? {
        val lines = significantLines(raw).map { commandNormalize(it) }.filter { it.length >= 8 }
        if (lines.size < 6) return null
        val unique = lines.distinct().size
        if (unique in 2..8 && lines.size >= unique * 2) {
            // 支配率: 上位キーが全体の半分以上
            val top = lines.groupBy { it }.maxByOrNull { it.value.size } ?: return null
            if (top.value.size >= 2 && top.value.size * 2 >= lines.size / maxOf(1, unique / 2)) {
                return Result(
                    true,
                    top.value.size,
                    top.key.length + 1,
                    "dominant-cycle unique=$unique top=${top.value.size}: ${top.key.take(40)}",
                )
            }
        }
        return null
    }

    private fun halfTextRepeat(raw: String): Result? {
        val n = normalize(raw)
        if (n.length < 80) return null
        val mid = n.length / 2
        val a = n.substring(0, mid).trim()
        val b = n.substring(mid).trim()
        if (a.length < 40 || b.length < 40) return null
        if (a == b) {
            return Result(true, 2, a.length, "half-text-exact len=${a.length}")
        }
        // 前方一致が十分長い
        val shared = a.commonPrefixWith(b).length
        if (shared >= maxOf(40, (minOf(a.length, b.length) * 0.7).toInt())) {
            return Result(true, 2, shared, "half-text-prefix shared=$shared")
        }
        // Jaccard on bigrams of halves
        val ba = a.windowed(3).toSet()
        val bb = b.windowed(3).toSet()
        if (ba.isNotEmpty() && bb.isNotEmpty()) {
            val inter = ba.intersect(bb).size.toDouble()
            val union = ba.union(bb).size.toDouble()
            if (union > 0 && inter / union >= 0.75) {
                return Result(true, 2, mid, "half-text-jaccard ratio=${"%.2f".format(inter / union)}")
            }
        }
        return null
    }

    /**
     * 改行なし連続テキストでの n-gram 連発（「あいうあいうあいう」型）。
     */
    private fun charNgramSpam(raw: String): Result? {
        val n = normalize(raw).replace(" ", "")
        if (n.length < 36) return null
        // unit length 6..40, require 3 repeats contiguous or counted
        var unit = 6
        while (unit <= 40) {
            if (n.length < unit * 3) break
            val counts = HashMap<String, Int>()
            var i = 0
            while (i + unit <= n.length) {
                val u = n.substring(i, i + unit)
                val c = (counts[u] ?: 0) + 1
                if (c >= 3) {
                    return Result(true, c, unit, "char-ngram x$c len=$unit: ${u.take(30)}")
                }
                counts[u] = c
                i += maxOf(1, unit / 3)
            }
            // contiguous AAA
            i = 0
            while (i + unit * 3 <= n.length) {
                val u = n.substring(i, i + unit)
                if (n.substring(i + unit, i + unit * 2) == u && n.substring(i + unit * 2, i + unit * 3) == u) {
                    return Result(true, 3, unit, "char-ngram-contiguous len=$unit")
                }
                i += 1
            }
            unit += 3
        }
        return null
    }

    /**
     * ツール／ファイル操作の宣言行が同一キーで2回以上（edit_file / read / 確認 など）。
     */

    /**
     * git/shell 操作宣言の連発。パスの . と / のゆれを同一視する。
     * 「実行します」+ 同一 git add 行のループを早期停止する。
     */
    private fun shellCommandSpam(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < 2) return null
        val shellish = Regex(
            """(git\s+add|git\s+commit|git\s+push|git\s+status|gradlew|\./scripts/|build_guard|実行します|ステージング)""",
            RegexOption.IGNORE_CASE,
        )
        val hits = lines.filter { shellish.containsMatchIn(it) }
        if (hits.size < 2) return null
        val keys = hits.map { commandNormalize(it) }
        val top = keys.groupBy { it }.maxByOrNull { it.value.size } ?: return null
        if (top.value.size >= 2) {
            return Result(
                true,
                top.value.size,
                48,
                "shell-cmd x${top.value.size}: ${top.key.take(50)}",
            )
        }
        // シェル系行が多数で多様性が低い
        if (hits.size >= 4 && keys.distinct().size <= maxOf(2, hits.size / 3)) {
            return Result(true, hits.size, 48, "shell-cmd-diversity unique=${keys.distinct().size}/${hits.size}")
        }
        return null
    }

    private fun toolishLineSpam(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < 2) return null
        val toolish = Regex(
            """(edit_file|read_file|write_file|search_replace|grep|acquireLease|FakeDao|実行します|確認します|読みます|修正します|続行します)""",
            RegexOption.IGNORE_CASE,
        )
        val hits = lines.filter { toolish.containsMatchIn(it) }
        if (hits.size < 2) return null
        val keys = hits.map { planningKey(it) }.filter { it.length >= 4 }
        if (keys.isEmpty()) return null
        val top = keys.groupBy { it }.maxByOrNull { it.value.size } ?: return null
        if (top.value.size >= 2) {
            return Result(true, top.value.size, 48, "toolish-line x${top.value.size}: ${top.key.take(40)}")
        }
        // ツール系行が直近ウィンドウの大半を占める
        if (hits.size >= 4 && hits.size * 2 >= lines.size) {
            return Result(true, hits.size, 48, "toolish-density ${hits.size}/${lines.size}")
        }
        return null
    }

    private fun significantLines(raw: String): List<String> =
        raw.split('\n').map { it.trimEnd() }.filter { it.isNotBlank() }

    private fun lineRepeat(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < LINE_REPEAT_THRESHOLD) return null
        val last = lines.last()
        if (last.length < MIN_LINE_LEN) return null
        var count = 1
        for (i in lines.size - 2 downTo 0) {
            if (sameLine(lines[i], last)) count++ else break
        }
        if (count >= LINE_REPEAT_THRESHOLD) {
            return Result(true, count, last.length + 1, "line-repeat x$count: ${last.take(60)}")
        }
        return null
    }


    /**
     * Same long line appears 3+ times anywhere in the buffer (not only as a trailing run).
     * Catches A B A B… where each "A" is an identical multi-sentence status paragraph.
     * This is the failure mode in Database/@SkipQueryVerification planning floods.
     */
    private fun exactLineFrequency(raw: String): Result? {
        // 2回で止める。3回待ちだとUIに既に大量が出る。
        val lines = significantLines(raw).filter { it.length >= 6 }
        if (lines.size < 2) return null
        val groups = lines.groupBy { commandNormalize(it) }
        val (key, hits) = groups.maxByOrNull { it.value.size } ?: return null
        if (hits.size < 2) return null
        return Result(
            true,
            hits.size,
            (key.length + 1).coerceAtLeast(MIN_UNIT),
            "exact-line-freq x${hits.size}: ${key.take(60)}",
        )
    }


    /** Identical paragraph (blank-line separated, >= 60 chars) appears 3+ times. */
    private fun paragraphFrequency(raw: String): Result? {
        val paras = raw.split(Regex("\n{2,}"))
            .map { normalize(it) }
            .filter { it.length >= 48 }
        if (paras.size < 2) return null
        val groups = paras.groupBy { it.take(200) }
        val (key, hits) = groups.maxByOrNull { it.value.size } ?: return null
        if (hits.size < 2) return null
        return Result(
            true,
            hits.size,
            (key.length + 1).coerceAtLeast(MIN_UNIT),
            "paragraph-freq x${hits.size}: ${key.take(60)}",
        )
    }

    /** A B A B A B… or A B C A B C… at the end of the line list. */
    private fun lineCycle(raw: String): Result? {
        val lines = significantLines(raw)
        for (period in 2..CYCLE_PERIODS) {
            val need = period * CYCLE_MIN_REPEATS
            if (lines.size < need) continue
            val tail = lines.takeLast(need)
            val pattern = tail.take(period)
            if (pattern.any { it.length < MIN_LINE_LEN }) continue
            // pattern itself must not be all identical (that is lineRepeat)
            if (pattern.distinct().size < 2) continue
            var ok = true
            for (rep in 1 until CYCLE_MIN_REPEATS) {
                val slice = tail.subList(rep * period, (rep + 1) * period)
                if (slice.indices.any { !sameLine(slice[it], pattern[it]) }) {
                    ok = false
                    break
                }
            }
            if (ok) {
                val unitLen = pattern.sumOf { it.length + 1 }
                return Result(
                    true,
                    CYCLE_MIN_REPEATS,
                    unitLen,
                    "line-cycle p=$period x$CYCLE_MIN_REPEATS: ${pattern.joinToString(" | ") { it.take(40) }}",
                )
            }
        }
        return null
    }

    /** Same line appears ≥ DENSITY_THRESHOLD times in the last DENSITY_WINDOW significant lines. */
    private fun lineDensity(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < DENSITY_THRESHOLD) return null
        val window = lines.takeLast(minOf(DENSITY_WINDOW, lines.size))
        val groups = window.groupBy { normalize(it) }
        val (key, hits) = groups.maxByOrNull { it.value.size } ?: return null
        if (key.length < MIN_LINE_LEN) return null
        if (hits.size >= DENSITY_THRESHOLD) {
            return Result(
                true,
                hits.size,
                key.length + 1,
                "line-density ${hits.size}/${window.size}: ${key.take(60)}",
            )
        }
        return null
    }

    /**
     * Trailing lines that are near-duplicates: equal after normalize, or share a
     * long common prefix (model tweaking the same status sentence).
     */

    /**
     * Many trailing lines share the same long prefix (status text with a changing tail).
     * Catches "進捗：テスト実行中（…）" variants that near-dup misses when the last line diverges.
     */
    private fun prefixDensity(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < DENSITY_THRESHOLD) return null
        val window = lines.takeLast(minOf(DENSITY_WINDOW, lines.size))
        val norms = window.map { normalize(it) }.filter { it.length >= 8 }
        if (norms.size < DENSITY_THRESHOLD) return null
        // Try several prefix lengths so JP status stems ("進捗：テスト実行中（") are not split.
        for (prefixLen in listOf(8, 10, 12, 16, 20, 24)) {
            val groups = norms.filter { it.length >= prefixLen }.groupBy { it.take(prefixLen) }
            val best = groups.maxByOrNull { it.value.size } ?: continue
            if (best.value.size >= DENSITY_THRESHOLD) {
                return Result(
                    true,
                    best.value.size,
                    prefixLen + 1,
                    "prefix-density ${best.value.size}/${window.size} p=$prefixLen: ${best.key.take(60)}",
                )
            }
        }
        return null
    }

    private fun nearDuplicateLines(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < LINE_REPEAT_THRESHOLD) return null
        val last = lines.last()
        if (last.length < NEAR_DUP_PREFIX) return null
        var count = 1
        for (i in lines.size - 2 downTo 0) {
            if (nearSame(lines[i], last)) count++ else break
        }
        if (count >= LINE_REPEAT_THRESHOLD) {
            return Result(true, count, last.length + 1, "near-dup-line x$count: ${last.take(60)}")
        }
        return null
    }

    /**
     * Long text dominated by a small set of lines (or near-duplicates).
     * Catches arbitrary cycling instruction spam that is neither a short
     * trailing block nor a dense single line (e.g. 5–8 distinct status
     * sentences repeating for dozens of lines).
     */

    /**
     * Stream keeps growing while the normalized head stays the same family of text
     * (model re-emitting the same status and appending more of the same).
     */
    private fun growingPrefixRepeat(raw: String): Result? {
        if (raw.length < 400) return null
        val n = normalize(raw)
        if (n.length < 400) return null
        val head = n.take(120)
        if (head.length < 40) return null
        var hits = 0
        var i = 0
        while (i + 80 <= n.length) {
            val slice = n.substring(i, minOf(i + 200, n.length))
            val prefix = head.take(minOf(80, head.length))
            if (slice.startsWith(prefix) || (slice.length >= 40 && prefix.startsWith(slice.take(40)))) {
                hits++
            }
            i += 100
        }
        if (hits < 3) return null
        return Result(true, hits, 200, "growing-prefix-repeat hits=$hits len=${raw.length}")
    }

    private fun uniquenessRatio(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < UNIQUENESS_MIN_LINES) return null
        // Group by normalized form so minor whitespace / punctuation variance does not inflate uniqueness.
        val groups = lines.groupBy { commandNormalize(it) }
        val unique = groups.size
        val ratio = unique.toDouble() / lines.size
        if (ratio > UNIQUENESS_RATIO) return null
        // Prefer the most frequent line as the "unit" for strip().
        val (key, hits) = groups.maxByOrNull { it.value.size } ?: return null
        if (key.length < MIN_LINE_LEN) return null
        val unitLen = (key.length + 1).coerceAtLeast(MIN_UNIT)
        return Result(
            true,
            hits.size,
            unitLen,
            "low-uniqueness unique=$unique/${lines.size} ratio=${"%.2f".format(ratio)} top=${key.take(50)}",
        )
    }

    // --- block patterns ---

    private fun shortUnitRun(raw: String): Result? {
        // Micro-stutter: "進捗進捗進捗…" or "...." with unit 4–11
        val maxUnit = minOf(raw.length / SHORT_RUN_THRESHOLD, MIN_UNIT - 1)
        if (maxUnit < MIN_SHORT_UNIT) return null
        var bestCount = 1
        var bestLen = 0
        for (unitLen in MIN_SHORT_UNIT..maxUnit) {
            if (raw.length < unitLen * SHORT_RUN_THRESHOLD) continue
            val unit = raw.substring(raw.length - unitLen)
            if (unit.isBlank()) continue
            var count = 1
            var pos = raw.length - unitLen
            while (pos >= unitLen) {
                if (raw.substring(pos - unitLen, pos) != unit) break
                count++
                pos -= unitLen
            }
            if (count > bestCount) {
                bestCount = count
                bestLen = unitLen
            }
        }
        return if (bestCount >= SHORT_RUN_THRESHOLD && bestLen > 0) {
            Result(true, bestCount, bestLen, "short-run x$bestCount len=$bestLen")
        } else null
    }


    /**
     * Token/phrase spam common in agent thrashing:
     * "Call tool. Execute. Go. OK." repeated, or the same 1–3 word command many times
     * in the recent window (not necessarily one trailing block).
     */
    private fun phraseSpam(raw: String): Result? {
        val norm = normalize(raw)
        if (norm.length < 40) return null
        // Split on spaces and light punctuation
        val tokens = norm
            .split(Regex("""[\s.,;:!?()\[\]{}']+"""))
            .map { it.trim() }
            .filter { it.length >= 2 }
        if (tokens.size < 12) return null
        val window = tokens.takeLast(minOf(40, tokens.size))
        val groups = window.groupBy { it.lowercase() }
        val (tok, hits) = groups.maxByOrNull { it.value.size } ?: return null
        // Same token ≥ 8 times in last 40 tokens
        if (hits.size >= 8 && tok.length >= 2) {
            return Result(true, hits.size, tok.length, "phrase-spam x${hits.size}: $tok")
        }
        // Bigrams: "call tool" / "execute now" style
        if (window.size >= 16) {
            val bigrams = (0 until window.size - 1).map { "${window[it].lowercase()} ${window[it + 1].lowercase()}" }
            val bg = bigrams.groupBy { it }.maxByOrNull { it.value.size } ?: return null
            if (bg.value.size >= 6 && bg.key.length >= 5) {
                return Result(true, bg.value.size, bg.key.length, "bigram-spam x${bg.value.size}: ${bg.key}")
            }
        }
        return null
    }

    /**
     * Repeated markdown/status sections separated by blank lines or `---`.
     * Catches the "paste the same CI status report N times" failure mode where
     * each section is larger than the old MAX_UNIT (500) and line-uniqueness
     * alone was too late or too weak after strip().
     */
    private fun sectionRepeat(raw: String): Result? {
        val sections = raw
            .split(Regex("""\n{2,}|(\n---+\n)"""))
            .map { it.trim() }
            .filter { it.length >= SECTION_MIN_CHARS }
        if (sections.size < SECTION_MIN_REPEATS) return null
        val groups = sections.groupBy { normalize(it).take(240) }
        val (key, hits) = groups.maxByOrNull { it.value.size } ?: return null
        if (hits.size < SECTION_MIN_REPEATS) return null
        val unitLen = hits.first().length.coerceAtLeast(SECTION_MIN_CHARS)
        return Result(
            true,
            hits.size,
            unitLen,
            "section-repeat x${hits.size} len~$unitLen key=${key.take(50)}",
        )
    }

    private fun exactTrailingBlock(raw: String): Result? {
        val maxUnit = minOf(raw.length / BLOCK_REPEAT_THRESHOLD, MAX_UNIT)
        var bestCount = 1
        var bestLen = 0
        var unitLen = MIN_UNIT
        while (unitLen <= maxUnit) {
            if (raw.length < unitLen * BLOCK_REPEAT_THRESHOLD) break
            val unit = raw.substring(raw.length - unitLen)
            if (unit.isBlank()) {
                unitLen += step(unitLen)
                continue
            }
            var count = 1
            var pos = raw.length - unitLen
            while (pos >= unitLen) {
                if (raw.substring(pos - unitLen, pos) != unit) break
                count++
                pos -= unitLen
            }
            if (count > bestCount) {
                bestCount = count
                bestLen = unitLen
            }
            unitLen += step(unitLen)
        }
        return if (bestCount >= BLOCK_REPEAT_THRESHOLD && bestLen > 0) {
            Result(true, bestCount, bestLen, "exact-block x$bestCount len=$bestLen")
        } else null
    }

    private fun normalizedTrailingBlock(raw: String): Result? {
        val norm = normalize(raw)
        if (norm.length < MIN_UNIT * BLOCK_REPEAT_THRESHOLD) return null
        val maxUnit = minOf(norm.length / BLOCK_REPEAT_THRESHOLD, MAX_UNIT)
        var unitLen = MIN_UNIT
        while (unitLen <= maxUnit) {
            if (norm.length < unitLen * BLOCK_REPEAT_THRESHOLD) break
            val unit = norm.substring(norm.length - unitLen)
            if (unit.isBlank()) {
                unitLen += step(unitLen)
                continue
            }
            var count = 1
            var pos = norm.length - unitLen
            while (pos >= unitLen) {
                if (norm.substring(pos - unitLen, pos) != unit) break
                count++
                pos -= unitLen
            }
            if (count >= BLOCK_REPEAT_THRESHOLD) {
                val rawUnit = ((unitLen.toDouble() / norm.length) * raw.length)
                    .toInt()
                    .coerceIn(MIN_UNIT, raw.length / 2)
                return Result(true, count, rawUnit, "norm-block x$count len~$rawUnit")
            }
            unitLen += step(unitLen)
        }
        return null
    }

    // --- helpers ---

    private fun step(unitLen: Int): Int = when {
        unitLen < 80 -> 1
        unitLen < 160 -> 2
        unitLen < 500 -> 4
        unitLen < 2000 -> 16
        else -> 64  // large status blocks; keep search tractable with MAX_UNIT=8000
    }

    private fun normalize(s: String): String =
        s.replace(Regex("""\s+"""), " ").trim()

    /** パスの . / ゆれや空白差を潰し、同一シェル操作宣言を同一キーにする。 */
    private fun commandNormalize(s: String): String {
        var t = normalize(s).lowercase()
        t = t.replace("com.androidharness", "com/androidharness")
        t = t.replace(Regex("""`+"""), "`")
        t = t.replace(Regex("""\s+"""), " ").trim()
        return t
    }

    private fun sameLine(a: String, b: String): Boolean =
        a == b || normalize(a) == normalize(b)

    private fun nearSame(a: String, b: String): Boolean {
        if (sameLine(a, b)) return true
        val na = normalize(a)
        val nb = normalize(b)
        if (na.length < NEAR_DUP_PREFIX || nb.length < NEAR_DUP_PREFIX) return false
        // Shared long prefix: model is regenerating the same status with a small tail change
        val n = minOf(na.length, nb.length, NEAR_DUP_PREFIX + 16)
        var shared = 0
        while (shared < n && na[shared] == nb[shared]) shared++
        if (shared >= NEAR_DUP_PREFIX) return true
        // One is almost a prefix of the other
        if (na.startsWith(nb) || nb.startsWith(na)) {
            val longer = maxOf(na.length, nb.length)
            val shorter = minOf(na.length, nb.length)
            if (shorter >= NEAR_DUP_PREFIX && longer - shorter <= 12) return true
        }
        return false
    }
}
