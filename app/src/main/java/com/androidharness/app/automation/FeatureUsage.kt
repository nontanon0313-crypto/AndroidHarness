package com.androidharness.app.automation

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 仕組みが端末で実際に使われたかの回数（12/24：引き継ぎ・出力の絞り込みが書き戻しに記録されず、端末で確かめられなかった）。
 * 回数と最後の時刻だけを残し、書き戻しの featureUsage に出す。動作には影響しない。
 * 時間を測るものは通算の平均・最長に加え、その日（端末の時刻）の回数と平均を「・今日 n 回 平均 m 秒」で出す（12/28 18:32）。
 */
object FeatureUsage {
    @Volatile private var prefs: SharedPreferences? = null

    fun attach(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("feature_usage", Context.MODE_PRIVATE)
    }

    fun hit(key: String, now: Long = System.currentTimeMillis()) {
        val p = prefs ?: return
        runCatching {
            synchronized(this) {
                p.edit().putLong("n_$key", p.getLong("n_$key", 0) + 1).putLong("t_$key", now).apply()
            }
        }
    }

    /** かかった時間を足す（12/27：枠が空くのに始まらない原因を測る）。回数・合計・最長を残す。 */
    fun time(key: String, ms: Long, now: Long = System.currentTimeMillis()) {
        val p = prefs ?: return
        runCatching {
            synchronized(this) {
                // 12/28 18:32：通算の平均だけでは修正の後に縮んだか分からない（resumeStepStart 通算 平均 37 秒）ので、その日の分も残す。
                val day = dayOf(now)
                val same = p.getString("dd_$key", null) == day
                p.edit().putLong("n_$key", p.getLong("n_$key", 0) + 1).putLong("t_$key", now)
                    .putLong("ms_$key", p.getLong("ms_$key", 0) + ms).putLong("mx_$key", maxOf(p.getLong("mx_$key", 0), ms))
                    .putString("dd_$key", day)
                    .putLong("dn_$key", (if (same) p.getLong("dn_$key", 0) else 0) + 1)
                    .putLong("dms_$key", (if (same) p.getLong("dms_$key", 0) else 0) + ms).apply()
                // 01/01 18:32：今日の平均だけでは、昼の壊れていた時間（14:40〜17:23）を含み、直した後に縮んだかが夜まで分からない。
                // 時ごとの箱を今の時と前の時の 2 つだけ持ち、snapshot に「この 2 時間」の回数と平均を出す。
                val hour = now / 3_600_000L
                val cur = p.getLong("hh_$key", -1)
                val e = p.edit()
                if (cur != hour) {
                    if (cur == hour - 1) e.putLong("ph_$key", cur).putLong("phn_$key", p.getLong("hn_$key", 0)).putLong("phms_$key", p.getLong("hms_$key", 0))
                    else e.putLong("ph_$key", -1).putLong("phn_$key", 0).putLong("phms_$key", 0)
                    e.putLong("hh_$key", hour).putLong("hn_$key", 1).putLong("hms_$key", ms)
                } else e.putLong("hn_$key", p.getLong("hn_$key", 0) + 1).putLong("hms_$key", p.getLong("hms_$key", 0) + ms)
                e.apply()
            }
        }
    }

    /** 「回数 回・最後 MM/dd HH:mm」の形（時間を測るものは「・平均 n 秒・最長 n 秒」を足す）。 */
    fun snapshot(): Map<String, String> {
        val p = prefs ?: return emptyMap()
        val fmt = SimpleDateFormat("MM/dd HH:mm", Locale.JAPAN)
        return p.all.keys.filter { it.startsWith("n_") }.map { it.removePrefix("n_") }.sorted().associateWith { k ->
            val n = p.getLong("n_$k", 0)
            val time = if (p.contains("ms_$k") && n > 0) "・平均 ${p.getLong("ms_$k", 0) / n / 1000} 秒・最長 ${p.getLong("mx_$k", 0) / 1000} 秒" else ""
            val dn = p.getLong("dn_$k", 0)
            val today = if (time.isNotEmpty() && dn > 0 && p.getString("dd_$k", null) == dayOf(System.currentTimeMillis()))
                "・今日 $dn 回 平均 ${p.getLong("dms_$k", 0) / dn / 1000} 秒" else ""
            "$n 回・最後 ${fmt.format(Date(p.getLong("t_$k", 0)))}$time$today${recent(p, k, System.currentTimeMillis())}"
        }
    }

