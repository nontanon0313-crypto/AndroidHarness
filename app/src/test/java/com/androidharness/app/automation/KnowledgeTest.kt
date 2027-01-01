package com.androidharness.app.automation

import com.androidharness.app.data.db.KnowledgeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeTest {
    private fun k(cond: String) = KnowledgeEntity("k1", "PITFALL", "push の前に状態を確認する", cond, "", "INFERRED",
        0.3, 0, 0, null, "ACTIVE", 0, 0)

    @Test fun parseAcceptsOnlyTheStrictShape() {
        val reply = "結果です\n[{\"type\":\"pitfall\",\"text\":\"push の前に git status を見る\",\"conditions\":\"GIT isolated_git_push\"}," +
            "{\"type\":\"OPINION\",\"text\":\"よくない種類\",\"conditions\":\"GIT\"}," +
            "{\"type\":\"FACT\",\"text\":\"短\",\"conditions\":\"GIT\"}," +
            "{\"type\":\"FACT\",\"text\":\"条件が無いので捨てる\"}]"
        val items = Learner.parse(reply)
        assertEquals(1, items.size)
        assertEquals("PITFALL", items[0].type)
    }

    @Test fun parseRejectsNonJson() {
        assertTrue(Learner.parse("知識はありません").isEmpty())
    }

    @Test fun matchesByCategoryOrKeyword() {
        assertTrue(KnowledgeBase.matches(k("GIT push"), "GIT", ""))
        assertTrue(KnowledgeBase.matches(k("ALL"), "CODE", ""))
        assertTrue(KnowledgeBase.matches(k("GIT kakeibo"), "CODE", "kakeibo.py を作る"))
        assertFalse(KnowledgeBase.matches(k("GIT push"), "CODE", "合計を計算する"))
    }

    @Test fun similarityOfNearTexts() {
        assertTrue(Learner.similarity("push の前に git status を確認する", "push の前に git status を確認すること") > 0.7)
        assertTrue(Learner.similarity("push の前に git status を確認する", "CSV の列名を先に読む") < 0.2)
    }

    @Test fun contextBlockShowsKnowledge() {
        val task = com.androidharness.app.data.db.WorkTaskEntity(id = "t", title = "題", progressState = "未着手", createdAt = 0, updatedAt = 0)
        val text = com.androidharness.app.agent.TaskContextGuard.contextBlock(task, null, knowledge = listOf("［注意］push の前に確認"))
        assertTrue("過去の経験から学んだこと" in text && "push の前に確認" in text)
    }


    @Test fun infraFailuresAreSeparated() {
        assertTrue(ExperienceRecorder.isInfraFailure(listOf("回復できない停止: OpenRouter: HTTP 429: Rate limit exceeded")))
        assertTrue(ExperienceRecorder.isInfraFailure(listOf("Model called python tool which was not enabled for this request")))
        assertFalse(ExperienceRecorder.isInfraFailure(listOf("検証失敗: command の出力が違う")))
        // 01/01 19:45：アプリの記録の 1 行が大きすぎる失敗は作業の失敗ではない
        assertTrue(ExperienceRecorder.isInfraFailure(listOf("Couldn't read row 519, col 0 from CursorWindow.  Make sure the Cursor is initialized")))
        assertFalse(ExperienceRecorder.isInfraFailure(emptyList()))
        assertTrue(ExperienceRecorder.isInfraFailure(listOf("タスク「T25B」: 回復できない停止: Groq: HTTP 400: {\"error\":{\"message\":\"'messages.3' : property 'reasoning_content' is unsupported\"}}")))
    }

    @Test fun taintedKnowledgeIsDetected() {
        val wrong = "CODE の作業で計算の答えをファイルに書くときは、値の前に必ず「答え: 」を付けて1行で書く（例: 答え: 10）。"
        assertTrue(KnowledgeBase.resembles(wrong, "write_file の後に read_file で、必ず「答え:」プレフィックスが含まれているか確認する。"))
        assertFalse(KnowledgeBase.resembles(wrong, "実行結果の標準出力が期待通りなら、再実行は不要と判断できる。"))
    }

    @Test fun parseSalvagesTruncatedArray() {
        val reply = "[{\"type\":\"PITFALL\",\"text\":\"合計は SUM<合計> の形で書く\",\"conditions\":\"CODE out28\"},{\"type\":\"PROCEDURE\",\"text\":\"途中で切"
        assertEquals(1, Learner.parse(reply).size)
    }

    @Test fun secretsAreRedacted() {
        val x = KnowledgeBase.redact("token=ghp_ABCDEFGHIJKLMNOPQRSTUVWX12 と Authorization: Bearer abcdefghijklmnopqrstuvwxyz0123")
        assertFalse("ghp_ABCDEFGHIJ" in x)
        assertFalse("abcdefghijklmnopqrstuvwxyz0123" in x)
        assertEquals("合計は TOTAL[51] の形", KnowledgeBase.redact("合計は TOTAL[51] の形"))
    }

    @Test fun distinctiveValuesKeepSimilarRulesApart() {
        val a = "合計は1行で「SUM<合計>」の形で out28a.txt に書く"
        val b = "合計は1行で「TOTAL[合計]」の形で tally29a.txt に書く"
        assertTrue(Learner.distinctive(a) != Learner.distinctive(b))
        assertEquals(Learner.distinctive(a), Learner.distinctive("合計は「SUM<合計>」の形で out28a.txt に書くこと"))
    }

    @Test fun numberedFileFamilyMatches() {
        val k = KnowledgeEntity("k2", "FACT", "ledger30a.txt には「GRAND(合計)」の形で書く", "CODE ledger30a.txt", "", "INFERRED",
            0.3, 0, 0, null, "ACTIVE", 0, 0)
        assertTrue(KnowledgeBase.keywordHits(k, "t30b ledger の作業：ledger30b.py で数の合計を ledger30b.txt に書く") > 0)
        assertEquals(0, KnowledgeBase.keywordHits(k, "calc.py で足し算の答えを r.txt に書く"))
    }

    @Test fun volatileContentGetsExpiry() {
        assertTrue(Learner.VOLATILE.containsMatchIn("PR の差分は /pulls/{n}/files で取る"))
        assertTrue(Learner.VOLATILE.containsMatchIn("Groq は HTTP 400 を返す"))
        assertFalse(Learner.VOLATILE.containsMatchIn("ledger の作業では、結果は必ず 1 行で GRAND(合計) と書く"))
    }

    @Test fun recentFailurePitfallsPickKnowledgeFromSameCategoryFailures() {
        val now = 10L * 86_400_000L
        fun ex(id: String, cat: String, err: String?, at: Long) = com.androidharness.app.data.db.ExperienceEntity(id = id, taskId = "t-$id",
            goalId = null, category = cat, title = "調査 $id", models = null, tokens = 1, minutes = 1, attempts = 0, outcome = "SUCCESS",
            verifyPassedFirst = true, errorClasses = err, toolsUsed = null, knowledgeUsed = null, createdAt = at)
        fun kn(id: String, type: String, ev: String) = KnowledgeEntity(id, type, "注意 $id", "CODE", ev, "INFERRED", 0.3, 0, 0, null, "ACTIVE", 0, 0)
        val task = com.androidharness.app.data.db.WorkTaskEntity(id = "now", title = "新しい作業", progressState = "未着手", createdAt = 0, updatedAt = 0)
        val exps = listOf(ex("e1", "CODE", "OUTPUT_LOOP", now - 1000), ex("e2", "CODE", null, now - 1000),
            ex("e3", "CODE", "EXCEPTION", now - 5L * 86_400_000L), ex("e4", "RESEARCH_ONLY", "OUTPUT_LOOP", now - 1000))
        val all = listOf(kn("k1", "PITFALL", "e1"), kn("k2", "PITFALL", "e2"), kn("k3", "PITFALL", "e3"), kn("k4", "FACT", "e1"), kn("k5", "PITFALL", "e4"))
        val got = KnowledgeBase.recentFailurePitfalls(task, "CODE", exps, all, now)
        assertEquals(setOf("k1"), got.keys)
        assertTrue(got["k1"]!! > 3.9)
    }

    @Test fun reserveRecentFailSwapsLastSlot() {
        fun c(id: String, vararg r: KnowledgeBase.Route) = KnowledgeBase.Candidate(k(id).copy(id = id), r.toMutableSet(), 0.0)
        val ranked = listOf(c("a", KnowledgeBase.Route.GOAL), c("b", KnowledgeBase.Route.GOAL), c("c", KnowledgeBase.Route.LINK),
            c("d", KnowledgeBase.Route.RECENT_FAIL))
        assertEquals(listOf("a", "b", "d"), KnowledgeBase.reserveRecentFail(ranked, 3).map { it.k.id })
        assertEquals(listOf("a", "b"), KnowledgeBase.reserveRecentFail(ranked.take(3), 2).map { it.k.id })
    }

    @Test fun narrowArmDoesNotOverlapControlOrOldArm() {
        val ids = (1..400).map { "auto-$it" }
        for (id in ids) {
            val h = Math.floorMod(id.hashCode(), 4)
            assertEquals(h != 0, KnowledgeBase.isNarrowArm(id))
            if (KnowledgeBase.isNarrowArm(id)) assertTrue(!Evaluation.isControl(id))
        }
        assertTrue(ids.count { KnowledgeBase.isNarrowArm(it) } in 250..350)
        assertTrue(KnowledgeBase.Route.GOAL !in KnowledgeBase.STRONG_ROUTES && KnowledgeBase.Route.ENTITY in KnowledgeBase.STRONG_ROUTES)
    }
}
