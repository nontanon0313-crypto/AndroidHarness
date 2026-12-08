package com.androidharness.app.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

/**
 * D-14: 移行で作る索引名が、Room がエンティティから期待する「index_表名_列名」と一致すること。
 * 一致しないと移行後のスキーマ検証に失敗し、古い DB を持つ端末が起動時に落ちる。
 */
class MigrationIndexNameTest {

    private fun recordSql(migration: androidx.room.migration.Migration): List<String> {
        val sql = mutableListOf<String>()
        val db = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL") sql += (args!![0] as String).replace(Regex("\\s+"), " ").trim()
            null
        } as SupportSQLiteDatabase
        migration.migrate(db)
        return sql
    }

    private fun createdIndexes(sql: List<String>) = sql
        .mapNotNull { Regex("CREATE INDEX IF NOT EXISTS (\\S+) ON (\\w+)\\((\\w+)\\)").find(it)?.groupValues }
        .map { Triple(it[1], it[2], it[3]) }

    @Test
    fun `33から34の索引名はRoomの命名規則に一致する`() {
        val created = createdIndexes(recordSql(AppDatabase.MIGRATION_33_34))
        assertEquals(AppDatabase.WORK_TASK_PERMISSION_INDEX_COLUMNS.size, created.size)
        created.forEach { (name, table, col) -> assertEquals("index_${table}_$col", name) }
        assertEquals(
            listOf("workspacePath", "projectId", "operation", "isActive", "taskId").sorted(),
            created.map { it.third }.sorted(),
        )
    }

    @Test
    fun `33から34は古い名前の索引を消す`() {
        val sql = recordSql(AppDatabase.MIGRATION_33_34)
        listOf("workspace", "project", "active", "task").forEach { old ->
            assertTrue(sql.any { it == "DROP INDEX IF EXISTS index_work_task_permissions_$old" })
        }
    }

    @Test
    fun `34から35はエンティティに無い索引を作らない`() {
        val sql = recordSql(AppDatabase.MIGRATION_34_35)
        val created = createdIndexes(sql)
        assertFalse(created.any { it.third == "leaseOwnerId" })
        assertTrue(sql.any { it == "DROP INDEX IF EXISTS index_work_tasks_leaseOwnerId" })
        created.forEach { (name, table, col) -> assertEquals("index_${table}_$col", name) }
    }
}
