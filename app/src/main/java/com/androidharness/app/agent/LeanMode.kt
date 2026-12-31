package com.androidharness.app.agent

import android.content.Context

/**
 * 軽量モード（12/15 利用者の決定：無料枠のモデルも使えるようにする）。
 *
 * 通常は毎回約 2 万 7 千トークン（説明文と約 90 個の道具の説明）を送るため、Groq の無料枠（1 分 7 千トークン）などでは
 * 1 回目から上限を超えていた（実測）。軽量モードのモデルには、作業に要る道具だけと短い説明文を送る。
 * どのモデルを軽量モードにするかは、モデルの自動選択（ModelScout）が決めて保存する。
 */
object LeanMode {
    @Volatile var appContext: Context? = null

    /** 作業に要る道具だけ（タスクの実行・隔離作業場所・Git・調べもの）。 */
    val CORE_TOOLS = setOf(
        "read_file", "write_file", "edit_file", "multi_edit", "apply_patch", "list_dir", "grep", "search_files",
        "create_dir", "delete_file", "move_file", "file_info",
        "shell", "pkg_install",
        "web_search", "web_fetch",
        "ask_user", "todo_write", "plan_subtasks", "request_user_decision", "resume_work_task",
        "isolated_git_clone", "isolated_git_push",
        "git_status", "git_diff", "git_log", "git_commit", "git_push", "git_pull", "git_branch", "git_checkout",
        "github_api", "github_create_pull_request", "ci_build_result",
        "research_collect", "make_dashboard",
        // 12/24 定期点検：shell の出力が 8000 文字を超えると頭と尻だけを渡し「read_tool_output で絞って読む」と案内するが、
        // 軽量モード（作業のモデルのほぼ全部）にはこの道具を渡しておらず、絞った 13 回で 1 回も使えなかった。
        "read_tool_output",
        // 12/31 定期点検：計算の道具（CalcTool）を 06:10 に追加の道具で渡したが、軽量モードには渡しておらず、
        // 入って 4 時間で calcTool 0 回・python での計算は増え続けた（shellCalc 517 回）。説明は短いので軽量モードにも渡す。
        "calc",
    )

    private const val PREFS = "lean_mode"
    private const val KEY = "models"

    fun key(providerId: String, model: String) = "$providerId|$model"

    fun isLean(providerId: String, model: String): Boolean = runCatching {
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.getStringSet(KEY, emptySet())?.contains(key(providerId, model))
    }.getOrNull() == true

    fun setLean(context: Context, keys: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(KEY, keys).apply()
    }

    /** 作業タスク・コードの会話向けの短い説明文。タスクの文脈（目的・完了条件・規則）はこの後ろに付く。 */
    const val WORK_PROMPT = """You are AndroidHarness, an autonomous coding agent working on the user's Android phone.
Work only through the tools. Read before you edit; keep changes small and verify them (run the code or tests with the shell tool when available).
Paths are relative to the workspace. Do not claim success without evidence from a tool result.
If something blocks you that you cannot solve, call request_user_decision (in a work task) or ask_user (in a chat) with the exact error.
Answer the user in Japanese."""

    /** 普通の会話向けの短い説明文。 */
    const val CHAT_PROMPT = """You are AndroidHarness, a helpful assistant on the user's Android phone.
Answer clearly and concisely in Japanese. Use the tools only when they are needed (for example web_search for current facts)."""
}
