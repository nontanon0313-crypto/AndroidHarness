package com.androidharness.app.data

import com.androidharness.app.data.db.ErrorRecordEntity
import com.androidharness.app.data.db.HarnessDao
import com.androidharness.app.core.JstTimeUtils

/** エラー分類。transient = 一時的な障害として自動再試行の対象。 */
enum class ErrorClass(
    val label: String,
    val transient: Boolean,
) {
    BUILD_FAILED("ビルド失敗", transient = false),
    CRASH("クラッシュ", transient = false),
    EXCEPTION("例外", transient = true),
    TIMEOUT("タイムアウト", transient = true),
    API_ERROR("API エラー", transient = false),
    RATE_LIMIT("API 利用制限・クォータ超過", transient = true),
    NETWORK_ERROR("通信エラー", transient = true),
    CONTEXT_LIMIT("コンテキスト上限", transient = true),
    UNKNOWN("原因不明", transient = false),
    /** 自動実行タスクの成果物がプログラムの検証に合格しなかった（T4-1）。 */
    VERIFICATION_FAILED("検証不合格", transient = false),
    /** 自動実行タスクが失敗で終わった（検証仕様なし・再開上限など）（T4-1）。 */
    TASK_FAILED("タスク失敗", transient = false),
    /** 出力ループの検知で実行を止めた（B-1 の計測用）。 */
    OUTPUT_LOOP("出力ループ停止", transient = false),
    /** ハーネスで解決できず、利用者の判断を仰いで止めた（T4-4）。他のタスクにも教訓として伝える。 */
    NEEDS_USER_DECISION("利用者の判断待ち", transient = false),
}

/** 処理段階。 */
enum class ErrorStage(val label: String) {
    BUILD("ビルド"), RUN("実行"), TURN("ターン処理"), TOOL("ツール実行"),
    API("API 呼び出し"), ENV("環境"), UNKNOWN("不明"),
}

/**
 * 障害記録基盤。
 *
 * クラッシュ、例外、タイムアウト、API エラー、ビルド失敗を構造化して保存し、
 * 回路遮断器（連続失敗抑制）の証拠としても使う。
 *
 * 原則として AI の記憶やプロンプトに依存せず、DB 行として保存する。
 * API キーやトークン等の秘密情報は [sanitizeSecrets] で除去してから保存する。
 * 原因が不明な場合も「原因不明」として証拠（メッセージ・スタックトレース・ログ参照）を残す。
 */
class ErrorRecordRepository(private val dao: HarnessDao) {

    companion object {
        /** 次のタスクに教訓として伝える失敗の種類（T4-2）。 */
        val LESSON_CLASSES = setOf(
            ErrorClass.VERIFICATION_FAILED.name,
            ErrorClass.TASK_FAILED.name,
            ErrorClass.BUILD_FAILED.name,
            ErrorClass.NEEDS_USER_DECISION.name,
        )
    }

    /** 秘密情報パターン（API キー、トークン、パスワード等をマスクする）。 */
    private val SECRET_PATTERNS = listOf(
        Regex("sk-[A-Za-z0-9]{16,}"),
        Regex("(?i)sk-proj-[A-Za-z0-9_-]{16,}"),
        Regex("(?i)Bearer\\s+\\S{8,}"),
        Regex("(?i)authorization\\s*:\\s*\\S+"),
        Regex("(?i)(api[_-]?key|secret|token|passwd|password)\\s*[:=]\\s*\\S{8,}"),
        Regex("(?i)x-api-key\\s*:\\s*\\S+"),
    )

    /** 秘密情報をマスクした文字列を返す。null なら null。 */
    fun sanitizeSecrets(text: String?): String? {
        if (text.isNullOrBlank()) return text
        var masked: String = text ?: ""
        for (pattern in SECRET_PATTERNS) {
            masked = masked.replace(pattern) { "****" }
        }
        return masked
    }

