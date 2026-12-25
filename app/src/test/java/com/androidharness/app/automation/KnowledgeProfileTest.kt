package com.androidharness.app.automation

import com.androidharness.app.data.db.KnowledgeEntity
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class KnowledgeProfileTest {
    private fun k(id: String, text: String, type: String = "FACT", source: String = "OBSERVED", status: String = "ACTIVE", uses: Int = 0) =
        KnowledgeEntity(id, type, text, "", "", source, 0.5, uses, 0, null, status, 0L, 0L)

    @Test fun shapesByMarks() {
        assertEquals("DEFINITION", KnowledgeProfile.shape(k("a", "中期目標とは長期目標の下の目標")))
        assertEquals("CALCULATION", KnowledgeProfile.shape(k("b", "3 + 4 を足すと 7")))
        assertEquals("PROCEDURE", KnowledgeProfile.shape(k("c", "まずテストを通してから直す")))
        assertEquals("GUESS", KnowledgeProfile.shape(k("d", "たぶん遅い", source = "INFERRED")))
        assertEquals("OTHER", KnowledgeProfile.shape(k("e", "event_bus.py がある")))
    }

    @Test fun countsAndShare() {
        val all = listOf(k("a", "x", uses = 9), k("b", "y", uses = 1), k("c", "z", status = "RETIRED", uses = 50))
        val p = KnowledgeProfile.build(all)
        assertEquals(3, p["total"]!!.jsonPrimitive.int)
        assertEquals(2, p["active"]!!.jsonPrimitive.int)
        assertEquals(2, p["activeUsed"]!!.jsonPrimitive.int)
        assertEquals("100.0", p["top10UseShare"]!!.jsonPrimitive.content)
        assertEquals(2, p["byTypeSourceStatus"]!!.jsonObject["FACT/OBSERVED/ACTIVE"]!!.jsonPrimitive.int)
    }
}
