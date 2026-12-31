package com.androidharness.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val totalInputTokens: Long = 0,
    val totalOutputTokens: Long = 0,
    val totalCachedTokens: Long = 0,
    val totalCacheWriteTokens: Long = 0,
    val requestCount: Long = 0,
    val lastInputTokens: Long = 0,
    val projectId: String? = null,
    val compactionSummary: String = "",
    val compactionBefore: Long = 0,
    /** Plan awaiting user approval; survives process death so the card reappears. */
    val pendingPlan: String? = null,
    val modelSelectionJson: String? = null,
    val workspaceSelectionJson: String? = null,
    val conversationJson: String? = null,
    /** The user-made project this chat belongs to. Null for an ordinary chat with one workspace. */
    val workProjectId: String? = null,
)

@kotlinx.serialization.Serializable
@Entity(tableName = "messages", indices = [Index("sessionId")])
data class MessageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val role: String,
    val text: String,
    val toolCallsJson: String,
    val toolCallId: String?,
    val toolName: String?,
    val isError: Boolean,
    val thinking: String = "",
    val thinkingMs: Long = 0,
    val outputTokens: Int = 0,
    val generationMs: Long = 0,
    val firstTokenMs: Long = 0,
    val streamMs: Long = 0,
    val imagesJson: String = "[]",
    val turnId: String? = null,
    val createdAt: Long,
    /** 元の発言日時（取得できない場合は null。DB記録日時で代用しない）。 */
    val originalTimestamp: Long? = null,
    /** 日時の取得元（例: "system", "message_header", "client_clock", null）。 */
    val timestampSource: String? = null,
    /** 日時の信頼性（例: "high", "low", "unknown", null）。 */
    val timestampReliability: String? = null,
    val artifactJson: String? = null,
    val generationJson: String? = null,
)

/** 作業イベント：作業開始・計画・実行・中断・再開・完了・エラー・検証など。 */
@Entity(
    tableName = "work_events",
    indices = [
        Index("sessionId"),
        Index("eventTimestamp"),
        // dedupKey の一意性は DB 制約で保証する。SELECT→INSERT の非原子性を
        // アプリ側だけでは防げないため、UNIQUE インデックスを併用する。
        Index(value = ["dedupKey"], unique = true),
    ],
)
data class WorkEventEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val eventType: String,
    /** イベント発生時刻（UTC エポックミリ秒）。取得できない場合は recordTimestamp と同じ値。 */
    val eventTimestamp: Long,
    /** DB記録日時（UTC エポックミリ秒）。 */
    val recordTimestamp: Long,
    val description: String,
    val relatedMessageId: String? = null,
    val metadata: String? = null,
    /** 重複登録を防ぐためのスナップショット（JSON）。取得できない場合は null。 */
    val dedupKey: String? = null,
)

/** 作業セッション：1 つの作業単位。 */
@Entity(
    tableName = "work_sessions",
    indices = [
        Index("startedAt"),
        Index("finishedAt"),
        Index("chatSessionId"),
    ],
)
data class WorkSessionEntity(
    @PrimaryKey val id: String,
    val chatSessionId: String? = null,
    val status: String, // started / paused / resumed / finished
    val startedAt: Long?,
    val pausedAt: Long?,
    val resumedAt: Long?,
    val finishedAt: Long?,
    val description: String? = null,
)

/** 作業状態：現在のフェーズ、ステータス、最新判断など。 */
@Entity(tableName = "work_states", indices = [Index("updatedAt")])
data class WorkStateEntity(
    @PrimaryKey val sessionId: String,
    val currentPhase: String? = null,
    val lastJudgment: String? = null,
    val currentStatus: String? = null,
    val latestResult: String? = null,
    val updatedAt: Long,
    /** 中断理由（取得できない場合は null / "不明"）。 */
    val pauseReason: String? = null,
)

/** 判断履歴：AI が行った判断とその時刻。 */
@Entity(
    tableName = "judgments",
    indices = [
        Index("sessionId"),
        Index("judgmentAt"),
    ],
)
data class JudgmentEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val judgmentText: String,
    /** 判断時刻（UTC エポックミリ秒）。 */
    val judgmentAt: Long,
    /** システム記録日時（UTC エポックミリ秒）。 */
    val recordTimestamp: Long,
)

