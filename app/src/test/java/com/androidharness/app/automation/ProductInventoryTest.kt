package com.androidharness.app.automation

import org.junit.Assert.assertEquals
import org.junit.Test

class ProductInventoryTest {
    @Test fun `ファイルの先頭から説明を1行取る`() {
        assertEquals("住人の記憶を保存する", ProductInventory.describe("#!/usr/bin/env python3\n\"\"\"住人の記憶を保存する\"\"\"\nimport json\n"))
        assertEquals("関係値の読み出し", ProductInventory.describe("# 関係値の読み出し\nimport x"))
        assertEquals("設計メモ", ProductInventory.describe("\n# 設計メモ\n本文"))
        assertEquals("", ProductInventory.describe("import json\n# 後ろの注釈"))
    }
    @Test fun `パスをそろえる`() {
        assertEquals("sim/a.py", ProductInventory.norm("./sim/a.py"))
        assertEquals("sim/a.py", ProductInventory.norm("/sim/a.py"))
    }
}
