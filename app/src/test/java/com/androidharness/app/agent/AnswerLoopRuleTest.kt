package com.androidharness.app.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** B-1: 回答本文は暴走（完全一致の反復）だけをループとみなす。 */
class AnswerLoopRuleTest {

    @Test
    fun ツールを使って進める普通の説明はループにしない() {
        val text = "設定ファイルを確認します。\n" +
            "次に、テストの結果を確認します。問題がなければ修正します。\n" +
            "git add と git commit を行います。"
        assertFalse(OutputLoopDetector.inspectRunaway(text).detected)
    }

    @Test
    fun 同じ文の暴走は止める() {
        val line = "ローカル検証を実行可能な範囲で実施します。まずGradle Wrapperの状態を確認します。"
        assertTrue(OutputLoopDetector.inspectRunaway(List(4) { line }.joinToString("\n")).detected)
        assertTrue(OutputLoopDetector.inspectRunaway(line.repeat(4)).detected)
    }
}
