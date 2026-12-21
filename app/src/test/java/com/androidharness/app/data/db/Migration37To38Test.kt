package com.androidharness.app.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class Migration37To38Test {
    @Test fun `予測の表の列はエンティティと一致する`() {
        val out = mutableListOf<String>()
        val db = Proxy.newProxyInstance(SupportSQLiteDatabase::class.java.classLoader, arrayOf(SupportSQLiteDatabase::class.java)) { _, m, a ->
            if (m.name == "execSQL") out += (a!![0] as String); null
        } as SupportSQLiteDatabase
        AppDatabase.MIGRATION_37_38.migrate(db)
        val body = out.first { "CREATE TABLE IF NOT EXISTS predictions " in it }.substringAfter("(").substringBeforeLast("PRIMARY KEY")
        val cols = body.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { it.substringBefore(' ') }
        val fields = PredictionEntity::class.java.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }
        assertEquals(fields.sorted(), cols.sorted())
    }
}