/** 作業タスク：マスタープランおよびフェーズ/項目単位の進捗管理。Work Timeline に統合。 */
@Entity(
    tableName = "work_tasks",
    indices = [
        Index("parentId"),
        Index("sessionId"),
        Index("progressState"),
        Index("phase"),
        Index("updatedAt"),
    ],
    foreignKeys = [
        ForeignKey(
            entity = WorkTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["parentId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
)
data class WorkTaskEntity(
    @PrimaryKey val id: String,
    /** 親タスク ID。null の場合はルート（マスタープラン）。 */
    val parentId: String? = null,
    /** このタスクが紐付くチャット/作業セッション ID。null なら再開時に新セッションを作成。 */
    val sessionId: String? = null,
    /** フェーズ番号（1-8）。null 可。 */
    val phase: Int? = null,
    val title: String,
    /** タスクの目的。 */
    val purpose: String? = null,
    /** 完了条件。 */
    val completionCondition: String? = null,
    /** 検証方法。 */
    val verificationMethod: String? = null,
    /**
     * 進捗状態。
     * 未着手 / 進行中 / 完了 / 中断 / 失敗 のいずれか。
     */
    val progressState: String,
    /** 依存するタスク ID のカンマ区切りリスト（例: "id1,id2"）。 */
    val dependsOn: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val completedAt: Long? = null,
    /** API制限等で待機が必要な場合の再試行可能時刻（UTC エポックミリ秒）。null なら即時再試行可。 */
    val retryAfter: Long? = null,
    /**
     * 自律再開の通算再試行回数。プロセス再起動でリセットされないよう DB に保持する。
     * 上限到達時は TASK_STATE_FAILED へ遷移する。
     */
    val retryCount: Int = 0,
    /**
     * 実行中マーカー（"running" または null）。同一タスクの二重再開を防ぐため、
     * startRun の前に立てる。プロセス終了時は resetStaleRunning で解除する。
     */
    val runState: String? = null,

    /** Lease 所有者ID。ロックを保持する実行主体の識別子。null ならロックなし。 */
    val leaseOwnerId: String? = null,
    /** Lease 期限（UTC エポックミリ秒）。期限切れは他の実行主体が回収可能。 */
    val leaseExpiresAt: Long? = null,
    /** 再開処理実行中フラグ（0/1）。再開処理自身の重複起動を防ぐ。 */
    val resumptionInProgress: Int = 0,
    /** 再開処理の試行回数。プロセス再起動でリセットされないよう DB に保持する。 */
    val resumptionAttemptCount: Int = 0,
    /** サーキットブレーカー状態（"open"/"closed"/"half-open"）。open 時は自動再開停止。 */
    val resumptionCircuitBreaker: String? = null,
    /** 中断理由（"USER_PAUSED"/"API_QUOTA"/"CONTEXT_LIMIT"/"NETWORK_ERROR"/"MODEL_PROVIDER_ERROR"/"PROCESS_DEATH"/"UNEXPECTED_FAILURE"）。 */
    val interruptionReason: String? = null,
    /** 中断の詳細原因。 */
    val interruptionCause: String? = null,
    /** 次に実行すべき工程名。 */
    val nextStep: String? = null,
    /** 最後に完了した工程名。 */
    val lastStep: String? = null,
    /** 現在の実行工程名。 */
    val currentStep: String? = null,
    /** 直近のエラーメッセージ。 */
    val lastError: String? = null,
    /** 最後に正常終了した時点（UTC エポックミリ秒）。 */
    val lastSuccessAt: Long? = null,
)

/** 障害記録：クラッシュ、例外、タイムアウト、API エラー、ビルド失敗を構造化して保存する。API キー等の秘密情報は保存しない。 */
@Entity(
    tableName = "error_records",
    indices = [
        Index("occurredAt"),
        Index("taskId"),
        Index("sessionId"),
        Index("errorClass"),
        Index(value = ["dedupKey"], unique = true),
    ],
)
data class ErrorRecordEntity(
    @PrimaryKey val id: String,
    /** 障害発生時刻（UTC エポックミリ秒）。取得できない場合は recordAt と同じ。 */
    val occurredAt: Long,
    /** DB 記録日時（UTC エポックミリ秒）。 */
    val recordAt: Long,
    /** 関連する作業タスク ID（特定できない場合は null）。 */
    val taskId: String? = null,
    /** 関連チャットセッション ID（特定できない場合は null）。 */
    val sessionId: String? = null,
    /** 障害が発生した処理段階：BUILD / RUN / TURN / TOOL / API / ENV / UNKNOWN。 */
    val stage: String,
    /** 関連プロバイダ（秘密情報は含まない）。 */
    val provider: String? = null,
    /** 関連モデル。 */
    val model: String? = null,
    /** エラー分類：BUILD_FAILED / CRASH / EXCEPTION / TIMEOUT / API_ERROR / RATE_LIMIT / NETWORK_ERROR / CONTEXT_LIMIT / UNKNOWN。 */
    val errorClass: String,
    /** プロセス終了コード。取得できない場合は null。 */
    val exitCode: Int? = null,
    /** 秘密情報を除去したメッセージ。 */
    val message: String,
    /** 秘密情報を除去したスタックトレース。 */
    val stackTrace: String? = null,
    /** ログへの参照（ファイルパスや logcat フィルタ）。ログの中身は保存しない。 */
    val logRef: String? = null,
    /** 重複記録防止キー。 */
    val dedupKey: String? = null,
    /** 解決日時。 */
    val resolvedAt: Long? = null,
    /** 解決方法（auto_retried / user_action_required / suppressed / unresolved 等）。 */
    val resolution: String? = null,
)

/**
 * 個別のコマンド・ツール実行の状態と終了結果。
 * WorkTask（作業全体）の下に、複数の TaskExecution が紐付く。
 * 実行状態と終了結果を分離し、exitCode=null（未取得）と exitCode=0（成功）を明確に区別する。
 */
@Entity(
    tableName = "task_executions",
    indices = [
        Index("workTaskId"),
        Index("commandFingerprint"),
        Index("executionState"),
        Index("updatedAt"),
    ],
    foreignKeys = [
        ForeignKey(
            entity = WorkTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["workTaskId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
)
data class TaskExecutionEntity(
    @PrimaryKey val id: String,
    /** 親となる作業タスク ID。 */
    val workTaskId: String,
    /** コマンド・ツール・引数・作業ディレクトリなど、実行操作の同一性を表すフィンガープリント。 */
    val commandFingerprint: String,
    /** 対象ファイル・ソース変更状態・作業条件など、実行時点の作業環境の同一性を表すフィンガープリント。 */
    val workContextFingerprint: String,
    /** 実行状態：NOT_STARTED / RUNNING / FINISHED / FAILED / EXIT_UNKNOWN / PROCESS_UNKNOWN / BLOCKED */
    val executionState: String,
    /** プロセス終了コード。取得できない場合は null。null と 0 は明確に区別する。 */
    val exitCode: Int? = null,
    /** 終了コードの取得元：ACTUAL（実際に取得）/ DEFAULT（デフォルト値）/ UNKNOWN（不明） */
    val exitCodeSource: String = "UNKNOWN",
    /** プロセス開始時刻（UTC エポックミリ秒）。 */
    val startedAt: Long? = null,
    /** 最終出力時刻（UTC エポックミリ秒）。 */
    val lastOutputAt: Long? = null,
    /** プロセス終了時刻（UTC エポックミリ秒）。 */
    val finishedAt: Long? = null,
    /** 開始からの経過時間（ミリ秒）。最新の計測情報から算出。 */
    val elapsedTimeMs: Long = 0,
    /** 最終出力からの無出力時間（ミリ秒）。最新の計測情報から算出。 */
    val silentDurationMs: Long = 0,
    /** タイムアウト時刻（UTC エポックミリ秒）。 */
    val timeoutAtMs: Long? = null,
    /** 直近の実行結果（要約）。 */
    val lastResult: String? = null,
    /** 直近の失敗理由。 */
    val lastFailureReason: String? = null,
    /** 再試行の根拠。AIが生成し、Harnessが検証する。 */
    val retryReason: String? = null,
    /** 次に実行すべき処理。 */
    val nextAction: String? = null,
    /** 実行をブロックしている理由。null の場合はブロックされていない。 */
    val blockedReason: String? = null,
    /** この TaskExecution に対する実行回数。 */
    val executionCount: Int = 0,
    /** 通算再試行回数。 */
    val retryCount: Int = 0,
    /** 最終更新日時（UTC エポックミリ秒）。 */
    val updatedAt: Long,
)

/**
 * 個別実行の履歴（開始、出力、終了、失敗、再試行、ブロックなど）。
 * TaskExecution に紐付く時系列イベント。
 */
@Entity(
    tableName = "execution_events",
    indices = [
        Index("taskExecutionId"),
        Index("eventTimestamp"),
    ],
    foreignKeys = [
        ForeignKey(
            entity = TaskExecutionEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskExecutionId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
)
data class ExecutionEventEntity(
    @PrimaryKey val id: String,
    /** 関連する TaskExecution ID。 */
    val taskExecutionId: String,
    /** イベントタイプ：START / OUTPUT / END / FAILURE / RETRY / BLOCK */
    val eventType: String,
    /** イベント発生日時（UTC エポックミリ秒）。 */
    val eventTimestamp: Long,
    /** 単調増加時計からの経過ミリ秒（アプリ起動基準）。 */
    val monotonicElapsedMs: Long = 0,
    /** イベントの詳細（要約）。 */
    val detail: String? = null,
    /** 出力への参照（ファイルパス等、中身は保存しない）。 */
    val outputRef: String? = null,
    /** DB 記録日時（UTC エポックミリ秒）。 */
    val createdAt: Long,
)

@Entity(tableName = "chat_answer_versions", indices = [Index("sessionId")])
data class ChatAnswerVersionEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val groupKey: String,
    val messagesJson: String,
    val createdAt: Long,
)

/**
 * A chat answer the user bookmarked. The text is a copy taken when it was saved, so the answer
 * outlives regenerating, editing or rewinding the chat it came from. Keyed by the message id, so
 * saving the same answer twice is one row.
 */
@Entity(tableName = "saved_answers", indices = [Index("sessionId"), Index("savedAt")])
data class SavedAnswerEntity(
    @PrimaryKey val messageId: String,
    val sessionId: String,
    val text: String,
    val answeredAt: Long,
    val savedAt: Long,
)

/** What the sidebar list needs: a bounded excerpt, never the full text of every saved answer. */
data class SavedAnswerRow(
    val messageId: String,
    val sessionId: String,
    val excerpt: String,
    val answeredAt: Long,
    val savedAt: Long,
)

/** Stable ordering even when several messages share a millisecond. No schema change. */
data class MessagePosition(val createdAt: Long, val rowId: Long, val turnId: String?)

/**
 * External-content FTS4 index over message text. Room installs content-sync
 * triggers on [MessageEntity] so every insert/delete keeps this current; the
 * v9 migration backfills it with existing history.
 */
@Fts4(contentEntity = MessageEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "message_fts")
data class MessageFtsEntity(
    val text: String,
)

/** One workspace: a folder the agent can work in. The table keeps its original name. */
@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String, // "APP", "SAF", "SHELL" or "SSH"
    val uri: String?,
    val lastUsedAt: Long,
)

/**
 * A project the user created: a name and the workspaces its chats work across.
 * [selectionJson] is an encoded ChatWorkspaceSelection (grants plus the primary workspace).
 */
@Entity(tableName = "work_projects")
data class WorkProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val selectionJson: String,
    val createdAt: Long,
    /** How new chats in this project are named, such as "ALPHA #". Null keeps "New chat". See ChatSeries. */
    val chatNamePattern: String? = null,
)

/** A saved fact or reviewed digest, owned by a section and optionally scoped to a project. */
@Entity(tableName = "memories", indices = [Index("scope"), Index("projectId"), Index("enabled")])
data class MemoryEntity(
    @PrimaryKey val id: String,
    val text: String,
    val category: String = "FACT",
    val scope: String = "GLOBAL",
    val projectId: String? = null,
    val sourceSessionId: String? = null,
    val pinned: Boolean = false,
    val enabled: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long,
    val lastUsedAt: Long = 0,
    val useCount: Int = 0,
    @ColumnInfo(defaultValue = "'SHARED'") val section: String = "SHARED",
    val consolidatedInto: String? = null,
    @ColumnInfo(defaultValue = "0") val isSummary: Boolean = false,
    val agentId: String? = null,
)

@Entity(tableName = "checkpoints", indices = [Index("sessionId")])
data class CheckpointEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val turnId: String,
    val relPath: String,
    val contentB64: String,
    val existedBefore: Boolean,
    val wasDirectory: Boolean = false,
    val createdAt: Long,
)

@Entity(tableName = "snippets")
data class SnippetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val body: String,
)

/** One model request's token cost, attributed to its model, drives per-model stats. */
@Entity(tableName = "usage_events", indices = [Index("sessionId")])
data class UsageEventEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val sessionId: String,
    val providerName: String,
    val model: String,
    val inputTokens: Long,
    val outputTokens: Long,
    val cachedTokens: Long = 0,
    val cacheWriteTokens: Long = 0,
    val createdAt: Long,
    val turnId: String? = null,
    @ColumnInfo(defaultValue = "0") val cacheReported: Boolean = false,
    val inputPrice: Double? = null,
    val cacheReadPrice: Double? = null,
    val cacheWritePrice: Double? = null,
)

/** Per-file line-change stats from one editing tool call, "+N −M" chips in chat. */
@Entity(tableName = "file_edits", indices = [Index("sessionId"), Index("turnId")])
data class FileEditEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val sessionId: String,
    val turnId: String,
    val relPath: String,
    val added: Long,
    val removed: Long,
    val createdAt: Long,
)

/** Historical AI activity survives chat deletion and undo; no file contents or readable paths. */
@Entity(tableName = "code_activity", indices = [Index("createdAt")])
data class CodeActivityEntity(
    @PrimaryKey val id: String,
    val fileKey: String,
    val added: Long,
    val removed: Long,
    val createdAt: Long,
)

data class CodeActivityTotals(val added: Long = 0, val removed: Long = 0, val files: Long = 0, val edits: Long = 0)

/**
 * Cumulative per-file change tracking for one chat session, powers the
 * GitHub-style "Files changed" view. Rows key on (session, path) and
 * accumulate [added]/[removed] across all editing calls in the session. The
 * first modification captures a gzipped pre-change snapshot ([baseGzip]) so
 * every later diff renders against session-start content, exactly like a git
 * commit's base. New files have no baseline bytes (diff against empty), and
 * oversized pre-states leave [hasBase] false ("diff unavailable").
 */
@Entity(
    tableName = "session_file_changes",
    primaryKeys = ["sessionId", "relPath"],
    indices = [Index("updatedAt")],
)
data class SessionFileChangeEntity(
    val sessionId: String,
    val relPath: String,
    val added: Long = 0,
    val removed: Long = 0,
    /** The file did not exist before this session created it. */
    val isNew: Boolean = false,
    /** Last observed state of the file in this session is deleted. */
    val isDeleted: Boolean = false,
    /** gzip'd UTF-8 content at the time this session first touched the file. */
    val baseGzip: ByteArray? = null,
    /** True when a usable baseline exists (new file ⇒ empty baseline). */
    val hasBase: Boolean = false,
    val updatedAt: Long = 0,
)

/** A checkpointed turn with the timestamp of its earliest snapshot. */
data class TurnFirstPojo(
    val turnId: String,
    val firstAt: Long,
)

/** Request totals in a date window, retaining session and model attribution. */
data class StatsUsagePojo(
    val sessionId: String,
    val providerName: String,
    val model: String,
    val inputTokens: Long,
    val outputTokens: Long,
    val cachedTokens: Long,
    val cacheWriteTokens: Long,
    val requests: Long,
    /** Token totals from requests made in DeepSeek's peak window, priced at list rate. */
    val peakInputTokens: Long = 0,
    val peakOutputTokens: Long = 0,
    val peakCachedTokens: Long = 0,
    val peakCacheWriteTokens: Long = 0,
)

/** Aggregated per (provider, model) usage within a time window. */
data class ModelUsagePojo(    val providerName: String,
    val model: String,
    val inputTokens: Long,
    val outputTokens: Long,
    val cachedTokens: Long,
    val cacheWriteTokens: Long,
    val requests: Long,
    val peakInputTokens: Long = 0,
    val peakOutputTokens: Long = 0,
    val peakCachedTokens: Long = 0,
    val peakCacheWriteTokens: Long = 0,
) {
    val totalTokens: Long get() = inputTokens + outputTokens
}

/**
 * DeepSeek's rate window: 01:00-04:00 and 06:00-10:00 UTC on weekdays are
 * peak; everything else, including weekends, is off-peak. SQLite's
 * 'unixepoch' modifier is UTC, so no device timezone leaks into the split.
 */
private const val PEAK_WINDOW_SQL =
    "(CAST(strftime('%w', createdAt / 1000, 'unixepoch') AS INTEGER) BETWEEN 1 AND 5 " +
        "AND CAST(strftime('%H', createdAt / 1000, 'unixepoch') AS INTEGER) IN (1,2,3,6,7,8,9))"

@Dao
interface HarnessDao {
    @Query("SELECT * FROM messages WHERE sessionId = :sessionId AND artifactJson IS NOT NULL ORDER BY createdAt, rowid")
    suspend fun artifactMessages(sessionId: String): List<MessageEntity>

    @Query("UPDATE sessions SET conversationJson = :config WHERE id = :id")
    suspend fun setConversation(id: String, config: String)

    // sessions
    @Query("SELECT * FROM sessions ORDER BY updatedAt DESC")
    fun sessionsFlow(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun session(id: String): SessionEntity?

    @Query("SELECT * FROM sessions WHERE id = :id")
    fun sessionFlow(id: String): Flow<SessionEntity?>

    @Query("UPDATE sessions SET modelSelectionJson = :selection WHERE id = :id")
    suspend fun setModelSelection(id: String, selection: String)

    @Query("UPDATE sessions SET projectId = :projectId, workspaceSelectionJson = NULL WHERE id = :id")
    suspend fun setSessionProject(id: String, projectId: String)

    @Query("UPDATE sessions SET projectId = :projectId, workspaceSelectionJson = :selection WHERE id = :id")
    suspend fun setChatWorkspaces(id: String, projectId: String, selection: String)

    @Query("SELECT relPath FROM checkpoints WHERE sessionId = :id UNION SELECT relPath FROM file_edits WHERE sessionId = :id UNION SELECT relPath FROM session_file_changes WHERE sessionId = :id")
    suspend fun savedWorkspacePaths(id: String): List<String>

    @Query("UPDATE checkpoints SET relPath = :newPath WHERE sessionId = :id AND relPath = :oldPath")
    suspend fun qualifyCheckpointPath(id: String, oldPath: String, newPath: String)
    @Query("UPDATE file_edits SET relPath = :newPath WHERE sessionId = :id AND relPath = :oldPath")
    suspend fun qualifyFileEditPath(id: String, oldPath: String, newPath: String)
    @Query("UPDATE session_file_changes SET relPath = :newPath WHERE sessionId = :id AND relPath = :oldPath")
    suspend fun qualifyFileChangePath(id: String, oldPath: String, newPath: String)

    @androidx.room.Transaction
    suspend fun saveChatWorkspaces(id: String, projectId: String, selection: String, qualifyLegacy: Boolean) {
        if (qualifyLegacy) savedWorkspacePaths(id).forEach { path ->
            require(!path.startsWith('/') && path.split('/').none { it == ".." } && !path.removePrefix("./").startsWith("@workspaces/")) {
                "This chat has saved changes outside its workspace or in a reserved path. Undo those changes before adding workspaces."
            }
            val newPath = "@workspaces/$projectId/" + com.androidharness.app.workspace.normalizeRelPath(path)
            qualifyCheckpointPath(id, path, newPath)
            qualifyFileEditPath(id, path, newPath)
            qualifyFileChangePath(id, path, newPath)
        }
        setChatWorkspaces(id, projectId, selection)
    }

    @Query("UPDATE sessions SET projectId = :projectId WHERE id = :id AND projectId IS NULL")
    suspend fun bindSessionProject(id: String, projectId: String)

    @Query("SELECT COUNT(*) FROM sessions WHERE projectId = :projectId OR instr(workspaceSelectionJson, '\"' || :projectId || '\"') > 0")
    suspend fun projectSessionCount(projectId: String): Int

    @Query("SELECT * FROM sessions WHERE projectId = :projectId OR instr(workspaceSelectionJson, '\"' || :projectId || '\"') > 0")
    suspend fun projectSessions(projectId: String): List<SessionEntity>

    @androidx.room.Transaction
    suspend fun deleteProjectAndChats(projectId: String, expectedChatIds: Set<String>) {
        val project = requireNotNull(project(projectId)) { "This project is no longer available." }
        check(project.kind != "APP") { "The app workspace cannot be deleted." }
        val chats = projectSessions(projectId)
        check(chats.all { it.projectId == projectId }) {
            "Chats in another project still use this workspace. Remove its access from those chats before deleting it."
        }
        check(chats.map { it.id }.toSet() == expectedChatIds) {
            "The project's chats changed. Close this dialog and review deletion again."
        }
        chats.forEach { chat ->
            deleteSavedAnswers(chat.id)
            deleteMessages(chat.id)
            deleteCheckpoints(chat.id)
            deleteUsageEvents(chat.id)
            deleteFileEdits(chat.id)
            deleteSessionFileChanges(chat.id)
            deleteSession(chat)
        }
        deleteProject(project)
    }

    /**
     * Deletes the app workspace's chats but keeps its row: the workspace itself is the
     * permanent default, so "reset" only empties it. Its folder is cleared separately.
     */
    @androidx.room.Transaction
    suspend fun deleteAppWorkspaceChats(projectId: String, expectedChatIds: Set<String>) {
        val project = requireNotNull(project(projectId)) { "This workspace is no longer available." }
        check(project.kind == "APP") { "Only the app workspace can be reset this way." }
        val chats = projectSessions(projectId)
        check(chats.all { it.projectId == projectId }) {
            "Chats in another project still use this workspace. Remove its access from those chats before resetting it."
        }
        check(chats.map { it.id }.toSet() == expectedChatIds) {
            "The workspace's chats changed. Close this dialog and review the reset again."
        }
        chats.forEach { chat ->
            deleteSavedAnswers(chat.id)
            deleteMessages(chat.id)
            deleteCheckpoints(chat.id)
            deleteUsageEvents(chat.id)
            deleteFileEdits(chat.id)
            deleteSessionFileChanges(chat.id)
            deleteSession(chat)
        }
    }

    @Insert
    suspend fun insertSession(session: SessionEntity)

    @Query("UPDATE sessions SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateSession(id: String, title: String, updatedAt: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM messages WHERE sessionId = :id AND role = 'USER')")
    suspend fun hasUserMessage(id: String): Boolean

    @Query("SELECT * FROM messages WHERE sessionId = :id AND role = 'USER' ORDER BY createdAt, rowid LIMIT 1")
    suspend fun firstUserMessage(id: String): MessageEntity?

    @Query("UPDATE sessions SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touchSession(id: String, updatedAt: Long)

    @Query(
        "UPDATE sessions SET totalInputTokens = totalInputTokens + :input, " +
            "totalOutputTokens = totalOutputTokens + :output, " +
            "totalCachedTokens = totalCachedTokens + :cached, " +
            "totalCacheWriteTokens = totalCacheWriteTokens + :cacheWrite, " +
            "requestCount = requestCount + 1, lastInputTokens = :input WHERE id = :id"
    )
    suspend fun addUsage(id: String, input: Long, output: Long, cached: Long, cacheWrite: Long)

    @Query("UPDATE sessions SET compactionSummary = :summary, compactionBefore = :before WHERE id = :id")
    suspend fun setCompaction(id: String, summary: String, before: Long)

    @Query("UPDATE sessions SET pendingPlan = :plan WHERE id = :id")
    suspend fun setPendingPlan(id: String, plan: String?)

    @Delete
    suspend fun deleteSession(session: SessionEntity)

    @Query("DELETE FROM messages WHERE sessionId = :sessionId")
    suspend fun deleteMessages(sessionId: String)

    @Query("DELETE FROM checkpoints WHERE sessionId = :sessionId")
    suspend fun deleteCheckpoints(sessionId: String)

    // messages
    @Query("SELECT * FROM messages WHERE sessionId = :sessionId ORDER BY createdAt ASC, rowid ASC")
    fun messagesFlow(sessionId: String): Flow<List<MessageEntity>>

    @Query("SELECT createdAt, rowid AS rowId, turnId FROM messages WHERE sessionId = :sessionId ORDER BY createdAt DESC, rowid DESC LIMIT 1 OFFSET :offset")
    suspend fun recentMessagePosition(sessionId: String, offset: Int): MessagePosition?

    @Query("SELECT createdAt, rowid AS rowId, turnId FROM messages WHERE sessionId = :sessionId AND (createdAt < :at OR (createdAt = :at AND rowid < :rowId)) ORDER BY createdAt DESC, rowid DESC LIMIT 1 OFFSET :offset")
    suspend fun olderMessagePosition(sessionId: String, at: Long, rowId: Long, offset: Int): MessagePosition?

    @Query("SELECT createdAt, rowid AS rowId, turnId FROM messages WHERE sessionId = :sessionId AND id = :messageId")
    suspend fun messagePosition(sessionId: String, messageId: String): MessagePosition?

    @Query("SELECT createdAt, rowid AS rowId, turnId FROM messages WHERE sessionId = :sessionId AND turnId = :turnId ORDER BY createdAt ASC, rowid ASC LIMIT 1")
    suspend fun firstMessageInTurn(sessionId: String, turnId: String): MessagePosition?

    @Query("SELECT * FROM messages WHERE sessionId = :sessionId AND (createdAt > :at OR (createdAt = :at AND rowid >= :rowId)) ORDER BY createdAt ASC, rowid ASC")
    fun messagesFromPositionFlow(sessionId: String, at: Long, rowId: Long): Flow<List<MessageEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM messages WHERE sessionId = :sessionId AND (createdAt < :at OR (createdAt = :at AND rowid < :rowId)))")
    fun hasOlderMessagesFlow(sessionId: String, at: Long, rowId: Long): Flow<Boolean>

    @Query("SELECT * FROM messages WHERE sessionId = :sessionId ORDER BY createdAt ASC, rowid ASC")
    suspend fun messages(sessionId: String): List<MessageEntity>

    @Query("SELECT text FROM messages WHERE sessionId = :sessionId AND role = 'TOOL' AND toolCallId = :toolCallId ORDER BY createdAt DESC, rowid DESC LIMIT 1")
    suspend fun toolOutput(sessionId: String, toolCallId: String): String?

    @Query("SELECT id FROM messages WHERE sessionId = :sessionId ORDER BY createdAt ASC, rowid ASC")
    suspend fun messageIds(sessionId: String): List<String>

    @Query("SELECT MAX(createdAt) FROM messages WHERE sessionId = :sessionId")
    suspend fun lastMessageAt(sessionId: String): Long?

    @Query("SELECT * FROM messages WHERE sessionId = :sessionId AND createdAt >= :since ORDER BY createdAt ASC, rowid ASC")
    suspend fun messagesSince(sessionId: String, since: Long): List<MessageEntity>

    @Query("SELECT MIN(createdAt) FROM messages WHERE sessionId = :sessionId AND createdAt >= :since")
    suspend fun firstMessageSince(sessionId: String, since: Long): Long?

    @Insert
    suspend fun insertMessage(message: MessageEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertChatAnswerVersion(version: ChatAnswerVersionEntity)

    @Query("SELECT * FROM chat_answer_versions WHERE sessionId = :sessionId ORDER BY createdAt, id")
    fun chatAnswerVersions(sessionId: String): Flow<List<ChatAnswerVersionEntity>>

    @Query("SELECT * FROM chat_answer_versions WHERE sessionId = :sessionId AND id = :id")
    suspend fun chatAnswerVersion(sessionId: String, id: String): ChatAnswerVersionEntity?

    @Query("DELETE FROM chat_answer_versions WHERE sessionId = :sessionId")
    suspend fun deleteChatAnswerVersions(sessionId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAnswer(answer: SavedAnswerEntity)

    @Query("DELETE FROM saved_answers WHERE messageId = :messageId")
    suspend fun unsaveAnswer(messageId: String)

    @Query("DELETE FROM saved_answers WHERE sessionId = :sessionId")
    suspend fun deleteSavedAnswers(sessionId: String)

    @Query("SELECT messageId FROM saved_answers WHERE sessionId = :sessionId")
    fun savedAnswerIds(sessionId: String): Flow<List<String>>

    @Query("SELECT messageId, sessionId, substr(text, 1, 1200) AS excerpt, answeredAt, savedAt FROM saved_answers ORDER BY savedAt DESC")
    fun savedAnswers(): Flow<List<SavedAnswerRow>>

    @Query("SELECT * FROM saved_answers WHERE messageId = :messageId")
    suspend fun savedAnswer(messageId: String): SavedAnswerEntity?

    @Query("SELECT * FROM messages WHERE sessionId = :sessionId AND turnId = :turnId AND role = 'ASSISTANT' AND toolCallsJson != '[]'")
    suspend fun toolMessagesForTurn(sessionId: String, turnId: String): List<MessageEntity>

    @Query("UPDATE messages SET toolCallsJson = :calls WHERE id = :messageId")
    suspend fun updateToolCalls(messageId: String, calls: String)

    @Query("UPDATE messages SET text = :text WHERE id = :messageId")
    suspend fun updateMessageText(messageId: String, text: String)

    @Query("SELECT EXISTS(SELECT 1 FROM messages WHERE id = :messageId)")
    suspend fun messageExists(messageId: String): Boolean

    @Query("SELECT id FROM messages WHERE sessionId = :sessionId ORDER BY createdAt DESC, rowid DESC LIMIT 1")
    suspend fun lastMessageId(sessionId: String): String?

    /** Deletes [messageId] and every message after it in the session. */
    @Query(
        "DELETE FROM messages WHERE sessionId = :sessionId AND (createdAt > " +
            "(SELECT createdAt FROM messages WHERE id = :messageId AND sessionId = :sessionId) " +
            "OR (createdAt = (SELECT createdAt FROM messages WHERE id = :messageId AND sessionId = :sessionId) " +
            "AND rowid >= (SELECT rowid FROM messages WHERE id = :messageId AND sessionId = :sessionId)))",
    )
    suspend fun deleteMessagesFrom(sessionId: String, messageId: String): Int

    // History tools search titles as well as visible messages, without loading full transcripts.
    @Query("SELECT m.* FROM messages m JOIN sessions s ON s.id = m.sessionId " +
        "WHERE (m.rowid IN (SELECT docid FROM message_fts WHERE text MATCH :match) OR s.title LIKE :title ESCAPE '\\') " +
        "AND m.role IN ('USER', 'ASSISTANT') AND m.toolCallId IS NULL AND m.text != '' " +
        "AND m.id NOT LIKE 'internal-chat-continuation-%' ORDER BY m.createdAt DESC, m.rowid DESC LIMIT :limit OFFSET :offset")
    suspend fun searchRecallFts(match: String, title: String, limit: Int, offset: Int): List<MessageEntity>

    @Query("SELECT m.* FROM messages m JOIN sessions s ON s.id = m.sessionId " +
        "WHERE (m.text LIKE :pattern ESCAPE '\\' OR s.title LIKE :pattern ESCAPE '\\') " +
        "AND m.role IN ('USER', 'ASSISTANT') AND m.toolCallId IS NULL AND m.text != '' " +
        "AND m.id NOT LIKE 'internal-chat-continuation-%' ORDER BY m.createdAt DESC, m.rowid DESC LIMIT :limit OFFSET :offset")
    suspend fun searchRecallLike(pattern: String, limit: Int, offset: Int): List<MessageEntity>

    // chat search
    @Query(
        "SELECT m.* FROM message_fts f JOIN messages m ON m.rowid = f.docid " +
            "WHERE f.text MATCH :match AND m.id NOT LIKE 'internal-chat-continuation-%' ORDER BY m.createdAt DESC LIMIT :limit"
    )
    suspend fun searchFts(match: String, limit: Int): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE text LIKE :pattern ESCAPE '\\' AND id NOT LIKE 'internal-chat-continuation-%' ORDER BY createdAt DESC LIMIT :limit")
    suspend fun searchLike(pattern: String, limit: Int): List<MessageEntity>

    @Query(
        "SELECT m.* FROM message_fts f JOIN messages m ON m.rowid = f.docid " +
            "WHERE f.text MATCH :match AND m.sessionId = :sessionId AND m.id NOT LIKE 'internal-chat-continuation-%' ORDER BY m.createdAt ASC LIMIT :limit"
    )
    suspend fun searchFtsInSession(match: String, sessionId: String, limit: Int): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE text LIKE :pattern ESCAPE '\\' AND sessionId = :sessionId AND id NOT LIKE 'internal-chat-continuation-%' ORDER BY createdAt ASC LIMIT :limit")
    suspend fun searchLikeInSession(pattern: String, sessionId: String, limit: Int): List<MessageEntity>

    @Query("SELECT * FROM sessions WHERE id IN (:ids)")
    suspend fun sessionsByIds(ids: List<String>): List<SessionEntity>

    /** Chats that were created but never used: no messages, no requests, no summary or plan. */
    @Query("SELECT * FROM sessions WHERE requestCount = 0 AND compactionSummary = '' AND pendingPlan IS NULL " +
        "AND NOT EXISTS (SELECT 1 FROM messages WHERE messages.sessionId = sessions.id)")
    suspend fun untouchedSessions(): List<SessionEntity>

    // chat backup (export/import)
    @Query("SELECT * FROM sessions ORDER BY createdAt ASC")
    suspend fun allSessions(): List<SessionEntity>

    @Query("SELECT id FROM sessions")
    suspend fun allSessionIds(): List<String>

    @Query("SELECT * FROM messages ORDER BY sessionId, createdAt ASC, rowid ASC")
    suspend fun allMessages(): List<MessageEntity>

    /** Batch insert for restored chats; IGNORE keeps a partial collision from aborting the import. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertImportedMessages(messages: List<MessageEntity>)

    // user-made projects
    @Query("SELECT * FROM work_projects ORDER BY createdAt DESC")
    fun workProjectsFlow(): Flow<List<WorkProjectEntity>>

    @Query("SELECT * FROM work_projects WHERE id = :id")
    suspend fun workProject(id: String): WorkProjectEntity?

    @Insert
    suspend fun insertWorkProject(project: WorkProjectEntity)

    @Query("UPDATE work_projects SET name = :name WHERE id = :id")
    suspend fun renameWorkProject(id: String, name: String)

    @Query("UPDATE work_projects SET chatNamePattern = :pattern WHERE id = :id")
    suspend fun setWorkProjectChatNames(id: String, pattern: String?)

    @Query("UPDATE work_projects SET selectionJson = :selection WHERE id = :id")
    suspend fun setWorkProjectSelection(id: String, selection: String)

    @Query("DELETE FROM work_projects WHERE id = :id")
    suspend fun deleteWorkProject(id: String)

    @Query("SELECT * FROM sessions WHERE workProjectId = :id")
    suspend fun workProjectSessions(id: String): List<SessionEntity>

    @Query("UPDATE sessions SET workProjectId = :workProjectId WHERE id = :id")
    suspend fun setSessionWorkProject(id: String, workProjectId: String?)

    @Query("SELECT * FROM sessions WHERE workProjectId IS NULL AND workspaceSelectionJson IS NOT NULL")
    suspend fun unfiledSelectionSessions(): List<SessionEntity>

    // workspaces
    @Query("SELECT * FROM projects ORDER BY lastUsedAt DESC")
    fun projectsFlow(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun project(id: String): ProjectEntity?

    @Insert
    suspend fun insertProject(project: ProjectEntity)

    @Query("UPDATE projects SET kind = :kind, uri = :uri WHERE id = :id")
    suspend fun setProjectLocation(id: String, kind: String, uri: String)

    @Query("UPDATE projects SET lastUsedAt = :at WHERE id = :id")
    suspend fun touchProject(id: String, at: Long)

    @Query("UPDATE projects SET name = :name WHERE id = :id")
    suspend fun renameProject(id: String, name: String)

    @Delete
    suspend fun deleteProject(project: ProjectEntity)

    // checkpoints
    @Insert
    suspend fun insertCheckpoint(checkpoint: CheckpointEntity)

    @Query("SELECT * FROM checkpoints WHERE sessionId = :sessionId AND turnId = :turnId ORDER BY createdAt DESC")
    suspend fun checkpointsForTurn(sessionId: String, turnId: String): List<CheckpointEntity>

    @Query("SELECT DISTINCT turnId FROM checkpoints WHERE sessionId = :sessionId")
    suspend fun turnsWithCheckpoints(sessionId: String): List<String>

    /** Checkpointed turns in chronological order of their first snapshot. */
    @Query(
        "SELECT turnId AS turnId, MIN(createdAt) AS firstAt FROM checkpoints " +
            "WHERE sessionId = :sessionId GROUP BY turnId ORDER BY firstAt ASC"
    )
    suspend fun checkpointTurnsOrdered(sessionId: String): List<TurnFirstPojo>

    /** Per-turn "+N −M" stats for the undo preview; file_edits rows. */
    @Query("SELECT * FROM file_edits WHERE sessionId = :sessionId AND turnId IN (:turnIds)")
    suspend fun fileEditsForTurns(sessionId: String, turnIds: List<String>): List<FileEditEntity>

    @Query("DELETE FROM file_edits WHERE sessionId = :sessionId AND turnId IN (:turnIds)")
    suspend fun deleteFileEditsForTurns(sessionId: String, turnIds: List<String>)

    @Query("DELETE FROM checkpoints WHERE sessionId = :sessionId AND turnId = :turnId")
    suspend fun deleteCheckpoints(sessionId: String, turnId: String)

    @Delete
    suspend fun deleteCheckpoint(checkpoint: CheckpointEntity)

    // snippets
    @Query("SELECT * FROM snippets ORDER BY name ASC")
    fun snippetsFlow(): Flow<List<SnippetEntity>>

    @Query("SELECT * FROM snippets ORDER BY name ASC")
    suspend fun allSnippets(): List<SnippetEntity>

    @Insert
    suspend fun insertSnippet(snippet: SnippetEntity)

    @Delete
    suspend fun deleteSnippet(snippet: SnippetEntity)

    @Query("SELECT * FROM usage_events WHERE sessionId = :sessionId ORDER BY rowId")
    fun usageEventsForSession(sessionId: String): Flow<List<UsageEventEntity>>

    // ── 次世代 B：経験・知識・タスクの評価 ──
    @androidx.room.Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insertExperience(e: ExperienceEntity): Long

    @Query("SELECT * FROM experiences ORDER BY createdAt DESC LIMIT :limit")
    suspend fun recentExperiences(limit: Int): List<ExperienceEntity>

    @Query("SELECT COUNT(*) FROM experiences WHERE taskId = :taskId")
    suspend fun experienceCount(taskId: String): Int

    @androidx.room.Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsertKnowledge(k: KnowledgeEntity)

    @androidx.room.Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insertLink(l: MemoryLinkEntity): Long

    @androidx.room.Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insertRunEvent(e: RunEventEntity): Long

    @Query("SELECT * FROM run_events WHERE startedAt >= :since ORDER BY startedAt")
    suspend fun runEventsSince(since: Long): List<RunEventEntity>

    @Query("SELECT COUNT(*) FROM guard_events WHERE taskId = :taskId")
    suspend fun guardCountForTask(taskId: String): Int

    /** 評価基盤：確認の結果（追加だけ）。 */
    @androidx.room.Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insertOutcomeEvent(e: OutcomeEventEntity): Long

    @Query("SELECT * FROM outcome_events WHERE at >= :since ORDER BY at")
    suspend fun outcomeEventsSince(since: Long): List<OutcomeEventEntity>

    @androidx.room.Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insertGuardEvent(e: GuardEventEntity): Long

    /** 拒否の後に移れたことだけを書く（まだ書かれていないときだけ）。 */
    @Query("UPDATE guard_events SET recoveredCalls = :calls, recoveredAt = :at WHERE id = :id AND recoveredCalls IS NULL")
    suspend fun setGuardRecovered(id: String, calls: Int, at: Long): Int

    @Query("SELECT * FROM guard_events WHERE at >= :since ORDER BY at")
    suspend fun guardEventsSince(since: Long): List<GuardEventEntity>

    @Query("SELECT * FROM error_records WHERE occurredAt >= :since")
    suspend fun errorRecordsSince(since: Long): List<ErrorRecordEntity>

    /** 予測は追加だけ（同じ id は無視）。予測の列を変える更新は置かない。 */
    @androidx.room.Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insertPrediction(p: PredictionEntity): Long

    @Query("SELECT * FROM predictions WHERE taskId = :taskId")
    suspend fun predictionsForTask(taskId: String): List<PredictionEntity>

    /** 結果は 1 回だけ書く（actual が空のときだけ）。 */
    @Query("UPDATE predictions SET actual = :actual, evaluatedAt = :at WHERE id = :id AND actual IS NULL")
    suspend fun setPredictionActual(id: String, actual: Double, at: Long)

    @Query("SELECT * FROM predictions ORDER BY madeAt DESC LIMIT :limit")
    suspend fun recentPredictions(limit: Int): List<PredictionEntity>

    @Query("SELECT * FROM memory_links WHERE fromId IN (:ids) OR toId IN (:ids)")
    suspend fun linksTouching(ids: List<String>): List<MemoryLinkEntity>

    @Query("SELECT COUNT(*) FROM memory_links")
    suspend fun linkCount(): Int

    @Query("SELECT * FROM memory_links WHERE relation = :relation ORDER BY createdAt DESC LIMIT :limit")
    suspend fun linksByRelation(relation: String, limit: Int): List<MemoryLinkEntity>

    @Query("SELECT relation || '=' || COUNT(*) FROM memory_links GROUP BY relation")
    suspend fun linkCountsByRelation(): List<String>

    @androidx.room.Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsertRetrieval(r: RetrievalEntity)

    @Query("SELECT * FROM retrievals WHERE taskId = :taskId ORDER BY createdAt DESC LIMIT 1")
    suspend fun lastRetrieval(taskId: String): RetrievalEntity?

    @Query("UPDATE retrievals SET outcome = :outcome WHERE taskId = :taskId AND outcome IS NULL")
    suspend fun setRetrievalOutcome(taskId: String, outcome: String)

    @Query("SELECT * FROM retrievals ORDER BY createdAt DESC LIMIT :limit")
    suspend fun recentRetrievals(limit: Int): List<RetrievalEntity>

    @Query("UPDATE experiences SET verifyPassedFirst = :value WHERE id = :id")
    suspend fun setExperienceFirstPass(id: String, value: Boolean)

    @Query("UPDATE experiences SET outcome = :outcome WHERE id = :id")
    suspend fun setExperienceOutcome(id: String, outcome: String)

    @Query("DELETE FROM knowledge WHERE id = :id")
    suspend fun deleteKnowledge(id: String)

    @Query("SELECT * FROM knowledge WHERE id = :id")
    suspend fun knowledge(id: String): KnowledgeEntity?

    @Query("SELECT * FROM knowledge ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun allKnowledge(limit: Int): List<KnowledgeEntity>

    @Query("SELECT * FROM knowledge WHERE status != 'RETIRED' ORDER BY confidence DESC, updatedAt DESC LIMIT :limit")
    suspend fun activeKnowledge(limit: Int): List<KnowledgeEntity>

    @androidx.room.Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsertTaskMeta(m: TaskMetaEntity)

    @Query("SELECT * FROM task_meta WHERE taskId = :taskId")
    suspend fun taskMeta(taskId: String): TaskMetaEntity?

    /** 進捗の画面：全作業の種類・優先度の材料をまとめて読む。 */
    @Query("SELECT * FROM task_meta")
    suspend fun allTaskMeta(): List<TaskMetaEntity>

    @Query("SELECT * FROM work_tasks WHERE progressState IN ('完了', '失敗') ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun recentFinishedTasks(limit: Int): List<WorkTaskEntity>

    /** 使用量の日次のまとめ用（12/17）。 */
    @Query("SELECT * FROM usage_events WHERE createdAt >= :since ORDER BY rowId")
    suspend fun usageEventsSince(since: Long): List<UsageEventEntity>

    // usage events (per-model attribution)
    @Insert
    suspend fun insertUsageEvent(event: UsageEventEntity)

    @Query(
        "SELECT sessionId, providerName, model, SUM(inputTokens) AS inputTokens, " +
            "SUM(outputTokens) AS outputTokens, SUM(cachedTokens) AS cachedTokens, " +
            "SUM(cacheWriteTokens) AS cacheWriteTokens, " +
            "SUM(CASE WHEN " + PEAK_WINDOW_SQL + " THEN inputTokens ELSE 0 END) AS peakInputTokens, " +
            "SUM(CASE WHEN " + PEAK_WINDOW_SQL + " THEN outputTokens ELSE 0 END) AS peakOutputTokens, " +
            "SUM(CASE WHEN " + PEAK_WINDOW_SQL + " THEN cachedTokens ELSE 0 END) AS peakCachedTokens, " +
            "SUM(CASE WHEN " + PEAK_WINDOW_SQL + " THEN cacheWriteTokens ELSE 0 END) AS peakCacheWriteTokens, " +
            "COUNT(*) AS requests " +
            "FROM usage_events WHERE createdAt >= :since AND createdAt < :until " +
            "GROUP BY sessionId, providerName, model"
    )
    fun statsUsageBetween(since: Long, until: Long): Flow<List<StatsUsagePojo>>

    @Query(
        "SELECT providerName, model, SUM(inputTokens) AS inputTokens, " +
            "SUM(outputTokens) AS outputTokens, SUM(cachedTokens) AS cachedTokens, " +
            "SUM(cacheWriteTokens) AS cacheWriteTokens, " +
            "SUM(CASE WHEN " + PEAK_WINDOW_SQL + " THEN inputTokens ELSE 0 END) AS peakInputTokens, " +
            "SUM(CASE WHEN " + PEAK_WINDOW_SQL + " THEN outputTokens ELSE 0 END) AS peakOutputTokens, " +
            "SUM(CASE WHEN " + PEAK_WINDOW_SQL + " THEN cachedTokens ELSE 0 END) AS peakCachedTokens, " +
            "SUM(CASE WHEN " + PEAK_WINDOW_SQL + " THEN cacheWriteTokens ELSE 0 END) AS peakCacheWriteTokens, " +
            "COUNT(*) AS requests " +
            "FROM usage_events WHERE createdAt >= :since " +
            "GROUP BY providerName, model ORDER BY (SUM(inputTokens) + SUM(outputTokens)) DESC"
    )
    fun usageByModelSince(since: Long): Flow<List<ModelUsagePojo>>

    @Query(
        "SELECT providerName, model, SUM(inputTokens) AS inputTokens, " +
            "SUM(outputTokens) AS outputTokens, SUM(cachedTokens) AS cachedTokens, " +
            "SUM(cacheWriteTokens) AS cacheWriteTokens, " +
            "SUM(CASE WHEN " + PEAK_WINDOW_SQL + " THEN inputTokens ELSE 0 END) AS peakInputTokens, " +
            "SUM(CASE WHEN " + PEAK_WINDOW_SQL + " THEN outputTokens ELSE 0 END) AS peakOutputTokens, " +
            "SUM(CASE WHEN " + PEAK_WINDOW_SQL + " THEN cachedTokens ELSE 0 END) AS peakCachedTokens, " +
            "SUM(CASE WHEN " + PEAK_WINDOW_SQL + " THEN cacheWriteTokens ELSE 0 END) AS peakCacheWriteTokens, " +
            "COUNT(*) AS requests " +
            "FROM usage_events WHERE sessionId = :sessionId " +
            "GROUP BY providerName, model ORDER BY (SUM(inputTokens) + SUM(outputTokens)) DESC"
    )
    fun usageByModelForSession(sessionId: String): Flow<List<ModelUsagePojo>>

    @Query("SELECT * FROM usage_events WHERE sessionId = :sessionId AND createdAt <= :upToCreatedAt ORDER BY createdAt ASC")
    suspend fun usageEventsForSessionUpTo(sessionId: String, upToCreatedAt: Long): List<UsageEventEntity>

    @Insert
    suspend fun insertUsageEvents(events: List<UsageEventEntity>)

    @Query("DELETE FROM usage_events WHERE sessionId = :sessionId")
    suspend fun deleteUsageEvents(sessionId: String)

    // file edits (diff chips in chat)
    @Insert
    suspend fun insertFileEdit(edit: FileEditEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCodeActivity(activity: CodeActivityEntity)

    @Query("SELECT COALESCE(SUM(added), 0) AS added, COALESCE(SUM(removed), 0) AS removed, COUNT(DISTINCT fileKey) AS files, COUNT(*) AS edits FROM code_activity WHERE createdAt >= :since AND createdAt < :until")
    fun codeActivityBetween(since: Long, until: Long): Flow<CodeActivityTotals>

    @Query("SELECT * FROM file_edits WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    fun fileEditsFlow(sessionId: String): Flow<List<FileEditEntity>>

    @Query("DELETE FROM file_edits WHERE sessionId = :sessionId")
    suspend fun deleteFileEdits(sessionId: String)

    // memories
    @Query("SELECT * FROM memories ORDER BY pinned DESC, updatedAt DESC")
    fun memoriesFlow(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories ORDER BY pinned DESC, updatedAt DESC")
    suspend fun allMemories(): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE enabled = 1 AND consolidatedInto IS NULL AND (scope = 'GLOBAL' OR (scope = 'PROJECT' AND projectId = :projectId)) ORDER BY pinned DESC, lastUsedAt DESC, updatedAt DESC")
    suspend fun activeMemories(projectId: String?): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE enabled = 1 AND consolidatedInto IS NULL")
    suspend fun enabledMemories(): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE lower(text) = lower(:text) AND scope = :scope AND ((projectId IS NULL AND :projectId IS NULL) OR projectId = :projectId) LIMIT 1")
    suspend fun findMemory(text: String, scope: String, projectId: String?): MemoryEntity?

    @Query("SELECT * FROM memories WHERE id = :id")
    suspend fun memory(id: String): MemoryEntity?

    @Query("SELECT projectId FROM sessions WHERE id = :id")
    suspend fun projectIdForSession(id: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemory(memory: MemoryEntity)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteMemory(id: String)

    @Query("DELETE FROM memories")
    suspend fun deleteAllMemories()

    @Query("UPDATE memories SET enabled = :enabled, updatedAt = :now WHERE id = :id")
    suspend fun setMemoryEnabled(id: String, enabled: Boolean, now: Long)

    @Query("UPDATE memories SET pinned = :pinned, updatedAt = :now WHERE id = :id")
    suspend fun setMemoryPinned(id: String, pinned: Boolean, now: Long)

    @Query("UPDATE memories SET lastUsedAt = :now, useCount = useCount + 1 WHERE id IN (:ids)")
    suspend fun markMemoriesUsed(ids: List<String>, now: Long)

    @Query("UPDATE memories SET text = :text, category = :category, scope = :scope, projectId = :projectId, updatedAt = :now WHERE id = :id")
    suspend fun updateMemory(id: String, text: String, category: String, scope: String, projectId: String?, now: Long)

    @Query("UPDATE memories SET consolidatedInto = :summaryId WHERE id IN (:ids)")
    suspend fun consolidateMemories(ids: List<String>, summaryId: String)

    @Query("UPDATE memories SET consolidatedInto = NULL WHERE consolidatedInto = :summaryId")
    suspend fun restoreConsolidatedMemories(summaryId: String)

    // session file changes (GitHub-style "Files changed" per chat)
    @Query(
        "SELECT * FROM session_file_changes WHERE sessionId = :sessionId " +
            "ORDER BY updatedAt DESC"
    )
    fun sessionFileChangesFlow(sessionId: String): Flow<List<SessionFileChangeEntity>>

    @Query("SELECT * FROM session_file_changes WHERE sessionId = :sessionId AND relPath = :relPath")
    suspend fun sessionFileChange(sessionId: String, relPath: String): SessionFileChangeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSessionFileChange(change: SessionFileChangeEntity)

    @Query("DELETE FROM session_file_changes WHERE sessionId = :sessionId")
    suspend fun deleteSessionFileChanges(sessionId: String)

    // === Work Events ===
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWorkEvent(event: WorkEventEntity)

    @Query("SELECT * FROM work_events WHERE sessionId = :sessionId ORDER BY eventTimestamp ASC, rowid ASC")
    suspend fun getWorkEvents(sessionId: String): List<WorkEventEntity>

    @Query("SELECT * FROM work_events WHERE eventTimestamp >= :fromTs AND eventTimestamp <= :toTs ORDER BY eventTimestamp ASC")
    suspend fun getWorkEventsByTimeRange(fromTs: Long, toTs: Long): List<WorkEventEntity>

    @Query("SELECT * FROM work_events WHERE dedupKey = :dedupKey LIMIT 1")
    suspend fun getWorkEventByDedupKey(dedupKey: String): WorkEventEntity?

    @Query("SELECT * FROM work_events WHERE eventType = :eventType ORDER BY eventTimestamp ASC")
    suspend fun getWorkEventsByType(eventType: String): List<WorkEventEntity>

    /**
     * 同一 eventTimestamp の行を rowid 順に確定させるため、rowid もソートキーに含める。
     * 同一ミリ秒に hit/clear が記録されても「最後の 1 件」が一意に定まる。
     */
    @Query("SELECT * FROM work_events WHERE eventType = :eventType ORDER BY eventTimestamp ASC, rowid ASC")
    suspend fun getWorkEventsByTypeOrdered(eventType: String): List<WorkEventEntity>

    @Query("SELECT * FROM work_events WHERE eventType = 'api_request' AND eventTimestamp >= :fromTs AND eventTimestamp <= :toTs ORDER BY eventTimestamp ASC")
    suspend fun getApiRequestEvents(fromTs: Long, toTs: Long): List<WorkEventEntity>

    @Query("SELECT COUNT(*) FROM work_events WHERE eventType = 'api_request' AND eventTimestamp >= :fromTs AND eventTimestamp <= :toTs")
    suspend fun countApiRequestEvents(fromTs: Long, toTs: Long): Int

    // === Work Sessions ===
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkSession(session: WorkSessionEntity)

    @Query("SELECT * FROM work_sessions WHERE id = :id")
    suspend fun getWorkSession(id: String): WorkSessionEntity?

    @Query("SELECT * FROM work_sessions WHERE chatSessionId = :chatSessionId ORDER BY startedAt DESC")
    suspend fun getWorkSessionsByChat(chatSessionId: String): List<WorkSessionEntity>

    @Query("SELECT * FROM work_sessions WHERE status != 'finished' AND (chatSessionId = :chatSessionId OR :chatSessionId IS NULL) ORDER BY startedAt DESC")
    suspend fun getUnfinishedSessions(chatSessionId: String?): List<WorkSessionEntity>

    // === Work States ===
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkState(state: WorkStateEntity)

    @Query("SELECT * FROM work_states WHERE sessionId = :sessionId")
    suspend fun getWorkState(sessionId: String): WorkStateEntity?

    // === Judgments ===
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertJudgment(judgment: JudgmentEntity)

    @Query("SELECT * FROM judgments WHERE sessionId = :sessionId ORDER BY judgmentAt ASC")
    suspend fun getJudgments(sessionId: String): List<JudgmentEntity>

    @Query("SELECT * FROM judgments WHERE judgmentAt >= :fromTs AND judgmentAt <= :toTs ORDER BY judgmentAt ASC")
    suspend fun getJudgmentsByTimeRange(fromTs: Long, toTs: Long): List<JudgmentEntity>

    // === 時系列統合ビュー ===
    @Query("""
        SELECT 'message' AS kind, id, sessionId, createdAt AS ts, role AS type, text AS detail
        FROM messages WHERE createdAt >= :fromTs AND createdAt <= :toTs
        UNION ALL
        SELECT 'work_event' AS kind, id, sessionId, eventTimestamp AS ts, eventType AS type, description AS detail
        FROM work_events WHERE eventTimestamp >= :fromTs AND eventTimestamp <= :toTs
        UNION ALL
        SELECT 'judgment' AS kind, id, sessionId, judgmentAt AS ts, 'judgment' AS type, judgmentText AS detail
        FROM judgments WHERE judgmentAt >= :fromTs AND judgmentAt <= :toTs
        ORDER BY ts ASC
    """)
    suspend fun getTimelineByTimeRange(fromTs: Long, toTs: Long): List<TimelineEntry>

    // === Work Tasks ===

    /**
     * 12/25 12:40 定期点検：REPLACE は既存行を削除してから入れ直すため、外部キーの ON DELETE CASCADE で
     * 子の作業（parentId）・実行の記録（task_executions）・その出来事（execution_events）まで消えていた
     * （中期目標を完了にすると下の作業が全部消える・動いている作業の実行の記録が消え、次の書き込みが
     * 「FOREIGN KEY constraint failed」で止まる：24h で 2 回・139 万トークン）。行を消さずに更新する Upsert にする。
     */
    @Upsert
    suspend fun insertWorkTask(task: WorkTaskEntity)

    /**
     * 同じ ID の行が無い場合だけ登録する。既存行は一切変更しない。
     * 戻り値は登録した行の rowId。既存行があり登録しなかった場合は -1。
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWorkTaskIfAbsent(task: WorkTaskEntity): Long

    @Query("SELECT * FROM work_tasks WHERE id = :id")
    suspend fun getWorkTask(id: String): WorkTaskEntity?

    @Query("SELECT * FROM work_tasks WHERE parentId = :parentId ORDER BY createdAt ASC")
    suspend fun getWorkTasks(parentId: String?): List<WorkTaskEntity>

    @Query("SELECT * FROM work_tasks ORDER BY phase NULLS LAST, createdAt ASC")
    suspend fun getAllWorkTasks(): List<WorkTaskEntity>

    @Query("SELECT * FROM work_tasks WHERE progressState != '完了' ORDER BY phase NULLS LAST, createdAt ASC")
    suspend fun getUnfinishedWorkTasks(): List<WorkTaskEntity>

    @Query("SELECT * FROM work_tasks WHERE phase = :phase ORDER BY createdAt ASC")
    suspend fun getWorkTasksByPhase(phase: Int): List<WorkTaskEntity>

    @Query("UPDATE work_tasks SET progressState = :progressState, updatedAt = :now, completedAt = :completedAt WHERE id = :id")
    suspend fun updateWorkTaskProgress(id: String, progressState: String, now: Long, completedAt: Long?)

    @Query("UPDATE work_tasks SET sessionId = :sessionId, updatedAt = :now WHERE id = :id")
    suspend fun associateWorkTaskSession(id: String, sessionId: String, now: Long)

    /** セッションID に紐付く最新の作業タスクを取得する（セッション単位の retryCount 同期用）。 */
    @Query("SELECT * FROM work_tasks WHERE sessionId = :sessionId ORDER BY createdAt DESC LIMIT 1")
    suspend fun getWorkTaskBySessionId(sessionId: String): WorkTaskEntity?

    /** 原子的に実行権を取得する。更新行数が 0 なら既に実行中/完了済み。 */
    @Query("UPDATE work_tasks SET progressState = '進行中', updatedAt = :now WHERE id = :id AND progressState IN ('未着手','中断') AND (retryAfter IS NULL OR retryAfter <= :now)")
    suspend fun claimWorkTask(id: String, now: Long): Int

    /** 再試行可能時刻を設定する（API制限等の待機用）。 */
    @Query("UPDATE work_tasks SET retryAfter = :retryAfter, updatedAt = :now WHERE id = :id")
    suspend fun setWorkTaskRetryAfter(id: String, retryAfter: Long, now: Long)

    /** 前回の実行結果（検証の失敗理由など）を記録する。次の再開プロンプトに載せる。 */
    @Query("UPDATE work_tasks SET interruptionReason = :reason, updatedAt = :now WHERE id = :id")
    suspend fun setWorkTaskInterruptionReason(id: String, reason: String?, now: Long)

    /** プロセス終了後の "進行中" タスクを "中断" に戻す（復旧用）。 */
    @Query("UPDATE work_tasks SET progressState = '中断', updatedAt = :now WHERE progressState = '進行中'")
    suspend fun resetStaleInProgress(now: Long)

    /**
     * プロセス終了で残った実行中マーカーを解除する（復旧用）。
     * 実行中状態は永続的な二重再開防止にのみ使うため、起動時に必ず落とす。
     */
    @Query("UPDATE work_tasks SET runState = NULL, updatedAt = :now WHERE runState = 'running'")
    suspend fun resetStaleRunning(now: Long)

    /** 実行中マーカーを立てる。既に running のタスクは 0 行 = 二重実行を防ぐ。 */
    @Query("UPDATE work_tasks SET runState = 'running', updatedAt = :now WHERE id = :id AND (runState IS NULL OR runState != 'running')")
    suspend fun markWorkTaskRunning(id: String, now: Long): Int

    /** 実行中マーカーを解除する。 */
    @Query("UPDATE work_tasks SET runState = NULL, updatedAt = :now WHERE id = :id")
    suspend fun clearWorkTaskRunning(id: String, now: Long)

    /** 通算再試行回数を DB に保存する（プロセス再起動を跨いで上限を維持する）。 */
    @Query("UPDATE work_tasks SET retryCount = :retryCount, updatedAt = :now WHERE id = :id")
    suspend fun setWorkTaskRetryCount(id: String, retryCount: Int, now: Long)

    /**
     * 通算再試行回数を条件付きで更新する。
     * 現在の値が expectedCount と一致する場合のみ newCount に更新し、更新行数を返す。
     * 複数の next() が同時に実行された場合の二重加算を防止する。
     */
    @Query("""
        UPDATE work_tasks
        SET retryCount = :newCount, updatedAt = :now
        WHERE id = :id AND retryCount = :expectedCount
    """)
    suspend fun setWorkTaskRetryCountIfExpected(id: String, expectedCount: Int, newCount: Int, now: Long): Int

    /** 再開試行回数を DB に保存する。 */
    @Query("UPDATE work_tasks SET resumptionAttemptCount = :count, updatedAt = :now WHERE id = :id")
    suspend fun setWorkTaskResumptionAttemptCount(id: String, count: Int, now: Long)

    /** サーキットブレーカー状態を DB に保存する。 */
    @Query("UPDATE work_tasks SET resumptionCircuitBreaker = :state, updatedAt = :now WHERE id = :id")
    suspend fun setWorkTaskResumptionCircuitBreaker(id: String, state: String?, now: Long)

    /**
     * Lease を取得する。所有者が null または期限切れであり、かつ進捗状態が
     * 未着手/中断 の場合のみ取得成功（更新行数 1）。
     * 所有者ID、有効期限、進捗状態（進行中）を原子的に設定する。
     */
    @Query("""
        UPDATE work_tasks
        SET leaseOwnerId = :ownerId, leaseExpiresAt = :expiresAt,
            progressState = '進行中', updatedAt = :now
        WHERE id = :taskId
          AND (leaseOwnerId IS NULL OR leaseExpiresAt IS NULL OR leaseExpiresAt <= :now)
          AND progressState IN ('未着手', '中断')
          AND (retryAfter IS NULL OR retryAfter <= :now)
    """)
    suspend fun acquireLease(taskId: String, ownerId: String, expiresAt: Long, now: Long): Int

    /**
     * Lease を解放する。所有者ID が一致する場合のみ解放し、再開処理フラグもリセットする（更新行数 1）。
     */
    @Query("""
        UPDATE work_tasks
        SET leaseOwnerId = NULL, leaseExpiresAt = NULL, resumptionInProgress = 0, updatedAt = :now
        WHERE id = :taskId AND leaseOwnerId = :ownerId
    """)
    suspend fun releaseLease(taskId: String, ownerId: String, now: Long): Int

    /**
     * Lease の有効期限を延長する。所有者ID が一致する場合のみ延長（更新行数 1）。
     */
    @Query("""
        UPDATE work_tasks
        SET leaseExpiresAt = :expiresAt, updatedAt = :now
        WHERE id = :taskId AND leaseOwnerId = :ownerId
    """)
    suspend fun extendLease(taskId: String, ownerId: String, expiresAt: Long, now: Long): Int

    /**
     * 期限切れの Lease を回収する（所有者を null に戻し、進捗状態を「中断」に復旧する）。
     * プロセス終了などで所有者が生存しなくなった場合に安全に回収し、
     * 次回の Lease 取得条件（progressState IN ('未着手','中断')）を満たすようにする。
     * 実行中のタスク（leaseOwnerId IS NULL）は対象外のため、誤って中断状態に戻さない。
     */
    @Query("""
        UPDATE work_tasks
        SET leaseOwnerId = NULL, leaseExpiresAt = NULL, progressState = '中断', updatedAt = :now
        WHERE leaseOwnerId IS NOT NULL AND leaseExpiresAt IS NOT NULL AND leaseExpiresAt <= :now
    """)
    suspend fun reclaimExpiredLeases(now: Long): Int

    /**
     * すべての Lease を回収する（プロセス起動直後専用）。
     * 「進行中」だったタスクだけを「中断」に戻し、完了・失敗などの終端状態は変更しない。
     */
    @Query("""
        UPDATE work_tasks
        SET leaseOwnerId = NULL, leaseExpiresAt = NULL,
            progressState = CASE WHEN progressState = '進行中' THEN '中断' ELSE progressState END,
            updatedAt = :now
        WHERE leaseOwnerId IS NOT NULL
    """)
    suspend fun reclaimAllLeases(now: Long): Int

    /**
     * 再開処理実行中フラグを設定する。所有者ID が一致する場合のみ設定（更新行数 1）。
     */
    @Query("""
        UPDATE work_tasks
        SET resumptionInProgress = :flag, updatedAt = :now
        WHERE id = :taskId AND leaseOwnerId = :ownerId
    """)
    suspend fun setResumptionInProgress(taskId: String, ownerId: String, flag: Int, now: Long): Int

    /**
     * 再開処理実行中フラグを所有者チェックなしでリセットする（復旧・クリーンアップ用）。
     */
    @Query("""
        UPDATE work_tasks
        SET resumptionInProgress = 0, updatedAt = :now
        WHERE id = :taskId
    """)
    suspend fun clearResumptionFlags(taskId: String, now: Long): Int

    /**
     * 期限切れの Lease を持つタスクの再開処理中フラグをリセットする（復旧用）。
     */
    @Query("""
        UPDATE work_tasks
        SET resumptionInProgress = 0, updatedAt = :now
        WHERE resumptionInProgress = 1 AND leaseOwnerId IS NULL
    """)
    suspend fun resetStaleResumptionInProgress(now: Long): Int

    /**
     * 実行中（RUNNING）の TaskExecution 全てを EXIT_UNKNOWN にリセットする。
     * アプリ再起動時に、プロセスが生きていない可能性がある RUNNING 状態を結果未確定とする。
     */
    @Query("UPDATE task_executions SET executionState = 'EXIT_UNKNOWN', updatedAt = :now WHERE executionState = 'RUNNING'")
    suspend fun resetStaleTaskExecutions(now: Long)

    // === Task Execution ===

    /** 12/25：REPLACE だと既存の実行の出来事（execution_events）が CASCADE で消えるため Upsert にする。 */
    @Upsert
    suspend fun insertTaskExecution(execution: TaskExecutionEntity)

    @Query("SELECT * FROM task_executions WHERE id = :id")
    suspend fun getTaskExecution(id: String): TaskExecutionEntity?

    @Query("SELECT * FROM task_executions WHERE workTaskId = :workTaskId ORDER BY updatedAt DESC")
    suspend fun getTaskExecutionsByWorkTask(workTaskId: String): List<TaskExecutionEntity>

    @Query("SELECT * FROM task_executions WHERE commandFingerprint = :commandFingerprint ORDER BY updatedAt DESC")
    suspend fun getTaskExecutionsByFingerprint(commandFingerprint: String): List<TaskExecutionEntity>

    @Query("""
        SELECT * FROM task_executions
        WHERE workTaskId = :workTaskId AND executionState = 'RUNNING'
        ORDER BY updatedAt DESC LIMIT 1
    """)
    suspend fun getRunningTaskExecutionByWorkTask(workTaskId: String): TaskExecutionEntity?

    @Query("""
        SELECT * FROM task_executions
        WHERE commandFingerprint = :commandFingerprint AND workContextFingerprint = :workContextFingerprint
        ORDER BY updatedAt DESC LIMIT 1
    """)
    suspend fun getLatestTaskExecutionByFingerprintAndContext(
        commandFingerprint: String,
        workContextFingerprint: String,
    ): TaskExecutionEntity?

    @Query("""
        SELECT * FROM task_executions
        WHERE commandFingerprint = :commandFingerprint
        ORDER BY updatedAt DESC LIMIT 1
    """)
    suspend fun getLatestTaskExecutionByFingerprint(commandFingerprint: String): TaskExecutionEntity?

    @Query("""
        UPDATE task_executions
        SET executionState = :executionState,
            exitCode = :exitCode,
            exitCodeSource = :exitCodeSource,
            startedAt = :startedAt,
            lastOutputAt = :lastOutputAt,
            finishedAt = :finishedAt,
            elapsedTimeMs = :elapsedTimeMs,
            silentDurationMs = :silentDurationMs,
            timeoutAtMs = :timeoutAtMs,
            lastResult = :lastResult,
            lastFailureReason = :lastFailureReason,
            retryReason = :retryReason,
            nextAction = :nextAction,
            blockedReason = :blockedReason,
            executionCount = :executionCount,
            retryCount = :retryCount,
            updatedAt = :updatedAt
        WHERE id = :id
    """)
    suspend fun updateTaskExecution(
        id: String,
        executionState: String,
        exitCode: Int?,
        exitCodeSource: String,
        startedAt: Long?,
        lastOutputAt: Long?,
        finishedAt: Long?,
        elapsedTimeMs: Long,
        silentDurationMs: Long,
        timeoutAtMs: Long?,
        lastResult: String?,
        lastFailureReason: String?,
        retryReason: String?,
        nextAction: String?,
        blockedReason: String?,
        executionCount: Int,
        retryCount: Int,
        updatedAt: Long,
    )

    @Query("DELETE FROM task_executions WHERE workTaskId = :workTaskId")
    suspend fun deleteTaskExecutionsByWorkTask(workTaskId: String)

    // === Execution Event ===

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExecutionEvent(event: ExecutionEventEntity)

    @Query("SELECT * FROM execution_events WHERE taskExecutionId = :taskExecutionId ORDER BY eventTimestamp ASC")
    suspend fun getExecutionEvents(taskExecutionId: String): List<ExecutionEventEntity>

    @Query("DELETE FROM execution_events WHERE taskExecutionId = :taskExecutionId")
    suspend fun deleteExecutionEventsByTaskExecution(taskExecutionId: String)

    // === 障害記録 ===
    /**
     * 保持件数 [keep] を超えた古い行を削除する（新しい行を残す）。
     *
     * 「新しい keep 件」の集合を NOT IN で指定し、それ以外を削除する。
     * 以前は IN で「新しい keep 件」を削除していたため、 newest が消えて
     * 古い行だけが残る逆転が起きていた（診断・集計が古い値で固定される）。
     */
    @Query(
        """
        DELETE FROM work_events
        WHERE eventType = :eventType
          AND rowid NOT IN (
            SELECT rowid FROM work_events
            WHERE eventType = :eventType
            ORDER BY eventTimestamp DESC, rowid DESC
            LIMIT :keep
          )
        """
    )
    suspend fun pruneWorkEventsByType(eventType: String, keep: Int)

    // === 障害記録 ===

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertErrorRecord(record: ErrorRecordEntity)

    @Query("SELECT * FROM error_records ORDER BY occurredAt DESC LIMIT :limit")
    suspend fun getErrorRecords(limit: Int): List<ErrorRecordEntity>

    @Query("SELECT * FROM error_records WHERE taskId = :taskId ORDER BY occurredAt DESC")
    suspend fun getErrorRecordsByTask(taskId: String): List<ErrorRecordEntity>

    @Query("SELECT * FROM error_records WHERE resolvedAt IS NULL ORDER BY occurredAt DESC LIMIT :limit")
    suspend fun getUnresolvedErrorRecords(limit: Int): List<ErrorRecordEntity>

    /**
     * 同一タスク・同一分類の未解決障害を新しい順に [limit] 件まで取得する。
     * 回路遮断器の「同一原因の連続失敗」判定に使う（解決済みは連鎖を切る）。
     */
    @Query("""
        SELECT * FROM error_records
        WHERE taskId = :taskId AND errorClass = :errorClass AND resolvedAt IS NULL
        ORDER BY occurredAt DESC
        LIMIT :limit
    """)
    suspend fun getUnresolvedByTaskAndClass(taskId: String, errorClass: String, limit: Int): List<ErrorRecordEntity>

    @Query("UPDATE error_records SET resolvedAt = :resolvedAt, resolution = :resolution WHERE id = :id")
    suspend fun markErrorRecordResolved(id: String, resolvedAt: Long, resolution: String)

    @Query("""
        SELECT errorClass, COUNT(*) AS cnt FROM error_records
        WHERE occurredAt >= :fromTs AND occurredAt <= :toTs
        GROUP BY errorClass
    """)
    suspend fun errorClassCounts(fromTs: Long, toTs: Long): List<ErrorClassCount>

    /** 保持期限を過ぎた解決済み記録を物理削除する（24 時間継続運用の肥大化防止）。 */
    @Query("DELETE FROM error_records WHERE resolvedAt IS NOT NULL AND occurredAt < :olderThan")
    suspend fun pruneResolvedErrorRecordsOlderThan(olderThan: Long)

    data class ErrorClassCount(val errorClass: String, val cnt: Int)

    data class TimelineEntry(
        val kind: String,
        val id: String,
        val sessionId: String,
        val ts: Long,
        val type: String,
        val detail: String?,
    )

    // ========================================================================
    // work_task_permissions: ユーザーの明示的な許可・禁止を構造化して保存
    // ========================================================================

    @Query("""
        SELECT * FROM work_task_permissions
        WHERE workspacePath = :workspacePath
          AND projectId = :projectId
          AND operation = :operation
          AND isActive = 1
          AND (expiresAt IS NULL OR expiresAt > :now)
          AND (revokedAt IS NULL OR revokedAt > :now)
        ORDER BY grantedAt DESC
    """)
    suspend fun findActivePermissions(
        workspacePath: String,
        projectId: String,
        operation: String,
        now: Long,
    ): List<WorkTaskPermissionEntity>

    @Query("""
        SELECT * FROM work_task_permissions
        WHERE workspacePath = :workspacePath
          AND projectId = :projectId
          AND taskId = :taskId
          AND operation = :operation
          AND isActive = 1
          AND (expiresAt IS NULL OR expiresAt > :now)
          AND (revokedAt IS NULL OR revokedAt > :now)
        ORDER BY grantedAt DESC
    """)
    suspend fun findActiveTaskPermissions(
        workspacePath: String,
        projectId: String,
        taskId: String,
        operation: String,
        now: Long,
    ): List<WorkTaskPermissionEntity>

    @Query("""
        SELECT * FROM work_task_permissions
        WHERE workspacePath = :workspacePath
          AND projectId = :projectId
          AND operation = :operation
          AND (supersededBy IS NOT NULL OR isActive = 0 OR revokedAt IS NOT NULL)
        ORDER BY grantedAt DESC
    """)
    suspend fun findSupersededOrRevokedPermissions(
        workspacePath: String,
        projectId: String,
        operation: String,
    ): List<WorkTaskPermissionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPermission(permission: WorkTaskPermissionEntity)

    @Query("UPDATE work_task_permissions SET isActive = 0, revokedAt = :revokedAt, revokedReason = :reason, updatedAt = :updatedAt WHERE id = :id")
    suspend fun revokePermission(id: String, revokedAt: Long, reason: String?, updatedAt: Long)

    @Query("UPDATE work_task_permissions SET isActive = 0, revokedAt = :revokedAt, revokedReason = :reason, updatedAt = :updatedAt WHERE workspacePath = :workspacePath AND projectId = :projectId AND operation = :operation AND isActive = 1")
    suspend fun revokeAllActivePermissions(
        workspacePath: String,
        projectId: String,
        operation: String,
        revokedAt: Long,
        reason: String?,
        updatedAt: Long,
    )
}

@Database(
    entities = [
        SessionEntity::class,
        MessageEntity::class,
        ProjectEntity::class,
        WorkProjectEntity::class,
        CheckpointEntity::class,
        SnippetEntity::class,
        UsageEventEntity::class,
        FileEditEntity::class,
        CodeActivityEntity::class,
        SessionFileChangeEntity::class,
        MessageFtsEntity::class,
        MemoryEntity::class,
        ChatAnswerVersionEntity::class,
        SavedAnswerEntity::class,
        WorkEventEntity::class,
        WorkSessionEntity::class,
        WorkStateEntity::class,
        JudgmentEntity::class,
        WorkTaskEntity::class,
        ErrorRecordEntity::class,
        TaskExecutionEntity::class,
        ExecutionEventEntity::class,
        WorkTaskPermissionEntity::class,
        TaskMetaEntity::class,
        ExperienceEntity::class,
        KnowledgeEntity::class,
        MemoryLinkEntity::class,
        RetrievalEntity::class,
        PredictionEntity::class,
        OutcomeEventEntity::class,
        GuardEventEntity::class,
        RunEventEntity::class,
    ],
    version = 41,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): HarnessDao

    companion object {
        val MIGRATION_26_27 = object : androidx.room.migration.Migration(26, 27) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE work_projects ADD COLUMN chatNamePattern TEXT")
            }
        }
        val MIGRATION_27_28 = object : androidx.room.migration.Migration(27, 28) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // MessageEntity に新規カラムを追加（既存データは維持、デフォルト null）
                db.execSQL("ALTER TABLE messages ADD COLUMN originalTimestamp INTEGER")
                db.execSQL("ALTER TABLE messages ADD COLUMN timestampSource TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN timestampReliability TEXT")

                // 新規テーブル作成
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS work_events (
                        id TEXT NOT NULL PRIMARY KEY,
                        sessionId TEXT NOT NULL,
                        eventType TEXT NOT NULL,
                        eventTimestamp INTEGER NOT NULL,
                        recordTimestamp INTEGER NOT NULL,
                        description TEXT NOT NULL,
                        relatedMessageId TEXT,
                        metadata TEXT,
                        dedupKey TEXT
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_events_sessionId ON work_events(sessionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_events_eventTimestamp ON work_events(eventTimestamp)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS work_sessions (
                        id TEXT NOT NULL PRIMARY KEY,
                        chatSessionId TEXT,
                        status TEXT NOT NULL,
                        startedAt INTEGER,
                        pausedAt INTEGER,
                        resumedAt INTEGER,
                        finishedAt INTEGER,
                        description TEXT
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_sessions_startedAt ON work_sessions(startedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_sessions_finishedAt ON work_sessions(finishedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_sessions_chatSessionId ON work_sessions(chatSessionId)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS work_states (
                        sessionId TEXT NOT NULL PRIMARY KEY,
                        currentPhase TEXT,
                        lastJudgment TEXT,
                        currentStatus TEXT,
                        latestResult TEXT,
                        updatedAt INTEGER NOT NULL,
                        pauseReason TEXT
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_states_updatedAt ON work_states(updatedAt)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS judgments (
                        id TEXT NOT NULL PRIMARY KEY,
                        sessionId TEXT NOT NULL,
                        judgmentText TEXT NOT NULL,
                        judgmentAt INTEGER NOT NULL,
                        recordTimestamp INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_judgments_sessionId ON judgments(sessionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_judgments_judgmentAt ON judgments(judgmentAt)")
            }
        }
        /**
         * v30: dedupKey の UNIQUE インデックスと work_tasks の再試行/実行中カラム。
         *
         * 既存の重複行は dedupKey ごとに最小 rowid の 1 行だけ残して整理してから
         * UNIQUE インデックスを作る。dedupKey が NULL の行は SQLite の UNIQUE では
         * 重複とみなされないため、そのまま保持される。
         */
        val MIGRATION_29_30 = object : androidx.room.migration.Migration(29, 30) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // 既存重複の整理（最小 rowid を残す）
                db.execSQL(
                    "DELETE FROM work_events WHERE dedupKey IS NOT NULL AND rowid NOT IN (" +
                        "SELECT MIN(rowid) FROM work_events WHERE dedupKey IS NOT NULL GROUP BY dedupKey)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_work_events_dedupKey " +
                        "ON work_events(dedupKey)"
                )
                db.execSQL("ALTER TABLE work_tasks ADD COLUMN retryCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE work_tasks ADD COLUMN runState TEXT")
                // インデックス名を Room が期待する `index_<table>_<column>` に正規化する。
                // 以前のマイグレーションは `idx_*` を作っていたため、そのままでは
                // マイグレーション後のスキーマ検証（TableInfo のインデックス名比較）に
                // 失敗し、起動時に "Room cannot verify the data integrity" で落ちる。
                // 旧名を削除してから正しい名前で作成する（既存データは変更しない）。
                db.execSQL("DROP INDEX IF EXISTS idx_work_events_sessionId")
                db.execSQL("DROP INDEX IF EXISTS idx_work_events_eventTimestamp")
                db.execSQL("DROP INDEX IF EXISTS idx_work_sessions_startedAt")
                db.execSQL("DROP INDEX IF EXISTS idx_work_sessions_finishedAt")
                db.execSQL("DROP INDEX IF EXISTS idx_work_sessions_chatSessionId")
                db.execSQL("DROP INDEX IF EXISTS idx_work_states_updatedAt")
                db.execSQL("DROP INDEX IF EXISTS idx_judgments_sessionId")
                db.execSQL("DROP INDEX IF EXISTS idx_judgments_judgmentAt")
                db.execSQL("DROP INDEX IF EXISTS idx_work_tasks_parentId")
                db.execSQL("DROP INDEX IF EXISTS idx_work_tasks_progressState")
                db.execSQL("DROP INDEX IF EXISTS idx_work_tasks_phase")
                db.execSQL("DROP INDEX IF EXISTS idx_work_tasks_updatedAt")
                db.execSQL("DROP INDEX IF EXISTS idx_work_tasks_sessionId")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_events_sessionId ON work_events(sessionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_events_eventTimestamp ON work_events(eventTimestamp)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_sessions_startedAt ON work_sessions(startedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_sessions_finishedAt ON work_sessions(finishedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_sessions_chatSessionId ON work_sessions(chatSessionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_states_updatedAt ON work_states(updatedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_judgments_sessionId ON judgments(sessionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_judgments_judgmentAt ON judgments(judgmentAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_tasks_parentId ON work_tasks(parentId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_tasks_progressState ON work_tasks(progressState)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_tasks_phase ON work_tasks(phase)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_tasks_updatedAt ON work_tasks(updatedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_tasks_sessionId ON work_tasks(sessionId)")
            }
        }

        val MIGRATION_28_29 = object : androidx.room.migration.Migration(28, 29) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS work_tasks (
                        id TEXT NOT NULL PRIMARY KEY,
                        parentId TEXT,
                        sessionId TEXT,
                        phase INTEGER,
                        title TEXT NOT NULL,
                        purpose TEXT,
                        completionCondition TEXT,
                        verificationMethod TEXT,
                        progressState TEXT NOT NULL,
                        dependsOn TEXT,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        completedAt INTEGER,
                        retryAfter INTEGER,
                        FOREIGN KEY (parentId) REFERENCES work_tasks(id) ON DELETE CASCADE
                    )
                """.trimIndent())
                // バージョン28以前でwork_tasksが既に存在する環境では上記CREATE TABLE IF NOT EXISTSはスキップされる。
                // sessionId列は、本開発時のライブDBに対し事前ALTER TABLEで追加済み。新規インストール時は
                // エンティティ定義（sessionId付き）からテーブルが作成されるため、ここでは重複列エラーを
                // 避けるためALTER TABLEは発行しない。
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_tasks_parentId ON work_tasks(parentId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_tasks_progressState ON work_tasks(progressState)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_tasks_phase ON work_tasks(phase)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_tasks_updatedAt ON work_tasks(updatedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_tasks_sessionId ON work_tasks(sessionId)")
            }
        }
        /**
         * v31: 障害記録テーブル error_records。既存テーブルに変更を加えず、純粋に追加する。
         * dedupKey は Room のスキーマ検証に合わせて `index_<table>_<column>` 形式で作成する。
         */
        val MIGRATION_30_31 = object : androidx.room.migration.Migration(30, 31) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS error_records (
                        id TEXT NOT NULL PRIMARY KEY,
                        occurredAt INTEGER NOT NULL,
                        recordAt INTEGER NOT NULL,
                        taskId TEXT,
                        sessionId TEXT,
                        stage TEXT NOT NULL,
                        provider TEXT,
                        model TEXT,
                        errorClass TEXT NOT NULL,
                        exitCode INTEGER,
                        message TEXT NOT NULL,
                        stackTrace TEXT,
                        logRef TEXT,
                        dedupKey TEXT UNIQUE,
                        resolvedAt INTEGER,
                        resolution TEXT
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_error_records_occurredAt ON error_records(occurredAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_error_records_taskId ON error_records(taskId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_error_records_sessionId ON error_records(sessionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_error_records_errorClass ON error_records(errorClass)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_error_records_dedupKey ON error_records(dedupKey)")
            }
        }
        /**
         * v32: タスク実行状態・実行履歴テーブル (task_executions, execution_events)。
         * WorkTask（作業全体）とは別に、個別のコマンド・ツール実行の状態と履歴を管理する。
         * 既存テーブルへの変更は行わず、純粋にテーブルを追加する。
         */
        val MIGRATION_31_32 = object : androidx.room.migration.Migration(31, 32) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS task_executions (
                        id TEXT NOT NULL PRIMARY KEY,
                        workTaskId TEXT NOT NULL,
                        commandFingerprint TEXT NOT NULL,
                        workContextFingerprint TEXT NOT NULL,
                        executionState TEXT NOT NULL DEFAULT 'NOT_STARTED',
                        exitCode INTEGER,
                        exitCodeSource TEXT NOT NULL DEFAULT 'UNKNOWN',
                        startedAt INTEGER,
                        lastOutputAt INTEGER,
                        finishedAt INTEGER,
                        elapsedTimeMs INTEGER NOT NULL DEFAULT 0,
                        silentDurationMs INTEGER NOT NULL DEFAULT 0,
                        timeoutAtMs INTEGER,
                        lastResult TEXT,
                        lastFailureReason TEXT,
                        retryReason TEXT,
                        nextAction TEXT,
                        blockedReason TEXT,
                        executionCount INTEGER NOT NULL DEFAULT 0,
                        retryCount INTEGER NOT NULL DEFAULT 0,
                        updatedAt INTEGER NOT NULL,
                        FOREIGN KEY (workTaskId) REFERENCES work_tasks(id) ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_task_executions_workTaskId ON task_executions(workTaskId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_task_executions_commandFingerprint ON task_executions(commandFingerprint)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_task_executions_executionState ON task_executions(executionState)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_task_executions_updatedAt ON task_executions(updatedAt)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS execution_events (
                        id TEXT NOT NULL PRIMARY KEY,
                        taskExecutionId TEXT NOT NULL,
                        eventType TEXT NOT NULL,
                        eventTimestamp INTEGER NOT NULL,
                        monotonicElapsedMs INTEGER NOT NULL DEFAULT 0,
                        detail TEXT,
                        outputRef TEXT,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY (taskExecutionId) REFERENCES task_executions(id) ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_execution_events_taskExecutionId ON execution_events(taskExecutionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_execution_events_eventTimestamp ON execution_events(eventTimestamp)")
            }
        }
        /**
         * v33: schema version bump only.
         * task_executions / execution_events は MIGRATION_31_32 で作成済み。
         * 追加の DDL が必要になった場合はここに追記する。
         */
        val MIGRATION_32_33 = object : androidx.room.migration.Migration(32, 33) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // no-op: version alignment for AppDatabase version = 33
            }
        }
        val MIGRATION_25_26 = object : androidx.room.migration.Migration(25, 26) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS work_projects (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, selectionJson TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("ALTER TABLE sessions ADD COLUMN workProjectId TEXT")
            }
        }
        val MIGRATION_24_25 = object : androidx.room.migration.Migration(24, 25) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS saved_answers (messageId TEXT NOT NULL PRIMARY KEY, sessionId TEXT NOT NULL, text TEXT NOT NULL, answeredAt INTEGER NOT NULL, savedAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_saved_answers_sessionId ON saved_answers(sessionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_saved_answers_savedAt ON saved_answers(savedAt)")
            }
        }
        val MIGRATION_23_24 = object : androidx.room.migration.Migration(23, 24) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE memories ADD COLUMN agentId TEXT")
            }
        }
        val MIGRATION_22_23 = object : androidx.room.migration.Migration(22, 23) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE memories ADD COLUMN section TEXT NOT NULL DEFAULT 'SHARED'")
                db.execSQL("ALTER TABLE memories ADD COLUMN consolidatedInto TEXT")
                db.execSQL("ALTER TABLE memories ADD COLUMN isSummary INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_21_22 = object : androidx.room.migration.Migration(21, 22) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS chat_answer_versions (id TEXT NOT NULL PRIMARY KEY, sessionId TEXT NOT NULL, groupKey TEXT NOT NULL, messagesJson TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_chat_answer_versions_sessionId ON chat_answer_versions(sessionId)")
            }
        }

        val MIGRATION_20_21 = object : androidx.room.migration.Migration(20, 21) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS memories (" +
                        "id TEXT NOT NULL PRIMARY KEY, text TEXT NOT NULL, category TEXT NOT NULL, " +
                        "scope TEXT NOT NULL, projectId TEXT, sourceSessionId TEXT, " +
                        "pinned INTEGER NOT NULL, enabled INTEGER NOT NULL, createdAt INTEGER NOT NULL, " +
                        "updatedAt INTEGER NOT NULL, lastUsedAt INTEGER NOT NULL, useCount INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memories_scope ON memories(scope)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memories_projectId ON memories(projectId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memories_enabled ON memories(enabled)")
            }
        }

        val MIGRATION_19_20 = object : androidx.room.migration.Migration(19, 20) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN conversationJson TEXT")
            }
        }

        val MIGRATION_18_19 = object : androidx.room.migration.Migration(18, 19) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS code_activity (id TEXT NOT NULL PRIMARY KEY, fileKey TEXT NOT NULL, added INTEGER NOT NULL, removed INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_code_activity_createdAt ON code_activity(createdAt)")
                db.query("SELECT rowId, sessionId, relPath, added, removed, createdAt FROM file_edits").use { rows ->
                    while (rows.moveToNext()) {
                        val path = rows.getString(2)
                        if (com.androidharness.app.data.CodeFilePolicy.counts(path) && (rows.getLong(3) > 0 || rows.getLong(4) > 0)) {
                            db.execSQL("INSERT OR IGNORE INTO code_activity (id, fileKey, added, removed, createdAt) VALUES (?, ?, ?, ?, ?)", arrayOf<Any>(
                                "legacy-${rows.getLong(0)}", com.androidharness.app.data.CodeFilePolicy.fileKey(rows.getString(1), path),
                                rows.getLong(3), rows.getLong(4), rows.getLong(5)))
                        }
                    }
                }
            }
        }
        val MIGRATION_17_18 = object : androidx.room.migration.Migration(17, 18) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN generationJson TEXT")
            }
        }

        val MIGRATION_16_17 = object : androidx.room.migration.Migration(16, 17) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN artifactJson TEXT")
            }
        }
        val MIGRATION_15_16 = object : androidx.room.migration.Migration(15, 16) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN workspaceSelectionJson TEXT")
            }
        }

        val MIGRATION_14_15 = object : androidx.room.migration.Migration(14, 15) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN modelSelectionJson TEXT")
            }
        }

        val MIGRATION_13_14 = object : androidx.room.migration.Migration(13, 14) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN firstTokenMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN streamMs INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Android CursorWindow hard-caps rows at 2MB; rows exceeding the cap
         * throw SQLiteBlobTooBigException and crash the app on startup/query.
         * Truncate oversized rows on open so corrupted sessions self-heal.
         * 12/31：文字数だけでなく UTF-8 のバイト数でも見る（日本語は 1 文字 3 バイトで、文字数が小さくても 2MB を超えうる）。
         */
        val OVERSIZED_ROW_SANITIZER = object : RoomDatabase.Callback() {
            override fun onOpen(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                super.onOpen(db)
                runCatching {
                    db.execSQL(
                        "UPDATE messages SET text = substr(text, 1, 100000) || char(10) || '[truncated for storage safety]' " +
                            "WHERE length(text) > 250000 OR length(CAST(text AS BLOB)) > 600000"
                    )
                    db.execSQL(
                        "UPDATE messages SET thinking = substr(thinking, 1, 100000) || char(10) || '[truncated for storage safety]' " +
                            "WHERE length(thinking) > 250000 OR length(CAST(thinking AS BLOB)) > 600000"
                    )
                    db.execSQL(
                        "UPDATE messages SET toolCallsJson = '[]' " +
                            "WHERE length(toolCallsJson) > 250000 OR length(CAST(toolCallsJson AS BLOB)) > 600000"
                    )
                }
            }
        }

        /** Attribute cache usage to turns; old rows keep unknown cache reporting. */
        val MIGRATION_12_13 = object : androidx.room.migration.Migration(12, 13) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE usage_events ADD COLUMN inputPrice REAL")
                db.execSQL("ALTER TABLE usage_events ADD COLUMN cacheReadPrice REAL")
                db.execSQL("ALTER TABLE usage_events ADD COLUMN cacheWritePrice REAL")
            }
        }

        val MIGRATION_11_12 = object : androidx.room.migration.Migration(11, 12) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE usage_events ADD COLUMN turnId TEXT")
                db.execSQL("ALTER TABLE usage_events ADD COLUMN cacheReported INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Persist measured model response speed without changing existing chat history. */
        val MIGRATION_10_11 = object : androidx.room.migration.Migration(10, 11) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN outputTokens INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN generationMs INTEGER NOT NULL DEFAULT 0")
            }
        }


        /** v5: per-session cache-write tokens (Anthropic cache creation). */
        val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE sessions ADD COLUMN totalCacheWriteTokens INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        /** v6: per-request, per-model usage attribution for the stats redesign. */
        val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS usage_events (" +
                        "rowId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "sessionId TEXT NOT NULL, " +
                        "providerName TEXT NOT NULL, " +
                        "model TEXT NOT NULL, " +
                        "inputTokens INTEGER NOT NULL, " +
                        "outputTokens INTEGER NOT NULL, " +
                        "cachedTokens INTEGER NOT NULL DEFAULT 0, " +
                        "cacheWriteTokens INTEGER NOT NULL DEFAULT 0, " +
                        "createdAt INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_usage_events_sessionId ON usage_events(sessionId)"
                )
            }
        }

        /** v7: thinking duration on messages + per-file edit stats for chat chips. */
        val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN thinkingMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS file_edits (" +
                        "rowId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "sessionId TEXT NOT NULL, " +
                        "turnId TEXT NOT NULL, " +
                        "relPath TEXT NOT NULL, " +
                        "added INTEGER NOT NULL, " +
                        "removed INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_file_edits_sessionId ON file_edits(sessionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_file_edits_turnId ON file_edits(turnId)")
            }
        }

        /** v8: cumulative per-session file changes ("Files changed" view). */
        val MIGRATION_7_8 = object : androidx.room.migration.Migration(7, 8) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS session_file_changes (" +
                        "sessionId TEXT NOT NULL, " +
                        "relPath TEXT NOT NULL, " +
                        "added INTEGER NOT NULL DEFAULT 0, " +
                        "removed INTEGER NOT NULL DEFAULT 0, " +
                        "isNew INTEGER NOT NULL DEFAULT 0, " +
                        "isDeleted INTEGER NOT NULL DEFAULT 0, " +
                        "baseGzip BLOB, " +
                        "hasBase INTEGER NOT NULL DEFAULT 0, " +
                        "updatedAt INTEGER NOT NULL DEFAULT 0, " +
                        "PRIMARY KEY(sessionId, relPath))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_session_file_changes_updatedAt " +
                        "ON session_file_changes(updatedAt)"
                )
            }
        }

        /**
         * v9: FTS4 search index over message text. Column list and options
         * must stay byte-identical to Room's generated CREATE for schema
         * validation; the rebuild backfills the index with existing history.
         */
        val MIGRATION_8_9 = object : androidx.room.migration.Migration(8, 9) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS `message_fts` USING FTS4(" +
                        "`text` TEXT NOT NULL, tokenize=unicode61, content=`messages`)"
                )
                db.execSQL("INSERT INTO message_fts(message_fts) VALUES('rebuild')")
            }
        }

        /** v10: plan approval persisted per session so it survives process death. */
        val MIGRATION_9_10 = object : androidx.room.migration.Migration(9, 10) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN pendingPlan TEXT")
            }
        }

        /**
         * v34: work_task_permissions テーブル。ユーザーの明示的な許可・禁止を構造化して保存し、
         * 古いメモリやチェックポイントの「禁止」記述によって新しい許可が無効化されないようにする。
         *
         * 優先順位:
         *   1. 最新のユーザーによる明示的な決定
         *   2. それ以前のユーザーによる決定
         *   3. 保存済みチェックポイント
         *   4. 過去の会話から抽出した一般的なルール
         *   5. Harness自身の推測
         *
         * 古い禁止事項と新しい許可事項が競合した場合、適用範囲内では新しい指示を優先する。
         * 有効期限または解除条件を持ち、失効・更新済みのルールは isActive=false で明示する。
         */
        /** work_task_permissions の索引を張る列（エンティティの indices と同じ並び）。 */
        val WORK_TASK_PERMISSION_INDEX_COLUMNS = listOf("workspacePath", "projectId", "operation", "isActive", "taskId")

        val MIGRATION_33_34 = object : androidx.room.migration.Migration(33, 34) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS work_task_permissions (
                        id TEXT NOT NULL PRIMARY KEY,
                        workspacePath TEXT NOT NULL,
                        projectId TEXT NOT NULL,
                        taskId TEXT,
                        operation TEXT NOT NULL,
                        decision TEXT NOT NULL,
                        scope TEXT NOT NULL,
                        grantedBy TEXT NOT NULL,
                        grantedAt INTEGER NOT NULL,
                        expiresAt INTEGER,
                        revokedAt INTEGER,
                        revokedReason TEXT,
                        isActive INTEGER NOT NULL DEFAULT 1,
                        supersededBy TEXT,
                        reason TEXT,
                        source TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                """.trimIndent())
                // 索引名は Room がエンティティ定義から期待する「index_表名_列名」に合わせる（D-14）。
                // 名前が違うと移行後のスキーマ検証で不一致になり、起動時に落ちる。
                for (old in listOf("workspace", "project", "active", "task")) {
                    db.execSQL("DROP INDEX IF EXISTS index_work_task_permissions_$old")
                }
                for (col in WORK_TASK_PERMISSION_INDEX_COLUMNS) {
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_work_task_permissions_$col ON work_task_permissions($col)")
                }
            }
        }

        /** v35: work_tasks に中断・再開制御用カラムを追加。Lease、再開試行回数、Circuit Breaker、
         * 中断理由、現在工程、直近エラー等を永続化し、コンテキスト切替後も正しい工程から再開できるようにする。
         * 既存データは維持し、デフォルト値で安全に追加する。
         */
        val MIGRATION_34_35 = object : androidx.room.migration.Migration(34, 35) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE work_tasks ADD COLUMN leaseOwnerId TEXT")
                db.execSQL("ALTER TABLE work_tasks ADD COLUMN leaseExpiresAt INTEGER")
                db.execSQL("ALTER TABLE work_tasks ADD COLUMN resumptionInProgress INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE work_tasks ADD COLUMN resumptionAttemptCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE work_tasks ADD COLUMN resumptionCircuitBreaker TEXT")
                db.execSQL("ALTER TABLE work_tasks ADD COLUMN interruptionReason TEXT")
                db.execSQL("ALTER TABLE work_tasks ADD COLUMN interruptionCause TEXT")
                db.execSQL("ALTER TABLE work_tasks ADD COLUMN nextStep TEXT")
                db.execSQL("ALTER TABLE work_tasks ADD COLUMN lastStep TEXT")
                db.execSQL("ALTER TABLE work_tasks ADD COLUMN currentStep TEXT")
                db.execSQL("ALTER TABLE work_tasks ADD COLUMN lastError TEXT")
                db.execSQL("ALTER TABLE work_tasks ADD COLUMN lastSuccessAt INTEGER")
                // エンティティに無い索引はスキーマ検証で不一致になるため作らない（D-14）。
                db.execSQL("DROP INDEX IF EXISTS index_work_tasks_leaseOwnerId")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_work_tasks_progressState ON work_tasks(progressState)")
            }
        }

        /** 次世代（フェーズ B）：タスクの評価・経験・知識の表を足す。既存の表は変えない。 */
        val MIGRATION_35_36 = object : androidx.room.migration.Migration(35, 36) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS task_meta (taskId TEXT NOT NULL, kind TEXT NOT NULL, origin TEXT NOT NULL, " +
                    "value REAL NOT NULL, urgency REAL NOT NULL, cost REAL NOT NULL, risk REAL NOT NULL, fingerprint TEXT, " +
                    "createdAt INTEGER NOT NULL, PRIMARY KEY(taskId))")
                db.execSQL("CREATE TABLE IF NOT EXISTS experiences (id TEXT NOT NULL, taskId TEXT NOT NULL, goalId TEXT, " +
                    "category TEXT NOT NULL, title TEXT NOT NULL, models TEXT, tokens INTEGER NOT NULL, minutes INTEGER NOT NULL, " +
                    "attempts INTEGER NOT NULL, outcome TEXT NOT NULL, verifyPassedFirst INTEGER NOT NULL, errorClasses TEXT, " +
                    "toolsUsed TEXT, knowledgeUsed TEXT, createdAt INTEGER NOT NULL, PRIMARY KEY(id))")
                db.execSQL("CREATE TABLE IF NOT EXISTS knowledge (id TEXT NOT NULL, type TEXT NOT NULL, text TEXT NOT NULL, " +
                    "conditions TEXT NOT NULL, evidence TEXT NOT NULL, source TEXT NOT NULL, confidence REAL NOT NULL, " +
                    "uses INTEGER NOT NULL, successesWhenUsed INTEGER NOT NULL, lastUsedAt INTEGER, status TEXT NOT NULL, " +
                    "createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(id))")
            }
        }

        /** 次の課題 A：予測の記録の表。既存の表は変えない。 */
        /** 評価基盤：作業の実行の履歴（累積の試行回数のため）。既存の表は変えない。 */
        /** 12/26 フェーズ 8 段階 3 子 3：知識の表に確定度・根拠の固定先・版を足し、既存の知識を出どころで割り当てる。 */
        val MIGRATION_40_41 = object : androidx.room.migration.Migration(40, 41) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE knowledge ADD COLUMN certainty TEXT")
                db.execSQL("ALTER TABLE knowledge ADD COLUMN anchor TEXT")
                db.execSQL("ALTER TABLE knowledge ADD COLUMN version INTEGER NOT NULL DEFAULT 1")
                db.execSQL("UPDATE knowledge SET certainty = CASE WHEN type = 'DECISION' OR id LIKE 'd-%' THEN NULL " +
                    "WHEN source = 'INFERRED' THEN 'GUESS' ELSE 'HEURISTIC' END")
            }
        }

        val MIGRATION_39_40 = object : androidx.room.migration.Migration(39, 40) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS run_events (id TEXT NOT NULL, taskId TEXT NOT NULL, sessionId TEXT NOT NULL, " +
                    "startedAt INTEGER NOT NULL, endedAt INTEGER NOT NULL, status TEXT NOT NULL, reason TEXT, model TEXT, PRIMARY KEY(id))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_run_events_taskId ON run_events (taskId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_run_events_startedAt ON run_events (startedAt)")
            }
        }

        /** 評価基盤（12/22）：確認の結果と、ガードレールの拒否の表。既存の表は変えない。 */
        val MIGRATION_38_39 = object : androidx.room.migration.Migration(38, 39) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS outcome_events (id TEXT NOT NULL, taskId TEXT NOT NULL, sessionId TEXT, at INTEGER NOT NULL, " +
                    "model TEXT, selfReported INTEGER NOT NULL, implConfirmed INTEGER, verified INTEGER NOT NULL, purposeConfirmed INTEGER, " +
                    "checksTotal INTEGER NOT NULL, checksPassed INTEGER NOT NULL, tampered INTEGER NOT NULL, PRIMARY KEY(id))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_outcome_events_taskId ON outcome_events (taskId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_outcome_events_at ON outcome_events (at)")
                db.execSQL("CREATE TABLE IF NOT EXISTS guard_events (id TEXT NOT NULL, at INTEGER NOT NULL, sessionId TEXT NOT NULL, taskId TEXT, " +
                    "tool TEXT NOT NULL, kind TEXT NOT NULL, reasonKey TEXT NOT NULL, model TEXT, recoveredCalls INTEGER, recoveredAt INTEGER, PRIMARY KEY(id))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_guard_events_sessionId ON guard_events (sessionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_guard_events_at ON guard_events (at)")
            }
        }

        val MIGRATION_37_38 = object : androidx.room.migration.Migration(37, 38) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS predictions (id TEXT NOT NULL, taskId TEXT NOT NULL, target TEXT NOT NULL, " +
                    "predicted REAL, low REAL, high REAL, basis TEXT NOT NULL, method TEXT NOT NULL, madeAt INTEGER NOT NULL, " +
                    "actual REAL, evaluatedAt INTEGER, PRIMARY KEY(id))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_predictions_taskId ON predictions (taskId)")
            }
        }

        /** 記憶の設計 M2：関連・検索の記録の表と、知識の時間・環境の列。既存の表の行は変えない。 */
        val MIGRATION_36_37 = object : androidx.room.migration.Migration(36, 37) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE knowledge ADD COLUMN lastVerifiedAt INTEGER")
                db.execSQL("ALTER TABLE knowledge ADD COLUMN validUntil INTEGER")
                db.execSQL("ALTER TABLE knowledge ADD COLUMN env TEXT")
                db.execSQL("ALTER TABLE knowledge ADD COLUMN supersededBy TEXT")
                db.execSQL("CREATE TABLE IF NOT EXISTS memory_links (id TEXT NOT NULL, fromId TEXT NOT NULL, toId TEXT NOT NULL, " +
                    "relation TEXT NOT NULL, weight REAL NOT NULL, evidence TEXT, createdAt INTEGER NOT NULL, PRIMARY KEY(id))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memory_links_fromId ON memory_links (fromId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memory_links_toId ON memory_links (toId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS retrievals (id TEXT NOT NULL, taskId TEXT NOT NULL, query TEXT NOT NULL, " +
                    "candidates TEXT NOT NULL, excluded TEXT NOT NULL, injected TEXT NOT NULL, outcome TEXT, createdAt INTEGER NOT NULL, " +
                    "PRIMARY KEY(id))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_retrievals_taskId ON retrievals (taskId)")
            }
        }
    }
}

/** タスクの種類・出どころ・評価（次世代 B）。work_tasks を変えずに横に持つ。 */
@Entity(tableName = "task_meta")
data class TaskMetaEntity(
    @PrimaryKey val taskId: String,
    /** GOAL_LONG／GOAL_MID／TASK／LEARNING／IMPROVEMENT */
    val kind: String,
    /** USER／CLAUDE／DISCOVERY／REVIEW */
    val origin: String,
    val value: Double,
    val urgency: Double,
    val cost: Double,
    val risk: Double,
    /** 重複防止の指紋。 */
    val fingerprint: String?,
    val createdAt: Long,
)

/** 経験：作業タスク 1 件の結果（次世代 B）。既存の記録からプログラムで作る。 */
@Entity(tableName = "experiences")
data class ExperienceEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    /** 最上位（マスタープラン直下）のタスク。 */
    val goalId: String?,
    /** 作業の種類（CODE／GIT／RESEARCH／DATA／REVIEW／OTHER）。 */
    val category: String,
    val title: String,
    /** 使ったモデルと量（例 "gpt-oss-120b=7077/1, …"）。 */
    val models: String?,
    val tokens: Long,
    val minutes: Long,
    /** 再開・やり直しの回数。 */
    val attempts: Int,
    /** SUCCESS／FAIL */
    val outcome: String,
    /** 最初の完了確認で合格したか。 */
    val verifyPassedFirst: Boolean,
    val errorClasses: String?,
    val toolsUsed: String?,
    /** この作業の文脈に入れた知識の id（フェーズ C）。 */
    val knowledgeUsed: String?,
    val createdAt: Long,
)

/** 知識：経験から得た事実・手順・落とし穴・判断の決まり（次世代 C で使う）。 */
@Entity(tableName = "knowledge")
data class KnowledgeEntity(
    @PrimaryKey val id: String,
    /** FACT／PROCEDURE／PITFALL／DECISION_RULE */
    val type: String,
    val text: String,
    /** 当てはまる条件（作業の種類・道具など）。 */
    val conditions: String,
    /** 元の経験の id（カンマ区切り）。 */
    val evidence: String,
    /** OBSERVED（記録で確認）／INFERRED（モデルの推測） */
    val source: String,
    val confidence: Double,
    val uses: Int,
    val successesWhenUsed: Int,
    val lastUsedAt: Long?,
    /** ACTIVE／SUSPECT／RETIRED */
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    /** 記憶の設計 M2（DB 37）：最後に記録で確かめた時刻。 */
    val lastVerifiedAt: Long? = null,
    /** これを過ぎたら使わない（環境や仕様が変わりうる知識）。 */
    val validUntil: Long? = null,
    /** 当てはまる環境（アプリの版・モデルなど）。 */
    val env: String? = null,
    /** 新しい知識に置き換えられたらその id。置き換えられた知識は使わない（元の記録は残す）。 */
    val supersededBy: String? = null,
    /**
     * 12/26 フェーズ 8 段階 3 子 3（DB 41）：確定度（Definitions.Certainty の名前）。既存は出どころで割り当てる
     * （推測 INFERRED→GUESS、観測・初期登録→HEURISTIC）。判断の記録（DECISION・d-）は知識ではないので null（直結の対象にしない）。
     */
    val certainty: String? = null,
    /** 根拠の固定先（根拠にしたファイルの道筋@コミット）。失効の判定に使う。 */
    val anchor: String? = null,
    /** 版（定義・方針を改めたときに上がる）。古い版は残し supersededBy で結ぶ。 */
    @ColumnInfo(defaultValue = "1") val version: Int = 1,
)

/** フェーズ 8 段階 3 子 3：知識の最初の確定度。MIGRATION_40_41 の割り当てと同じ規則。 */
fun initialKnowledgeCertainty(id: String, type: String, source: String): String? = when {
    type == "DECISION" || id.startsWith("d-") -> null
    source == "INFERRED" -> "GUESS"
    else -> "HEURISTIC"
}

/**
 * 記憶の設計 M2：記憶同士の関連（経験・知識の両方を結ぶ）。
 * relation：DERIVED_FROM（知識→元の経験）・SIMILAR・SOLVES（解決策→問題）・CAUSE・CONTRADICTS・REQUIRES・ALTERNATIVE。
 */
@Entity(tableName = "memory_links", indices = [Index("fromId"), Index("toId")])
data class MemoryLinkEntity(
    @PrimaryKey val id: String,
    val fromId: String,
    val toId: String,
    val relation: String,
    val weight: Double,
    /** 結んだ根拠（経験 id など）。 */
    val evidence: String?,
    val createdAt: Long,
)

/**
 * 予測の記録（次の課題 A・K、DB 38）。作業を始める前に保存し、予測の列は後から書き換えない
 * （DAO に予測を更新する手段を置かない。結果は actual が空のときに 1 回だけ書く）。
 * predicted が null の行は「根拠不足で予測しない」（根拠のない数値を作らない）。
 */
@Entity(tableName = "predictions", indices = [Index("taskId")])
data class PredictionEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    /** SUCCESS・FIRST_PASS（確率）、TOKENS・MINUTES（中央値と範囲）。 */
    val target: String,
    val predicted: Double?,
    val low: Double?,
    val high: Double?,
    /** 根拠：使った記録の件数・作業の種類・方法。 */
    val basis: String,
    val method: String,
    val madeAt: Long,
    val actual: Double?,
    val evaluatedAt: Long?,
)



/** 評価基盤（12/22 追加）：作業の 1 回分の実行（開始・終了・終わり方・モデル）。完了しても消えないので、累積の試行回数・再試行の消費を数えられる。追加だけ。 */
@Entity(tableName = "run_events", indices = [Index("taskId"), Index("startedAt")])
data class RunEventEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val sessionId: String,
    val startedAt: Long,
    val endedAt: Long,
    /** 終わったときの状態（completed・paused・failed・cancelled など）。 */
    val status: String,
    val reason: String?,
    val model: String?,
)

