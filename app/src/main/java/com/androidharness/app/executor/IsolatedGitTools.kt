package com.androidharness.app.executor

import com.androidharness.app.data.env.ShellTierRouter
import com.androidharness.app.tools.Schema
import com.androidharness.app.tools.Tool
import com.androidharness.app.tools.ToolContext
import com.androidharness.app.tools.ToolResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.UUID

/**
 * 隔離作業場所の Git の取得と送信を、本体が仲介する（案A / A4。利用者の決定 12/14：git 操作は本体が行う、main にも push してよい）。
 *
 * - AI（実行用アプリ）は通信できず、トークンにも触れない。取得・送信は本体が、本体の一時フォルダで行う。
 * - 本体の git は、AI が書いた設定やフックを一切使わない：取得は本体が新しく clone して中身だけを渡し、
 *   送信は AI のリポジトリから「オブジェクトと参照」だけを本体の新しい空のリポジトリに写して push する。
 * - 送信先は利用者のリポジトリ（[OWNER]）だけ。強制 push はしない。
 */
private const val OWNER = "nontanon0313-crypto"
private val REPO_RE = Regex("^$OWNER/[A-Za-z0-9._-]{1,100}$")
private val BRANCH_RE = Regex("^(?!-)(?!.*\\.\\.)[A-Za-z0-9._/-]{1,100}$")
private fun String.q(): String = "'" + replace("'", "'\\''") + "'"

private class JudgeGit(
    private val router: ShellTierRouter,
    private val cacheDir: File,
    private val token: suspend () -> String?,
) {
    /** 認証の見出しを、本体の非公開フォルダの一時設定ファイルにだけ置く（コマンドや AI 側に残さない）。 */
    suspend fun <T> session(block: suspend (tmp: File, env: String) -> T): T {
        val tmp = File(cacheDir, "isolated-git/${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val auth = token()?.takeIf { it.isNotBlank() }
            val header = auth?.let {
                "\textraHeader = AUTHORIZATION: basic " +
                    android.util.Base64.encodeToString("x-access-token:$it".toByteArray(), android.util.Base64.NO_WRAP) + "\n"
            }.orEmpty()
            val cfg = File(tmp, "gitconfig").apply {
                writeText("[http]\n$header[core]\n\thooksPath = /dev/null\n\tfsmonitor = false\n[safe]\n\tdirectory = *\n" +
                    "[transfer]\n\tfsckObjects = true\n[user]\n\tname = AndroidHarness\n\temail = harness@localhost\n")
            }
            val env = "GIT_CONFIG_NOSYSTEM=1 GIT_CONFIG_GLOBAL=${cfg.absolutePath.q()} GIT_TERMINAL_PROMPT=0"
            return block(tmp, env)
        } finally {
            tmp.deleteRecursively()
        }
    }

    suspend fun run(command: String, cwd: File, timeoutMs: Int = 180_000) =
        router.run(command, cwd, timeoutMs, 24_000)
}

