package com.ssunday.hermeslite.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelOptionsTest {
    private fun parse(s: String) = parseModelOptions(Json.parseToJsonElement(s).jsonObject)

    @Test fun readsProvidersAndCurrent() {
        val o = parse("""{"model":"gpt-5","provider":"openai","providers":[
            {"slug":"openai","name":"OpenAI","models":["gpt-5","gpt-5-mini"],"is_current":true},
            {"slug":"anthropic","name":"Anthropic","models":["claude-sonnet-5-5"],"total_models":1}]}""")
        assertEquals(ModelChoice("openai", "gpt-5"), o.current)
        assertEquals(listOf(ModelChoice("openai", "gpt-5"), ModelChoice("openai", "gpt-5-mini"), ModelChoice("anthropic", "claude-sonnet-5-5")), o.choices)
    }

    @Test fun toleratesJunk() {
        val o = parse("""{"providers":[{"name":"no slug","models":["x"]},"str",{"slug":"a","models":[1,"","m",null]}]}""")
        assertNull(o.current)
        assertEquals(listOf(ModelChoice("a", "m")), o.choices)
        assertEquals(ModelOptions(null, emptyList()), parse("{}"))
    }

    @Test fun switchValueUsesDashboardFlags() {
        assertEquals("gpt-5 --provider openai --session", modelSwitchValue(ModelChoice("openai", "gpt-5")))
        assertEquals("gpt-5 --session", modelSwitchValue(ModelChoice("", "gpt-5")))
    }

    @Test fun pickBeatsCurrent() {
        val o = ModelOptions(ModelChoice("a", "m1"), emptyList())
        assertEquals(ModelChoice("a", "m1"), shownModel(null, o))
        assertEquals(ModelChoice("a", "m2"), shownModel(ModelChoice("a", "m2"), o))
        assertNull(shownModel(null, null))
    }
}
