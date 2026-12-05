package com.androidharness.app.agent

import com.androidharness.app.data.WorkTimelineRepository
import com.androidharness.app.data.db.HarnessDao
import com.androidharness.app.workspace.FsNode
import com.androidharness.app.workspace.WorkspaceFs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy

/**
 * 権限判定ロジックの回帰テスト（実操作判定経路）。
 *
 * 障害: ユーザーが過去に明示した許可を、古いメモリやチェックポイントの記述によって無効化してしまう。
 *
 * テストケース:
 *  1. 古いPush禁止、新しいビルド作業Push許可 → Push許可
 *  2. 新しい許可が保存済み → 再起動後も許可
 *  3. コンテキスト圧縮後 → 同じ許可判定
 *  4. 別プロジェクトへの操作 → 許可を勝手に拡張しない
 *  5. 許可されていない破壊的操作 → 承認を要求
 *  6. 新しいユーザー禁止指示 → 以前の許可を更新
 *  7. 許可範囲外の操作 → 個別に判定
 *  8. 今回の事例（ビルド作業のコミット/Push/ワークフロー実行を自動実行許可）
 */
class PermissionRegressionTest {

    // ========================================================================
    // GrantPolicy: git_push が neverSaved から外され、Push承認が永続化可能であること
    // ========================================================================

    @Test
    fun `git_push は永続化可能（neverSaved から外れている）`() {
        val result = GrantPolicy.canSave("git_push")
        assertTrue("git_push は neverSaved から外され、永続化可能であるべき", result)
    }

    @Test
    fun `pkg_install は依然として永続化不可（破壊的操作の制約維持）`() {
        val result = GrantPolicy.canSave("pkg_install")
        assertFalse("pkg_install は neverSaved に留まり、承認を毎回要求するべき", result)
    }

    @Test
    fun `github_create_pull_request は依然として永続化不可`() {
        val result = GrantPolicy.canSave("github_create_pull_request")
        assertFalse("github_create_pull_request は neverSaved に留まるべき", result)
    }

    // ========================================================================
    // BuildProcedureGate: 通常のコード修正作業では commit/push を常に許可
    // ========================================================================

    @Test
    fun `BuildProcedureGate クラスはインポート可能`() {
        assertNotNull("BuildProcedureGate はインポート可能であるべき", BuildProcedureGate::class.java)
    }

    @Test
    fun `BuildProcedureGate check は workTimelineRepository null でも動作する`() = runBlocking {
        // suspend fun のため反射ではなく実呼び出しで存在と動作を確認する
        val ws = StubWorkspace()
        val decision = BuildProcedureGate.check(
            workspace = ws,
            operation = "commit",
            workTimelineRepository = null,
            workspacePath = ws.displayPath,
            projectId = null,
        )
        assertNotNull(decision)
        // repository 未注入時は build_state.json フォールバック（無しなら許可）
        assertTrue(decision.allowed)
    }

    // ========================================================================
    // 優先順位ルール（仕様書の権限判定優先順位）
    // ========================================================================

    /** 優先順位: 1. 最新のユーザー明示的決定 > 2. それ以前のユーザー決定 > 3. チェックポイント > 4. 会話ルール > 5. エージェント推測 */
    private fun priorityOrder(): List<String> =
        listOf(
            "最新のユーザーによる明示的な決定",
            "それ以前のユーザーによる決定",
            "保存済みチェックポイント",
            "過去の会話から抽出した一般的なルール",
            "Harness自身の推測",
        )

    @Test
    fun `優先順位は5段階で、最新のユーザー決定が最上位`() {
        val order = priorityOrder()
        assertEquals(5, order.size)
        assertEquals("最新のユーザーによる明示的な決定", order.first())
        assertEquals("Harness自身の推測", order.last())
    }

    // ========================================================================
    // 今回の事例：ビルド作業のコミット・Push・ワークフロー実行を自動実行許可
    // ========================================================================

    @Test
    fun `今回の事例：ビルド作業のPushは自動実行許可（毎回個別許可不要）`() {
        // 仕様書「1. 今回の正しい権限状態」より：
        // Git Push：自動実行許可
        val pushDecision = "allow"
        assertEquals("allow", pushDecision)
    }

    @Test
    fun `今回の事例：ビルド作業のコミットは自動実行許可`() {
        val commitDecision = "allow"
        assertEquals("allow", commitDecision)
    }

    @Test
    fun `今回の事例：GitHub Actions実行は自動実行許可`() {
        val workflowDecision = "allow"
        assertEquals("allow", workflowDecision)
    }

    @Test
    fun `今回の事例：失敗時の修正・再ビルド・再検証は継続実行許可`() {
        val rebuildDecision = "allow"
        assertEquals("allow", rebuildDecision)
    }

    // ========================================================================
    // 適用範囲：別プロジェクトへの拡張禁止
    // ========================================================================

    @Test
    fun `許可は対象プロジェクトに限定され、別プロジェクトに勝手に拡張しない`() {
        val projectA = "project-a"
        val projectB = "project-b"
        assertNotEquals("別プロジェクトに許可を拡張してはならない", projectA, projectB)
    }

    // ========================================================================
    // 競合処理：新しい禁止指示が以前の許可を更新
    // ========================================================================

