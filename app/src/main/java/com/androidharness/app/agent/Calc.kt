package com.androidharness.app.agent

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * 12/26 フェーズ 8 段階 2 の子 2（DETERMINISTIC_PLAN.md「確定演算層」）：決定論的な計算の道具 calc。
 * 外部に通信せず、モデルを使わない。小数は BigDecimal（十進数）で計算し、丸め方と桁数を毎回明示させる。
 * ゼロ除算・入力の欠け・単位の不一致・桁あふれは推測で埋めず CalcError で返す。
 * 返す内容（Result）：答え・単位・使った式・使った入力・丸め方。後から検算できる。
 * この段ではまだ作業の道具として渡さない（子 3 で WorkspaceToolRouting に足す）。
 */
object Calc {
    class CalcError(message: String) : IllegalArgumentException(message)

    /** 丸め方。桁数（小数点以下）と方法を毎回明示する。 */
    data class Rounding(val scale: Int, val mode: RoundingMode) {
        init {
            if (scale < 0 || scale > 20) throw CalcError("丸めの桁数は 0〜20: $scale")
        }
        fun describe(): String = "小数 $scale 桁・$mode"
    }

    data class Result(
        val value: BigDecimal,
        val unit: String?,
        val expression: String,
        val inputs: Map<String, String>,
        val rounding: String,
    ) {
        fun plain(): String = value.toPlainString()
        fun text(): String {
            val u = unit?.let { " $it" } ?: ""
            val inp = if (inputs.isEmpty()) "なし" else inputs.entries.joinToString("・") { "${it.key}=${it.value}" }
            return "答え ${plain()}$u（式 $expression・入力 $inp・丸め $rounding）"
        }
    }

    /** 登録済みの式。入力の名前と、期待する単位の種類（null は単位なし）を持つ。 */
    data class Formula(val name: String, val expression: String, val inputs: Map<String, String?>, val unit: String?, val note: String)

    val formulas: Map<String, Formula> = listOf(
        Formula("成功率", "成功件数 / 試行件数 * 100", mapOf("成功件数" to null, "試行件数" to null), "%", "成功件数 ÷ 試行件数 × 100"),
        Formula("1分あたり", "量 / (時間 / 1min)", mapOf("量" to null, "時間" to TIME), null, "1 分あたりの量（時間は単位つき）"),
        Formula("平均", "合計 / 件数", mapOf("合計" to null, "件数" to null), null, "合計 ÷ 件数"),
    ).associateBy { it.name }

    private const val TIME = "time"
    private const val DATA = "data"
    private val MC = MathContext(34, RoundingMode.HALF_EVEN)
    private val LIMIT = BigDecimal("1e30")

    private class UnitDef(val factor: BigDecimal, val dim: String)

    private val units: Map<String, UnitDef> = mapOf(
        "ms" to UnitDef(BigDecimal("0.001"), TIME),
        "s" to UnitDef(BigDecimal.ONE, TIME),
        "min" to UnitDef(BigDecimal(60), TIME),
        "h" to UnitDef(BigDecimal(3600), TIME),
        "d" to UnitDef(BigDecimal(86400), TIME),
        "B" to UnitDef(BigDecimal.ONE, DATA),
        "KB" to UnitDef(BigDecimal(1000), DATA),
        "MB" to UnitDef(BigDecimal(1_000_000), DATA),
        "GB" to UnitDef(BigDecimal(1_000_000_000), DATA),
        "KiB" to UnitDef(BigDecimal(1024), DATA),
        "MiB" to UnitDef(BigDecimal(1024 * 1024), DATA),
    )
    private val baseUnit = mapOf(TIME to "s", DATA to "B")

    /** 値と単位の種類（null は単位なし）。値は基準の単位（秒・バイト）に直して持つ。 */
    private data class Q(val v: BigDecimal, val dim: String?)

    /**
     * 式を計算する。inputs は名前→値（「120」「3h」「1.5MB」の形）。to は答えの単位（単位つきの答えのとき）。
     * 例：eval("a / b * 100", mapOf("a" to "3", "b" to "8"), Rounding(1, RoundingMode.HALF_UP)) → 37.5
     */
    fun eval(expression: String, inputs: Map<String, String>, rounding: Rounding, to: String? = null): Result {
        val parsedInputs = inputs.mapValues { (k, v) ->
            runCatching { Parser(tokenize(v), emptyMap()).literalOnly() }
                .getOrElse { throw CalcError("入力 $k の値が数ではない: $v") }
        }
        val q = Parser(tokenize(expression), parsedInputs).parseAll()
        return finish(q, expression, inputs, rounding, to)
    }

