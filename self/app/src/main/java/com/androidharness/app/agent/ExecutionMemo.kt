// 役割：作業の中で、状態が変わっていないのに同じ読み取りを繰り返す呼び出しを、実行せずに前の結果で返す（決まった規則。モデルは使わない）。
package com.androidharness.app.agent

import com.androidharness.app.tools.ToolResult
import java.util.concurrent.ConcurrentHashMap

/**
 * 12/31 利用者「行き当たりばったりに感じる。論理的に数式やアルゴリズムを用いて」（参考：自律型・論理的問題解決エンジン 12. 不要な処理を発生させない）。
 *
 * 実行済みの判定：作業ごとに「状態の版」v を持ち、書く道具（読み取り専用でない道具。shell も含める）が 1 回動くたびに v を 1 進める。
 * 読み取り専用の道具の呼び出し c=(名前, 引数) の結果を (c, v) で覚え、同じ (c, v) がもう一度来たら、実行せずに覚えた結果を返す。
 *   再実行が要る ⇔ その後に書く道具が動いた（v が変わった）。v が同じなら、読み取りの結果は変わらない（同じ入力・同じ状態）。
 * 外から変わりうるもの（時刻・ネット）を読む道具は覚えない（[VOLATILE]）。
 */
object ExecutionMemo {
    private val VOLATILE = setOf("web_fetch", "web_search", "fetch", "now", "time", "ci_build_result", "loop_status", "list_tasks")
    private class State { @Volatile var version = 0L; val memo = ConcurrentHashMap<String, Pair<Long, ToolResult>>() }
    private val bySession = ConcurrentHashMap<String, State>()

    private fun state(session: String) = bySession.getOrPut(session) {
        if (bySession.size > 300) bySession.clear()
        State()
    }

    private fun key(name: String, args: String) = name + "|" + args.replace(Regex("\\s+"), "")

    /** 覚えた結果があれば返す（無ければ null で、実行する）。 */
    fun lookup(session: String, name: String, args: String, readOnly: Boolean): ToolResult? {
        if (!readOnly || name in VOLATILE) return null
        val s = state(session)
        val hit = s.memo[key(name, args)]?.takeIf { it.first == s.version } ?: return null
        return ToolResult(hit.second.ok, "（同じ呼び出しを前の手でしていて、その後に書く操作が無いので、実行せずに前の結果を返します）\n" + hit.second.output)
    }

    /** 実行した結果を覚える。書く道具なら状態の版を進める。 */
    fun record(session: String, name: String, args: String, readOnly: Boolean, result: ToolResult) {
        val s = state(session)
        if (!readOnly) { s.version++; s.memo.clear(); return }
        if (name in VOLATILE) return
        if (s.memo.size > 500) s.memo.clear()
        s.memo[key(name, args)] = s.version to result
    }
}
