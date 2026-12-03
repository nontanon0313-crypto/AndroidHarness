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
    private const val LINE_REPEAT_THRESHOLD = 2
    private const val BLOCK_REPEAT_THRESHOLD = 2
    private const val SHORT_RUN_THRESHOLD = 8
    /** Check cycle periods 2..CYCLE_PERIODS (was 3; longer cycles were missed). */
    private const val CYCLE_PERIODS = 8
    /** Period must complete this many times at the end of the stream. */
    private const val CYCLE_MIN_REPEATS = 2
    /** Was 20/5: planning spam of ~2–4 variants needs a tighter window to fire early. */
    private const val DENSITY_WINDOW = 12
    private const val DENSITY_THRESHOLD = 3
    private const val NEAR_DUP_PREFIX = 12
    /**
     * Was 15/0.35: "I'll check size" loops reach dozens of lines but detection waited too long;
     * already-emitted UI text could not be retracted. Fire earlier.
     */
    private const val UNIQUENESS_MIN_LINES = 6
    private const val UNIQUENESS_RATIO = 0.50
    /** Section/paragraph repeat: min section size and min repeats. */
    private const val SECTION_MIN_CHARS = 80
    private const val SECTION_MIN_REPEATS = 2
    /**
     * 「確認します」「実行します」など意図表明だけの行が直近に密集しているとループ。
     * ツールを呼ばずに同じ宣言を連発する障害（du -sh / AppContainer 探索の無限宣言）向け。
     */
    private const val PLANNING_WINDOW = 16
    private const val PLANNING_MIN_HITS = 3

    private val PLANNING_LINE = Regex(
        """(を|の)?(確認|実行|検索|読み込み|検証|調査|探索|取得|作成|修正|更新|待機|スキップ|編集|変更|処理)(します|する|中|を続け)|対応可能です|アノテーション|du\s+-sh|grep\s+で|を検索します|git\s+add|@Database|@SkipQueryVerification""",
    )


    fun inspect(raw: String): Result {
        if (raw.length < MIN_SHORT_UNIT * 3) return Result(false)

        // 最優先の安全網: 同一行が3回以上 or ユニーク率が低い長文
        frequentLineSpam(raw)?.let { return it }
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
    private fun frequentLineSpam(raw: String): Result? {
        val lines = significantLines(raw)
        if (lines.size < 6) return null
        val groups = lines.groupBy { normalize(it) }
        if (groups.isEmpty()) return null
        val (key, hits) = groups.maxBy { it.value.size }
        if (key.length >= MIN_LINE_LEN && hits.size >= 3) {
            return Result(
                true,
                hits.size,
                (key.length + 1).coerceAtLeast(MIN_UNIT),
                "freq-line x${hits.size}/${lines.size}: ${key.take(60)}",
            )
        }
        val unique = groups.size
        val ratio = unique.toDouble() / lines.size
        if (ratio <= UNIQUENESS_RATIO && key.length >= MIN_LINE_LEN) {
            return Result(
                true,
                hits.size,
                (key.length + 1).coerceAtLeast(MIN_UNIT),
                "low-uniqueness unique=$unique/${lines.size} ratio=${"%.2f".format(ratio)} top=${key.take(50)}",
            )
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
        val n = normalize(line)
            .lowercase()
            .replace(Regex("""`[^`]+`"""), "`cmd`")
            .replace(Regex("""\d+"""), "N")
            .replace(Regex("""\s+"""), "")
        return n.take(48)
    }

    /**
     * Fingerprint for cross-round answer comparison (AgentEngine).
     * Whitespace-collapsed, lowercased, truncated so minor table formatting does not evade match.
     */
    fun answerFingerprint(text: String): String {
        val n = normalize(text).lowercase().replace(Regex("\\s+"), " ").trim()
        if (n.length < 40) return n
        // Head + length keeps distinct long answers apart while matching near-copies.
        return n.take(400) + "#" + n.length
    }

    fun answersSimilar(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        val na = normalize(a).lowercase().replace(Regex("\\s+"), " ").trim()
        val nb = normalize(b).lowercase().replace(Regex("\\s+"), " ").trim()
        if (na == nb) return true
        // One is a near-prefix of the other (same report with a short tail added/removed).
        val shorter = if (na.length <= nb.length) na else nb
        val longer = if (na.length <= nb.length) nb else na
        if (shorter.length >= 24 && longer.startsWith(shorter)) return true
        if (shorter.length >= 24) {
            val n = minOf(shorter.length, 300)
            // Allow small divergence at the end of the shared prefix (punctuation / table row).
            if (longer.take(n) == shorter.take(n)) return true
        }
        val fa = answerFingerprint(a)
        val fb = answerFingerprint(b)
        if (fa == fb) return true
        val pa = fa.substringBefore("#")
        val pb = fb.substringBefore("#")
        // Was 120: short status answers (~40 chars) never matched; use 24.
        if (pa.length >= 24 && pb.length >= 24) {
            val n = minOf(pa.length, pb.length, 300)
            if (pa.take(n) == pb.take(n)) return true
        }
        return false
    }

    fun strip(raw: String, maxRepeats: Int = 2): String {
        val r = inspect(raw)
        if (!r.detected || r.unitLength <= 0 || r.repeatCount <= maxRepeats) return raw
        val drop = r.unitLength * (r.repeatCount - maxRepeats)
        return raw.substring(0, (raw.length - drop).coerceAtLeast(0))
    }

    // --- line patterns ---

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
        val lines = significantLines(raw).filter { it.length >= 18 }
        if (lines.size < 2) return null
        val groups = lines.groupBy { normalize(it) }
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
        val groups = lines.groupBy { normalize(it) }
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
