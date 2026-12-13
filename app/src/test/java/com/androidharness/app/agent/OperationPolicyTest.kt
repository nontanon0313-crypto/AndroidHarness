package com.androidharness.app.agent

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** T3-2: 運用で禁止している操作をツールの実行前に止める。 */
class OperationPolicyTest {

    @Test
    fun 端末でのGradle実行を止める() {
        listOf(
            "./gradlew test", "gradle build", "cd app && ./gradlew assembleDebug",
            "JAVA_HOME=/x ./gradlew :app:test", "bash gradlew build", "nohup ./gradlew build &",
            "timeout 600 ./gradlew test", "(cd x; gradle test)", "git pull\n./gradlew build",
        ).forEach { cmd ->
            val r = OperationPolicy.denyReason("shell", cmd)
            assertNotNull(cmd, r)
            assertTrue(r!!.startsWith("禁止（no-device-build）"))
        }
        assertNotNull(OperationPolicy.denyReason("shell_background", "./gradlew build"))
    }

    @Test
    fun 引数としてのgradleは止めない() {
        listOf(
            "ls gradle", "cat gradle/libs.versions.toml", "grep gradle build.gradle.kts", "git add gradlew",
            "cat app/build.gradle", "echo gradle", "find . -name '*.gradle'", "git status",
        ).forEach { cmd -> assertNull(cmd, OperationPolicy.denyReason("shell", cmd)) }
    }

    @Test
    fun Shizukuを使いに行かない() {
        assertNotNull(OperationPolicy.denyReason("shell", "rish -c id"))
        assertNotNull(OperationPolicy.denyReason("shell", "cd x; shizuku"))
        assertNull(OperationPolicy.denyReason("shell", "grep rish notes.txt"))
        assertNull(OperationPolicy.denyReason("shell", "cat shizuku.txt"))
    }

    @Test
    fun シェル以外のツールは対象外() {
        assertNull(OperationPolicy.denyReason("read_file", "./gradlew test"))
        assertNull(OperationPolicy.denyReason("shell", null))
    }

    @Test
    fun 別のシェルや言語を挟んだ迂回も止める() {
        listOf(
            "bash -c \"./gradlew build\"", "sh -c 'gradle test'", "bash -lc './gradlew a'", "env ./gradlew x",
            "echo x | xargs gradle", "python3 -c \"import os; os.system('./gradlew t')\"", "`./gradlew`",
        ).forEach { cmd -> assertNotNull(cmd, OperationPolicy.denyReason("shell", cmd)) }
        listOf("git commit -m 'gradle'", "echo 'gradle'").forEach { cmd -> assertNull(cmd, OperationPolicy.denyReason("shell", cmd)) }
    }
}
