package com.androidharness.app.agent

import com.androidharness.app.agent.QuestionTriage.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionTriageTest {
    // DETERMINISTIC_PLAN.md「振り分けの仕組み」の例の 6 問
    @Test fun definitionGoesToDirect() {
        val d = QuestionTriage.triage("「確認用アプリ」とは何か")
        assertEquals(Stage.DIRECT, d.stage)
        assertEquals(listOf("def-verifier"), d.definitionIds)
    }

    @Test fun remainingMinutesGoesToCalcWhenInputsKnown() {
        val d = QuestionTriage.triage("このモデルの上限が戻るまであと何分か",
            mapOf("終わりの時刻" to "2026-12-27T03:10", "今の時刻" to "2026-12-27T01:40"))
        assertEquals(Stage.CALC, d.stage)
        assertEquals("残り時間", d.calcRule)
    }

    @Test fun impactGoesToDerive() {
        assertEquals(Stage.DERIVE, QuestionTriage.triage("この関数を変えると影響するファイルはどれか").stage)
    }

    @Test fun lastErrorGoesToTool() {
        assertEquals(Stage.TOOL, QuestionTriage.triage("最後に失敗した作業の誤りの文").stage)
    }

    @Test fun causeGoesToInferenceWithCandidates() {
        val d = QuestionTriage.triage("この誤りの原因は何か")
        assertEquals(Stage.INFERENCE, d.stage)
        assertTrue(d.withCandidates)
    }

    @Test fun designGoesToInference() {
        val d = QuestionTriage.triage("新しい機能の設計をどうするか")
        assertEquals(Stage.INFERENCE, d.stage)
        assertFalse(d.withCandidates)
    }

    // 境界
    @Test fun calcWithMissingInputsDoesNotCalc() {
        val d = QuestionTriage.triage("このモデルの上限が戻るまであと何分か", mapOf("今の時刻" to "2026-12-27T01:40"))
        assertEquals(Stage.INFERENCE, d.stage)
        assertEquals(listOf("終わりの時刻"), d.missingInputs)
    }

    @Test fun registeredFormulaGoesToCalc() {
        val d = QuestionTriage.triage("今日の成功率は", mapOf("成功件数" to "37", "試行件数" to "38"))
        assertEquals(Stage.CALC, d.stage)
        assertEquals("成功率", d.calcRule)
    }

    @Test fun coOccurrenceIsNotDerived() {
        assertEquals(Stage.INFERENCE, QuestionTriage.triage("一緒に見たファイルに影響するものはどれか").stage)
    }

    @Test fun unknownTermIsNotDirect() {
        assertEquals(Stage.INFERENCE, QuestionTriage.triage("ふわふわとは何か").stage)
    }

    @Test fun guessCertaintyIsNeverDirect() {
        assertTrue(Definitions.BUILTIN.all { it.certainty.direct })
        assertFalse(Definitions.Certainty.GUESS.direct)
    }

    @Test fun undecidedGoesToResearch() {
        assertEquals(Stage.RESEARCH, QuestionTriage.triage("この誤りの原因は何か", inferenceUndecided = true).stage)
    }
}
