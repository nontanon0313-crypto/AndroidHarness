package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Test

class TaskDifficultyTest {
    @Test fun `渡された作業ややり直しは難しい・自分で作った易しい作業は易しい`() {
        assertEquals(TaskDifficulty.EASY, TaskDifficulty.estimate(own = true, category = "OTHER", checks = 1, priorAttempts = 0))
        assertEquals(TaskDifficulty.NORMAL, TaskDifficulty.estimate(own = true, category = "CODE", checks = 1, priorAttempts = 0))
        assertEquals(TaskDifficulty.HARD, TaskDifficulty.estimate(own = false, category = "CODE", checks = 1, priorAttempts = 0))
        assertEquals(TaskDifficulty.HARD, TaskDifficulty.estimate(own = true, category = "CODE", checks = 0, priorAttempts = 1))
        assertEquals(TaskDifficulty.NORMAL, TaskDifficulty.estimate(own = true, category = "CODE", checks = 5, priorAttempts = 0))
        assertEquals(TaskDifficulty.HARD, TaskDifficulty.estimate(own = false, category = "OTHER", checks = 0, priorAttempts = 0))
    }
    @Test fun `確認の項目の数と結果の点`() {
        assertEquals(3, TaskDifficulty.checks("a\n\nb\nc\n"))
        assertEquals(1.0, TaskDifficulty.score(true, true), 1e-9)
        assertEquals(0.6, TaskDifficulty.score(true, false), 1e-9)
        assertEquals(0.0, TaskDifficulty.score(false, false), 1e-9)
    }
}
