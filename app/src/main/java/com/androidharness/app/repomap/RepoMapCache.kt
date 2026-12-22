package com.androidharness.app.repomap

import com.androidharness.app.workspace.WorkspaceFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class RepoMapCache {

    private data class CachedFile(
        val length: Long,
        val symbols: List<SymbolInfo>,
    )

    private data class FileKey(val workspace: String, val relPath: String)
    private val fileCache = ConcurrentHashMap<FileKey, CachedFile>()

    fun invalidate(relPath: String) {
        fileCache.keys.filter { it.relPath == relPath }.forEach { fileCache.remove(it) }
    }

    fun clear() {
        fileCache.clear()
    }

    suspend fun getMap(workspace: WorkspaceFs, maxChars: Int = 10_000): String =
        withContext(Dispatchers.IO) {
            try {
                // 打ち切り（withTimeout）が効くように、1 件ごとに止める合図を見る（12/22：応答なしで落ちた）。
                val nodes = mutableListOf<com.androidharness.app.workspace.FsNode>()
                for (n in workspace.walk(".")) {
                    coroutineContext.ensureActive()
                    if (n.isFile && isIndexable(n.name)) nodes += n
                    if (nodes.size >= 200) break
                }

                val entries = mutableListOf<FileEntry>()
                for (node in nodes) {
                    coroutineContext.ensureActive()
                    val path = node.relPath
                    val key = FileKey(workspace.displayPath, path)
                    val len = node.length
                    val cached = fileCache[key]

                    val symbols = if (cached != null && cached.length == len) {
                        cached.symbols
                    } else {
                        val content = runCatching { node.readText() }.getOrDefault("")
                        val extracted = RepoSymbolExtractor.extract(path, content)
                        fileCache[key] = CachedFile(len, extracted)
                        extracted
                    }
                    entries += FileEntry(path, symbols)
                }

                RepoMapGenerator.generate(entries, maxChars)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                ""
            }
        }

    private fun isIndexable(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in INDEXABLE_EXTENSIONS
    }

    companion object {
        private val INDEXABLE_EXTENSIONS = setOf(
            "kt", "kts", "java", "py", "js", "ts", "jsx", "tsx", "html", "htm",
            "xml", "svg", "css", "scss", "json", "sh", "bash", "zsh", "gradle",
            "yaml", "yml", "toml",
        )
    }
}