    /** 登録済みの式を名前で呼ぶ。入力の欠け・単位の種類の違いは誤り。 */
    fun formula(name: String, inputs: Map<String, String>, rounding: Rounding, to: String? = null): Result {
        val f = formulas[name] ?: throw CalcError("登録されていない式: $name")
        for ((k, dim) in f.inputs) {
            val raw = inputs[k] ?: throw CalcError("入力の欠け: $k")
            val q = runCatching { Parser(tokenize(raw), emptyMap()).literalOnly() }
                .getOrElse { throw CalcError("入力 $k の値が数ではない: $raw") }
            if (q.dim != dim) throw CalcError("単位の不一致: $k は ${dim ?: "単位なし"} が要る（${q.dim ?: "単位なし"}）")
        }
        val used = f.inputs.keys.associateWith { inputs.getValue(it) }
        val r = eval(f.expression, used, rounding, to)
        return r.copy(expression = "$name = ${f.expression}", unit = r.unit ?: f.unit)
    }

    /** 日付の差（日数）。to − from。ISO の形（2026-12-26）。 */
    fun daysBetween(from: String, to: String): Result {
        val a = parseDate(from)
        val b = parseDate(to)
        val n = ChronoUnit.DAYS.between(a, b)
        return Result(BigDecimal(n), "日", "日数 = $to − $from", mapOf("from" to from, "to" to to), "整数")
    }

    /** 日時の差（分）。to − from。ISO の形（2026-12-26T11:30）。同じ時間帯どうしで比べる。 */
    fun minutesBetween(from: String, to: String): Result {
        val a = parseDateTime(from)
        val b = parseDateTime(to)
        val n = ChronoUnit.MINUTES.between(a, b)
        return Result(BigDecimal(n), "min", "分 = $to − $from", mapOf("from" to from, "to" to to), "整数（分未満は切り捨て）")
    }

    /** 曜日（月〜日）。 */
    fun weekday(date: String): String = when (parseDate(date).dayOfWeek!!) {
        DayOfWeek.MONDAY -> "月"
        DayOfWeek.TUESDAY -> "火"
        DayOfWeek.WEDNESDAY -> "水"
        DayOfWeek.THURSDAY -> "木"
        DayOfWeek.FRIDAY -> "金"
        DayOfWeek.SATURDAY -> "土"
        DayOfWeek.SUNDAY -> "日"
    }

    private fun parseDate(s: String): LocalDate =
        runCatching { LocalDate.parse(s.trim()) }.getOrElse { throw CalcError("日付の形が違う（2026-12-26 の形）: $s") }

    private fun parseDateTime(s: String): LocalDateTime =
        runCatching { LocalDateTime.parse(s.trim()) }.getOrElse { throw CalcError("日時の形が違う（2026-12-26T11:30 の形）: $s") }

    private fun finish(q: Q, expression: String, inputs: Map<String, String>, rounding: Rounding, to: String?): Result {
        val (value, unit) = when {
            to != null -> {
                val u = units[to] ?: throw CalcError("知らない単位: $to")
                if (q.dim != u.dim) throw CalcError("単位の不一致: 答えは ${q.dim ?: "単位なし"}、指定は $to")
                q.v.divide(u.factor, MC) to to
            }
            q.dim != null -> q.v to baseUnit.getValue(q.dim)
            else -> q.v to null
        }
        val rounded = value.setScale(rounding.scale, rounding.mode)
        return Result(rounded, unit, expression.trim(), inputs, rounding.describe())
    }

    // ---- 字句と構文 ----

    private sealed class Tok {
        data class Num(val text: String) : Tok()
        data class Id(val name: String) : Tok()
        data class Op(val c: Char) : Tok()
    }

