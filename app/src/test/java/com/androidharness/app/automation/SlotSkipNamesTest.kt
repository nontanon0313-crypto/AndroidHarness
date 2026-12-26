package com.androidharness.app.automation

// 再開の判定で重なったファイル名の日ごとの集計（SlotSkipNames）の試験。
import org.junit.Assert.assertEquals
import org.junit.Test

class SlotSkipNamesTest {
    @Test fun mergesCountsAndKeepsTopFive() {
        var s = SlotSkipNames.merge("", listOf("agent.py", "world.py"))
        s = SlotSkipNames.merge(s, listOf("agent.py"))
        assertEquals("agent.py:2 world.py:1", s)
        s = SlotSkipNames.merge(s, listOf("a.py", "b.py", "c.py", "d.py"))
        assertEquals(5, s.split(' ').size)
        assertEquals("agent.py:2", s.split(' ').first())
    }
}
