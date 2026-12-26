package com.androidharness.app.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefinitionsTest {
    @Test fun findsJapaneseTermsAndAliases() {
        val m = Definitions.matcher.find("確認用アプリで合格したら Executor の結果を掲示板に書く")
        assertEquals(listOf("def-verifier", "def-executor", "def-board"), m.map { it.definition.id })
    }

    @Test fun sameDefinitionOnlyOnce() {
        val m = Definitions.matcher.find("verifier と 確認用アプリ と verifier")
        assertEquals(1, m.size)
    }

    @Test fun asciiTermsRespectWordEdges() {
        assertTrue(Definitions.matcher.find("myexecutors を見る").isEmpty())
        assertEquals(1, Definitions.matcher.find("run ./gradlew build").size)
    }

    @Test fun longestMatchWins() {
        val m = Definitions.matcher.find("隔離された作業場所で実行")
        assertEquals("def-isolated-workspace", m.single().definition.id)
    }

    @Test fun limitAndEmpty() {
        assertTrue(Definitions.matcher.find("").isEmpty())
        assertEquals(2, Definitions.matcher.find("確認用アプリ 実行用アプリ 掲示板", limit = 2).size)
        assertEquals("", Definitions.brief("関係のない文"))
    }

    @Test fun briefHasBodiesOnlyAndRespectsLength() {
        val b = Definitions.brief("中期目標の完了確認を実行用アプリで")
        assertTrue(b.startsWith("用語の定義"))
        assertTrue(b.contains("- 中期目標："))
        assertTrue(b.contains("- 完了確認："))
        val short = Definitions.brief("中期目標の完了確認を実行用アプリで", maxChars = 80)
        assertTrue(short.length <= 80 || short.isEmpty())
    }

    @Test fun onlyDirectCertaintiesAreRegistered() {
        assertTrue(Definitions.BUILTIN.all { it.certainty.direct })
        assertFalse(Definitions.Certainty.HEURISTIC.direct)
        assertFalse(Definitions.Certainty.GUESS.direct)
        assertEquals(Definitions.BUILTIN.size, Definitions.BUILTIN.map { it.id }.toSet().size)
    }

    @Test fun briefForTaskSkipsControlGroupOnly() {
        val ids = (1..40).map { "auto-$it" }
        val (control, given) = ids.partition { Definitions.isControl(it) }
        assertTrue(control.isNotEmpty() && given.isNotEmpty())
        control.forEach { assertEquals("", Definitions.briefForTask(it, "確認用アプリの結果", null)) }
        given.forEach { assertTrue(Definitions.briefForTask(it, "確認用アプリの結果", "掲示板に書く").contains("用語の定義")) }
    }
}
