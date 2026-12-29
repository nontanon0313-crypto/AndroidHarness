package com.androidharness.app.automation

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LongGoalStagesTest {
    @Test fun `今の段階と次の段階を作業探しに渡す`() {
        val json = File("src/main/assets/product/stages.json").readText()
        val b = LongGoalStages.brief(json)!!
        assertTrue(b, b.contains("段階 2「正しく速くこなす」"))
        assertTrue(b, b.contains("次の段階 3"))
        assertTrue(b, b.contains("段階2："))
    }
    @Test fun `進行中の段階が無ければ渡さない`() {
        assertNull(LongGoalStages.brief("""{"stages":[{"no":1,"name":"a","state":"b","check":"c","status":"完了"}]}"""))
    }
}
