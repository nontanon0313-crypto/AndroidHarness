package com.androidharness.app.automation

import android.content.Context
import com.androidharness.app.data.db.HarnessDao
import com.androidharness.app.data.db.WorkTaskEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 作業タスクの受け取り口（自動ループ）。リポジトリの main にある docs/autonomy/tasks/<名前>.json を読み、
 * まだ登録されていないタスクだけを登録する。登録済みのタスクは一切変更しない。
 *
 * 利用者がチャットに登録用の文を貼らなくても、Claude が main に置いたタスクをハーネスが自分で拾う。
 * デバッグ版で GitHub が連携されているときだけ動く。CiUpdateWorker（15 分ごと）と起動時に呼ぶ。
 *
 * 形式: {"id":"…","title":"…","purpose":"…","completionCondition":"…","verification":{"checks":[…]},
 *        "parentId":"…"（省略可）,"phase":9（省略可）,"dependsOn":"…"（省略可）,
 *        "kind":"GOAL_MID"（省略可。GOAL_MID／TASK／LEARNING／IMPROVEMENT。書けば出どころ CLAUDE の種類として残す）}
 * 中期目標（GOAL_MID）は phase を持たない子の入れ物として登録する（作業探しの中期目標と同じ扱い。12/29 仮想世界の段階 1）。
 */
