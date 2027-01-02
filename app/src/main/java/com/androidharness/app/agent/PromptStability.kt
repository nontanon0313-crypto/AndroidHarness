package com.androidharness.app.agent

/**
 * E-2a-2d・E-2a-2e（01/02）：1 つの会話（session）の 1 手ごとに、指示文の部分（CORE・ENVIRONMENT・REPO_MAP など）の中身が前の手から変わったかを数える（記録だけ）。
 * 提供元の先頭の使い回し（cachedPct）は指示文の頭が変わると効かなくなるため、どの部分が手ごとに変わるかと、変わった最初の行を見る。
 * featureUsage の sysPartChange_<部分> に出る。「平均 n 秒」の n が、変わった手の割合（%）。モデルが替わった手は sysPartChange_MODEL_SWITCH に数え、部分は数えない。
 */
object PromptStability {
    private class Last(val model: String, val parts: Map<ContextBreakdown.Part, String>)
    private val last = java.util.concurrent.ConcurrentHashMap<String, Last>()

    /** [key] は会話（session）の id。同じ会話の前の手と比べる（最初の手は数えない）。 */
    fun record(key: String, model: String, system: String) {
        runCatching {
            val now = ContextBreakdown.splitSystemText(system)
            val prev = last.put(key, Last(model, now))
            if (last.size > 500) last.clear()
            if (prev == null) return
            val fu = com.androidharness.app.automation.FeatureUsage
            val switched = prev.model != model
            fu.time("sysPartChange_MODEL_SWITCH", if (switched) 100_000L else 0L)
            if (switched) return
            var any = false
            for ((part, text) in now) {
                val before = prev.parts[part]
                val changed = before != text
                any = any || changed
                fu.time("sysPartChange_${part.name}", if (changed) 100_000L else 0L)
                if (changed && before != null && (part == ContextBreakdown.Part.CORE || part == ContextBreakdown.Part.ENVIRONMENT)) {
                    fu.hit("sysPartDiff_${part.name}_${firstDiffLine(before, text)}")
                }
            }
            fu.time("sysPartChange_ANY", if (any || prev.parts.keys != now.keys) 100_000L else 0L)
        }
    }

    /** 変わった最初の行の頭 24 文字（英数字と日本語だけ）。どの行が手ごとに変わるかを見分ける。 */
    internal fun firstDiffLine(a: String, b: String): String {
        val la = a.lines()
        val lb = b.lines()
        val i = la.indices.firstOrNull { it >= lb.size || la[it] != lb[it] } ?: la.size
        val line = lb.getOrNull(i) ?: la.getOrNull(i) ?: "END"
        return line.filter { it.isLetterOrDigit() }.take(24).ifEmpty { "BLANK" }
    }
}
