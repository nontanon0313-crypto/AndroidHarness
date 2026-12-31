package com.androidharness.app.agent

/**
 * 役割分け（12/31 利用者「何をするか考えるエージェントと、ただ指示通り実行して結果を返すだけのエージェントに分ける」）。
 *
 * 自動の作業のうち [inGroup] の組（ExecArm の 3 分の 1。送る履歴を縮める組とは別の分け方）で:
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

    fun inGroup(taskId: String): Boolean = ExecArm.of(taskId) == ExecArm.SPLIT

    const val PLANNER_NOTE = "\n\n## Role: planner\n" +
        "You only decide what to do. You cannot read, edit or run anything yourself.\n" +
        "1. Write the step list with todo_write.\n" +
        "2. For each step call task once. prompt = one line: action, target file or command, done condition. Steps that do not depend on each other go in one message.\n" +
        "3. Use each step's result to pick the next step. On failure, add one step that fixes the cause.\n" +
        "4. When all steps are done, reply with a short summary.\n"

    const val EXECUTOR_SYSTEM = "You are an executor. Do exactly the one step you are given with your tools. " +
        "Then reply in at most two lines: what changed and the result (paths, exit codes, the key error line). No plans, no explanations."
}

/**
 * どこまで分けるかの比べ（12/31 利用者「賢いモデルほど一人で作業させた方が効率が上がる傾向がある。…どこまで細かくエージェントを分けるか検証しつつ進めよう」）。
 * 自動の作業を 3 つに分け、同じ時期で比べる（Evaluation の execArm*）。
 * - 0 従来：モデルが 1 手ずつ考えて実行する
 * - 1 実行フロー：1 人のモデルが手順をまとめて run_steps で渡し、ハーネスがモデルを呼ばずに実行する（RunSteps）
 * - 2 役割分け：考える役と、AI の実行役に分ける（RoleSplit。設定が無効なら従来と同じ動き）
 */
object ExecArm {
    const val PLAIN = 0
    const val FLOW = 1
    const val SPLIT = 2
    fun of(taskId: String): Int = Math.floorMod(taskId.hashCode() ushr 7, 3)
}
