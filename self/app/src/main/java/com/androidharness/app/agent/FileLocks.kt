package com.androidharness.app.agent

import java.util.concurrent.ConcurrentHashMap

/**
 * マルチタスクの競合防止（追加課題 E）：同じ作業場所の同じファイルを、別の会話（作業）が同時に書き換えないようにする。
 * 自動の作業は最上位の目標ごとに作業場所を共有する（後の作業が前の作業のファイルを使うため）ので、同時に動かすと
 * 同じファイルを上書きし合う恐れがある。書き込みの道具（write_file・edit_file・apply_patch）の前にファイルを借り、
 * 別の会話が借りている間は書き込みを断る（読むのは自由）。借りた会話が [TTL] 書かなければ自動で返す。
 * シェルでの書き込みは対象外（道具の引数からファイルを特定できないため）。
 */
object FileLocks {
    const val TTL = 30 * 60_000L
    private data class Lock(val owner: String, val at: Long)
    private val locks = ConcurrentHashMap<String, Lock>()

    /** 借りられたら null、別の会話が借りていればその会話の id。 */
    @Synchronized fun acquire(scope: String, paths: List<String>, owner: String, now: Long = System.currentTimeMillis()): String? {
        val keys = paths.map { "$scope|${normalize(it)}" }
        for (k in keys) {
            val l = locks[k]
            if (l != null && l.owner != owner && now - l.at < TTL) return l.owner
        }
        keys.forEach { locks[it] = Lock(owner, now) }
        return null
    }

    fun releaseAll(owner: String) { locks.entries.removeIf { it.value.owner == owner } }

    fun normalize(p: String): String = p.trim().removePrefix("./").replace(Regex("/+"), "/").trimEnd('/')

    /** 道具の引数から、書き込む先のファイルを取り出す。 */
    fun targets(tool: String, args: kotlinx.serialization.json.JsonObject): List<String> = when (tool) {
        "write_file", "edit_file" -> listOfNotNull((args["path"] as? kotlinx.serialization.json.JsonPrimitive)?.content)
        "apply_patch" -> {
            val patch = (args["patch"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                ?: (args["input"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
            Regex("\\*\\*\\* (?:Update|Add|Delete) File: (.+)").findAll(patch).map { it.groupValues[1].trim() }.toList()
        }
        else -> emptyList()
    }
}