/** 評価基盤（12/22）：作業の確認の結果。自己申告・実装の確認・検証の成功・目的の達成を分けて残す。追加だけ。 */
@Entity(tableName = "outcome_events", indices = [Index("taskId"), Index("at")])
data class OutcomeEventEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val sessionId: String?,
    val at: Long,
    val model: String?,
    /** モデルが「終わった」と申告した。 */
    val selfReported: Boolean,
    /** ファイルの確認（file_exists など）がすべて合格。ファイルの確認が無ければ null（未取得）。 */
    val implConfirmed: Boolean?,
    /** 確認がすべて合格（命令の確認を含む）。 */
    val verified: Boolean,
    /** 目的の達成を確かめたか。確かめる方法が無ければ null（未検証）。 */
    val purposeConfirmed: Boolean?,
    val checksTotal: Int,
    val checksPassed: Int,
    /** 検証仕様が実行中に書き換えられていた。 */
    val tampered: Boolean,
)

/** 評価基盤（12/22）：ガードレールが拒んだ操作。拒否の後、正しい手段へ移れたか（何回目の呼び出しで）も残す。 */
@Entity(tableName = "guard_events", indices = [Index("sessionId"), Index("at")])
data class GuardEventEntity(
    @PrimaryKey val id: String,
    val at: Long,
    val sessionId: String,
    val taskId: String?,
    val tool: String,
    /** SHELL_POLICY・TMP・FILE_LOCK・CONFIG・HOOK・WORKSPACE・POLL・USER・OTHER */
    val kind: String,
    /** 理由の要約（パス・数字を落とした短い文）。同じ原因の再発を数える鍵。 */
    val reasonKey: String,
    val model: String?,
    /** 拒否の後、成功した呼び出しまでの回数。移れなければ null。 */
    val recoveredCalls: Int?,
    val recoveredAt: Long?,
)

