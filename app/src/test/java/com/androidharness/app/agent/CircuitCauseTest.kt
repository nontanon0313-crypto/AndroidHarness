package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CircuitCauseTest {
    @Test fun verifyFail() = assertEquals("確認に不合格", CircuitCause.of("検証失敗: 不合格: experiment/hello.py（ファイルがありません）"))
    @Test fun loop() = assertEquals("返答の繰り返しで打ち切り", CircuitCause.of("返答の繰り返しで打ち切り（output_loop_aborted）。3 分後に別のモデルで再開"))
    @Test fun tokenLimit() = assertEquals("トークンの上限", CircuitCause.of("使用量の上限に達しました（Token limit reached）"))
    @Test fun blank() = assertEquals("記録なし", CircuitCause.of(null))
    @Test fun other() = assertEquals("その他", CircuitCause.of("なにか"))
    @Test fun messageKeepsPrefix() {
        val m = CircuitCause.message(3, "実行中の予期しない失敗", "検証失敗: x")
        // Evaluation は「回完了しなかったため自動再開を停止」で打ち切りの作業を見つけるので、この文は残す。
        assertTrue(m.contains("回完了しなかったため自動再開を停止"))
        assertTrue(m.endsWith("（最後の止まり方：確認に不合格）"))
    }
    @Test fun otherKeepsExcerpt() {
        val m = CircuitCause.message(3, "モデル・Providerエラー", "なにか\n変な止まり方")
        assertTrue(m.contains("（最後の止まり方：その他）：なにか 変な止まり方"))
    }
}
