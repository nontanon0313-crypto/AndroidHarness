package com.androidharness.app.agent

import com.androidharness.app.data.ErrorClass
import com.androidharness.app.data.ErrorRecordRepository
import com.androidharness.app.data.ErrorStage

/**
 * 自動復旧基盤。
 *
 * 障害分類ごとに復旧方針を定義し、一時的な障害は自動再試行し、同一原因の連続失敗は
 * 回路遮断器で抑制して無限ループを防ぐ。復旧後は処理結果を検証し、
 * 自動復旧できない場合は原因と必要なユーザー操作だけを提示する。
 *
 * DB・状態遷移・復旧ポリシーとして構造化し、AI の記憶やプロンプトに依存しない。
 */

/** 復旧後の検証結果。 */
enum class VerifyResult { PASSED, FAILED, UNKNOWN }

/** 回復判定。 */
sealed class RecoveryDecision {
    /** 自動再試行を許可する。遅延時間は [RecoveryPolicy] に従う。 */
    object Retry : RecoveryDecision()
    /** 連続失敗により自動復旧を抑制。原因とユーザー操作を提示する。 */
    data class Suppressed(val reason: String, val userActionHint: String) : RecoveryDecision()
    /** 自動復旧不可。原因とユーザー操作を提示する。 */
    data class UserAction(val reason: String, val userActionHint: String) : RecoveryDecision()
}

/** 分類別の復旧方針。 */
data class RecoveryPolicy(
    val errorClass: ErrorClass,
    /** 自動再試行の上限（0 で自動再試行不可）。 */
    val maxAutoRetries: Int,
    /** 初回再試行までの遅延（ms）。指数バックオフで増加する。 */
    val baseDelayMs: Long,
    /** 最大遅延（ms）。 */
    val maxDelayMs: Long = 6L * 60 * 60 * 1000,
    val backoffMultiplier: Double = 2.0,
    /** 復旧後の処理結果を検証するか。 */
    val verifyAfterRecovery: Boolean = true,
    /** 自動復旧不可・抑制時に提示する、ユーザーに必要な操作のヒント。 */
    val userActionHint: String = "",
)

object RecoveryPolicies {
    val all: Map<ErrorClass, RecoveryPolicy> = mapOf(
        ErrorClass.RATE_LIMIT to RecoveryPolicy(
            ErrorClass.RATE_LIMIT, maxAutoRetries = 8, baseDelayMs = 30_000,
            maxDelayMs = 6L * 60 * 60 * 1000, verifyAfterRecovery = true,
            userActionHint = "API 側の利用制限です。待機後に自動再試行します。頻繁に発生する場合は API キーやモデル設定を見直してください。"),
        ErrorClass.NETWORK_ERROR to RecoveryPolicy(
            ErrorClass.NETWORK_ERROR, maxAutoRetries = 4, baseDelayMs = 5_000,
            maxDelayMs = 2L * 60 * 60 * 1000,
            userActionHint = "通信エラーです。回線状態を確認し、必要に応じて再開してください。"),
        ErrorClass.TIMEOUT to RecoveryPolicy(
            ErrorClass.TIMEOUT, maxAutoRetries = 3, baseDelayMs = 10_000,
            maxDelayMs = 30 * 60 * 1000,
            userActionHint = "タイムアウトです。入力を短くするか、再試行してください。"),
        ErrorClass.CONTEXT_LIMIT to RecoveryPolicy(
            ErrorClass.CONTEXT_LIMIT, maxAutoRetries = 5, baseDelayMs = 2_000,
            userActionHint = "コンテキスト上限に達しました。チャットを圧縮するか、新しいセッションで続行してください。"),
        ErrorClass.EXCEPTION to RecoveryPolicy(
            ErrorClass.EXCEPTION, maxAutoRetries = 2, baseDelayMs = 5_000,
            userActionHint = "予期しない例外です。保存済み状態から再開できる場合があります。"),
        ErrorClass.API_ERROR to RecoveryPolicy(
            ErrorClass.API_ERROR, maxAutoRetries = 0, baseDelayMs = 0,
            verifyAfterRecovery = false,
            userActionHint = "API エラーです。API キー、モデル、エンドポイント設定を確認してください。"),
        ErrorClass.BUILD_FAILED to RecoveryPolicy(
            ErrorClass.BUILD_FAILED, maxAutoRetries = 0, baseDelayMs = 0,
            verifyAfterRecovery = false,
            userActionHint = "ビルドに失敗しました。エラーを修正し、再開してください。"),
        ErrorClass.CRASH to RecoveryPolicy(
            ErrorClass.CRASH, maxAutoRetries = 1, baseDelayMs = 10_000,
            userActionHint = "アプリがクラッシュしました。再起動後、保存済み状態から作業を再開できます。"),
        ErrorClass.UNKNOWN to RecoveryPolicy(
            ErrorClass.UNKNOWN, maxAutoRetries = 0, baseDelayMs = 0,
            verifyAfterRecovery = false,
            userActionHint = "原因が不明です。エラーレコードとログを確認し、手動で再開してください。")
    )

