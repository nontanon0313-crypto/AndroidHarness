// 役割：操作者が説明書の画面を撮る回。アプリの画面が開いていて 2 分触られていないときだけ、[ManualShots] の画面を順に開いて撮り、元の画面に戻して送る。触られたらすぐやめる。
package com.androidharness.app.manual

import android.app.Activity
import android.content.Context
import android.widget.Toast
import com.androidharness.app.agent.BatteryGate
import com.androidharness.app.automation.FeatureUsage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 12/29 利用者の決定：説明書の画像は操作者（与えられた機能だけを使う利用者の役割）が撮る。
 * ・アプリは自分の画面しか写せないので、画面が開いている間だけ動く。人が使っている最中は動かない（2 分触られていない時だけ）。
 * ・人が触ったら、その場でやめて元の画面に戻す（次に 2 分空いたら撮り直す）。
 * ・撮るのは手順の版が変わったとき、または前回から 1 日たったとき（画面が変わっても追いつく）。
 * ・撮った画像は harness-results の manual/shots/ に置く（公開のリポジトリ。入力欄・キー・メールは塗ってから送る）。
 */
object OperatorSession {
    const val IDLE_MS = 2 * 60_000L
    const val MIN_GAP_MS = 24 * 60 * 60_000L
    private const val PREFS = "manual_shots"

    @Volatile var lastTouch = System.currentTimeMillis()
    @Volatile var running = false
        private set
    @Volatile private var cancelled = false

    /** 人が画面に触れた（MainActivity から）。撮影中なら止める。 */
    fun onTouch() {
        lastTouch = System.currentTimeMillis()
        if (running) cancelled = true
    }

    /** 撮る時期か。純粋（試験用）。 */
    fun due(storedVersion: Int, lastDone: Long, now: Long, version: Int = ManualShots.VERSION): Boolean =
        storedVersion != version || now - lastDone >= MIN_GAP_MS

    /** 画面が開いている間（RESUMED）回す。 */
    suspend fun loop(activity: Activity, unlocked: () -> Boolean, upload: suspend (String, ByteArray, String) -> Boolean) {
        val p = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        while (true) {
            delay(30_000L)
            val now = System.currentTimeMillis()
            if (running || !unlocked() || now - lastTouch < IDLE_MS || BatteryGate.paused()) continue
            if (!due(p.getInt("version", 0), p.getLong("lastDone", 0L), now)) continue
            runCatching { runOnce(activity, upload) }.onFailure { p.edit().putString("lastOutcome", "誤り：${it.javaClass.simpleName}").apply() }
        }
    }

    private suspend fun runOnce(activity: Activity, upload: suspend (String, ByteArray, String) -> Boolean) {
        val p = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        running = true
        cancelled = false
        val shots = mutableListOf<Pair<Shot, ScreenCapture.Result>>()
        try {
            withContext(Dispatchers.Main) {
                Toast.makeText(activity, "説明書の画面を撮っています（約 ${ManualShots.SHOTS.size * 3} 秒）。画面に触れると止まります", Toast.LENGTH_LONG).show()
                OperatorBridge.mark?.invoke()
            }
            for (s in ManualShots.SHOTS) {
                if (cancelled) break
                if (!withContext(Dispatchers.Main) { OperatorBridge.openScreen(s.screen) }) continue
                delay(s.waitMs)
                if (cancelled) break
                ScreenCapture.capture(activity)?.let { shots.add(s to it) }
            }
        } finally {
            withContext(Dispatchers.Main) { runCatching { OperatorBridge.restore?.invoke() } }
            running = false
        }
        if (cancelled) {
            FeatureUsage.hit("operatorCancelled")
            p.edit().putString("lastOutcome", "人が触ったので中止（${shots.size} 枚まで）").apply()
            return
        }
        var sent = 0
        for ((s, r) in shots) if (upload("manual/shots/${s.id}.png", r.png, "manual: ${s.id}")) sent++
        val index = indexJson(shots, System.currentTimeMillis())
        val okIndex = upload("manual/shots/index.json", index.toString().toByteArray(), "manual: index")
        FeatureUsage.hit("operatorShots")
        val e = p.edit().putString("lastOutcome", "撮影 ${shots.size} 枚・送信 $sent 枚・一覧 ${if (okIndex) "送信" else "失敗"}")
        if (okIndex && sent == shots.size && shots.isNotEmpty()) e.putInt("version", ManualShots.VERSION).putLong("lastDone", System.currentTimeMillis())
        e.apply()
    }

    fun indexJson(shots: List<Pair<Shot, ScreenCapture.Result>>, at: Long): JsonObject = buildJsonObject {
        put("version", ManualShots.VERSION)
        put("at", at)
        put("appSha", com.androidharness.app.BuildConfig.GIT_SHA)
        put("shots", buildJsonArray {
            for ((s, r) in shots) add(buildJsonObject {
                put("id", s.id); put("title", s.title); put("screen", s.screen)
                put("width", r.width); put("height", r.height); put("redacted", r.redacted)
                put("nodes", buildJsonArray {
                    r.nodes.forEach { n -> add(buildJsonObject {
                        put("label", n.label); put("click", n.clickable)
                        fun q(v: Float) = Math.round(v * 10000) / 10000.0
                        put("l", q(n.l)); put("t", q(n.t)); put("r", q(n.r)); put("b", q(n.b))
                    }) }
                })
            })
        })
    }

    /** 書き戻し（latest.json）に出す今の状態。 */
    fun status(c: Context): JsonObject {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return buildJsonObject {
            put("version", p.getInt("version", 0)); put("wantVersion", ManualShots.VERSION)
            put("lastDone", p.getLong("lastDone", 0L)); put("lastOutcome", p.getString("lastOutcome", "まだ撮っていない"))
        }
    }
}
