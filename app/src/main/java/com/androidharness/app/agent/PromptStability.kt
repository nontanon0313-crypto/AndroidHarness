package com.androidharness.app.agent

/**
 * E-2a-2d（01/02）：作業の 1 手ごとに、指示文の部分（CORE・ENVIRONMENT・REPO_MAP など）の中身が前の手から変わったかを数える（記録だけ）。
 * 提供元の先頭の使い回し（cachedPct）は指示文の頭が変わると効かなくなるため、どの部分が手ごとに変わるかを見る。
 * featureUsage の sysPartChange_<部分> に出る。「平均 n 秒」の n が、変わった手の割合（%）。
 */
object PromptStability {
    private val last = java.util.concurrent.ConcurrentHashMap<String, Map<ContextBreakdown.Part, Int>>()

    /** [key] は作業の id。同じ作業の前の手と比べる（最初の手は数えない）。 */
    fun record(key: String, system: String) {
        runCatching {
            val now = ContextBreakdown.splitSystemText(system).mapValues { it.value.hashCode() }
            val prev = last.put(key, now)
            if (last.size > 500) last.clear()
            if (prev == null) return
            val fu = com.androidharness.app.automation.FeatureUsage
            var any = false
            for ((part, h) in now) {
                val changed = prev[part] != h
                any = any || changed
                fu.time("sysPartChange_${part.name}", if (changed) 100_000L else 0L)
            }
            fu.time("sysPartChange_ANY", if (any || prev.keys != now.keys) 100_000L else 0L)
        }
    }
}
