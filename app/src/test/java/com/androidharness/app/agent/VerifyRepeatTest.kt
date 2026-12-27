package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VerifyRepeatTest {
    private val tmp = "合格: a.py / 不合格: コマンド「python3 scripts/export_emotion_csv.py /tmp/emotest 2>&1 && l」（PermissionError: [Errno 13] Permission denied: '/tmp/emotest'）"

    @Test fun brokenCheckStopsAtOnce() { assertNotNull(VerifyRepeat.decide(tmp, 1)) }

    @Test fun programUsingTmpIsFixableByWork() {
        assertNull(VerifyRepeat.decide("不合格: コマンド「python3 run.py」（Permission denied: '/tmp/x'）", 1))
    }

    @Test fun sameFailureTwiceStops() {
        val s = "不合格: コマンド「python3 -m unittest」（FAILED (failures=1)）"
        assertNull(VerifyRepeat.decide(s, 1)); assertNotNull(VerifyRepeat.decide(s, 2))
        assertEquals(VerifyRepeat.fingerprint("x 12 行目"), VerifyRepeat.fingerprint("x 345 行目"))
    }

    @Test fun executorNotRespondingIsNotWorkFailure() {
        val s = "合格: verify_demo.sh / 不合格: コマンド「bash verify_demo.sh」（コマンドが失敗しました: 作業場所の写しに失敗しました: 実行用アプリが応答しません（read tasks/goal-rsi/x.py））"
        assertEquals(true, VerifyRepeat.infraUnavailable(s))
        assertEquals(false, VerifyRepeat.infraUnavailable("不合格: コマンド「python3 -m unittest」（FAILED (failures=1)）"))
        val big = "不合格: コマンド「bash scripts/ci_analyze.sh」（コマンドが失敗しました: 作業場所の写しに失敗しました: 作業場所が大きすぎます（2000 ファイル・64MB まで）。多いもの: push-repo=240件/34MB）"
        assertEquals(true, VerifyRepeat.infraUnavailable(big))
    }

    @Test fun progressComparesFailCounts() {
        assertEquals(2, VerifyRepeat.failCount("合格: a / 不合格: b / 不合格: c"))
        assertEquals("first", VerifyRepeat.progressKind(null, 2))
        assertEquals("fewer", VerifyRepeat.progressKind(3, 1))
        assertEquals("same", VerifyRepeat.progressKind(2, 2))
        assertEquals("more", VerifyRepeat.progressKind(1, 2))
    }
}
