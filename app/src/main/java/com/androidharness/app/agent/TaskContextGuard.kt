package com.androidharness.app.agent

import com.androidharness.app.data.db.WorkTaskEntity

/**
 * 自動実行タスクの「忘れ」と「資料を読まずに作業を始める」をプログラムで防ぐ（T3-3 / B-6 / B-7）。
 *
 * - [contextBlock]: 現在のタスクの目的・完了判定・必読資料をシステムプロンプトに毎回載せる。
 *   会話が長くなって要約されても、システムプロンプトは Run の全リクエストに付くため失われない。
 * - [blockReason]: 必読資料を読む前の、読み取り以外のツール実行を拒否する。
 */
object TaskContextGuard {
    const val READ_TOOL = "read_file"

    /** パスの表記ゆれ（先頭の ./、区切り文字、前後の空白）をそろえる。 */
    fun normalize(path: String): String =
        path.trim().replace('\\', '/').removePrefix("./").trimStart('/')

    /** まだ読んでいない必読資料。 */
    fun missingReads(required: List<String>, done: Set<String>): List<String> {
        val doneNorm = done.map(::normalize).toSet()
        return required.map(::normalize).filter { it.isNotEmpty() && it !in doneNorm }.distinct()
    }

    /**
     * ツール実行を拒否する理由。実行してよい場合は null。
     * 読み取り専用のツールはいつでも実行できる（資料を読むために必要）。
     */
    fun blockReason(toolName: String, toolIsReadOnly: Boolean, required: List<String>, done: Set<String>): String? {
        if (toolIsReadOnly) return null
        val missing = missingReads(required, done)
        if (missing.isEmpty()) return null
        return "実行ブロック: このタスクでは、作業を始める前に次の資料を読む必要があります（$toolName は読み終わるまで実行できません）。\n" +
            missing.joinToString("\n") { "- $it" } +
            "\n次: $READ_TOOL で上の資料をすべて読んでから、作業を始めてください。"
    }

    /** read_file の成功で読んだことにするパス。必読資料に含まれるものだけを返す。 */
    fun readPathIfRequired(toolName: String, ok: Boolean, path: String?, required: List<String>): String? {
        if (toolName != READ_TOOL || !ok || path.isNullOrBlank()) return null
        val n = normalize(path)
        return n.takeIf { it in required.map(::normalize) }
    }

    /** システムプロンプトに載せる現在のタスクの情報。 */
    fun contextBlock(
        task: WorkTaskEntity,
        spec: TaskVerificationSpec?,
        children: List<WorkTaskEntity> = emptyList(),
        /** 過去の失敗（他のタスクを含む）。同じ失敗を繰り返さないために載せる（T4-2）。 */
        lessons: List<String> = emptyList(),
        /** 基本ルール（題名: 内容）。会話が長くなっても忘れないよう毎回載せる（B-6）。 */
        rules: List<String> = emptyList(),
        /** 次世代 C：過去の経験から学んだ知識（作業の種類が合うもの）。 */
        knowledge: List<String> = emptyList(),
    ): String = buildString {
        append("\n\n# 現在のタスク（プログラムが管理・この内容が会話の内容より優先）\n")
        append("- タスク: ").append(task.title).append('\n')
        task.purpose?.let { append("- 目的: ").append(it).append('\n') }
        task.completionCondition?.let { append("- 完了条件: ").append(it).append('\n') }
        if (spec != null) {
            append("- 完了の判定（作業終了後にプログラムが確認。合格しなければ完了にならない）:\n")
            append(CompletionVerifier.describe(spec).prependIndent("  ")).append('\n')
            if (spec.requiredReads.isNotEmpty()) {
                append("- 必読資料（読むまで読み取り以外のツールは拒否される）: ")
                    .append(spec.requiredReads.joinToString(", ")).append('\n')
            }
        }
        task.interruptionReason?.let { append("- 前回の結果: ").append(it).append('\n') }
        if (children.isNotEmpty()) {
            append("- 子タスク（このタスクを分けたもの）:\n")
            children.forEach { c ->
                append("  - ").append(c.title).append("（").append(c.progressState).append("）")
                c.interruptionReason?.takeIf { c.progressState != "完了" }?.let { append(": ").append(it.take(200)) }
                append('\n')
            }
            append("- 子タスクが失敗している場合は、原因を確認し、このタスクの中で直すか、条件を変えた子タスクを plan_subtasks で追加する。\n")
            append("- 子タスクが「却下」の場合は、利用者がその計画を認めなかった。別の分け方の計画を plan_subtasks で出し直す。\n")
        } else {
            append("- 1 回の作業で終わらない大きさなら、plan_subtasks で検証仕様つきの子タスクに分けてから作業を終える。\n")
        }
        append("- このタスクと無関係な作業はしない。完了条件を満たしたら作業を終える。\n")
        // 12/19 実測：解決できないまま「完了済みとしてマークして進めます」と利用者に選ばせようとした。完了はアプリの確認だけが決める。
        append("- 完了かどうかはアプリが確認の方法で判定する。確認に通らないまま「完了にする」と言ったり、利用者に完了扱いを選ばせたりしない。" +
            "行き詰まったら、試したこと・出力・推定した原因を書いて作業を終える（中断として残り、後で別の方法で再開される）。\n")
        if (rules.isNotEmpty()) {
            append("\n# 基本ルール（常に守る）\n")
            rules.forEach { append("- ").append(it).append('\n') }
        }
        if (knowledge.isNotEmpty()) {
            append("\n# 過去の経験から学んだこと（参考。効いたかどうかは結果で測られる。合わない場合は理由を示して従わなくてよい）\n")
            knowledge.forEach { append("- ").append(it.take(LESSON_MAX_CHARS)).append('\n') }
        }
        if (lessons.isNotEmpty()) {
            append("\n# 過去の失敗（同じ失敗を繰り返さない。同じ方法を取る場合は、条件を変えた根拠を示す）\n")
            lessons.forEach { append("- ").append(it.take(LESSON_MAX_CHARS)).append('\n') }
        }
    }

    /** 1 件の失敗をプロンプトに載せる最大文字数（長いログでコンテキストを埋めない）。 */
    const val LESSON_MAX_CHARS = 200
}
