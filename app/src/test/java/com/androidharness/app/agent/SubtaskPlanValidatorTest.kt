package com.androidharness.app.agent

import com.androidharness.app.data.db.WorkTaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** T5-2: モデルが提案した子タスク計画の検査。 */
class SubtaskPlanValidatorTest {

    private val parent = WorkTaskEntity(id = "p", parentId = "root", phase = 1, title = "親", progressState = "進行中", createdAt = 0, updatedAt = 0)
    private val check = """{"checks":[{"type":"file_exists","path":"a.txt"}]}"""

    private fun drafts(json: String) = SubtaskPlanValidator.parseDrafts(json).also { assertNotNull(json, it) }!!

    private fun rejected(r: SubtaskPlanValidator.Result): List<String> =
        (r as? SubtaskPlanValidator.Result.Rejected)?.errors ?: throw AssertionError("合格してしまった: $r")

    @Test
    fun validPlanIsAcceptedWithParentScopedIdsAndDependencies() {
        val r = SubtaskPlanValidator.validate(parent, 1, emptyList(), drafts("""[
            {"key":"a","title":"A","purpose":"a を作る","verification":$check},
            {"key":"b","title":"B","purpose":"b を作る","verification":$check,"dependsOn":["a"]}
        ]"""))
        val ok = r as SubtaskPlanValidator.Result.Ok
        assertEquals(listOf("p.a", "p.b"), ok.subtasks.map { it.id })
        assertEquals(listOf("p.a"), ok.subtasks[1].dependsOn)
        assertNotNull(CompletionVerifier.parse(ok.subtasks[0].verificationJson))
    }

    @Test
    fun subtaskWithoutVerificationIsRejected() {
        val errors = rejected(SubtaskPlanValidator.validate(parent, 1, emptyList(),
            drafts("""[{"key":"a","title":"A","purpose":"x"}]""")))
        assertTrue(errors.joinToString(), errors.any { it.contains("verification.checks") })
    }

    @Test
    fun badChecksAreRejected() {
        val errors = rejected(SubtaskPlanValidator.validate(parent, 1, emptyList(), drafts("""[
            {"key":"a","title":"A","purpose":"x","verification":{"checks":[{"type":"command","path":"x"}]}},
            {"key":"b","title":"B","purpose":"x","verification":{"checks":[{"type":"file_line_equals","path":"x","text":"y"}]}}
        ]""")))
        assertEquals(2, errors.size)
    }

    @Test
    fun cyclesUnknownDependenciesAndDuplicatesAreRejected() {
        assertTrue(rejected(SubtaskPlanValidator.validate(parent, 1, emptyList(), drafts("""[
            {"key":"a","title":"A","purpose":"x","verification":$check,"dependsOn":["b"]},
            {"key":"b","title":"B","purpose":"x","verification":$check,"dependsOn":["a"]}
        ]"""))).any { it.contains("循環") })
        assertTrue(rejected(SubtaskPlanValidator.validate(parent, 1, emptyList(), drafts("""[
            {"key":"a","title":"A","purpose":"x","verification":$check,"dependsOn":["zzz"]}
        ]"""))).any { it.contains("zzz") })
        assertTrue(rejected(SubtaskPlanValidator.validate(parent, 1, emptyList(), drafts("""[
            {"key":"a","title":"A","purpose":"x","verification":$check},
            {"key":"a","title":"A2","purpose":"x","verification":$check}
        ]"""))).any { it.contains("重複") })
    }

    @Test
    fun existingSiblingCanBeADependencyButNotReused() {
        val sibling = WorkTaskEntity(id = "p.a", parentId = "p", phase = 1, title = "A", progressState = "完了", createdAt = 0, updatedAt = 0)
        val ok = SubtaskPlanValidator.validate(parent, 1, listOf(sibling), drafts("""[
            {"key":"b","title":"B","purpose":"x","verification":$check,"dependsOn":["p.a"]}
        ]""")) as SubtaskPlanValidator.Result.Ok
        assertEquals(listOf("p.a"), ok.subtasks[0].dependsOn)
        assertTrue(rejected(SubtaskPlanValidator.validate(parent, 1, listOf(sibling), drafts("""[
            {"key":"a","title":"A","purpose":"x","verification":$check}
        ]"""))).any { it.contains("既に") })
    }

    @Test
    fun limitsAreEnforced() {
        val many = (1..11).joinToString(",", "[", "]") { """{"key":"k$it","title":"T","purpose":"x","verification":$check}""" }
        assertTrue(rejected(SubtaskPlanValidator.validate(parent, 1, emptyList(), drafts(many))).any { it.contains("10 件") })
        assertTrue(rejected(SubtaskPlanValidator.validate(parent, SubtaskPlanValidator.MAX_DEPTH, emptyList(),
            drafts("""[{"key":"a","title":"A","purpose":"x","verification":$check}]"""))).any { it.contains("階層") })
        assertTrue(rejected(SubtaskPlanValidator.validate(parent, 1, emptyList(),
            drafts("""[{"key":"Bad Key","title":"A","purpose":"x","verification":$check}]"""))).any { it.contains("key は") })
    }

    @Test
    fun malformedJsonIsNotParsed() {
        assertEquals(null, SubtaskPlanValidator.parseDrafts("[{\"key\":"))
    }
}
