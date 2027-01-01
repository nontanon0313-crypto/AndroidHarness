// 役割：フェーズ 8 子 3。作業に渡す計算の道具（calc）。十進数で計算し、丸めの桁と方法を毎回明示し、ゼロ除算・単位の不一致は誤りにする（agent/Calc.kt）。
package com.androidharness.app.automation

import com.androidharness.app.agent.Calc
import com.androidharness.app.tools.Schema
import com.androidharness.app.tools.Tool
import com.androidharness.app.tools.ToolContext
import com.androidharness.app.tools.ToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.math.RoundingMode

/**
 * 変わること：作業が shell（python -c・bc など）で計算する代わりに、丸めと単位を明示した計算を使える。
 * 12/31 利用者「168H も超過を放置し続けてるのは何？」：渡すのに WorkspaceToolRouting.kt（安全の仕組みのファイル）を変える前提で
 * 12/26 から利用者の判断待ちにしていたが、段階 2-1b と同じく本体の追加の道具として渡せば安全の仕組みのファイルに触れず、手動インストールも要らない。
 * 計算だけでファイル・通信に触れないので、判定側で動かしてよい。
 */
class CalcTool : Tool {
    override val name = "calc"
    override val description =
        "Exact decimal calculator. Use this for any arithmetic, rates, averages, unit conversions and date differences instead of " +
            "python -c, bc, expr, awk or shell arithmetic. Give the expression (+ - * / and parentheses, names from inputs), " +
            "inputs as name=value pairs, and always the rounding: scale (digits after the point, 0-20) and mode " +
            "(HALF_UP, HALF_EVEN, DOWN, UP, FLOOR, CEILING). Division by zero and unit mismatch are errors, not guesses. " +
            "For dates use expression days_between(from,to) or minutes_between(from,to) with ISO dates."
    override val parametersSchema = Schema.obj(mapOf(
        "expression" to Schema.string("Expression, e.g. (a - b) / b * 100, or days_between(2026-12-01,2026-12-31)."),
        "inputs" to Schema.string("Optional inputs as name=value separated by commas, e.g. a=625,b=855. Values may carry units like 30min."),
        "scale" to Schema.integer("Digits after the decimal point (0-20)."),
        "mode" to Schema.string("Rounding mode: HALF_UP, HALF_EVEN, DOWN, UP, FLOOR or CEILING."),
        "to" to Schema.string("Optional unit to convert the answer to (e.g. h, min, MB)."),
    ), required = listOf("expression", "scale", "mode"))
    override val isReadOnly = true

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        fun s(k: String) = (args[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        FeatureUsage.hit("calcTool")
        return runCatching { ToolResult(true, run(s("expression"), s("inputs"), (args["scale"] as? JsonPrimitive)?.intOrNull ?: s("scale").toIntOrNull(), s("mode"), s("to"))) }
            .getOrElse { ToolResult(false, "計算の誤り: ${it.message}") }
    }

    companion object {
        internal fun run(expression: String, inputs: String, scale: Int?, mode: String, to: String): String {
            val days = Regex("""days_between\(\s*([^,]+?)\s*,\s*([^)]+?)\s*\)""").matchEntire(expression)
            if (days != null) return Calc.daysBetween(days.groupValues[1], days.groupValues[2]).text()
            val mins = Regex("""minutes_between\(\s*([^,]+?)\s*,\s*([^)]+?)\s*\)""").matchEntire(expression)
            if (mins != null) return Calc.minutesBetween(mins.groupValues[1], mins.groupValues[2]).text()
            val sc = scale ?: throw Calc.CalcError("丸めの桁数（scale）が無い")
            val rm = runCatching { RoundingMode.valueOf(mode.uppercase()) }.getOrElse { throw Calc.CalcError("丸めの方法（mode）が分からない: $mode") }
            val map = inputs.split(',').map { it.trim() }.filter { it.isNotEmpty() }.associate { p ->
                val i = p.indexOf('=')
                if (i <= 0) throw Calc.CalcError("入力は name=value の形: $p")
                p.substring(0, i).trim() to p.substring(i + 1).trim()
            }
            return Calc.eval(expression, map, Calc.Rounding(sc, rm), to.ifBlank { null }).text()
        }
    }
}
