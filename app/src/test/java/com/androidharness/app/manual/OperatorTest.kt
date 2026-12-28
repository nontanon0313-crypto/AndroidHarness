package com.androidharness.app.manual

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OperatorTest {
    @Test fun `操作者は役割に無い画面を開けない`() {
        assertEquals("progress", OperatorRole.routeOf("progress"))
        assertNull(OperatorRole.routeOf("chat/123"))
        assertNull(OperatorRole.routeOf("files"))
        assertFalse(OperatorBridge.openScreen("terminal"))
        // 撮影の手順は役割にある画面だけ
        ManualShots.SHOTS.forEach { assertTrue(it.id, OperatorRole.routeOf(it.screen) != null) }
    }
    @Test fun `撮る時期は手順の版が変わったときか1日たったとき`() {
        val now = 10L * 24 * 60 * 60_000L
        assertTrue(OperatorSession.due(0, now, now))
        assertFalse(OperatorSession.due(ManualShots.VERSION, now - 60_000L, now))
        assertTrue(OperatorSession.due(ManualShots.VERSION, now - OperatorSession.MIN_GAP_MS, now))
    }
    @Test fun `キーやメールアドレスに見える文字は塗る`() {
        assertTrue(ScreenCapture.isSecret("sk-or-v1-abcdef123456"))
        assertTrue(ScreenCapture.isSecret("nvapi-ABCDEFGH1234"))
        assertTrue(ScreenCapture.isSecret("me@example.com"))
        assertTrue(ScreenCapture.isSecret("a".repeat(40)))
        assertFalse(ScreenCapture.isSecret("AI モデルの登録"))
        assertFalse(ScreenCapture.isSecret("nemotron-3.5-super-120b"))
    }
}
