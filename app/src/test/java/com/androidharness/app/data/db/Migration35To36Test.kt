package com.androidharness.app.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

/** 次世代 B：35→36 で作る表の列が、エンティティの列と一致すること（一致しないと移行後の検証で起動時に落ちる）。 */
class Migration35To36Test {
    private fun sql(): List<String> {
        val out = mutableListOf<String>()
        val db = Proxy.newProxyInstance(SupportSQLiteDatabase::class.java.classLoader, arrayOf(SupportSQLiteDatabase::class.java)) { _, m, a ->
            if (m.name == "execSQL") out += (a!![0] as String); null
        } as SupportSQLiteDatabase
        AppDatabase.MIGRATION_35_36.migrate(db)
        return out
    }

    private fun columns(table: String): List<String> {
        val stmt = sql().first { it.contains("CREATE TABLE IF NOT EXISTS $table ") }
        val body = stmt.substringAfter("(").substringBeforeLast("PRIMARY KEY")
        return body.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { it.substringBefore(' ') }
    }

    private fun fields(cls: Class<*>) = cls.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }

    @Test fun `作る表の列はエンティティと一致する`() {
        assertEquals(fields(TaskMetaEntity::class.java).sorted(), columns("task_meta").sorted())
        assertEquals(fields(ExperienceEntity::class.java).sorted(), columns("experiences").sorted())
        // 36→37 で足す 4 列と 40→41 で足す 3 列を除けば一致する。
        assertEquals((fields(KnowledgeEntity::class.java) - setOf("lastVerifiedAt", "validUntil", "env", "supersededBy",
            "certainty", "anchor", "version")).sorted(),
            columns("knowledge").sorted())
    }
}
