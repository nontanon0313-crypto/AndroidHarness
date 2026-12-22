package com.androidharness.app.automation

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 押しても何も起きない通知を作らない（12/19・12/22 に同じ失敗を 2 回）。
 * 通知を組み立てるファイルでは、組み立てる数だけ setContentIntent があること。
 * 安全に関わるファイル（ここでは変えない）は、レビューを通すまで例外にする。
 */
class NotificationTapTest {
    private val except = setOf("PlanApproval.kt", "CiBuildResultTool.kt")

    @Test fun everyNotificationOpensSomething() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.exists() }
        val bad = root.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") && it.name !in except }.mapNotNull { f ->
            val s = f.readText()
            val builders = Regex("""Notification(Compat)?\.Builder\(""").findAll(s).count()
            val taps = Regex("""setContentIntent\(""").findAll(s).count()
            if (builders > taps) "${f.name}：通知 $builders・押した先 $taps" else null
        }.toList()
        assertTrue("押しても何も起きない通知：$bad", bad.isEmpty())
    }
}
