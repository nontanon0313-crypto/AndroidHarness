package com.androidharness.app.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import com.androidharness.app.agent.Definitions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

/** フェーズ 8 段階 3 子 3：知識の表に確定度・根拠の固定先・版を足す移行と、既存の知識の割り当て。 */
class Migration40To41Test {
    private fun run(): List<String> {
        val out = mutableListOf<String>()
        val db = Proxy.newProxyInstance(SupportSQLiteDatabase::class.java.classLoader, arrayOf(SupportSQLiteDatabase::class.java)) { _, m, a ->
            if (m.name == "execSQL") out += (a!![0] as String); null
        } as SupportSQLiteDatabase
        AppDatabase.MIGRATION_40_41.migrate(db)
        return out
    }

    @Test fun `足す列はエンティティの新しい項目と一致する`() {
        val added = run().filter { it.startsWith("ALTER TABLE knowledge ADD COLUMN ") }
            .map { it.removePrefix("ALTER TABLE knowledge ADD COLUMN ").substringBefore(' ') }.sorted()
        assertEquals(listOf("anchor", "certainty", "version"), added)
        val fields = KnowledgeEntity::class.java.declaredFields.map { it.name }
        assertTrue(fields.containsAll(added))
    }

    @Test fun `版は NOT NULL で既定 1（エンティティの既定と同じ）`() {
        assertTrue(run().any { it == "ALTER TABLE knowledge ADD COLUMN version INTEGER NOT NULL DEFAULT 1" })
        val k = KnowledgeEntity("k", "FACT", "t", "", "", "OBSERVED", 0.5, 0, 0, null, "ACTIVE", 0, 0)
        assertEquals(1, k.version)
        assertNull(k.certainty)
    }

    @Test fun `既存の割り当て：推測は推測・観測は経験則・判断の記録は確定度なし`() {
        assertEquals("GUESS", initialKnowledgeCertainty("k-1", "PITFALL", "INFERRED"))
        assertEquals("HEURISTIC", initialKnowledgeCertainty("k-2", "FACT", "OBSERVED"))
        assertEquals("HEURISTIC", initialKnowledgeCertainty("seed1", "PROCEDURE", "SEEDED"))
        assertNull(initialKnowledgeCertainty("d-1a-2", "DECISION", "OBSERVED"))
        assertNull(initialKnowledgeCertainty("d-1a-3", "FACT", "OBSERVED"))
        // 割り当ては直結しない段だけ（確からしさ 1.00 でも確定扱いにしない）。
        listOf("GUESS", "HEURISTIC").forEach { assertTrue(!Definitions.Certainty.valueOf(it).direct) }
        // SQL の割り当ても同じ規則。
        val update = run().single { it.startsWith("UPDATE knowledge SET certainty") }
        assertTrue("type = 'DECISION' OR id LIKE 'd-%' THEN NULL" in update)
        assertTrue("WHEN source = 'INFERRED' THEN 'GUESS' ELSE 'HEURISTIC'" in update)
    }
}