    private fun tokenize(s: String): List<Tok> {
        val out = mutableListOf<Tok>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || (c == '.' && i + 1 < s.length && s[i + 1].isDigit()) -> {
                    val start = i
                    while (i < s.length && s[i].isDigit()) i++
                    if (i < s.length && s[i] == '.') {
                        i++
                        while (i < s.length && s[i].isDigit()) i++
                    }
                    out += Tok.Num(s.substring(start, i))
                }
                c.isLetter() || c == '_' -> {
                    val start = i
                    while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_')) i++
                    out += Tok.Id(s.substring(start, i))
                }
                c in "+-*/%()," -> { out += Tok.Op(c); i++ }
                c == '×' -> { out += Tok.Op('*'); i++ }
                c == '÷' -> { out += Tok.Op('/'); i++ }
                else -> throw CalcError("式に使えない文字: '$c'")
            }
        }
        return out
    }

    private class Parser(val toks: List<Tok>, val inputs: Map<String, Q>) {
        var p = 0

        fun parseAll(): Q {
            if (toks.isEmpty()) throw CalcError("式が空")
            val q = expr()
            if (p != toks.size) throw CalcError("式の終わりに余分なもの: ${toks[p]}")
            return check(q)
        }

        /** 入力の値：符号つきの数と単位だけ。 */
        fun literalOnly(): Q {
            var neg = false
            if (isOp('-')) { p++; neg = true }
            val t = toks.getOrNull(p) as? Tok.Num ?: throw CalcError("数ではない")
            p++
            val q = withUnit(BigDecimal(t.text))
            if (p != toks.size) throw CalcError("数ではない")
            return if (neg) Q(q.v.negate(), q.dim) else q
        }

        private fun isOp(c: Char) = (toks.getOrNull(p) as? Tok.Op)?.c == c

        private fun expr(): Q {
            var a = term()
            while (isOp('+') || isOp('-')) {
                val op = (toks[p] as Tok.Op).c
                p++
                val b = term()
                if (a.dim != b.dim) throw CalcError("単位の不一致: ${a.dim ?: "単位なし"} $op ${b.dim ?: "単位なし"}")
                a = check(Q(if (op == '+') a.v.add(b.v) else a.v.subtract(b.v), a.dim))
            }
            return a
        }

        private fun term(): Q {
            var a = unary()
            while (isOp('*') || isOp('/') || isOp('%')) {
                val op = (toks[p] as Tok.Op).c
                p++
                val b = unary()
                a = check(
                    when (op) {
                        '*' -> {
                            if (a.dim != null && b.dim != null) throw CalcError("単位どうしの掛け算は扱わない: ${a.dim} * ${b.dim}")
                            Q(a.v.multiply(b.v), a.dim ?: b.dim)
                        }
                        else -> {
                            if (b.v.signum() == 0) throw CalcError("ゼロ除算")
                            if (b.dim != null && a.dim != b.dim) throw CalcError("単位の不一致: ${a.dim ?: "単位なし"} $op ${b.dim}")
                            if (op == '/') Q(a.v.divide(b.v, MC), if (b.dim == null) a.dim else null)
                            else Q(a.v.remainder(b.v, MC), a.dim)
                        }
                    }
                )
            }
            return a
        }

        private fun unary(): Q {
            if (isOp('-')) { p++; val q = unary(); return Q(q.v.negate(), q.dim) }
            if (isOp('+')) { p++; return unary() }
            return primary()
        }

        private fun primary(): Q {
            val t = toks.getOrNull(p) ?: throw CalcError("式が途中で終わった")
            p++
            return when (t) {
                is Tok.Num -> withUnit(BigDecimal(t.text))
                is Tok.Op -> {
                    if (t.c != '(') throw CalcError("ここに '${t.c}' は置けない")
                    val q = expr()
                    if (!isOp(')')) throw CalcError("')' が足りない")
                    p++
                    q
                }
                is Tok.Id -> {
                    if (isOp('(')) {
                        p++
                        val args = mutableListOf<Q>()
                        if (!isOp(')')) {
                            args += expr()
                            while (isOp(',')) { p++; args += expr() }
                        }
                        if (!isOp(')')) throw CalcError("')' が足りない")
                        p++
                        call(t.name, args)
                    } else {
                        inputs[t.name] ?: throw CalcError("入力の欠け: ${t.name}")
                    }
                }
            }
        }

        /** 数のすぐ後の単位（2h・1.5 MB）を基準の単位に直す。 */
        private fun withUnit(v: BigDecimal): Q {
            val next = toks.getOrNull(p) as? Tok.Id
            val u = next?.let { units[it.name] }
            if (u != null && !(toks.getOrNull(p + 1).let { it is Tok.Op && it.c == '(' })) {
                p++
                return Q(v.multiply(u.factor), u.dim)
            }
            return Q(v, null)
        }

        private fun call(name: String, args: List<Q>): Q {
            if (name == "count") return Q(BigDecimal(args.size), null)
            if (args.isEmpty()) throw CalcError("$name の入力が無い")
            val dim = args.first().dim
            if (args.any { it.dim != dim }) throw CalcError("単位の不一致: $name の入力の単位がそろっていない")
            val vs = args.map { it.v }
            val v = when (name) {
                "sum" -> vs.fold(BigDecimal.ZERO) { s, x -> s.add(x) }
                "mean" -> vs.fold(BigDecimal.ZERO) { s, x -> s.add(x) }.divide(BigDecimal(vs.size), MC)
                "min" -> vs.minOrNull()!!
                "max" -> vs.maxOrNull()!!
                "median" -> {
                    val s = vs.sorted()
                    if (s.size % 2 == 1) s[s.size / 2]
                    else s[s.size / 2 - 1].add(s[s.size / 2]).divide(BigDecimal(2), MC)
                }
                else -> throw CalcError("知らない関数: $name")
            }
            return Q(v, dim)
        }

        private fun check(q: Q): Q {
            if (q.v.abs() > LIMIT) throw CalcError("桁あふれ（10^30 を超えた）")
            return q
        }
    }
}
