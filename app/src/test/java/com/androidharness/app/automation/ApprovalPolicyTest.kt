package com.androidharness.app.automation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApprovalPolicyTest {
    @Test fun processChangeNeedsNoApproval() {
        assertFalse(ApprovalPolicy.needsApproval("verifyコマンドとchecksの標準規格策定", "確認コマンドの書き方の標準を定め、preflight_check に追加する"))
        assertFalse(ApprovalPolicy.needsApproval("作業場所の環境設定を整える", "設定を変える"))
        assertTrue(ApprovalPolicy.needsApproval("世界のモデルを作る", "作業の結果を予測するための内部の模型を作り、計画に使う"))
    }

    @Test fun textPutsPlainWordsFirstAndHidesCommands() {
        val checks = listOf(Json.parseToJsonElement("""{"type":"command","command":"python3 scripts/x.py && echo OK","text":"OK"}""") as JsonObject)
        val t = ApprovalPolicy.text(ApprovalPolicy.fallback("世界のモデル"), "やること", checks)
        assertTrue(t.startsWith("承認してほしいこと："))
        assertFalse(t.contains("python3"))
        assertFalse(ApprovalPolicy.plain("notes/verify.md を作る").contains(".md"))
    }
}