    /**
     * 障害を記録する。recordId（または dedupKey）が既存行と重複すれば上書きで 1 行にまとめる。
     * 記録失敗は呼び出し側の実行を止めないよう runCatching で守ることを推奨する。
     *
     * @return 記録された行の id
     */
    suspend fun recordFailure(
        stage: ErrorStage,
        errorClass: ErrorClass,
        message: String?,
        taskId: String? = null,
        sessionId: String? = null,
        provider: String? = null,
        model: String? = null,
        exitCode: Int? = null,
        stackTrace: String? = null,
        logRef: String? = null,
        dedupKey: String? = null,
        occurredAt: Long = JstTimeUtils.nowEpochMillis(),
    ): String {
        val id = dedupKey ?: java.util.UUID.randomUUID().toString()
        val now = JstTimeUtils.nowEpochMillis()
        dao.insertErrorRecord(ErrorRecordEntity(
            id = id,
            occurredAt = occurredAt,
            recordAt = now,
            taskId = taskId,
            sessionId = sessionId,
            stage = stage.label,
            provider = provider,
            model = model,
            errorClass = errorClass.name,
            exitCode = exitCode,
            message = sanitizeSecrets(message) ?: "メッセージを取得できませんでした（原因不明）",
            stackTrace = sanitizeSecrets(stackTrace),
            logRef = logRef,
            dedupKey = dedupKey,
        ))
        return id
    }

    /** ビルド失敗を記録する専用エントリポイント（終了コード＋ログ参照付き）。 */
    suspend fun recordBuildFailure(
        exitCode: Int,
        message: String,
        taskId: String? = null,
        sessionId: String? = null,
        logRef: String? = null,
        dedupKey: String? = null,
    ): String = recordFailure(
        stage = ErrorStage.BUILD,
        errorClass = ErrorClass.BUILD_FAILED,
        message = message,
        taskId = taskId,
        sessionId = sessionId,
        exitCode = exitCode,
        logRef = logRef,
        dedupKey = dedupKey,
    )

    suspend fun getRecentErrors(limit: Int = 100): List<ErrorRecordEntity> =
        dao.getErrorRecords(limit)

    suspend fun getErrorsByTask(taskId: String): List<ErrorRecordEntity> =
        dao.getErrorRecordsByTask(taskId)

    /**
     * 次のタスクに伝える「過去の失敗」（T4-2）。新しい順に [limit] 件。
     * 作業の成果に関わる失敗（検証不合格・タスク失敗・ビルド失敗）だけを対象にする。
     * 通信・利用制限・プロバイダーの障害は作業の教訓にならないため除く。
     */
    suspend fun recentLessons(limit: Int = 5): List<ErrorRecordEntity> =
        dao.getErrorRecords(100)
            .filter { it.errorClass in LESSON_CLASSES }
            .take(limit)

    /** タスクの未解決の失敗をすべて解決済みにする（タスクが検証に合格して完了したとき）。 */
    suspend fun resolveTaskErrors(taskId: String, resolution: String) {
        dao.getErrorRecordsByTask(taskId).filter { it.resolvedAt == null }.forEach { markResolved(it.id, resolution) }
    }

    suspend fun getUnresolvedErrors(limit: Int = 200): List<ErrorRecordEntity> =
        dao.getUnresolvedErrorRecords(limit)

    /**
     * 同一タスク・同一分類の未解決障害数を返す（回路遮断器用）。
     * 解決済みの行は連鎖を切るためカウントに含めない。
     */
    suspend fun consecutiveFailureCount(taskId: String, errorClass: ErrorClass): Int =
        dao.getUnresolvedByTaskAndClass(taskId, errorClass.name, limit = 100).size

    suspend fun markResolved(id: String, resolution: String) {
        dao.markErrorRecordResolved(id, JstTimeUtils.nowEpochMillis(), resolution)
    }

    suspend fun errorClassStats(from: Long, to: Long): Map<String, Int> =
        dao.errorClassCounts(from, to).associate { it.errorClass to it.cnt }

    /** 保持期限を過ぎた解決済み記録を物理削除する（24 時間継続運用の肥大化防止）。 */
    suspend fun pruneResolvedOlderThan(olderThan: Long) = dao.pruneResolvedErrorRecordsOlderThan(olderThan)
}
