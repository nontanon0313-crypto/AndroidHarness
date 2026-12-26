package com.androidharness.app.agent

/**
 * 12/26 フェーズ 8 段階 3 の子 1（DETERMINISTIC_PLAN.md「定義の登録簿と名称からの直結」）。
 * 定義は「名称・別名・本文（短く）・範囲・根拠・版・確定度」で持ち、作業の指示や道具の結果に登録済みの名称が出たら、
 * モデルを使わずに文字列の照合で見つけて本文だけを添える。照合は全ての名称と別名を 1 つの辞書（トライ木）にして、
 * 文を 1 回なめて探す（件数が増えても速さがほとんど変わらない）。
 * 段階 1 の決定 2：中身は今の知識から移さず、ハーネスの用語と利用者の方針を手で登録して始める。
 * この段ではまだ作業の指示に添えない（子 2 でつなぐ）。動作は変わらない。
 */
object Definitions {
    /** 確定度（DETERMINISTIC_PLAN.md「確定度の段階」）。直結してよいのは上の 5 段階だけ。 */
    enum class Certainty(val label: String, val direct: Boolean) {
        PRINCIPLE("不変の原理", true),
        DEFINITION("定義・名称", true),
        POLICY("利用者の方針", true),
        CODE_SPEC("コードの仕様", true),
        VERIFIED_PROCEDURE("検証済みの手順", true),
        HEURISTIC("経験則", false),
        GUESS("推測", false),
    }

    data class Definition(
        val id: String,
        val name: String,
        val aliases: List<String>,
        val body: String,
        val scope: String,
        val source: String,
        val version: Int,
        val certainty: Certainty,
    ) {
        val names: List<String> get() = listOf(name) + aliases
    }

    data class Match(val definition: Definition, val term: String, val start: Int)

    /** 最初の登録：ハーネス自身の用語と利用者の方針。本文は短く、長い説明や由来は入れない。 */
    val BUILTIN: List<Definition> = listOf(
        Definition("def-verifier", "確認用アプリ", listOf("verifier"),
            "判定側とは別のアプリ。作業場所の写しに対して確認（ファイル・コマンド）を実行し、合否を決める。作業のモデルの申告では合格にならない。",
            "作業の確認", "PROJECT_STATE.md 12/13 案A", 1, Certainty.DEFINITION),
        Definition("def-executor", "実行用アプリ", listOf("executor"),
            "インターネットを完全に遮断した別アプリ。作業の shell とファイル操作を実行する。",
            "作業の実行", "PROJECT_STATE.md 12/13 案A", 1, Certainty.DEFINITION),
        Definition("def-isolated-workspace", "隔離作業場所", listOf("隔離された作業場所"),
            "実行用アプリの中の作業用の場所。コマンドは原則ここで実行し、git の操作は本体が行う。",
            "作業の実行", "PROJECT_STATE.md 12/14", 1, Certainty.DEFINITION),
        Definition("def-board", "掲示板", emptyList(),
            "同じ目標の他の作業の記録。同じことを調べ直さず、同じ失敗を避けるために読む。",
            "マルチタスク", "MT1〜MT4（12/22）", 1, Certainty.DEFINITION),
        Definition("def-handoff", "引き継ぎ", emptyList(),
            "やり直し・再開のとき、前回までの道具の呼び出しと結果からハーネスが作る決まった形の要約。",
            "再開", "12/23 利用者の了承", 1, Certainty.DEFINITION),
        Definition("def-goal-check", "完了確認", listOf("goalcheck"),
            "中期目標の確認をまとめて実行し、合格すれば目標を完了にする作業。不足は作業として出し直す。",
            "目標", "ROADMAP.md 12/24", 1, Certainty.DEFINITION),
        Definition("def-mid-goal", "中期目標", listOf("GOAL_MID"),
            "長期目標の下の目標。下の作業が終わり完了確認に合格すると完了になる。",
            "目標", "12/17 利用者の決定", 1, Certainty.DEFINITION),
        Definition("def-policy-free-models", "有料のモデル", listOf("有料モデル", "課金"),
            "利用者の方針：有料（課金）のモデル・提供元は使わない。無料のものだけを使う。",
            "モデル選び", "12/21 利用者の方針", 1, Certainty.POLICY),
        Definition("def-policy-no-device-build", "端末でのビルド", listOf("gradlew", "assembleDebug"),
            "利用者の方針：端末でビルド・コンパイルをしない。ビルドは GitHub Actions で行う。",
            "ビルド", "12/11 利用者の方針", 1, Certainty.POLICY),
        Definition("def-policy-no-shizuku", "Shizuku", emptyList(),
            "利用者の方針：Shizuku など他の媒体や他の DB を勝手に探しに行かない。",
            "環境", "12/09・12/11 利用者の方針", 1, Certainty.POLICY),
    )

