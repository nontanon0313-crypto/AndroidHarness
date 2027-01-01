package com.androidharness.app.agent

import java.util.concurrent.ConcurrentHashMap

/**
 * 長時間ジョブ（GitHub Actions 等）のステータスを短間隔で連打しないためのゲート。
 *
 * 障害:
 * - モデルが `gh run view` / `gh run list` を数十秒〜数分おきに繰り返し、
 *   毎回同じ「まだ実行中」報告を出してトークンを消費し、レート制限に達する。
 *
 * 対策:
 * - ステータスポールと判定したコマンドについて、同一セッション・同一対象への
 *   再実行を [MIN_INTERVAL_MS] 未満では拒否する。
 * - 拒否時は「待て」「github_workflow_wait を使え」と明示する。
 * - モデルがメッセージを繰り返す余地を実行時に潰す。
 */
object StatusPollGate {

    /** 同一対象への最小ポーリング間隔（5分）。 */
    const val MIN_INTERVAL_MS = 5 * 60 * 1000L

    data class Decision(
        val allowed: Boolean,
        val reason: String? = null,
        /** 次に許可されるまでの残り秒。拒否時のみ。 */
        val retryAfterSeconds: Long = 0,
    )

    private data class Entry(
        val atMs: Long,
        val stillRunning: Boolean,
    )

    private val last = ConcurrentHashMap<String, Entry>()

    /**
     * shell コマンドがワークフロー／長時間ジョブのステータス確認かどうか。
     */
    fun isStatusPollCommand(command: String): Boolean {
        val c = command.lowercase()
        return c.contains("gh run view") ||
            c.contains("gh run list") ||
            c.contains("gh run watch") ||
            c.contains("get_workflow_status") ||
            c.contains("list_workflow_runs") ||
            (c.contains("build_guard") && (c.contains("status") || c.contains("workflow"))) ||
            (c.contains("workflow") && (c.contains("status") || c.contains("conclusion"))) ||
            (c.contains("actions/") && c.contains("/runs"))
    }

    /**
     * コマンドからポーリング対象キーを粗く取る（run id や workflow 名など）。
     */
    fun pollKey(sessionId: String?, command: String): String {
        val runId = Regex("""\b(\d{6,})\b""").find(command)?.groupValues?.getOrNull(1)
        val normalized = command.trim().replace(Regex("\\s+"), " ").take(200)
        return listOfNotNull(sessionId, runId, normalized).joinToString("|")
    }

    fun check(sessionId: String?, command: String, nowMs: Long = System.currentTimeMillis()): Decision {
        if (!isStatusPollCommand(command)) return Decision(allowed = true)
        val key = pollKey(sessionId, command)
        val prev = last[key] ?: return Decision(allowed = true)
        // 前回が「完了」なら間隔制限はかけない（再確認は許可）
        if (!prev.stillRunning) return Decision(allowed = true)
        val elapsed = nowMs - prev.atMs
        if (elapsed >= MIN_INTERVAL_MS) return Decision(allowed = true)
        val remainSec = ((MIN_INTERVAL_MS - elapsed + 999) / 1000).coerceAtLeast(1)
        return Decision(
            allowed = false,
            retryAfterSeconds = remainSec,
            reason = buildString {
                append("ステータス確認の連打は禁止です。前回の確認からまだ ")
                append(remainSec)
                append(" 秒しか経っていません（最小間隔 ")
                append(MIN_INTERVAL_MS / 1000)
                append(" 秒）。\n")
                append("長時間の GitHub Actions / CI を待つ場合は、短い `gh run view` の繰り返しではなく ")
                append("`github_workflow_wait` ツールを1回だけ呼んでください。")
                append("ツールが内部で待機し、完了時にだけ結果を返します。\n")
                append("進捗メッセージを繰り返し出力しないでください。完了まで静かに待つか、")
                append("ユーザーに「CI実行中・完了後に再開する」と一度だけ伝えてください。")
            },
        )
    }

    /**
     * ステータス確認を実行したあと、結果が「まだ実行中」なら記録する。
     * 完了なら stillRunning=false で記録し、次回の即時確認を許可する。
     */
    fun record(sessionId: String?, command: String, output: String, nowMs: Long = System.currentTimeMillis()) {
        if (!isStatusPollCommand(command)) return
        val key = pollKey(sessionId, command)
        val still = isStillRunningOutput(output)
        last[key] = Entry(nowMs, still)
    }

    fun isStillRunningOutput(output: String): Boolean {
        val o = output.lowercase()
        if (o.contains("\"status\":\"completed\"") || o.contains("status=completed") ||
            o.contains("conclusion\":\"success\"") || o.contains("conclusion=success") ||
            o.contains("conclusion\":\"failure\"") || o.contains("conclusion=failure")
        ) {
            // completed が明示されていれば実行中ではない
            if (o.contains("completed")) return false
        }
        return o.contains("in_progress") ||
            o.contains("queued") ||
            o.contains("pending") ||
            o.contains("waiting") ||
            o.contains("requested") ||
            o.contains("status\":\"in_progress\"") ||
            o.contains("running")
    }

    /** テスト用 */
    fun clear() {
        last.clear()
    }
}
