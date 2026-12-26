package com.androidharness.app.agent

/**
 * 問いの振り分け（DETERMINISTIC_PLAN.md「振り分けの仕組み」・段階 4 の子 1）。
 * モデルを使わない規則で、上の段から順に試し、答えが出る段で止める。
 * 1 直接参照 → 2 計算 → 3 規則による導出 → 4 既存の道具 → 5 推論 → 6 追加の調べ。
 * ここでは振り分けるだけで、答えは作らない（作業にはまだ使わない）。
 */
object QuestionTriage {
    enum class Stage(val label: String) {
        DIRECT("直接参照"),
        CALC("計算"),
        DERIVE("規則による導出"),
        TOOL("既存の道具"),
        INFERENCE("推論"),
        RESEARCH("追加の調べ"),
    }

    data class Decision(
        val stage: Stage,
        val reason: String,
        val definitionIds: List<String> = emptyList(),
        val calcRule: String? = null,
        /** 計算の規則には当たったが足りなかった入力（計算に進まなかった理由）。 */
        val missingInputs: List<String> = emptyList(),
        /** 推論に過去の同じ症状を「候補」として添えるか（原因の問い）。 */
        val withCandidates: Boolean = false,
    )

    /** 計算で答える問いの型。問いに語が含まれ、入力が全て揃えば計算の段。 */
    data class CalcRule(val name: String, val cues: List<String>, val inputs: List<String>)

    val CALC_RULES: List<CalcRule> =
        Calc.formulas.values.map { CalcRule(it.name, listOf(it.name), it.inputs.keys.toList()) } + listOf(
            CalcRule("残り時間", listOf("あと何分", "あと何時間", "あと何日", "まで何分", "まで何時間", "まで何日"), listOf("終わりの時刻", "今の時刻")),
            CalcRule("日数の差", listOf("何日間", "何日たった", "何日経った"), listOf("始めの日", "終わりの日")),
            CalcRule("曜日", listOf("何曜日"), listOf("日付")),
        )

    private val DEFINITION_CUES = listOf("とは", "の意味", "の定義", "何を指す", "って何")
    /** 推移でたどってよい関係の語。「一緒に見た」「同時に見た」からは導かない。 */
    private val DERIVE_CUES = listOf("影響する", "影響を受ける", "呼び出", "依存", "参照している", "含まれる")
    private val DERIVE_SET_CUES = listOf("どれ", "どの", "一覧", "すべて", "全部")
    private val CO_OCCURRENCE = listOf("一緒に見た", "同時に見た", "一緒に開いた")
    private val TOOL_CUES = listOf("最後に", "直近の", "誤りの文", "の中身", "の内容", "の行数", "ファイル一覧", "コミット", "git の記録", "いつ変更")
    private val OPEN_CUES = listOf("原因", "なぜ", "どうする", "どうすれば", "設計", "べきか")
    private val CAUSE_CUES = listOf("原因", "なぜ")

    /**
     * @param known 問いに使える確定した入力（名前→値）。計算の段はこれが揃うときだけ選ぶ。
     * @param inferenceUndecided 推論でも決まらなかった問いなら true（追加の調べへ）。
     */
    fun triage(question: String, known: Map<String, String> = emptyMap(), inferenceUndecided: Boolean = false): Decision {
        val q = question.trim()
        if (inferenceUndecided) return Decision(Stage.RESEARCH, "推論でも決まらなかったので、調べる道筋を添えて調べる作業にする")
        val open = OPEN_CUES.any { q.contains(it) }

        // 1 直接参照：定義を問う形で、直結してよい確定度の登録がある
        if (!open && DEFINITION_CUES.any { q.contains(it) }) {
            val defs = Definitions.matcher.find(q).filter { it.definition.certainty.direct }
            if (defs.isNotEmpty()) {
                return Decision(Stage.DIRECT, "登録簿に定義がある：" + defs.joinToString("・") { it.definition.name },
                    definitionIds = defs.map { it.definition.id })
            }
        }

        // 2 計算：計算の型に当たり、入力が全て揃っている
        var missing: List<String> = emptyList()
        var missingRule: String? = null
        for (rule in CALC_RULES) {
            if (rule.cues.none { q.contains(it) }) continue
            val lack = rule.inputs.filter { known[it].isNullOrBlank() }
            if (lack.isEmpty()) return Decision(Stage.CALC, "計算の型「${rule.name}」に当たり、入力が揃っている", calcRule = rule.name)
            if (missingRule == null) { missingRule = rule.name; missing = lack }
        }

        // 3 規則による導出：推移でたどれる関係を、集合として問う
        if (!open && CO_OCCURRENCE.none { q.contains(it) } &&
            DERIVE_CUES.any { q.contains(it) } && DERIVE_SET_CUES.any { q.contains(it) }) {
            return Decision(Stage.DERIVE, "推移でたどれる関係の集合を問うている", calcRule = missingRule, missingInputs = missing)
        }

        // 4 既存の道具：記録・ファイルを 1 回引けば決まる
        if (!open && TOOL_CUES.any { q.contains(it) }) {
            return Decision(Stage.TOOL, "記録・ファイルを 1 回引けば決まる", calcRule = missingRule, missingInputs = missing)
        }

        // 5 推論：決まった正解が無い。原因の問いは過去の同じ症状を候補として添える
        val cause = CAUSE_CUES.any { q.contains(it) }
        val why = when {
            missingRule != null -> "計算の型「$missingRule」に当たるが入力が足りない（${missing.joinToString("・")}）"
            cause -> "原因の問い：過去の同じ症状は候補にとどめて添える"
            else -> "決まった正解が無い"
        }
        return Decision(Stage.INFERENCE, why, calcRule = missingRule, missingInputs = missing, withCandidates = cause)
    }
}