class IsolatedGitCloneTool(
    router: ShellTierRouter,
    cacheDir: File,
    token: suspend () -> String?,
) : Tool {
    private val git = JudgeGit(router, cacheDir, token)
    override val name = "isolated_git_clone"
    override val description =
        "Isolated workspace only: download a GitHub repository into a folder of this workspace (the harness fetches it, " +
            "because this workspace has no network). Then use git in the shell tool for local work (status, diff, commit, branch). " +
            "Use isolated_git_push to publish commits."
    override val parametersSchema = Schema.obj(
        mapOf(
            "repo" to Schema.string("Repository as owner/name, e.g. $OWNER/AndroidHarness"),
            "branch" to Schema.string("Branch to check out (default main)"),
            "dir" to Schema.string("Folder in this workspace to create (must not exist yet)"),
        ),
        required = listOf("repo", "dir"),
    )
    override val isReadOnly = false
    override fun isAvailable(ctx: ToolContext) = ctx.workspace is ExecutorFs

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult = withContext(Dispatchers.IO) {
        val ws = ctx.workspace as? ExecutorFs ?: return@withContext ToolResult(false, "Only in the isolated workspace.")
        val repo = args["repo"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        val branch = args["branch"]?.jsonPrimitive?.contentOrNull?.trim()?.ifEmpty { null } ?: "main"
        val dir = args["dir"]?.jsonPrimitive?.contentOrNull.orEmpty().trim().trim('/')
        if (!REPO_RE.matches(repo)) return@withContext ToolResult(false, "Only repositories of $OWNER can be used: $repo")
        if (!BRANCH_RE.matches(branch)) return@withContext ToolResult(false, "Invalid branch name: $branch")
        if (dir.isEmpty() || dir == ".") return@withContext ToolResult(false, "Give a new folder name in dir.")
        val target = ws.resolve(dir)
        if (target.exists) return@withContext ToolResult(false, "$dir already exists in the workspace.")
        git.session { tmp, env ->
            val res = git.run("$env git clone --depth 50 --single-branch --branch ${branch.q()} " +
                "${"https://github.com/$repo.git".q()} repo", tmp)
            if (res.exitCode != 0) return@session ToolResult(false, "Clone failed: ${(res.rawStderr + res.rawOutput).takeLast(1500)}")
            val src = File(tmp, "repo")
            var files = 0
            var skipped = 0
            src.walkTopDown().forEach { f ->
                val rel = f.relativeTo(src).path
                if (rel.isEmpty()) return@forEach
                if (java.nio.file.Files.isSymbolicLink(f.toPath())) { skipped++; return@forEach }
                if (f.isDirectory) ws.resolve("$dir/$rel").mkdirs()
                else { ws.resolve("$dir/$rel").writeBytes(f.readBytes()); files++ }
            }
            // AI 側の設定は本体が作った最小のものにする（取得元の URL だけ。認証は入れない）。
            ws.resolve("$dir/.git/config").writeText(
                "[core]\n\trepositoryformatversion = 0\n\tfilemode = false\n\tbare = false\n" +
                    "[remote \"origin\"]\n\turl = https://github.com/$repo.git\n\tfetch = +refs/heads/$branch:refs/remotes/origin/$branch\n" +
                    "[branch \"$branch\"]\n\tremote = origin\n\tmerge = refs/heads/$branch\n")
            ToolResult(true, "Cloned $repo ($branch, last 50 commits) into $dir: $files files" +
                (if (skipped > 0) ", $skipped symbolic links skipped" else "") + ". This workspace has no network: " +
                "use isolated_git_push to publish.")
        }
    }
}

class IsolatedGitPushTool(
    router: ShellTierRouter,
    cacheDir: File,
    token: suspend () -> String?,
) : Tool {
    private val git = JudgeGit(router, cacheDir, token)
    override val name = "isolated_git_push"
    override val description =
        "Isolated workspace only: publish commits from a repository folder of this workspace to GitHub (the harness pushes, " +
            "because this workspace has no network). Commit with git in the shell tool first. No force push."
    override val parametersSchema = Schema.obj(
        mapOf(
            "dir" to Schema.string("Repository folder in this workspace (made by isolated_git_clone)"),
            "repo" to Schema.string("Repository as owner/name"),
            "branch" to Schema.string("Remote branch to push to"),
            "ref" to Schema.string("Local branch or commit to push (default: the current branch)"),
        ),
        required = listOf("dir", "repo", "branch"),
    )
    override val isReadOnly = false
    override fun isAvailable(ctx: ToolContext) = ctx.workspace is ExecutorFs

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult = withContext(Dispatchers.IO) {
        val ws = ctx.workspace as? ExecutorFs ?: return@withContext ToolResult(false, "Only in the isolated workspace.")
        val dir = args["dir"]?.jsonPrimitive?.contentOrNull.orEmpty().trim().trim('/')
        val repo = args["repo"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        val branch = args["branch"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        if (!REPO_RE.matches(repo)) return@withContext ToolResult(false, "Only repositories of $OWNER can be used: $repo")
        if (!BRANCH_RE.matches(branch)) return@withContext ToolResult(false, "Invalid branch name: $branch")
        val gitDir = ws.resolve("$dir/.git")
        if (!gitDir.isDirectory) return@withContext ToolResult(false, "$dir is not a Git repository in this workspace.")
        val head = runCatching { ws.resolve("$dir/.git/HEAD").readText().trim() }.getOrDefault("")
        val ref = args["ref"]?.jsonPrimitive?.contentOrNull?.trim()?.ifEmpty { null }
            ?: head.removePrefix("ref: ").takeIf { head.startsWith("ref: refs/heads/") }
            ?: return@withContext ToolResult(false, "HEAD is detached; give ref.")
        if (!Regex("^[A-Za-z0-9._/-]{1,120}$").matches(ref) || ref.contains("..")) return@withContext ToolResult(false, "Invalid ref: $ref")
        git.session { tmp, env ->
            val bare = File(tmp, "bare.git")
            val init = git.run("$env git init -q --bare bare.git", tmp)
            if (init.exitCode != 0) return@session ToolResult(false, "Could not prepare: ${init.rawStderr.take(500)}")
            // オブジェクトと参照だけを写す。設定・フック・その他は写さない。
            var bytes = 0L
            for (part in listOf("objects", "refs")) {
                for (node in ws.walk("$dir/.git/$part")) {
                    if (!node.isFile) continue
                    val rel = "$dir/.git/".let { p -> node.relPath.removePrefix(p) }
                    val data = (node.openInputStream() ?: continue).use { it.readBytes() }
                    bytes += data.size
                    if (bytes > 128L * 1024 * 1024) return@session ToolResult(false, "Repository is too large to push from here (128MB).")
                    File(bare, rel).apply { parentFile?.mkdirs(); writeBytes(data) }
                }
            }
            for (name in listOf("packed-refs", "shallow")) {
                val node = ws.resolve("$dir/.git/$name")
                if (node.exists && node.isFile) File(bare, name).writeBytes((node.openInputStream() ?: continue).use { it.readBytes() })
            }
            val sha = git.run("$env git --git-dir=bare.git rev-parse --verify ${(ref + "^{commit}").q()}", tmp)
            if (sha.exitCode != 0) return@session ToolResult(false, "Unknown ref $ref: ${sha.rawStderr.take(500)}")
            val commit = sha.rawOutput.trim()
            val push = git.run("$env git --git-dir=bare.git push ${"https://github.com/$repo.git".q()} " +
                "${"$commit:refs/heads/$branch".q()}", tmp)
            val out = (push.rawStderr + push.rawOutput).replace(Regex("AUTHORIZATION: basic \\S+"), "AUTHORIZATION: ***").takeLast(1500)
            if (push.exitCode != 0) ToolResult(false, "Push failed: $out")
            else ToolResult(true, "Pushed ${commit.take(7)} to $repo $branch.\n$out")
        }
    }
}