    fun forErrorClass(errorClass: ErrorClass): RecoveryPolicy = all.getValue(errorClass)
}

/**
 * 回路遮断器。同一タスク・同一分類の連続失敗がポリシー上限に達したら、
 * 自動復旧を抑制して無限ループを防ぐ。
 */
class RecoveryCircuitBreaker(private val repository: ErrorRecordRepository) {

    /**
     * [taskId] の [errorClass] について自動復旧を抑制すべきなら true。
     * taskId が null の場合は抑制しない（タスク特定不可＝ユーザー判断に委ねる）。
     */
    suspend fun isSuppressed(taskId: String?, errorClass: ErrorClass): Boolean {
        if (taskId == null) return false
        val policy = RecoveryPolicies.forErrorClass(errorClass)
        return repository.consecutiveFailureCount(taskId, errorClass) >= policy.maxAutoRetries
    }

    /**
     * 復旧後の検証：タスクが再開可能な状態かを確認する。
     * [taskResumable] は上層（WorkTimelineRepository / RunManager）がタスクの進捗状態から
     * 判断した値を渡す。検証に失敗すれば自動復旧は完了とみなさない。
     */
    suspend fun verify(taskId: String?, taskResumable: Boolean): VerifyResult {
        // taskId は将来の診断用に保持。現状は再開可能性のみで判定する。
        return if (taskResumable) VerifyResult.PASSED else VerifyResult.FAILED
    }
}

/**
 * 障害からエラー分類を判定する。
 *
 * 終了コード・HTTP コード → 例外タイプ → メッセージキーワード の順で判定し、
 * どれにも一致しなければ UNKNOWN（原因不明）とする。
 */
fun classifyError(
    stage: ErrorStage,
    cause: Throwable?,
    message: String?,
    code: Int? = null,
): ErrorClass {
    val lower = (message ?: "").lowercase()

    // 終了コード / HTTP コードベース
    code?.let { c ->
        return when {
            c == 429 || c == 402 -> ErrorClass.RATE_LIMIT
            c == 408 -> ErrorClass.TIMEOUT
            c in 500..599 -> ErrorClass.API_ERROR
            c in 400..499 -> ErrorClass.API_ERROR
            else -> ErrorClass.UNKNOWN
        }
    }

    // 例外タイプベース
    when (cause) {
        is java.net.SocketTimeoutException,
        is java.net.ConnectException,
        is java.io.IOException -> return ErrorClass.NETWORK_ERROR
    }
    var c = cause
    while (c != null) {
        when {
            c.message?.contains("overloaded", ignoreCase = true) == true ||
                c.message?.contains("rate limit", ignoreCase = true) == true ||
                c.message?.contains("quota", ignoreCase = true) == true ->
                return ErrorClass.RATE_LIMIT
            c is java.io.IOException -> return ErrorClass.NETWORK_ERROR
        }
        c = c.cause
    }

    // メッセージベース
    return when {
        lower.contains("rate limit") || lower.contains("quota") || lower.contains("429") ||
            lower.contains("too many requests") -> ErrorClass.RATE_LIMIT
        lower.contains("タイムアウト") || lower.contains("timeout") || lower.contains("timed out") ->
            ErrorClass.TIMEOUT
        lower.contains("コンテキスト") || lower.contains("context") || lower.contains("上限") ||
            lower.contains("context_length") || lower.contains("maximum context") ->
            ErrorClass.CONTEXT_LIMIT
        lower.contains("ビルド失敗") || lower.contains("build failed") || lower.contains("exit code") &&
            stage == ErrorStage.BUILD -> ErrorClass.BUILD_FAILED
        lower.contains("クラッシュ") || lower.contains("crash") || lower.contains("fatal") ->
            ErrorClass.CRASH
        lower.contains("exception") || lower.contains("エラー") || lower.contains("error") ->
            ErrorClass.EXCEPTION
        else -> ErrorClass.UNKNOWN
    }
}

/** 中断理由（InterruptionReason）からエラー分類へ変換する。 */
fun interruptionReasonToErrorClass(reason: com.androidharness.app.agent.InterruptionReason): ErrorClass =
    when (reason) {
        InterruptionReason.API_QUOTA -> ErrorClass.RATE_LIMIT
        InterruptionReason.NETWORK_ERROR -> ErrorClass.NETWORK_ERROR
        InterruptionReason.CONTEXT_LIMIT -> ErrorClass.CONTEXT_LIMIT
        InterruptionReason.MODEL_PROVIDER_ERROR -> ErrorClass.API_ERROR
        InterruptionReason.PROCESS_DEATH -> ErrorClass.CRASH
        InterruptionReason.USER_PAUSED -> ErrorClass.UNKNOWN
        InterruptionReason.UNEXPECTED_FAILURE -> ErrorClass.EXCEPTION
    }
