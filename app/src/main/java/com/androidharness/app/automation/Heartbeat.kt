// 役割：書き戻し（latest.json）とは別の軽い生存通知を harness-results の results/heartbeat.json に 5 分ごとに置く。
// 書き戻しの成否・作成中か・送れなかった間の出来事（状態の変わり目）も載せ、監視側（scripts/device_state.py）が
// 「端末の停止」「通信の障害」「書き戻しだけの異常」「生存通知だけの異常」を証拠で分けられるようにする。モデルは使わない。
package com.androidharness.app.automation

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager
import android.os.SystemClock
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * 01/02 利用者「どっちも動いてるけど」「足りないらしいよ」：書き戻しが 16:48〜19:06 に届かなかったとき、
 * 書き戻しの古さだけでは端末の停止と送信の失敗を分けられず、端末の停止と誤って知らせた。
 *
 * 独立させるところ：書き戻しの作成の排他（reportLock）・書き戻しの通信の設定（上限 60/240 秒）とは別の
 * 自分の通信（接続 15 秒・全体 30 秒）と自分の繰り返し（アプリの動いている間の 5 分ごと）で送る。
 * 繰り返しが 12 分以上動いていないときは、定期の回（CiUpdateWorker・15 分）が代わりに送る（繰り返しの止まりも記録）。
 * 中身は 2KB ほど。同じ版の作業者の状態の文（作業の題名を含みうる）は公開の場所なので載せない。
 */
object Heartbeat {
    const val PATH = "results/heartbeat.json"
    const val INTERVAL_MS = 5 * 60_000L
    private const val LOOP_LATE_MS = 12 * 60_000L
    private const val PREFS = "heartbeat"
    private const val KEEP_TRANSITIONS = 24

    @Volatile private var started = false
    @Volatile private var loopAt = 0L
    @Volatile private var processStartAt = 0L
    @Volatile private var http: OkHttpClient? = null
    @Volatile private var token: (suspend () -> String?)? = null
    @Volatile private var cachedSha: String? = null
    private val sendLock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** アプリの起動時に 1 回呼ぶ。2 回目以降は何もしない。 */
    fun start(context: Context, client: OkHttpClient, tokenProvider: suspend () -> String?) {
        if (started || !context.packageName.endsWith(".debug")) return
        started = true
        val app = context.applicationContext
        processStartAt = System.currentTimeMillis()
        http = client.newBuilder().connectTimeout(15, TimeUnit.SECONDS).callTimeout(30, TimeUnit.SECONDS).build()
        token = tokenProvider
        val p = prefs(app)
        val lastPid = p.getInt("pid", 0)
        val bootAt = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        val lastBoot = p.getLong("bootAt", 0L)
        // 端末の再起動は起動時刻が 1 分より大きく変わったとき（時計の微調整で数秒ずれるため）。
        if (lastBoot > 0L && kotlin.math.abs(bootAt - lastBoot) > 60_000L) transition(app, "端末が再起動した（前の起動 ${fmt(lastBoot)}）")
        else if (lastPid != 0 && lastPid != android.os.Process.myPid()) transition(app, "アプリが起動し直した（前の動いていた最後 ${fmt(p.getLong("aliveAt", 0L))}）")
        p.edit().putInt("pid", android.os.Process.myPid()).putLong("bootAt", bootAt).apply()
        scope.launch {
            while (isActive) {
                loopAt = System.currentTimeMillis()
                runCatching { beat(app, "繰り返し") }
                delay(INTERVAL_MS)
            }
        }
    }

    /** 定期の回（CiUpdateWorker）から呼ぶ。繰り返しが 12 分以上動いていなければ代わりに送る。 */
    suspend fun beatIfLoopLate(context: Context) {
        if (!started) return
        val late = System.currentTimeMillis() - loopAt
        if (late < LOOP_LATE_MS) return
        transition(context.applicationContext, "生存通知の繰り返しが ${late / 60_000} 分動いていない（定期の回から送った）")
        beat(context.applicationContext, "定期の回")
    }

