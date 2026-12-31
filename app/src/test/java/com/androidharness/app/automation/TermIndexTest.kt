package com.androidharness.app.automation

import com.androidharness.app.data.db.KnowledgeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TermIndexTest {
    private fun k(id: String, text: String, cond: String = "CODE") = KnowledgeEntity(id, "FACT", text, cond, "", "INFERRED", 0.3, 0, 0, null, "ACTIVE", 1, 1)
    // 多い語（作業・修正）が手がかりにならないよう、関係の無い知識を 100 件まぜる
    private val filler = (1..100).map { k("f$it", "作業の修正 $it 番目の記録") }

    @Test fun personNameFindsKnowledgeAboutThePerson() {
        val all = filler + k("s", "佐藤さんは月曜の朝に報告を受け取る")
        val (hit, used) = TermIndex.lookup(TermIndex.index(all), TermIndex.terms("佐藤さんに送る報告を作る"))
        assertTrue(used.toString(), "佐藤さん" in used)
        assertEquals("s", hit.maxByOrNull { it.value }!!.key)
    }

    @Test fun commonWordsAreNotClues() {
        val all = filler + k("s", "佐藤さんは月曜の朝に報告を受け取る")
        val (hit, _) = TermIndex.lookup(TermIndex.index(all), TermIndex.terms("作業の修正をする"))
        assertTrue(hit.isEmpty())
    }

    @Test fun secondHopReachesKnowledgeWithoutSharedWords() {
        val all = filler + listOf(k("a", "再開処理はリースの期限で作業を取り直す"), k("b", "リースの期限切れで同じ処理が二重に動いた"))
        val (hit, _) = TermIndex.lookup(TermIndex.index(all), TermIndex.terms("タスクの再開処理を直す"))
        assertTrue(hit.keys.toString(), "a" in hit && "b" in hit)
    }

    @Test fun fileNamesAndErrorNamesAreTerms() {
        val t = TermIndex.terms("tests/test_calc.py で ModuleNotFoundError")
        assertTrue(t.toString(), "tests/test_calc.py" in t && "modulenotfounderror" in t)
    }
}