    private class Node {
        val next = HashMap<Char, Node>()
        val ends = ArrayList<Pair<String, Definition>>()
    }

    class Matcher(defs: List<Definition>) {
        private val root = Node()

        init {
            for (d in defs) for (n in d.names) {
                val key = n.trim().lowercase()
                if (key.length < 2) continue
                var cur = root
                for (c in key) cur = cur.next.getOrPut(c) { Node() }
                cur.ends.add(n to d)
            }
        }

        /** 文を 1 回なめ、各位置で最長の名称だけを取る。同じ定義は最初の 1 回だけ返す。 */
        fun find(text: String, limit: Int = 5): List<Match> {
            if (text.isEmpty() || limit <= 0) return emptyList()
            val low = text.lowercase()
            val out = ArrayList<Match>()
            val seen = HashSet<String>()
            var i = 0
            while (i < low.length && out.size < limit) {
                var cur: Node? = root
                var best: Pair<String, Definition>? = null
                var bestLen = 0
                var j = i
                while (j < low.length) {
                    cur = cur?.next?.get(low[j]) ?: break
                    if (cur.ends.isNotEmpty()) { best = cur.ends[0]; bestLen = j - i + 1 }
                    j++
                }
                if (best != null && isWordEdge(low, i, i + bestLen)) {
                    if (seen.add(best.second.id)) out.add(Match(best.second, best.first, i))
                    i += bestLen
                } else {
                    i++
                }
            }
            return out
        }

        /** 英字の名称は単語の途中では当てない（executor を myexecutors に当てない）。日本語は区切りが無いので見ない。 */
        private fun isWordEdge(s: String, start: Int, end: Int): Boolean {
            fun ascii(c: Char) = c in 'a'..'z' || c in '0'..'9' || c == '_'
            val first = s[start]; val last = s[end - 1]
            if (ascii(first) && start > 0 && ascii(s[start - 1])) return false
            if (ascii(last) && end < s.length && ascii(s[end])) return false
            return true
        }
    }

    val matcher: Matcher by lazy { Matcher(BUILTIN.filter { it.certainty.direct }) }

    /** 添える文：見つかった定義の本文だけ。長さの上限を超えたら残りは入れない（文脈を増やしすぎない）。 */
    fun brief(text: String, limit: Int = 5, maxChars: Int = 600): String {
        val found = matcher.find(text, limit)
        if (found.isEmpty()) return ""
        val sb = StringBuilder("用語の定義（登録済み・確定）:\n")
        var added = 0
        for (m in found) {
            val line = "- ${m.definition.name}：${m.definition.body}\n"
            if (sb.length + line.length > maxChars) break
            sb.append(line)
            added++
        }
        return if (added == 0) "" else sb.toString()
    }

    /**
     * 作業ごとの対照群（4 件に 1 件は定義を添えない）。知識の対照群（id の hashCode で 4 件に 1 件）とは別の割り当てにして、
     * 定義の効果と知識の効果が混ざらないようにする（12/26 19:32 段階 3 子 2）。
     */
    fun isControl(taskId: String): Boolean = Math.floorMod(("def-" + taskId).hashCode(), 4) == 0

    /** 作業の題名と目的から添える文を作る。対照群は空。 */
    fun briefForTask(taskId: String, title: String, purpose: String?): String =
        if (isControl(taskId)) "" else brief(title + "\n" + purpose.orEmpty())
}