    /** 書き戻しを作り始めた（ResultsReporter から）。 */
    fun noteReportStart(context: Context) {
        prefs(context).edit().putLong("rep_startAt", System.currentTimeMillis()).apply()
    }

    /** 書き戻しの試みの終わり（ResultsReporter から）。ok＝書いた・同じ内容、false＝失敗・取り消し。 */
    fun noteReport(context: Context, ok: Boolean, wrote: Boolean, failClass: String?, failText: String?) {
        val p = prefs(context)
        val now = System.currentTimeMillis()
        val fails = p.getInt("rep_fails", 0)
        val e = p.edit().putLong("rep_attemptAt", now).putLong("rep_endAt", now)
        if (ok) {
            if (wrote) e.putLong("rep_okAt", now)
            if (fails > 0) transition(context, "書き戻しが戻った（続けて失敗 $fails 回・最初 ${fmt(p.getLong("rep_firstFailAt", 0L))}［${p.getString("rep_failClass", "").orEmpty()}］）")
            e.putInt("rep_fails", 0)
        } else {
            val cls = failClass ?: NetFailure.UNKNOWN
            if (fails == 0) { e.putLong("rep_firstFailAt", now); transition(context, "書き戻しが失敗し始めた［$cls］") }
            else if (cls != p.getString("rep_failClass", null)) transition(context, "書き戻しの失敗の種類が変わった［${p.getString("rep_failClass", "")}→$cls］")
            e.putInt("rep_fails", fails + 1).putLong("rep_failAt", now).putString("rep_failClass", cls)
                .putString("rep_failText", failText.orEmpty().take(120))
        }
        e.apply()
    }

    private suspend fun beat(context: Context, via: String) = withContext(Dispatchers.IO) {
        if (!sendLock.tryLock()) return@withContext
        try { send(context, via) } finally { sendLock.unlock() }
    }

    private suspend fun send(context: Context, via: String) {
        val client = http ?: return
        val auth = runCatching { token?.invoke()?.takeIf { it.isNotBlank() } }.getOrNull() ?: return
        val p = prefs(context)
        val now = System.currentTimeMillis()
        val seq = p.getLong("seq", 0L) + 1
        p.edit().putLong("seq", seq).putLong("aliveAt", now).apply()
        val text = build(context, seq, via, now).toString()
        var (ok, cls, raw) = upload(client, auth, text, seq)
        if (!ok && cls == NetFailure.CONFLICT) {
            cachedSha = null
            val r = upload(client, auth, text, seq); ok = r.first; cls = r.second; raw = r.third
        }
        val fails = p.getInt("hb_fails", 0)
        val e = p.edit()
        if (ok) {
            if (fails > 0) transition(context, "生存通知が戻った（送れなかった $fails 回・最初 ${fmt(p.getLong("hb_firstFailAt", 0L))}［${p.getString("hb_failClass", "").orEmpty()}］）")
            e.putInt("hb_fails", 0).putLong("hb_okAt", now)
        } else {
            if (fails == 0) { e.putLong("hb_firstFailAt", now); transition(context, "生存通知が送れなくなった［$cls］${raw.take(60)}") }
            e.putInt("hb_fails", fails + 1).putLong("hb_failAt", now).putString("hb_failClass", cls)
        }
        e.apply()
    }

