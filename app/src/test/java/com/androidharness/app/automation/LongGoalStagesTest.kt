package com.androidharness.app.automation

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LongGoalStagesTest {
    @Test fun `今の段階と次の段階を作業探しに渡す`() {
        val json = File("src/main/assets/product/stages.json").readText()
        val b = LongGoalStages.brief(json)!!
        assertTrue(b, b.contains("段階 2「自分を直せる」"))
        assertTrue(b, b.contains("2-1 自分のリポジトリを読み"))
        assertTrue(b, b.contains("次の段階 3"))
        assertTrue(b, b.contains("段階2："))
        assertTrue(b, b.contains(SelfPatchTool.MARKER))
    }

    @Test fun `自分を直す作業の印のある作業にだけ道具を渡す`() {
        assertTrue(SelfPatchTool.offered("x\n- タスク: a\n- 目的: ${SelfPatchTool.MARKER}確認の不合格を減らす\n"))
        org.junit.Assert.assertFalse(SelfPatchTool.offered("x\n- 目的: 確認の不合格を減らす ${SelfPatchTool.MARKER}\n"))
    }
    @Test fun `進行中の段階が無ければ渡さない`() {
        assertNull(LongGoalStages.brief("""{"stages":[{"no":1,"name":"a","state":"b","check":"c","status":"完了"}]}"""))
    }

    @Test fun `中期目標は変わることと確かめ方を書いたものだけ`() {
        assertTrue(LongGoalStages.statesChange("段階2：確認の失敗を減らす。変わること：Permission denied の失敗が1日45件から10件に減る。確かめ方：verifyFailKinds の件数"))
        org.junit.Assert.assertFalse(LongGoalStages.statesChange("CSV列合計関数の実装と評価"))
        org.junit.Assert.assertFalse(LongGoalStages.statesChange("変わること：良くなる。"))
    }

    @Test
    fun withChange_appendsSeparateFields() {
        val p = LongGoalStages.withChange("段階2：自分の直しを出す道具を作る。", "変わること：propose_self_patch の提案が1日0件から3件に増える", "selfPatchProposed の件数")
        assertTrue(LongGoalStages.statesChange(p))
        val same = "段階2：x。変わること：失敗が45件から10件に減る。確かめ方：verifyFailKinds の件数"
        org.junit.Assert.assertEquals(same, LongGoalStages.withChange(same, "別の変化をここに", "別の確かめ方"))
        org.junit.Assert.assertFalse(LongGoalStages.statesChange(LongGoalStages.withChange("段階2：x。", "", "")))
    }
}
