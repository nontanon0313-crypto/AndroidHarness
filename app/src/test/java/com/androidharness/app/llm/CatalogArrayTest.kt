package com.androidharness.app.llm

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogArrayTest {
    @Test fun topLevelArrayIsReadAsModelList() {
        val out = ModelCatalog.parseCatalog(ProviderType.OPENAI_COMPAT, """[{"id":"glm-4-7-flash","object":"model"},{"id":"glm-4-5-flash"}]""")
        assertEquals(listOf("glm-4-5-flash", "glm-4-7-flash"), out.map { it.id }.sorted())
    }
}
