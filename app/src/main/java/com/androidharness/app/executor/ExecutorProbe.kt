package com.androidharness.app.executor

import android.content.Context

/**
 * A0 の確認（案A）。実行用アプリについて、決まった 3 点だけを調べて 1 行で返す。
 * AI が任意のコマンドを渡す口ではない（コマンドはここに固定）。
 *
 * 1. 実行できる: echo の出力が返る
 * 2. 外へ通信できない: ping が失敗する（通信権限がないので OS が拒否する）
 * 3. 判定側のデータを読めない: 判定側の DB が読めない
 */
object ExecutorProbe {

    suspend fun run(
        context: Context,
        envSync: ExecutorEnvSync? = null,
        client: ExecutorClient = ExecutorClient(context),
    ): String {
        if (!client.isInstalled()) return "EXECUTOR 未インストール"
        val info = client.info() ?: return "EXECUTOR 応答なし（呼び出しが拒否されたか、起動できない）"
        val echo = client.run("echo A0-OK", 20)
        val echoOk = echo != null && echo.exit == 0 && echo.stdout.trim() == "A0-OK"
        val net = client.run("ping -c 1 -W 3 1.1.1.1; echo EXIT=\$?", 20)
        val netText = (net?.stdout.orEmpty() + " " + net?.stderr.orEmpty()).replace('\n', ' ').trim()
        val netBlocked = net != null && !netText.contains("EXIT=0") && !netText.contains("1 received")
        val db = "/data/data/${context.packageName}/databases/harness.db"
        val read = client.run("head -c 16 '$db' >/dev/null && echo READ=YES || echo READ=NO", 20)
        val dbBlocked = read != null && read.stdout.contains("READ=NO")
        val pass = echoOk && netBlocked && dbBlocked
        // A1: 判定側の道具一式を渡し、実行用アプリの中で bash・python・git が動くか（あるものだけ）。
        val a1 = envSync?.let { sync ->
            val envLine = sync.ensure()
            val tools = client.run(
                "echo BASH=\$BASH_VERSION; command -v python3 >/dev/null && python3 -c 'print(\"PY=\"+str(2+3))'; " +
                    "command -v git >/dev/null && git --version | head -1; true", 60)
            val text = (tools?.stdout.orEmpty() + " " + tools?.stderr.orEmpty()).replace('\n', ' ').trim()
            val ok = envLine.startsWith("ENV OK") && Regex("BASH=\\d").containsMatchIn(text)
            (if (ok) "A1 PASS" else "A1 FAIL") + " | " + envLine + " | " + text.take(200)
        }
        return buildString {
            append(if (pass) "A0 PASS" else "A0 FAIL")
            append(" | ").append(info.stdout.trim())
            append(" | 実行=").append(if (echoOk) "OK" else "NG(${echo?.exit}:${echo?.stderr?.take(80)})")
            append(" | 通信遮断=").append(if (netBlocked) "OK" else "NG").append("(").append(netText.take(120)).append(")")
            append(" | 判定DB遮断=").append(if (dbBlocked) "OK" else "NG(${read?.stdout?.trim()})")
            if (a1 != null) append(" || ").append(a1)
        }
    }
}