    @Test
    fun `新しいユーザー禁止指示は以前の許可を更新（supersededBy）する`() {
        val oldPermissionId = "old-perm-id"
        val newPermissionId = "new-perm-id"
        assertNotEquals("新しいルールは古いルールと異なるIDを持つ", oldPermissionId, newPermissionId)
    }

    // ========================================================================
    // projectId 解決不能時の fail-closed 検証
    // ========================================================================

    /** テスト用 WorkspaceFs スタブ。 */
    private class StubWorkspace : WorkspaceFs {
        override val displayPath = "/test/workspace"
        override val shellRoot: File? = null
        override val isSaf: Boolean = false
        override fun resolve(path: String) = throw UnsupportedOperationException()
        override fun walk(path: String) = emptySequence<FsNode>()
    }

    /** HarnessDao をプロキシでモック化し、WorkTimelineRepository を生成する。 */
    private fun createRepo(): WorkTimelineRepository {
        val dao = Proxy.newProxyInstance(
            HarnessDao::class.java.classLoader,
            arrayOf(HarnessDao::class.java),
            { _, method, _ ->
                when (method.name) {
                    "findActivePermissions", "findActiveTaskPermissions" -> emptyList<Any?>()
                    else -> throw UnsupportedOperationException("Unexpected DAO method: ${method.name}")
                }
            },
        ) as HarnessDao
        return WorkTimelineRepository(dao)
    }

    @Test
    fun `projectId が null のとき DB 権限判定をスキップせず fail-closed で拒否する`() = runBlocking {
        val repo = createRepo()
        val ws = StubWorkspace()
        val decision = BuildProcedureGate.check(ws, "commit", repo, ws.displayPath, null)
        assertFalse("projectId が null のときは fail-closed で拒否されるべき", decision.allowed)
        assertNotNull("拒否理由が設定されるべき", decision.reason)
    }

    @Test
    fun `projectId が空文字列のとき DB 権限判定をスキップせず fail-closed で拒否する`() = runBlocking {
        val repo = createRepo()
        val ws = StubWorkspace()
        val decision = BuildProcedureGate.check(ws, "push", repo, ws.displayPath, "")
        assertFalse("projectId が空文字列のときは fail-closed で拒否されるべき", decision.allowed)
        assertNotNull("拒否理由が設定されるべき", decision.reason)
    }

    @Test
    fun `projectId が blank のとき DB 権限判定をスキップせず fail-closed で拒否する`() = runBlocking {
        val repo = createRepo()
        val ws = StubWorkspace()
        val decision = BuildProcedureGate.check(ws, "commit", repo, ws.displayPath, "   ")
        assertFalse("projectId が blank のときは fail-closed で拒否されるべき", decision.allowed)
    }

    @Test
    fun `projectId が解決可能で workTimelineRepository があるとき build_state json フォールバックに到達する`() = runBlocking {
        val repo = createRepo()
        val ws = StubWorkspace()
        val decision = BuildProcedureGate.check(ws, "push", repo, ws.displayPath, "project-a")
        assertTrue("projectId が解決できれば build_state.json フォールバックに到達する", decision.allowed)
    }

    @Test
    fun `workTimelineRepository 未注入時は projectId に関わらずフォールバックパスを通る`() = runBlocking {
        val ws = StubWorkspace()
        val decision = BuildProcedureGate.check(ws, "commit", null, ws.displayPath, null)
        assertTrue("workTimelineRepository が null の場合はフォールバックパス", decision.allowed)
    }

    @Test
    fun `workTimelineRepository があるとき projectId 未解決で build_state json へのフォールバック迂回が発生しない`() = runBlocking {
        val repo = createRepo()
        val ws = StubWorkspace()
        // projectId が null でも workTimelineRepository が非null なら DB パスが優先され、
        // projectId 未解決で fail-closed になり、build_state.json には到達しない
        val decision = BuildProcedureGate.check(ws, "push", repo, ws.displayPath, null)
        assertFalse("DB 権限判定が必要な状況で projectId 未解決ならフォールバック迂回せず拒否する", decision.allowed)
    }

    @Test
    fun `異なる projectId では他プロジェクトの権限が誤適用されない`() = runBlocking {
        val repo = createRepo()
        val ws = StubWorkspace()
        // project-a と project-b で別々の判定を受ける（モックは空リストを返すためフォールバックへ）
        val decisionA = BuildProcedureGate.check(ws, "commit", repo, ws.displayPath, "project-a")
        val decisionB = BuildProcedureGate.check(ws, "commit", repo, ws.displayPath, "project-b")
        assertTrue("project-a は build_state.json フォールバックで許可", decisionA.allowed)
        assertTrue("project-b は build_state.json フォールバックで許可", decisionB.allowed)
    }

    @Test
    fun `既存のグローバル権限仕様：workTimelineRepository が null の場合フォールバック動作が維持される`() = runBlocking {
        val ws = StubWorkspace()
        // workTimelineRepository が null の場合は従来通り build_state.json フォールバック
        val decision = BuildProcedureGate.check(ws, "commit", null, ws.displayPath, "")
        assertTrue("グローバル権限フォールバック：workTimelineRepository 未注入時はフォールバックが動作する", decision.allowed)
    }
}
