package com.androidharness.app.agent

// 中断の文を理由（InterruptionReason）に振り分ける規則と、理由の一覧。WorkResumptionManager.kt から分けた（動きは同じ）。

/**
 * 中断理由の判定。
 *
 * 順序が重要:
 * - USER_PAUSED は最も具体的な語だけで判定する（"pause" の部分一致は誤判定が多い）。
 * - API_QUOTA は CONTEXT_LIMIT より先に判定する。"rate limit" は "limit" を含むため、
 *   CONTEXT_LIMIT を先に評価すると API_QUOTA に到達せず、5 分の待機が 1 分になる。
 */
internal fun classifyInterruptionText(rawText: String): InterruptionReason {
    val lower = rawText.lowercase()
    return when {
        lower.contains("ユーザー") || lower.contains("user paused") || lower.contains("user stopped") ||
            lower.contains("ユーザーによる一時停止") -> InterruptionReason.USER_PAUSED
        lower.contains("クォータ") || lower.contains("quota") || lower.contains("レート") ||
            lower.contains("rate limit") || lower.contains("rate_limit") || lower.contains("429") ||
            lower.contains("too many requests") || lower.contains("利用制限") ||
            StreamRetrier.isRateLimitMessage(rawText) -> InterruptionReason.API_QUOTA
        lower.contains("コンテキスト") || lower.contains("context") || lower.contains("上限") ->
            InterruptionReason.CONTEXT_LIMIT
        lower.contains("通信") || lower.contains("network") || lower.contains("接続") || lower.contains("connection") ||
            lower.contains("timeout") ||
            // 12/24 03:13 定期点検 auto-d4ed8156・auto-00c41906・auto-57dbd5a0：同時に動く作業が増え、実行用アプリが前の命令で
            // 塞がっている間のファイル操作が待ちを超えて「実行用アプリが応答しません（stat …）」となり、どの種類にも当たらず
            // 「回復できない停止」で即失敗になった。実行用アプリが一時的に塞がっていただけなので待って続ける。
            lower.contains("実行用アプリが応答しません") ||
            // 12/26 16:32 定期点検：「stream was reset: CANCEL」（提供元が HTTP/2 の流れを途中で打ち切った。OkHttp の StreamResetException）が
            // どの種類にも当たらず「回復できない停止」で 1 回目から失敗になった（24 時間で 2 作業・91 分）。通信が切れただけなので待って続ける。
            lower.contains("stream was reset") ||
            // 12/26 21:32 定期点検：「Nvidia: Unable to resolve host "integrate.api.nvidia.com": No address associated with hostname」
            // （端末の DNS が一時的に引けない。Java の UnknownHostException）がどの種類にも当たらず「回復できない停止」で
            // 1 回目から失敗になった（24 時間で 5 作業・146 分）。通信が一時的に切れただけなので待って続ける。
            lower.contains("unable to resolve host") || lower.contains("no address associated with hostname") ||
            // 12/28 16:32 定期点検：「Read error: ssl=0x…: Failure in SSL library, usually a protocol error」（TLS の読み込み中に
            // 通信が切れた。javax.net.ssl.SSLException）がどの種類にも当たらず「回復できない停止」で 1 回目から失敗になった
            // （24 時間で 1 作業・4 分）。通信が一時的に切れただけなので待って続ける。
            lower.contains("failure in ssl library") || lower.contains("read error: ssl") || lower.contains("ssl handshake") ||
            // 12/22 定期点検 auto-64ab61ba ほか 4 件：「Stream stalled - no data received for 90s (timed out)」が
            // どの種類にも当たらず「回復できない停止」で即失敗になった。応答が途切れただけなので待って続ける。
            StreamRetrier.isStallFailure(rawText) -> InterruptionReason.NETWORK_ERROR
        lower.contains("モデル") || lower.contains("provider") || lower.contains("プロバイダ") || lower.contains("llm") ||
            lower.contains("not enabled for this request") ||
            // 12/21 auto-03944d67：モデルが無い道具（repo_browser.print_tree）を呼び、提供元が 400 で返した。モデル側の誤り。
            lower.contains("tool call validation failed") ||
            // 12/22 定期点検 auto-b4857894：動いている間にモデルの選び直しが切り替え先の一覧を入れ替え、使っていた切り替え先が
            // 一覧から外れて「Fallback routing changed」で失敗になった。許可の判定はそのまま（その送信は断る）で、
            // 作業は待ってから新しく選ばれたモデルを起点に続ける。許可外の切り替え先（outside …）は従来どおり失敗。
            lower.contains("fallback routing changed") ||
            // 12/23 12:35 定期点検 auto-0f596bde：12:27:36 のモデルの選び直しで切り替え先の一覧が入れ替わり、17 秒後の次のターンで
            // 使っていたモデル（Nvidia）が「outside this chat's allowed fallback routes」となって回復できない停止→失敗になった
            // （上の「Fallback routing changed」と同じ原因で、文言の出る場所だけが違う）。その送信は従来どおり断り、作業は待ってから
            // 再開する（再開時は新しく選ばれたモデルを起点にする。再開の回数は自動再開の上限で数える）。許可の判定は変えない。
            lower.contains("outside this chat's allowed fallback routes") ||
            // 12/23 17:35 定期点検 auto-69a750dd：「This model is currently experiencing high demand. … Please try again later.」が
            // どの種類にも当たらず「回復できない停止」で即失敗になった。提供元の一時的な混雑なので待って続ける。
            lower.contains("experiencing high demand") || lower.contains("model is overloaded") ||
            // 12/23 18:35 定期点検 auto-38d62925：「Model returned no output at all: the model may be down, rate-limited, or incompatible.」
            // （AgentEngine の空の返答の理由）がどの種類にも当たらず「回復できない停止」で即失敗になった。提供元側の空の返答なので待って続ける。
            lower.contains("returned no output at all") ||
            // 12/23 20:35 定期点検 auto-b1651492：「Model stopped after reasoning without producing an answer.」（同じく AgentEngine の
            // 空の返答の理由。考えただけで答えを出さなかった）がどの種類にも当たらず「回復できない停止」で即失敗になった。上と同じく待って続ける。
            lower.contains("stopped after reasoning without producing an answer") ||
            // 12/26 19:32 定期点検：「Model hit the token limit before producing output.」（AgentEngine の空の返答の理由。考えも答えも出さずに
            // 出力の上限で止まった）がどの種類にも当たらず「回復できない停止」で 1 回目から失敗になった（24 時間で 1 作業）。上と同じく待って続ける。
            lower.contains("token limit before producing output") ||
            lower.contains("upstream server error") || lower.contains("output limit while reasoning") || Regex("http 4\\d\\d|http 5\\d\\d").containsMatchIn(lower) ->
            InterruptionReason.MODEL_PROVIDER_ERROR
        lower.contains("interrupted") || lower.contains("プロセス終了") || lower.contains("process death") ->
            InterruptionReason.PROCESS_DEATH
        else -> InterruptionReason.UNEXPECTED_FAILURE
    }
}

enum class InterruptionReason(
    val label: String,
    val autoReopen: Boolean,
    val permanent: Boolean,
) {
    CONTEXT_LIMIT("コンテキスト上限", autoReopen = true, permanent = false),
    API_QUOTA("API利用制限・クォータ超過", autoReopen = true, permanent = false),
    NETWORK_ERROR("通信エラー", autoReopen = true, permanent = false),
    MODEL_PROVIDER_ERROR("モデル・Providerエラー", autoReopen = true, permanent = false),
    PROCESS_DEATH("アプリプロセス終了", autoReopen = true, permanent = false),
    USER_PAUSED("ユーザーによる一時停止", autoReopen = false, permanent = false),
    UNEXPECTED_FAILURE("実行中の予期しない失敗", autoReopen = true, permanent = false),
}
