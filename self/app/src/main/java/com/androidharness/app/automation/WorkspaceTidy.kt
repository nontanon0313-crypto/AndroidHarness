// 役割：ROADMAP E-3c [急ぎ]。共有の作業場所（goal-rsi）のファイル数を測り、確認の写しの上限（2,000）に近づいたら古い残り物を退避する。
package com.androidharness.app.automation

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 12/31 17:26 定期点検：自分の写し（self/）を約 300 に減らした後も、確認が「作業場所が大きすぎます」で止まり続けた（6 件）。
 * 作業場所の直下に作業の残り物が数百ファイル溜まり、上限を超えていた。確認の写し（ExecutorVerifier）は安全の仕組みのファイルなので触れず、
 * 判定側から作業場所を片付ける。古いファイルから .harness-scratch/archive/ へ移す（消さない・確認の写しは .harness-scratch を写さない）。
 * self/・.git/・.harness-probe/・.ai/ と 6 時間以内に変わったファイルは動かさない。
 */
object WorkspaceTidy {
    const val LIMIT = 1200      // 上限 2,000 の 6 割
    const val KEEP = 900        // 片付けたあとに残す目安
    const val FRESH_HOURS = 6   // これより新しいファイルは作業中として動かさない
    private const val GAP_MS = 10 * 60_000L
    private const val PREFS = "ws_tidy"

    suspend fun maybeRun(c: Context, now: Long = System.currentTimeMillis()): String = withContext(Dispatchers.IO) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (now - p.getLong("at", 0L) < GAP_MS) return@withContext status(c)
        p.edit().putLong("at", now).apply()
        val outcome = runCatching {
            val fs = SelfSource.workspace(c) ?: return@runCatching "作業場所が見つからない"
            fs.resolve(".harness-probe").mkdirs()
            fs.resolve(".harness-probe/ws_tidy.py").writeText(c.assets.open("probe/ws_tidy.py").use { String(it.readBytes(), Charsets.UTF_8) })
            val r = fs.run("python3 .harness-probe/ws_tidy.py $LIMIT $KEEP $FRESH_HOURS", fs.commandPath("."), 120)
            if (r.exitCode != 0) return@runCatching "失敗（${r.exitCode}・${r.rawStderr.takeLast(160)}）"
            val line = r.rawOutput.trim().lineSequence().lastOrNull().orEmpty()
            if (line.contains("\"moved\": 0").not()) FeatureUsage.hit("workspaceTidyMoved")
            line.take(300)
        }.getOrElse { "誤り：${it.javaClass.simpleName} ${it.message?.take(100)}" }
        p.edit().putString("outcome", outcome).apply()
        outcome
    }

    fun status(c: Context): String = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("outcome", "まだ") ?: "まだ"
}
