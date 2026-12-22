package com.androidharness.app.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class Migration38To39Test {
    private fun cols(sql: List<String>, table: String): List<String> {
        val body = sql.first { "CREATE TABLE IF NOT EXISTS $table " in it }.substringAfter("(").substringBeforeLast("PRIMARY KEY")
        return body.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { it.substringBefore(' ') }.sorted()
    }
    private fun fields(c: Class<*>) = c.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }.sorted()

    @Test fun `評価の表の列はエンティティと一致する`() {
        val out = mutableListOf<String>()
        val db = Proxy.newProxyInstance(SupportSQLiteDatabase::class.java.classLoader, arrayOf(SupportSQLiteDatabase::class.java)) { _, m, a ->
            if (m.name == "execSQL") out += (a!![0] as String); null
        } as SupportSQLiteDatabase
        AppDatabase.MIGRATION_38_39.migrate(db)
        assertEquals(fields(OutcomeEventEntity::class.java), cols(out, "outcome_events"))
        assertEquals(fields(GuardEventEntity::class.java), cols(out, "guard_events"))
    }

    @Test fun `実行の履歴の表の列はエンティティと一致する`() {
        val out = mutableListOf<String>()
        val db = Proxy.newProxyInstance(SupportSQLiteDatabase::class.java.classLoader, arrayOf(SupportSQLiteDatabase::class.java)) { _, m, a ->
            if (m.name == "execSQL") out += (a!![0] as String); null
        } as SupportSQLiteDatabase
        AppDatabase.MIGRATION_39_40.migrate(db)
        assertEquals(fields(RunEventEntity::class.java), cols(out, "run_events"))
    }
}
