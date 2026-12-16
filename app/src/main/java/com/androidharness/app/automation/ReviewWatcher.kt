package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.data.db.HarnessDao
import com.androidharness.app.data.db.WorkTaskEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 自動レビュー（12/15 利用者が導入を決定）。
 *
 * AI が作ったプルリクエスト（ai/ で始まる枝から）を 15 分ごとに探し、まだレビューのタスクがないものに
 * 「レビュー」の作業タスクを作る。レビューは作った時とは別の新しいチャットで行い、
 * 差分を読んで「判定: 承認 / 要修正」と指摘をプルリクエストにコメントする。取り込み（マージ）はしない。
 */
class ReviewWatcher(
    client: OkHttpClient,
    private val token: suspend () -> String?,
    private val context: Context,
    private val dao: HarnessDao,
) {
    private val http = client.newBuilder().callTimeout(60, TimeUnit.SECONDS).build()

    suspend fun scan(): List<String> = withContext(Dispatchers.IO) {
        if (!context.packageName.endsWith(".debug")) return@withContext emptyList()
        val auth = runCatching { token()?.takeIf { it.isNotBlank() } }.getOrNull() ?: return@withContext emptyList()
        val text = runCatching {
            http.newCall(Request.Builder().url("https://api.github.com/repos/$REPO/pulls?state=open&per_page=30")
                .header("Accept", "application/vnd.github+json").header("Authorization", "Bearer $auth").get().build())
                .execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
        }.getOrNull() ?: return@withContext emptyList()
        val added = mutableListOf<String>()
        for (pr in runCatching { Json.parseToJsonElement(text).jsonArray.map { it.jsonObject } }.getOrDefault(emptyList())) {
            val number = pr["number"]?.jsonPrimitive?.intOrNull ?: continue
            val head = pr["head"]?.jsonObject?.get("ref")?.jsonPrimitive?.contentOrNull.orEmpty()
            val sha = pr["head"]?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull.orEmpty().take(7)
            if (!head.startsWith("ai/") || sha.isEmpty()) continue
            // 新しいコミットが送られたら（直した後など）、その版をもう一度レビューする。
            val id = reviewId(number, sha)
            if (dao.getWorkTask(id) != null) continue
            if (dao.getWorkTask(TaskInbox.DEFAULT_PARENT) == null) continue
            val title = pr["title"]?.jsonPrimitive?.contentOrNull.orEmpty().take(80)
            val base = pr["base"]?.jsonObject?.get("ref")?.jsonPrimitive?.contentOrNull.orEmpty()
            val now = System.currentTimeMillis()
            val task = WorkTaskEntity(
                id = id,
                parentId = TaskInbox.DEFAULT_PARENT,
                phase = 9,
                title = "レビュー: PR #$number $title",
                purpose = "プルリクエスト #$number（$head → $base、「$title」）をレビューする。取り込み（マージ）はしない。\n" +
                    "1) github_api で GET /repos/$REPO/pulls/$number と GET /repos/$REPO/pulls/$number/files を取得し、目的と差分を読む。\n" +
                    "2) 正しさ・抜け・危険な変更（秘密の情報・破壊的な操作）・試験の有無と十分さを確かめる。\n" +
                    "3) ワークスペースの review.md に、1 行目「判定: 承認」または「判定: 要修正」、続けて指摘を箇条書きで書く（なければ「指摘なし」）。\n" +
                    "4) github_api で POST /repos/$REPO/issues/$number/comments に、body として review.md の内容を送る。",
                completionCondition = "review.md に判定と指摘があり、プルリクエストにコメントされていること",
                verificationMethod = """{"checks":[{"type":"file_contains","path":"review.md","text":"判定:"}]}""",
                progressState = "未着手",
                dependsOn = null,
                createdAt = now,
                updatedAt = now,
            )
            if (dao.insertWorkTaskIfAbsent(task) >= 0) added += id
        }
        if (added.isNotEmpty()) {
            // 結果の書き戻しで追えるように、受け取り口のタスクとして扱う。
            val prefs = context.getSharedPreferences(TaskInbox.PREFS, Context.MODE_PRIVATE)
            prefs.edit().putStringSet(TaskInbox.KEY_IDS, prefs.getStringSet(TaskInbox.KEY_IDS, emptySet()).orEmpty() + added).apply()
            ResumptionWorker.scheduleNow(context)
        }
        added
    }

    companion object {
        const val REPO = TaskInbox.REPO
        fun reviewId(number: Int, sha: String) = "review-pr-$number-$sha"
    }
}
