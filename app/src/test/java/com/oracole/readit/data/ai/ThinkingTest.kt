package com.oracole.readit.data.ai

// 验证协议、层级和翻译缓存之间的约定。
// 直接检查客户端生成的 JSON，不依赖网络或真实密钥。
// 新增协议时，重点确认默认档位下哪些字段必须省略。
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ThinkingTest {
    private val api = ChatApi("https://example.org/v1/", "model-a", Thinking.GENERIC)
    private fun ChatApi.body(level: String?) = JSONObject(requestBody("S", "U", 512, level))

    @Test fun presetsKeepOrderAndDiscardRemovedLevels() {
        val choices = Thinking(Thinking.GENERIC, Thinking.parse(" low， medium ,low,, none ，custom "))
        assertEquals(listOf("low", "medium", "none", "custom"), choices.presets)
        assertEquals("medium", choices.selection("medium"))
        assertNull(choices.selection("max"))
        assertNull(choices.copy(protocol = Thinking.NONE).selection("medium"))
    }

    @Test fun defaultExplicitNoneAndDisabledProtocolAreDistinct() {
        val base = setOf("model", "messages", "max_tokens", "stream")
        assertEquals(base, api.body(null).keySet())
        assertEquals(base, api.copy(protocol = Thinking.NONE).body("high").keySet())
        for (level in listOf("none", "medium", "custom")) {
            val body = api.body(level)
            assertEquals(base + "reasoning_effort", body.keySet())
            assertEquals(level, body.getString("reasoning_effort"))
        }
    }

    @Test fun deepSeekStillDisablesThinkingByDefaultAndRequiresJson() {
        val deepSeek = api.copy(protocol = Thinking.DEEPSEEK)
        val off = deepSeek.body(null)
        assertEquals("disabled", off.getJSONObject("thinking").getString("type"))
        assertFalse(off.has("reasoning_effort"))
        assertEquals("json_object", off.getJSONObject("response_format").getString("type"))
        for (level in listOf("low", "high", "max")) {
            val body = deepSeek.body(level)
            assertEquals("enabled", body.getJSONObject("thinking").getString("type"))
            assertEquals(level, body.getString("reasoning_effort"))
        }
    }

    @Test fun customBudgetsReserveMediumInsteadOfMax() {
        val medium = Thinking.budget(Thinking.GENERIC, "medium")
        val custom = Thinking.budget(Thinking.GENERIC, "custom")
        assertEquals(medium.generate, custom.generate)
        assertEquals(medium.translate, custom.translate)
        assertTrue(custom.translate < Thinking.Budget.MAX.translate)
        assertTrue(custom.generate < Thinking.Budget.MAX.generate)
        assertEquals(0, Thinking.budget(Thinking.GENERIC, "none").generate)
        assertEquals(0, Thinking.budget(Thinking.NONE, "max").translate)
    }

    @Test fun translationCacheSeparatesServicesModelsAndEfforts() {
        fun key(service: ChatApi = api, effort: String? = null) = service.translationTab(1, "自然", effort)
        assertEquals("https://example.org/v1/chat/completions", api.endpoint)
        assertEquals(key(), key(api.copy(baseUrl = "https://example.org/v1")))
        val tabs = setOf(key(), key(effort = "null"), key(effort = "none"), key(effort = "medium"),
            key(api.copy(baseUrl = "https://example.net")), key(api.copy(model = "model-b")),
            key(api.copy(protocol = Thinking.DEEPSEEK)))
        assertEquals(7, tabs.size)
    }
}
