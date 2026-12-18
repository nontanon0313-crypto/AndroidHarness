package com.androidharness.app.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

/** 記憶の設計 M2：36→37 で作る表・足す列が、エンティティと一致すること（不一致だと起動時の検証で落ちる）。 */
class Migration36To37Test {
    private fun sql(): List<String> {
        val out = mutableListOf<String>()
        val db = Proxy.newProxyInstance(SupportSQLiteDatabase::class.java.classLoader, arrayOf(SupportSQLiteDatabase::class.java)) { _, m, a ->
            if (m.name == "execSQL") out += (a!![0] as String); null
        } as SupportSQLiteDatabase
        AppDatabase.MIGRATION_36_37.migrate(db)
        return out
    }

    private fun columns(table: String): List<String> {
        val stmt = sql().first { it.contains("CREATE TABLE IF NOT EXISTS $table ") }
        val body = stmt.substringAfter("(").substringBeforeLast("PRIMARY KEY")
        return body.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { it.substringBefore(' ') }
    }

    private fun fields(cls: Class<*>) = cls.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }

    @Test fun `作る表の列はエンティティと一致する`() {
        assertEquals(fields(MemoryLinkEntity::class.java).sorted(), columns("memory_links").sorted())
        assertEquals(fields(RetrievalEntity::class.java).sorted(), columns("retrievals").sorted())
    }

    @Test fun `知識に足す列`() {
        val added = sql().filter { it.startsWith("ALTER TABLE knowledge ADD COLUMN ") }.map { it.removePrefix("ALTER TABLE knowledge ADD COLUMN ").substringBefore(' ') }
        assertEquals(listOf("lastVerifiedAt", "validUntil", "env", "supersededBy"), added)
        assertTrue(added.all { it in fields(KnowledgeEntity::class.java) })
    }
}