    /** 置けたか・失敗の種類・失敗の元の文。 */
    private fun upload(client: OkHttpClient, auth: String, text: String, seq: Long): Triple<Boolean, String, String> = runCatching {
        val base = "https://api.github.com/repos/${ResultsReporter.REPO}/contents/$PATH"
        fun req(b: Request.Builder) = b.header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28").header("Authorization", "Bearer $auth").build()
        if (cachedSha == null) {
            client.newCall(req(Request.Builder().url("$base?ref=${ResultsReporter.BRANCH}").get())).execute().use { r ->
                if (r.isSuccessful) cachedSha = runCatching { Json.parseToJsonElement(r.body?.string().orEmpty()).jsonObject["sha"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                else if (r.code != 404) { val b = r.body?.string().orEmpty(); return Triple(false, NetFailure.ofHttp(r.code, b), "GET ${r.code} ${b.take(80)}") }
            }
        }
        val body = buildJsonObject {
            put("message", "heartbeat: $seq")
            put("branch", ResultsReporter.BRANCH)
            put("content", Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP))
            cachedSha?.let { put("sha", it) }
        }.toString().toRequestBody("application/json".toMediaType())
        client.newCall(req(Request.Builder().url(base).put(body))).execute().use { r ->
            val b = r.body?.string().orEmpty()
            if (r.isSuccessful) {
                cachedSha = runCatching { Json.parseToJsonElement(b).jsonObject["content"]?.jsonObject?.get("sha")?.jsonPrimitive?.contentOrNull }.getOrNull()
                Triple(true, "", "")
            } else Triple(false, NetFailure.ofHttp(r.code, b), "PUT ${r.code} ${b.take(80)}")
        }
    }.getOrElse { Triple(false, NetFailure.ofThrowable(it), "${it.javaClass.simpleName}: ${it.message}") }

    private fun build(context: Context, seq: Long, via: String, now: Long) = buildJsonObject {
        val p = prefs(context)
        put("schema", 1)
        put("seq", seq)
        put("via", via)
        put("generatedAt", iso(now))
        put("bootAt", iso(p.getLong("bootAt", 0L)))
        put("processStartAt", iso(processStartAt))
        put("pid", android.os.Process.myPid())
        put("appSha", com.androidharness.app.BuildConfig.GIT_SHA)
        put("intervalMin", INTERVAL_MS / 60_000)
        put("heartbeat", buildJsonObject {
            put("lastOkAt", iso(p.getLong("hb_okAt", 0L)))
            put("failsSinceOk", p.getInt("hb_fails", 0))
            put("lastFailAt", iso(p.getLong("hb_failAt", 0L)))
            p.getString("hb_failClass", null)?.let { put("lastFailClass", it) }
        })
        put("report", buildJsonObject {
            val start = p.getLong("rep_startAt", 0L); val end = p.getLong("rep_endAt", 0L)
            put("lastAttemptAt", iso(p.getLong("rep_attemptAt", 0L)))
            put("lastOkAt", iso(p.getLong("rep_okAt", 0L)))
            put("lastFailAt", iso(p.getLong("rep_failAt", 0L)))
            put("consecutiveFails", p.getInt("rep_fails", 0))
            p.getString("rep_failClass", null)?.let { put("lastFailClass", it) }
            p.getString("rep_failText", null)?.let { put("lastFailText", it) }
            // 作り始めた後に終わりの記録がなければ作成中（書き戻しだけが固まったかを見分ける）。
            put("inFlightSince", if (start > end) iso(start) else "")
        })
        put("agent", buildJsonObject {
            put("active", com.androidharness.app.RuntimeNotifier.active.value)
            put("lastStatusAt", iso(com.androidharness.app.RuntimeNotifier.lastUpdateAt))
        })
        put("device", buildJsonObject {
            val pm = context.getSystemService(PowerManager::class.java)
            runCatching { put("powerSave", pm?.isPowerSaveMode == true) }
            runCatching { put("deviceIdle", pm?.isDeviceIdleMode == true) }
            runCatching {
                val cm = context.getSystemService(ConnectivityManager::class.java)
                val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
                put("network", when {
                    caps == null -> "なし"
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> "つながっている"
                    else -> "つながっているが外に出られない"
                })
            }
        })
        put("transitions", JsonArray(p.getString("transitions", "").orEmpty().split('\n').filter { it.isNotBlank() }.map { JsonPrimitive(it) }))
    }

    private fun transition(context: Context, text: String) = runCatching {
        val p = prefs(context)
        val list = p.getString("transitions", "").orEmpty().split('\n').filter { it.isNotBlank() }
        p.edit().putString("transitions", (list + "${fmt(System.currentTimeMillis())} $text").takeLast(KEEP_TRANSITIONS).joinToString("\n")).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun iso(ms: Long): String = if (ms <= 0L) "" else
        java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.of("Asia/Tokyo")).toOffsetDateTime().toString()
    private fun fmt(ms: Long): String = if (ms <= 0L) "-" else
        java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.JAPAN).format(java.util.Date(ms))
}