/** 記憶の設計 M2：検索の記録。何を探し、候補は何で、何を除き、何を入れ、結果はどうだったか。 */
@Entity(tableName = "retrievals", indices = [Index("taskId")])
data class RetrievalEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val query: String,
    /** 候補 id と見つけた経路（id:経路+経路,…）。 */
    val candidates: String,
    /** 除いた候補の数と理由の内訳。 */
    val excluded: String,
    val injected: String,
    /** 作業の結果（SUCCESS・FAIL・INFRA）。作業が終わってから書く。 */
    val outcome: String?,
    val createdAt: Long,
)

/**
 * 作業タスクの権限・許可・禁止記録。
 * ユーザーの明示的な決定を構造化データとして永続化し、コンテキスト圧縮やセッション再開後も
 * 同じ権限判断を再現できるようにする。
 */
@Entity(
    tableName = "work_task_permissions",
    indices = [
        Index("workspacePath"),
        Index("projectId"),
        Index("operation"),
        Index("isActive"),
        Index("taskId"),
    ],
)
data class WorkTaskPermissionEntity(
    @PrimaryKey val id: String,
    /** 対象ワークスペースパス。 */
    val workspacePath: String,
    /** 対象プロジェクトID。 */
    val projectId: String,
    /** 対象タスクID（作業単位の継続的な許可の場合）。nullならプロジェクト/操作単位の許可。 */
    val taskId: String? = null,
    /** 対象操作（例: "git_commit", "git_push", "file_read", "file_edit", "github_actions"）。 */
    val operation: String,
    /** 決定: "allow" / "deny" / "require_approval"。 */
    val decision: String,
    /** 適用範囲: "task" / "project" / "global"。 */
    val scope: String,
    /** 許可・禁止の根拠となったユーザー指示の要約。 */
    val grantedBy: String,
    /** 決定日時（UTC エポックミリ秒）。 */
    val grantedAt: Long,
    /** 有効期限（UTC エポックミリ秒）。nullなら無期限。 */
    val expiresAt: Long? = null,
    /** 解除日時（UTC エポックミリ秒）。nullなら未解除。 */
    val revokedAt: Long? = null,
    /** 解除理由。 */
    val revokedReason: String? = null,
    /** 有効フラグ。0=失効/更新済み、1=有効。 */
    val isActive: Int = 1,
    /** このルールを更新・失効させた新しいルールのID。 */
    val supersededBy: String? = null,
    /** 決定の理由・補足。 */
    val reason: String? = null,
    /** 情報源: "user_explicit" / "checkpoint" / "conversation_rule" / "agent_inference"。 */
    val source: String,
    /** 作成日時（UTC エポックミリ秒）。 */
    val createdAt: Long,
    /** 更新日時（UTC エポックミリ秒）。 */
    val updatedAt: Long,
)
