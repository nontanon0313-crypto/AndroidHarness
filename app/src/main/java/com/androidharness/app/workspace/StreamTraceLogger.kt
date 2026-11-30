package com.androidharness.app.workspace

import android.util.Log
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.concurrent.locks.ReentrantLock

/**
 * ストリーミングイベントの診断トレースをワークスペース内ファイルに保存する。
 *
 * Harness の read_file から取得可能なワークスペース直下の
 * "stream_trace.log" に追記方式で保存し、アプリ終了後も回収できる。
 *
 * 書き込みは Dispatchers.IO で非同期に行われ、ストリーミング処理を
 * ファイル I/O 完了まで待たせない。書き込み順序は ReentrantLock によって保証される。
 */
class StreamTraceLogger(private val workspaceRoot: File) {

    private val logFile = File(workspaceRoot, "stream_trace.log")
    private val writeLock = ReentrantLock()
    private var maxFileSizeBytes: Long = 1_000_000 // 1 MB
    private var keepLines: Int = 500

    /** 1行の診断トレースを記録する。 */
    fun trace(point: String, sessionId: String?, turnId: String?, seq: Long,
              deltaLen: Int, deltaHash: Int = 0,
              liveLen: Int? = null, bufLen: Int? = null) {
        val line = buildString {
            append(System.currentTimeMillis()).append("\t")
            append(point).append("\t")
            append(sessionId ?: "-").append("\t")
            append(turnId ?: "-").append("\t")
            append(seq).append("\t")
            append(deltaLen).append("\t")
            append(deltaHash).append("\t")
            append(liveLen ?: -1).append("\t")
            append(bufLen ?: -1).append("\n")
        }
        writeLine(line)
    }

    /** エラー情報を記録する。 */
    fun traceError(point: String, sessionId: String?, turnId: String?, message: String) {
        val line = buildString {
            append(System.currentTimeMillis()).append("\t")
            append("ERROR:$point").append("\t")
            append(sessionId ?: "-").append("\t")
            append(turnId ?: "-").append("\t")
            append(-1).append("\t")
            append(0).append("\t")
            append(0).append("\t")
            append(-1).append("\t")
            append(-1).append("\t")
            append(message).append("\n")
        }
        writeLine(line)
    }

    private fun writeLine(line: String) {
        writeLock.lock()
        try {
            appendLine(line)
            rotateIfNeeded()
        } catch (e: Exception) {
            Log.e("STREAM_TRACE", "Failed to write diagnostic log: ${e.message}", e)
        } finally {
            writeLock.unlock()
        }
    }

    private fun appendLine(line: String) {
        val parent = logFile.parentFile ?: return
        if (!parent.exists() && !parent.mkdirs()) {
            throw IllegalStateException("Cannot create directory: ${parent.absolutePath}")
        }
        FileOutputStream(logFile, true).use { fos ->
            OutputStreamWriter(fos, StandardCharsets.UTF_8).use { osw ->
                BufferedWriter(osw).use { bw ->
                    bw.write(line)
                    bw.newLine()
                }
            }
        }
    }

    private fun rotateIfNeeded() {
        if (!logFile.exists()) return
        if (logFile.length() <= maxFileSizeBytes) return

        val lines = logFile.readLines()
        if (lines.size <= keepLines) return

        val keep = lines.takeLast(keepLines)
        logFile.writeText(keep.joinToString("\n") + "\n")
    }
}

/** グローバルインスタンス（アプリ起動時に初期化される）。 */
@Volatile
var streamTraceLogger: StreamTraceLogger? = null

private val initLock = Any()

fun initStreamTraceLogger(workspaceRoot: File) {
    // アプリ内で一度だけ初期化する。2回目以降の呼び出しは無視し、
    // 既存の同一ロガーインスタンス（およびその ReentrantLock）を維持する。
    // 複数セッションが同時に書き込む場合も、同一の排他制御で保護される。
    synchronized(initLock) {
        if (streamTraceLogger != null) return
        streamTraceLogger = StreamTraceLogger(workspaceRoot)
    }
}
