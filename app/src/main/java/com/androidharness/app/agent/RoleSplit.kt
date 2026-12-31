package com.androidharness.app.agent

/**
 * 役割分け（12/31 利用者「何をするか考えるエージェントと、ただ指示通り実行して結果を返すだけのエージェントに分ける」）。
 *
 * 自動の作業のうち [inGroup] の組（約半分。送る履歴を縮める組とは別の分け方）で:
 * - 考える役（本体）には「一覧を書く（todo_write）」と「実行役に頼む（task）」だけを渡す。読む・書く・動かすは自分でしない。
 * - 実行役（task の子）には、その 1 項目だけを短い指示で渡し、道具の説明は送らず、結果は 1〜2 行で返させる。
 * 考える役の履歴には各項目の結果 1〜2 行だけが残る（式の n·H と r·n² を小さくする）。
 *
 * 実行役が書き換えの道具を使えるのは、利用者が「サブエージェントの操作道具」を有効にしているときだけ（許可を勝手に広げない）。
 * 無効のときはこの組でも分けずに今まで通り動かし、roleSplitBlockedSetting を数える。
 * 比べ方：Evaluation の firstPassRoleSplit / tokensPerOkRoleSplit（組の外と同じ時期で比べる）。
 */
object RoleSplit {
    @Volatile var enabled = true
    val PLANNER_TOOLS = setOf("task", "todo_write")

    fun inGroup(taskId: String): Boolean = (taskId.hashCode() ushr 5) and 1 == 1

    const val PLANNER_NOTE = "\n\n## Role: planner\n" +
        "You only decide what to do. You cannot read, edit or run anything yourself.\n" +
        "1. Write the step list with todo_write.\n" +
        "2. For each step call task once. prompt = one line: action, target file or command, done condition. Steps that do not depend on each other go in one message.\n" +
        "3. Use each step's result to pick the next step. On failure, add one step that fixes the cause.\n" +
        "4. When all steps are done, reply with a short summary.\n"

    const val EXECUTOR_SYSTEM = "You are an executor. Do exactly the one step you are given with your tools. " +
        "Then reply in at most two lines: what changed and the result (paths, exit codes, the key error line). No plans, no explanations."
}
