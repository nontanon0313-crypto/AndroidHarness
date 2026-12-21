package com.androidharness.app.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CloudflareCatalogTest {
    @Test fun modelsUrl() {
        val want = "https://api.cloudflare.com/client/v4/accounts/abc123/ai/models/search?task=Text%20Generation&per_page=100"
        assertEquals(want, ModelCatalog.cloudflareModelsUrl("https://api.cloudflare.com/client/v4/accounts/abc123/ai/v1"))
        assertEquals(want, ModelCatalog.cloudflareModelsUrl("https://api.cloudflare.com/client/v4/accounts/abc123/ai/v1/"))
        assertNull(ModelCatalog.cloudflareModelsUrl("https://api.groq.com/openai/v1"))
    }

    @Test fun parseSearch() {
        val body = """{"result":[{"name":"@cf/openai/gpt-oss-120b","task":{"name":"Text Generation"}},{"name":"@cf/qwen/qwen3-30b"}],"success":true}"""
        assertEquals(listOf("@cf/openai/gpt-oss-120b", "@cf/qwen/qwen3-30b"), ModelCatalog.parseCatalog(ProviderType.OPENAI_COMPAT, body).map { it.id })
    }
}
