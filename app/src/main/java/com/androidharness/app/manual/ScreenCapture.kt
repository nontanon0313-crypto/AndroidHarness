// 役割：アプリが自分の画面を写す（PixelCopy）。画面の部品の文字と位置を集め（説明書の番号を付ける場所）、キーやメールアドレスに見える文字と入力欄を黒く塗る。
package com.androidharness.app.manual

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

object ScreenCapture {
    /** 画面の部品（位置は画像の幅・高さに対する割合）。 */
    data class Node(val label: String, val l: Float, val t: Float, val r: Float, val b: Float, val clickable: Boolean)
    class Result(val png: ByteArray, val width: Int, val height: Int, val nodes: List<Node>, val redacted: Int)

    private const val MAX_WIDTH = 720
    private val SECRET = Regex("(sk-|sk_|AIza|gsk_|nvapi-|ghp_|gho_|github_pat_|xox[bp]-|hf_)[A-Za-z0-9_\\-]{6,}|[A-Za-z0-9_\\-]{32,}")
    private val EMAIL = Regex("[\\w.+-]+@[\\w-]+\\.[\\w.]+")

    /** 公開してはいけない文字か（キー・トークン・メールアドレス）。純粋（試験用）。 */
    fun isSecret(text: String): Boolean = SECRET.containsMatchIn(text) || EMAIL.containsMatchIn(text)

    private fun findRoots(v: View, out: MutableList<ViewRootForTest>) {
        if (v is ViewRootForTest) out.add(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) findRoots(v.getChildAt(i), out)
    }

    private fun walk(n: SemanticsNode, out: MutableList<SemanticsNode>) {
        out.add(n)
        n.children.forEach { walk(it, out) }
    }

    /** 部品と塗る場所を集める（画面の側のスレッドで）。 */
    private fun collect(root: View): Pair<List<Pair<String, RectF>>, List<RectF>> {
        val roots = mutableListOf<ViewRootForTest>().also { findRoots(root, it) }
        val labels = mutableListOf<Pair<String, RectF>>()
        val secrets = mutableListOf<RectF>()
        val clickable = mutableSetOf<RectF>()
        for (r in roots) {
            val all = mutableListOf<SemanticsNode>().also { walk(r.semanticsOwner.rootSemanticsNode, it) }
            for (n in all) {
                val b = n.boundsInWindow
                if (b.width <= 0f || b.height <= 0f) continue
                val rect = RectF(b.left, b.top, b.right, b.bottom)
                val c = n.config
                val text = (c.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text } ?: "") +
                    (c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ") ?: "")
                val editable = c.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
                val password = c.getOrNull(SemanticsProperties.Password) != null
                // 入力欄は中身ごと塗る（持ち主が入れたキーなどが写らないように）。キー・メールに見える文字も塗る。
                if (password || editable.isNotBlank() || isSecret(text)) { secrets.add(rect); continue }
                if (text.isNotBlank()) {
                    labels.add(text.trim().take(40) to rect)
                    if (c.getOrNull(SemanticsActions.OnClick) != null) clickable.add(rect)
                }
            }
        }
        return labels.map { (t, r) -> (if (r in clickable) "▶$t" else t) to r } to secrets
    }

    suspend fun capture(activity: Activity): Result? {
        val root = activity.window.decorView
        val w = root.width
        val h = root.height
        if (w <= 0 || h <= 0) return null
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val ok = suspendCancellableCoroutine { c ->
            runCatching {
                PixelCopy.request(activity.window, bmp, { r -> if (c.isActive) c.resume(r == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
            }.onFailure { if (c.isActive) c.resume(false) }
        }
        if (!ok) return null
        val (labels, secrets) = withContext(Dispatchers.Main) { runCatching { collect(root) }.getOrDefault(emptyList<Pair<String, RectF>>() to emptyList()) }
        return withContext(Dispatchers.Default) {
            val canvas = Canvas(bmp)
            val paint = Paint().apply { color = android.graphics.Color.BLACK }
            secrets.forEach { canvas.drawRect(it, paint) }
            val scale = if (w > MAX_WIDTH) MAX_WIDTH.toFloat() / w else 1f
            val out = if (scale < 1f) Bitmap.createScaledBitmap(bmp, MAX_WIDTH, (h * scale).toInt(), true) else bmp
            val png = ByteArrayOutputStream().use { s -> out.compress(Bitmap.CompressFormat.PNG, 100, s); s.toByteArray() }
            val nodes = labels.map { (t, r) ->
                val click = t.startsWith("▶")
                Node(t.removePrefix("▶"), r.left / w, r.top / h, r.right / w, r.bottom / h, click)
            }.take(80)
            Result(png, out.width, out.height, nodes, secrets.size)
        }
    }
}