    /** 「・この 2 時間 n 回 平均 m 秒」（今の時と前の時の箱。時間を測るものだけ）。 */
    internal fun recent(p: SharedPreferences, k: String, now: Long): String {
        if (!p.contains("hh_$k")) return ""
        val hour = now / 3_600_000L
        var n = 0L; var ms = 0L
        val cur = p.getLong("hh_$k", -1)
        if (cur == hour || cur == hour - 1) { n += p.getLong("hn_$k", 0); ms += p.getLong("hms_$k", 0) }
        val prev = p.getLong("ph_$k", -1)
        if (cur == hour && prev == hour - 1) { n += p.getLong("phn_$k", 0); ms += p.getLong("phms_$k", 0) }
        return if (n > 0) "・この 2 時間 $n 回 平均 ${ms / n / 1000} 秒" else ""
    }

    private fun dayOf(ms: Long): String = SimpleDateFormat("yyyyMMdd", Locale.JAPAN).format(Date(ms))

    const val HANDOFF_RESUME = "handoffResume"
    /** 12/26 20:32：「ファイルがありません」で落ちた確認のうち、同じ名前のファイルが別の場所にあった／どこにも無かった数。 */
    const val VERIFY_MISSING_ELSEWHERE = "verifyMissingElsewhere"
    const val VERIFY_MISSING_NOWHERE = "verifyMissingNowhere"
    /** 12/28：作業のモデルが確認の見るファイルを作らずに終えようとして、作るよう 1 回促した数（MissingFileNudge）。 */
    const val VERIFY_MISSING_NUDGED = "verifyMissingNudged"
    /** 12/28 22:32：そのうち、確認の命令が直接動かすファイル（unittest tests/test_x.py など）が無くて促した数。 */
    const val VERIFY_MISSING_NUDGED_CMD = "verifyMissingNudgedCmd"
    /** 12/29：確認の命令の試験が、読み込めない場所の自前のモジュールを読み込んでいて、直すよう 1 回促した数（MissingFileNudge.unresolvedImports）。 */
    const val VERIFY_IMPORT_NUDGED = "verifyImportNudged"
    /** 12/29 16:32：確認の命令の出力に求める文字列が作業の道具の結果に一度も出ないまま終えようとして、確かめるよう 1 回促した数（MissingFileNudge.unseenOutputs）。 */
    const val VERIFY_OUTPUT_NUDGED = "verifyOutputNudged"
    /**
     * 12/30 06:32：同じ回答の繰り返しの見分け（RepeatedAnswerScope.classify）。いつもの繰り返しで止めた数、
     * 確認の前の促しの下書きと同じで促しの後に道具を使わず止めた数、促しの後に道具で直したので止めなかった数。
     */
    const val REPEAT_STOP_OTHER = "repeatStopOther"
    const val REPEAT_STOP_AFTER_NUDGE = "repeatStopAfterNudge"
    const val REPEAT_KEPT_AFTER_NUDGE = "repeatKeptAfterNudge"
    /** 12/31：道具を呼ぶときに添えた文と同じまとめを、道具を使った後の最後の答えとして書いた（止めずに確認へ進めた）。 */
    const val REPEAT_KEPT_AFTER_TOOLS = "repeatKeptAfterTools"
    /** 12/30 10:32：いつもの繰り返しで止めたとき、似ていた前の回答の直後の種類と、その後の道具の数（RepeatedAnswerScope.repeatContext）。記録だけ。 */
    const val REPEAT_STOP_CTX_PREFIX = "repeatStopCtx_"
    /** 12/30 08:32：回答指紋の再出現で止めた数（促しの後に道具を使った回／それ以外）。原因の切り分けの記録だけ。 */
    const val FP_STOP_AFTER_NUDGE_WORKED = "fpStopAfterNudgeWorked"
    const val FP_STOP_OTHER = "fpStopOther"
    /** 12/27：file_exists がフォルダを指し、フォルダがあって合格した数。 */
    const val VERIFY_DIR_EXISTS = "verifyDirExists"
    /** 12/28 フェーズ 13：ファイルの有無だけで合格した作業の数と、そのファイルが空・形が壊れている・中身なしだった数（記録だけ）。 */
    const val FILE_ONLY_PASS = "fileOnlyPass"
    const val FILE_ONLY_EMPTY = "fileOnlyEmpty"
    const val FILE_ONLY_BAD_JSON = "fileOnlyBadJson"
    const val FILE_ONLY_STUB = "fileOnlyStub"
    const val HANDOFF_SPLIT = "handoffSplit"
    const val READ_OUTPUT_PATTERN = "readToolOutputPattern"
    const val READ_OUTPUT_LINES = "readToolOutputLines"
    const val READ_OUTPUT_PAGE = "readToolOutputPage"
    const val FRESH_SHELL_TRUNCATED = "freshShellTruncated"
    // 避けるモデルがある作業の始めのモデル（12/24 20:30：繰り返しで打ち切った後も 28/77 が同じモデルで再開していた）
    const val MODEL_AVOID_PRIMARY_SAME = "modelAvoidPrimarySame"
    const val MODEL_AVOID_PICKED_SAME = "modelAvoidPickedSame"
    const val MODEL_AVOID_OTHER_PROVIDER_SAME_NAME = "modelAvoidOtherProviderSameName"
    const val MODEL_AVOID_HARNESS_AUTO = "modelAvoidHarnessAuto"
    const val MODEL_AVOID_OTHER = "modelAvoidOther"
    const val MODEL_AVOID_ERROR = "modelAvoidError"
    // 打ち切りの多いモデルの後回し（12/25：打ち切り 94 回中 67 回が 1 つのモデル）
    const val MODEL_LOOP_PRONE_SKIPPED = "modelLoopProneSkipped"
    const val MODEL_LOOP_PRONE_KEPT = "modelLoopProneKept"
    /** 12/26：検証の不合格が多いモデルを後回しにした回・他に候補が無く使った回。 */
    const val MODEL_VERIFY_PRONE_SKIPPED = "modelVerifyProneSkipped"
    const val MODEL_VERIFY_PRONE_KEPT = "modelVerifyProneKept"
    /** 12/26：途中の切り替え先で、打ち切り・検証の不合格が多いモデルを後回しにして別のモデルへ切り替えた回・それでも使った回。 */
    const val FALLBACK_PRONE_SKIPPED = "fallbackProneSkipped"
    const val FALLBACK_PRONE_KEPT = "fallbackProneKept"
    // 一時的な止まり（混雑・通信・実行用アプリの応答なし・空の返答）で再開の回数を返した（12/25）
    const val TRANSIENT_REFUND = "transientRefund"
    // 「進行中」のまま残った作業を拾い直したときに再開の回数を返した回（12/25 10:35）
    const val ORPHAN_REFUND = "orphanRefund"
    // 返答の繰り返しの打ち切りで再開の回数を返した回（12/26 22:32・同じ作業で 2 回まで）
    const val LOOP_REFUND = "loopRefund"
    // 確認の不合格が続くとき、前の不合格と比べて不合格の数が減った・同じ・増えた回（12/27 22:32・記録だけ）
    const val VERIFY_FAIL_FEWER = "verifyFailFewer"
    const val VERIFY_FAIL_SAME_COUNT = "verifyFailSameCount"
    const val VERIFY_FAIL_MORE = "verifyFailMore"
    // 打ち切りで終わった回のモデルの決まり方（12/25 14:40：始めでは後回しにしているのに打ち切りが 1 つのモデルに偏る）
    const val LOOP_STOP_SWITCHED_MODEL = "loopStopSwitchedModel"
    const val LOOP_STOP_START_MODEL_FOLLOW_UP = "loopStopStartModelFollowUp"
    const val LOOP_STOP_START_MODEL_NEW = "loopStopStartModelNew"
    /** 中期目標の完了確認で「./x.sh」を「bash x.sh」に直した数（12/25 20:40）。 */
    const val GOAL_CHECK_SH_REWRITTEN = "goalCheckShRewritten"
    /** 中期目標の完了確認の不合格の後に「目標の確認を通す」作業を作った回数（12/29 14:32）。 */
    const val GOAL_FIX_MADE = "goalFixMade"
    /** 作業探しの件数の上限から、すぐ動けない待ちの作業を外したので探せた回（12/29 22:32）。 */
    const val DISCOVERY_WAIT_EXCLUDED = "discoveryWaitExcluded"
    /** 中期目標を分け直すとき、前回の完了確認の不合格の文（足りない所）を渡した数（12/27 04:32）。 */
    const val GOAL_CHECK_GAP_GIVEN = "goalCheckGapGiven"
    /** 12/28：進めている中期目標が無いので、作業探しで次の中期目標を求めた回数。 */
    const val NO_MID_ASK_MID = "noMidAskMid"
    /** 12/28 19:32：進めている中期目標が無いとき、やり方の改善の言葉を含む中期目標の提案を、自己改善に落とさず中期目標のまま登録した数。 */
    const val NO_MID_KEPT_MID = "noMidKeptMid"
    /** 12/30 12:32：同じファイルの未完了の作業が多いので、作業探しの候補を登録しなかった数。 */
    const val DISCOVERY_FILE_CROWDED = "discoveryFileCrowded"
    /** 作業探しに今の弱点（直近 24h の失敗・中断の理由の上位）を渡した数と、渡すものが無かった数（12/26 02:40。渡した時刻が端末の設定にだけ残り確かめられなかった）。 */
    const val WEAKNESS_BRIEF_GIVEN = "weaknessBriefGiven"
    const val WEAKNESS_BRIEF_EMPTY = "weaknessBriefEmpty"
    /** 作業探しの弱点に、問題集で解けなかった・1 回目で落ちた問題を足した数（12/26 21:32 フェーズ 9 の問題集の子 3）。 */
    const val BENCH_WEAK_GIVEN = "benchWeakGiven"
    /**
     * 12/26 14:40：見回りで「始められる作業があるのに空いている」が平均 5.9 枠（上限 12・上限まで 0/14 回）。
     * 再開の判定が、すぐ始められる作業を始めなかった理由ごとの回数（記録だけ。動作は変えない）。
     */
    const val RESUME_STARTED = "resumeStarted"
    const val RESUME_SKIP_FILE_BUSY = "resumeSkipFileBusy"
    const val RESUME_SKIP_USER_PAUSED = "resumeSkipUserPaused"
    const val RESUME_DEFERRED = "resumeDeferred"
    const val RESUME_ALREADY_RUNNING = "resumeAlreadyRunning"
    const val RESUME_START_FAILED = "resumeStartFailed"
    const val RESUME_LIMIT_REACHED = "resumeLimitReached"
    /** 12/27：再開の判定 1 回にかかった時間と、その中で相談役の返事を待った時間（判定はロックの中で 1 件ずつ始める）。 */
    const val RESUME_JUDGE_TIME = "resumeJudgeTime"
    const val RESUME_ADVISOR_WAIT = "resumeAdvisorWait"
    /** 12/27 12:32：ロックを取る前に、始める見込みの作業の相談をまとめて並行で頼んだ時間（1 秒以上だけ）。 */
    const val RESUME_ADVISOR_PREFETCH = "resumeAdvisorPrefetch"
    /**
     * 12/27 16:32 定期点検：相談役の先読み（a431309）の後も、始められる作業があるのに空いている回の 12 回中 9 回がロック待ち・3 回が判定の途中
     * （途中の経過 平均 約 180 秒）で、相談役の待ちは 3 回だけ。判定の中のどこに時間がかかっているかを段ごとに数える（1 秒以上だけ。記録だけ）。
     */
    const val RESUME_STEP_HOUSEKEEP = "resumeStepHousekeep"   // 判定の前処理（期限切れの回収・取り残しの拾い直し・作業の一覧）
    const val RESUME_STEP_CLASSIFY = "resumeStepClassify"     // 中断の理由の判定
    const val RESUME_STEP_PREDICT = "resumeStepPredict"       // 結果の予測の保存
    const val RESUME_STEP_WORKSPACE = "resumeStepWorkspace"   // 隔離作業場所の用意・チャットの作成
    const val RESUME_STEP_MODEL = "resumeStepModel"           // 始めのモデルの振り分け
    const val RESUME_STEP_HANDOFF = "resumeStepHandoff"       // 前の回の引き継ぎの組み立て
    const val RESUME_STEP_START = "resumeStepStart"           // 実行の開始（相談役の待ち・引き継ぎを含む）
    /** 12/28 03:32：判定の中で相談役の先読みが済んでおらず、待たずに方針なしで始めた回。 */
    const val RESUME_ADVISOR_SKIP = "resumeAdvisorSkip"
    /** 12/28 03:32：実行の開始で、作業場所の鍵（RunManager.workspaceGuard）が空くのを待った時間（1 秒以上だけ。記録だけ）。 */
    const val RESUME_STEP_GUARD = "resumeStepGuard"
    /** 12/28 08:32：作業の後処理で、確認の命令を作業場所の鍵の外で先に走らせた時間（回数・平均・最長）。 */
    const val VERIFY_PRE_TIME = "verifyPreTime"
    /** 12/28 08:32：先に走らせた確認の仕様が、鍵の中で読んだ仕様と違い、確かめ直した回。 */
    const val VERIFY_PRE_MISMATCH = "verifyPreMismatch"
    /** 12/28 08:32：作業の後処理が作業場所の鍵を待った時間・持っていた時間（1 秒以上だけ。記録だけ）。 */
    const val FINISH_GUARD_WAIT = "finishGuardWait"
    const val FINISH_GUARD_HOLD = "finishGuardHold"
    /**
     * 12/31 05:32 先に効率 E-1d：verifyPreTime が今日 平均 2,709 秒（45 分）で、04:44 の見回りの進行中 12 件全部が「確認・後続の実行中」だった。
     * 確認用アプリは 1 つずつしか確かめない（ExecutorVerifier の鍵）ので、待ちと実際の確かめを分けて測る（記録だけ・動作は変えない）。
     * verifyCmdQueue＝確認の命令を頼んだときに先に待っていた数（「平均 n 秒」の n が件数）、verifyCmdTime＝頼んでから結果までの時間、
     * verifyCmdSolo＝先に待っていたものが無かったときの時間（≒ 1 回の確かめにかかる時間）。
     */
    const val VERIFY_CMD_QUEUE = "verifyCmdQueue"
    const val VERIFY_CMD_TIME = "verifyCmdTime"
    const val VERIFY_CMD_SOLO = "verifyCmdSolo"
    /** 12/31 E-1e-1：前の確認（ファイル・前のコマンド）が不合格だったので確認用アプリへ頼まなかったコマンドの数。 */
    const val VERIFY_CMD_SKIPPED = "verifyCmdSkipped"
    /** 01/01 20:32 定期点検：確認「ls フォルダ」で text がフォルダ名の形を「ls -d フォルダ」に直した数（Discovery.lsDirFix）。 */
    const val LS_DIR_FIXED = "lsDirFixed"
    /** 01/01 23:32 定期点検（E-1h-4）：作業探しの確認が型を緩めても読めないので登録しなかった数（Discovery）。 */
    const val SPEC_UNREADABLE_REJECTED = "specUnreadableRejected"
    /**
     * 12/28 05:32 定期点検：12/28 は再開待ちだけの回の時刻待ちが平均 20 件で、理由の 144/160 が「強いモデルが空くまで先送り」（MT4）。
     * 先送りは「その間は他の作業を回す」前提だが、1 件も始めずに枠が空いたまま終わった回を数える（記録だけ。動作は変えない）。
     * resumeDeferIdle＝その回の数、resumeDeferIdleTasks＝その回に先送りした作業の数、resumeDeferIdleSlots＝その回に空いていた枠の数（どちらも「平均 n 秒」の n が 1 回あたりの件数・枠数）。
     */
    const val RESUME_DEFER_IDLE = "resumeDeferIdle"
    const val RESUME_DEFER_IDLE_TASKS = "resumeDeferIdleTasks"
    const val RESUME_DEFER_IDLE_SLOTS = "resumeDeferIdleSlots"

    /** [block] にかかった時間を、1 秒以上なら [key] に数える。 */
    inline fun <T> timed(key: String, block: () -> T): T {
        val t0 = System.currentTimeMillis()
        try { return block() } finally {
            val ms = System.currentTimeMillis() - t0
            if (ms >= 1_000L) time(key, ms)
        }
    }
}
