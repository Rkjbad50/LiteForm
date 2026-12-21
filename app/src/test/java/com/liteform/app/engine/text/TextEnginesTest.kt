package com.liteform.app.engine.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextEnginesTest {

    private val md = TextToMarkdown()
    private val json = TextToJson()

    @Test
    fun convertsHeadingsListsAndWrappedParagraphs() {
        val sample = """
            NEWTON'S LAWS

            An object stays at rest
            unless a force acts on it.

            Key terms
            - Inertia
            - Momentum
        """.trimIndent()

        val result = md.convert(sample, autoDetect = true)
        assertTrue(result.contains("## Newton's laws"))
        assertTrue(result.contains("An object stays at rest unless a force acts on it."))
        assertTrue(result.contains("- Inertia"))
    }

    @Test
    fun keepsTextUnchangedWhenAutoDetectOff() {
        val raw = "HELLO WORLD\nline two"
        assertEquals(raw, md.convert(raw, autoDetect = false))
    }

    @Test
    fun escapesQuotesAndPreservesUnicodeInJson() {
        val raw = "नमस्ते \"LiteForm\"\nLine 2\\path"
        val linesJson = json.convert(raw, JsonOutputMode.LINES)
        assertTrue(linesJson.contains("नमस्ते \\\"LiteForm\\\""))
        assertTrue(linesJson.contains("Line 2\\\\path"))
        assertTrue(linesJson.startsWith("{\n  \"lines\": ["))

        val paraJson = json.convert("Para 1\nwrapped\n\nPara 2", JsonOutputMode.PARAGRAPHS)
        assertTrue(paraJson.contains("\"id\": 1"))
        assertTrue(paraJson.contains("\"text\": \"Para 1 wrapped\""))
        assertTrue(paraJson.contains("\"id\": 2"))
    }
}
