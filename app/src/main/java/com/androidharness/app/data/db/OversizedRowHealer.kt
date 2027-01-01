package com.androidharness.app.data.db

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 01/01 18:32 定期点検：CursorWindow（1 行 2MB まで）を超える行があると「Couldn't read row N, col 0 from CursorWindow」で
 * 作業がその場で失敗する。会話の記録（messages）だけ切る直し（12/31）の後も 01/01 11:47・14:30 に同じ「row 519」で再発し、
 * 別の表の行と見られるが、どの表かは記録に無かった。この失敗が起きたときに全部の表の文字の欄を調べ、
 * 大きすぎる欄を切ってから作業を待って続けさせる。どの表・欄を切ったかと、失敗した場所（スタックの自分の行）を返して記録に残す。
 */
object OversizedRowHealer {
    /** 1 欄がこのバイト数を超えたら切る（1 行に大きな欄が 3 つあっても 2MB に収まる大きさ）。 */
    const val MAX_FIELD_BYTES = 600_000
    const val KEEP_CHARS = 100_000
    /** 作業の止まりの理由に入れる印（RunManager がこの印で「待って続ける」に回す）。 */
    const val MARK = "DB の行が大きすぎて読めない"

    fun isOversizedRowError(t: Throwable?): Boolean {
        var e = t
        var depth = 0
        while (e != null && depth < 6) {
            val m = e.message.orEmpty()
            if (e is android.database.sqlite.SQLiteBlobTooBigException || "CursorWindow" in m || "Row too big" in m) return true
            e = e.cause
            depth++
        }
        return false
    }

    fun isOversizedRowText(text: String): Boolean = "CursorWindow" in text || MARK in text

    /** 失敗した場所：スタックの中の自分のコードの最初の 3 行（どの読み込みで起きたかを次に特定するため）。 */
    fun whereFrom(t: Throwable): String =
        t.stackTrace.filter { it.className.startsWith("com.androidharness") }.take(3)
            .joinToString(" < ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }

    /** 全部の表の文字の欄で大きすぎるものを切る。返すのは「表.欄=件数」の一覧。 */
    fun heal(db: SupportSQLiteDatabase): List<String> {
        val tables = mutableListOf<String>()
        db.query("SELECT name, sql FROM sqlite_master WHERE type = 'table'").use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue
                val sql = c.getString(1).orEmpty()
                if (name.startsWith("sqlite_") || name.startsWith("room_") || name == "android_metadata") continue
                if (sql.contains("VIRTUAL TABLE", ignoreCase = true) || name.contains("_fts")) continue
                tables += name
            }
        }
        val out = mutableListOf<String>()
        for (t in tables) {
            val cols = mutableListOf<Pair<String, Boolean>>()
            db.query("PRAGMA table_info(`$t`)").use { c ->
                val ni = c.getColumnIndex("name"); val ti = c.getColumnIndex("type"); val nn = c.getColumnIndex("notnull")
                while (c.moveToNext()) {
                    val type = c.getString(ti).orEmpty().uppercase()
                    if (type == "TEXT" || type == "BLOB") cols += c.getString(ni) to (c.getInt(nn) == 1)
                }
            }
            for ((col, _) in cols) {
                val n = runCatching {
                    db.execSQL("UPDATE `$t` SET `$col` = substr(`$col`, 1, $KEEP_CHARS) || char(10) || '[truncated for storage safety]' " +
                        "WHERE length(CAST(`$col` AS BLOB)) > $MAX_FIELD_BYTES")
                    db.query("SELECT changes()").use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
                }.getOrDefault(0)
                if (n > 0) out += "$t.$col=$n"
            }
        }
        return out
    }
}