class TaskInbox(
    client: OkHttpClient,
    private val token: suspend () -> String?,
    private val context: Context,
    private val dao: HarnessDao,
    /** この版にその道具があるか。タスクの "requiresTools" を満たさない版では登録しない（古い版で失敗させない）。 */
    private val hasTool: (String) -> Boolean = { true },
) {
    private val http = client.newBuilder().callTimeout(60, TimeUnit.SECONDS).build()

    /** 登録したタスクの id の一覧を返す（何もしなければ空）。 */
    suspend fun sync(): List<String> = withContext(Dispatchers.IO) {
        if (!context.packageName.endsWith(".debug")) return@withContext emptyList()
        val auth = runCatching { token()?.takeIf { it.isNotBlank() } }.getOrNull() ?: return@withContext emptyList()
        val listing = get(auth, "/repos/$REPO/contents/$DIR?ref=main", raw = false) ?: return@withContext emptyList()
        val files = runCatching { Json.parseToJsonElement(listing).jsonArray.map { it.jsonObject } }.getOrNull().orEmpty()
            .filter { (it["name"]?.jsonPrimitive?.contentOrNull ?: "").endsWith(".json") }
        val added = mutableListOf<String>()
        val seen = mutableListOf<String>()
        for (f in files) {
            val path = f["path"]?.jsonPrimitive?.contentOrNull ?: continue
            val text = get(auth, "/repos/$REPO/contents/$path?ref=main", raw = true) ?: continue
            val obj = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: continue
            val required = runCatching { (obj["requiresTools"] as? kotlinx.serialization.json.JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull } }.getOrNull().orEmpty()
            if (required.any { !hasTool(it) && it !in CAPABILITIES }) continue
            val task = toEntity(obj) ?: continue
            seen += task.id
            if (dao.getWorkTask(task.id) != null) continue
            if (task.parentId != null && dao.getWorkTask(task.parentId) == null) continue
            if (dao.insertWorkTaskIfAbsent(task) >= 0) {
                added += task.id
                seedKnowledge(obj)
                kindOf(obj)?.let { k ->
                    fun num(n: String, d: Double) = obj[n]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.coerceIn(0.0, 1.0) ?: d
                    runCatching { dao.upsertTaskMeta(com.androidharness.app.data.db.TaskMetaEntity(task.id, k, "CLAUDE",
                        num("value", 0.8), num("urgency", 0.5), num("cost", 0.5), num("risk", 0.2), null, task.createdAt)) }
                }
            }
        }
        // 結果の書き戻し（ResultsReporter）で、受け取り口から来たタスクだけを報告するために覚えておく。
        if (seen.isNotEmpty()) context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(KEY_IDS, seen.toSet() + context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet(KEY_IDS, emptySet()).orEmpty().filter { it.startsWith("review-pr-") || it.startsWith("fix-pr-") || it.startsWith("goal-") }).apply()
        // 新しいタスクを登録したら、15 分を待たずに再開の判定を動かす。
        if (added.isNotEmpty()) ResumptionWorker.scheduleNow(context)
        added
    }

    /**
     * 次世代 C の試験用：タスクと一緒に置いた知識（"seedKnowledge": [{id,type,text,conditions}]）を入れる。
     * main に置けるのは Claude だけなので、出どころは SEEDED として区別する（効果測定で RETIRED になるかを試す）。
     */
    private suspend fun seedKnowledge(o: JsonObject) {
        val arr = o["seedKnowledge"] as? kotlinx.serialization.json.JsonArray ?: return
        val now = System.currentTimeMillis()
        for (el in arr) {
            val k = el as? JsonObject ?: continue
            fun s(n: String) = k[n]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            val id = s("id")?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{3,64}")) } ?: continue
            val type = s("type")?.takeIf { it in Learner.TYPES } ?: continue
            val text = s("text")?.take(200) ?: continue
            val cond = s("conditions")?.take(120) ?: continue
            if (dao.knowledge(id) != null) continue
            dao.upsertKnowledge(com.androidharness.app.data.db.KnowledgeEntity(id, type, text, cond, "", "SEEDED", 0.6, 0, 0, null,
                "ACTIVE", now, now, certainty = "HEURISTIC"))
        }
    }

    private fun toEntity(o: JsonObject): WorkTaskEntity? {
        fun s(k: String) = o[k]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val id = s("id")?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{3,64}")) } ?: return null
        val title = s("title") ?: return null
        val now = System.currentTimeMillis()
        return WorkTaskEntity(
            id = id,
            parentId = s("parentId") ?: DEFAULT_PARENT,
            phase = if (kindOf(o) == "GOAL_MID") null else o["phase"]?.jsonPrimitive?.intOrNull,
            title = title,
            purpose = s("purpose"),
            completionCondition = s("completionCondition"),
            // "planApproval": true（計画の承認を求める）は、確認の定義に入れて最上位のタスクに持たせる。
            verificationMethod = (o["verification"] as? JsonObject)?.let { v ->
                if (o["planApproval"]?.jsonPrimitive?.contentOrNull == "true")
                    JsonObject(v + ("planApproval" to kotlinx.serialization.json.JsonPrimitive(true))) else v
            }?.toString(),
            progressState = "未着手",
            dependsOn = s("dependsOn"),
            createdAt = now,
            updatedAt = now,
        )
    }

    /** タスクの "kind"（決まった種類だけ。それ以外は無視）。 */
    private fun kindOf(o: JsonObject): String? =
        o["kind"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it in KINDS }

    private fun get(auth: String, path: String, raw: Boolean): String? = runCatching {
        http.newCall(Request.Builder().url(API + path)
            .header("Accept", if (raw) "application/vnd.github.raw" else "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("Authorization", "Bearer $auth").get().build()).execute().use { r ->
            if (r.isSuccessful) r.body?.string() else null
        }
    }.getOrNull()

    companion object {
        const val REPO = "nontanon0313-crypto/AndroidHarness"
        const val PREFS = "task_inbox"
        /**
         * 道具の名前では表せない、この版でできること。タスクの "requiresTools" に書ける。
         * verify-copies-git：確認用アプリへの写しに .git も含める（12/14）。
         * self-copy-restore：自分の直しの道具が壊れた self/ の写しを元の版の zip から取り直す（12/30 段階 2-1b-4）。
         */
        val CAPABILITIES = setOf("verify-copies-git", "report-children", "per-task-workspace", "plan-approval",
            "auto-review", "research", "dashboard", "supervision", "report-models", "experience", "learning", "learning-v2", "learning-v3", "learning-v4", "learning-v5", "memory-m2", "memory-m2b", "memory-m5", "inbox-kind", "self-copy-restore")
        const val KEY_IDS = "ids"
        /** 受け取り口で書ける種類（長期目標は利用者が決めるので書けない）。 */
        val KINDS = setOf("GOAL_MID", "TASK", "LEARNING", "IMPROVEMENT")
        const val DIR = "docs/autonomy/tasks"
        private const val API = "https://api.github.com"
        /** 親を書かなければマスタープランの下に置く。 */
        const val DEFAULT_PARENT = "24ede8920430421295c2f6d20fde6c40"
    }
}
