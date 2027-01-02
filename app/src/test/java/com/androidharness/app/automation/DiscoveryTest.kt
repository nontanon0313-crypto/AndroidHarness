package com.androidharness.app.automation

import com.androidharness.app.data.db.TaskMetaEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryTest {
    @Test fun crowdedFileRejectsWhenOpenTasksReachCap() {
        val cand = com.androidharness.app.agent.TaskFiles.ofParts(listOf("src/string_patterns.py"), "型ヒントを追加")
        val open = listOf(setOf("string_patterns.py"), setOf("string_patterns.py", "readme.md"), setOf("other.py"))
        assertEquals(null, Discovery.crowdedFile(cand, open))
        assertEquals("string_patterns.py", Discovery.crowdedFile(cand, open + listOf(setOf("string_patterns.py"))))
        assertEquals(null, Discovery.crowdedFile(setOf("new.py"), open + listOf(setOf("string_patterns.py"))))
    }

    @Test fun fingerprintIgnoresNumbersAndPunctuation() {
        assertEquals(Discovery.fingerprint("T30A ledger の作業：合計を書く"), Discovery.fingerprint("T31A ledger の作業、合計を書く"))
    }

    @Test fun networkAndCleanTreeChecksAreUnusable() {
        assertTrue(Discovery.unusableCommand("gh workflow run auto_revert.yml -f pr_number=999"))
        assertTrue(Discovery.unusableCommand("cd self && git push origin fix"))
        assertTrue(Discovery.unusableCommand("python3 -c \"import subprocess; subprocess.run(['gh','pr','list'])\""))
        assertTrue(!Discovery.unusableCommand("grep -n gh README.md"))
        assertTrue(!Discovery.needsNetwork("python3 ghost.py"))
        assertTrue(Discovery.gitCleanTreeCheck("git status", "nothing to commit"))
        assertTrue(Discovery.gitCleanTreeCheck("git -C self status", "working tree clean"))
        assertTrue(!Discovery.gitCleanTreeCheck("git status", "On branch"))
        assertTrue(!Discovery.gitCleanTreeCheck("git log --oneline", "nothing to commit"))
    }

    @Test fun unusableCommandCatchesChecksThatCannotPass() {
        assertTrue(Discovery.unusableCommand("./run_ci.sh"))
        assertTrue(Discovery.unusableCommand("python3 -c \"from world import World; w=World(); assert w.step() == 1\""))
        assertTrue(!Discovery.unusableCommand("python3 -c \"from world import World; assert World().step() == 1; print('success')\""))
        assertTrue(!Discovery.unusableCommand("python3 -c \"import emotion\" && echo success"))
        assertTrue(!Discovery.unusableCommand("bash run_ci.sh"))
        assertTrue(!Discovery.unusableCommand("python3 -m unittest discover"))
        assertTrue(Discovery.unusableCommand("python3 -m unittest discover tests/test_autonomous_loop.py"))
        assertTrue(!Discovery.unusableCommand("python3 -m unittest discover -s tests -p 'test_*.py'"))
        assertTrue(!Discovery.unusableCommand("python3 -m unittest tests/test_autonomous_loop.py"))
        assertTrue(Discovery.unusableCommand("python3 scripts/export_emotion_csv.py /tmp/emotest 2>&1 && ls /tmp/emotest"))
        assertTrue(!Discovery.unusableCommand("python3 scripts/export_emotion_csv.py out/emotest && ls out/emotest"))
        assertTrue(Discovery.unusableCommand("ls a.md && grep -c 'ループ' a.md"))
        assertTrue(!Discovery.unusableCommand("grep 'ループ' a.md"))
        assertTrue(!Discovery.unusableCommand("grep -n 'x' notes/tmp/a.md"))
        assertTrue(Discovery.unusableCommand("bash -c 'echo \"test log content\" > /tmp_cli_test.txt && python3 a.py /tmp_cli_test.txt'"))
        assertTrue(!Discovery.unusableCommand("python3 a.py > /dev/null"))
        assertTrue(!Discovery.unusableCommand("python3 a.py > out/x.txt"))
    }

    @Test fun runnableGoalChecksRewritesDirectShellScripts() {
        val (json, n) = Discovery.runnableGoalChecks(
            """{"checks":[{"type":"file_exists","path":"run_ci.sh"},{"type":"command","command":"./run_ci.sh","text":"OK"},""" +
                """{"type":"command","command":"cd x && ./scripts/t.sh --v","text":"OK"},{"type":"command","command":"bash run_ci.sh","text":"OK"}]}""")
        assertEquals(2, n)
        assertTrue(json!!.contains("\"command\":\"bash run_ci.sh\""))
        assertTrue(json.contains("cd x && bash scripts/t.sh --v"))
        assertTrue(!json.contains("./"))
        assertEquals("x" to 0, Discovery.runnableGoalChecks("x"))
        val same = """{"checks":[{"type":"command","command":"python3 a.py","text":"1"}]}"""
        assertEquals(same to 0, Discovery.runnableGoalChecks(same))
    }

    @Test fun inAppToolAsCommandIsUnusable() {
        assertTrue(Discovery.unusableCommand("python3 -c \"import subprocess; r=subprocess.run(['propose_self_patch', '--dry'])\""))
        assertTrue(Discovery.unusableCommand("propose_self_patch --check"))
        assertFalse(Discovery.unusableCommand("grep propose_self_patch self/README.md"))
        assertTrue(Discovery.unusableCommand("python3 -c \"import os, shutil; print(shutil.which('propose_self_patch') is not None)\""))
        assertTrue(Discovery.unusableCommand("python3 -c \"import os; print(os.path.exists('propose_self_patch'))\""))
        assertFalse(Discovery.unusableCommand("python3 -c \"print('propose_self_patch' in open('self/README.md').read())\""))
        val vm = "{\"checks\":[{\"type\":\"command\",\"command\":\"bash -c 'cd self && git diff HEAD~1 --name-only'\",\"text\":\"a\"}," +
            "{\"type\":\"command\",\"command\":\"python3 -c \\\"import subprocess; subprocess.run(['propose_self_patch'])\\\"\",\"text\":\"ok\"}]}"
        val (out, fixed) = Discovery.runnableGoalChecks(vm)
        assertEquals(1, fixed)
        assertFalse(out!!.contains("propose_self_patch"))
    }

    @Test fun lsDirFixPrintsTheFolderNameItself() {
        assertEquals("ls -d self/", Discovery.lsDirFix("ls self/", "self/"))
        assertEquals("ls -d self", Discovery.lsDirFix("ls self", "self/"))
        assertEquals("ls -dla self/", Discovery.lsDirFix("ls -la self/", "self"))
        assertEquals("ls self/", Discovery.lsDirFix("ls self/", "a.py"))
        assertEquals("ls -d self/", Discovery.lsDirFix("ls -d self/", "self/"))
        assertEquals("ls self/ | wc -l", Discovery.lsDirFix("ls self/ | wc -l", "self/"))
        val (json, n) = Discovery.runnableGoalChecks("""{"checks":[{"type":"command","command":"ls self/","text":"self/"}]}""")
        assertEquals(1, n)
        assertTrue(json!!.contains("ls -d self/"))
    }

    @Test fun unusableCommandCatchesChecksIndependentOfTheWork() {
        assertTrue(Discovery.unusableCommand("python3 -c"))
        assertTrue(Discovery.unusableCommand("python3 -c "))
        assertTrue(Discovery.unusableCommand("python3 -c \"def clamp(v): return max(0.0, min(1.0, v)); print(clamp(1.5), clamp(-0.5), clamp(0.5))\""))
        assertTrue(Discovery.unusableCommand("python3 -c \"def validate(v): return 0.0 <= v <= 1.0; print(validate(0.5))\""))
        assertTrue(!Discovery.unusableCommand("python3 -c \"from emotion import clamp; print(clamp(1.5))\""))
        assertTrue(!Discovery.unusableCommand("python3 -c \"print(open('out.txt').read())\""))
        assertTrue(!Discovery.unusableCommand("python3 -c \"print('x')\" && cat a.txt"))
    }

    @Test fun unusableCommandCatchesBashOnPythonFile() {
        assertTrue(Discovery.unusableCommand("bash scripts/test_event_publish.py"))
        assertTrue(Discovery.unusableCommand("cd w && sh t.py"))
        assertTrue(!Discovery.unusableCommand("python3 scripts/test_event_publish.py"))
        assertTrue(!Discovery.unusableCommand("bash run_ci.sh"))
    }

    @Test fun unusableCommandCatchesToolsNotInStdlib() {
        assertTrue(Discovery.unusableCommand("mypy emotion_state.py"))
        assertTrue(Discovery.unusableCommand("python3 -m flake8 a.py"))
        assertTrue(Discovery.unusableCommand("ls a.py && ruff check a.py"))
        assertTrue(!Discovery.unusableCommand("python3 mypy_notes.py"))
        assertTrue(!Discovery.unusableCommand("grep blackbox a.md"))
    }

    @Test fun directoryPathsCatchesFolders() {
        assertEquals(setOf("reports"), Discovery.directoryPaths(listOf("reports", "reports/analysis.md")))
        assertEquals(setOf("logs/"), Discovery.directoryPaths(listOf("logs/", "a.py")))
        assertEquals(emptySet<String>(), Discovery.directoryPaths(listOf("report.md", "reports.md", "a/b.txt")))
    }

    @Test fun outsideWorkspacePathCatchesAbsolute() {
        assertTrue(Discovery.outsideWorkspacePath("/tmp/sample_logs/test1.csv"))
        assertTrue(Discovery.outsideWorkspacePath("~/a.txt"))
        assertTrue(Discovery.outsideWorkspacePath("../a.txt"))
        assertTrue(!Discovery.outsideWorkspacePath("data/sample.csv"))
        assertTrue(!Discovery.outsideWorkspacePath("a..b.txt"))
    }

    @Test fun unittestCaseMismatchCatchesLowercaseOk() {
        val cmd = "python3 -m unittest tests/test_export_emotion_csv.py"
        assertTrue(Discovery.unittestCaseMismatch(cmd, "ok"))
        assertTrue(!Discovery.unittestCaseMismatch(cmd, "OK"))
        assertTrue(!Discovery.unittestCaseMismatch("python3 -c \"print('ok')\"", "ok"))
        assertTrue(!Discovery.unittestCaseMismatch("python3 -m unittest tests/test_x.py && echo ok", "ok"))
    }

    @Test fun countOnlyMismatchCatchesNumberOutputWithWordText() {
        val cmd = "python3 -c \"import json; d=json.load(open('notes/p.json')); print(len(d.get('checks',[])))\""
        assertTrue(Discovery.countOnlyMismatch(cmd, "checks"))
        assertTrue(!Discovery.countOnlyMismatch(cmd, "13"))
        assertTrue(!Discovery.countOnlyMismatch("python3 -c \"print('checks', len([1]))\"", "checks"))
        assertTrue(!Discovery.countOnlyMismatch("python3 -c \"import x; print('ok')\"", "ok"))
        assertTrue(!Discovery.countOnlyMismatch("python3 -c \"print(len([1]))\" && echo checks", "checks"))
    }

    @Test fun readySoonIgnoresLongWaits() {
        fun t(state: String, retryAfter: Long? = null, phase: Int? = 1) = com.androidharness.app.data.db.WorkTaskEntity(
            id = "t", title = "題", progressState = state, createdAt = 0, updatedAt = 0, retryAfter = retryAfter, phase = phase)
        val now = 1_000_000_000L
        assertTrue(Discovery.readySoon(t("未着手"), now))
        assertTrue(Discovery.readySoon(t("進行中"), now))
        assertTrue(Discovery.readySoon(t("中断", now + 60_000L), now))
        assertTrue(!Discovery.readySoon(t("中断", now + 6 * 60 * 60_000L), now))
        assertTrue(!Discovery.readySoon(t("中断", Long.MAX_VALUE), now))
        assertTrue(!Discovery.readySoon(t("失敗"), now))
        assertTrue(!Discovery.readySoon(t("未着手", phase = null), now))
    }

    @Test fun waitingNotReadyExcludesTimeAndDependencyWaits() {
        fun t(id: String, state: String, retryAfter: Long? = null, dependsOn: String? = null) = com.androidharness.app.data.db.WorkTaskEntity(
            id = id, title = "題", progressState = state, createdAt = 0, updatedAt = 0, retryAfter = retryAfter, phase = 1, dependsOn = dependsOn)
        val now = 1_000_000_000L
        val done = t("d", "完了"); val open = t("o", "未着手")
        val all = listOf(done, open)
        assertTrue(!Discovery.waitingNotReady(t("a", "進行中"), all, now))
        assertTrue(!Discovery.waitingNotReady(t("b", "未着手"), all, now))
        assertTrue(!Discovery.waitingNotReady(t("c", "未着手", dependsOn = "d"), all, now))
        assertTrue(Discovery.waitingNotReady(t("e", "未着手", dependsOn = "d,o"), all, now))
        assertTrue(Discovery.waitingNotReady(t("f", "中断", now + 6 * 60 * 60_000L), all, now))
        assertTrue(!Discovery.waitingNotReady(t("g", "中断", now + 60_000L), all, now))
    }

    @Test fun priorityPrefersValuableCheapUnderGoal() {
        val good = TaskMetaEntity("a", "TASK", "DISCOVERY", 0.9, 0.6, 0.2, 0.1, null, 0)
        val poor = TaskMetaEntity("b", "TASK", "DISCOVERY", 0.3, 0.2, 0.8, 0.6, null, 0)
        assertTrue(Discovery.score(good, true) > Discovery.score(poor, true))
        assertTrue(Discovery.score(good, true) > Discovery.score(good, false))
        assertEquals(0.5, Discovery.score(null, false), 1e-9)
    }

    @Test fun causeGroupsSameFailure() {
        val a = "タスク「World クラスとシミュレーションループ実装」: 回復できない停止: output_loop_aborted"
        val b = "タスク「感情状態データクラスの実装」: 回復できない停止: output_loop_aborted"
        val f = SelfDiagnosisCause.of(a)
        assertEquals(f, SelfDiagnosisCause.of(b))
        assertEquals("output_loop_aborted", f)
    }

    @Test fun causeShowsFailedPartFirst() {
        val m = "検証失敗（同じ不合格が 3 回続いた）: 合格: コマンド「bash -c 'cd self && git diff HEAD~1 --name-only'」 / 不合格: コマンド「python3 x.py」"
        assertEquals("検証失敗（同じ不合格が # 回続いた）: 不合格: コマンド「python# x.py」", SelfDiagnosisCause.of(m))
        val n = "検証失敗: 不合格: コマンド「ls」 / 合格: a"
        assertEquals(n, SelfDiagnosisCause.failFirst(n))
    }
}
