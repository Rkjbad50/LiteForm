package com.liteform.app.engine.text

enum class JsonOutputMode(val label: String) {
    LINES("List of lines"),
    PARAGRAPHS("Numbered paragraphs")
}

class TextToJson {

    /**
     * Pure Kotlin JSON serializer with 2-space pretty-printing.
     * Safely escapes quotes, backslashes, control characters, and preserves Unicode (e.g. Hindi).
     */
    fun convert(input: String, mode: JsonOutputMode): String {
        val normalized = input.replace("\r\n", "\n").replace("\r", "\n")
        return when (mode) {
            JsonOutputMode.LINES -> {
                val lines = normalized
                    .split('\n')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                if (lines.isEmpty()) {
                    "{\n  \"lines\": []\n}"
                } else {
                    buildString {
                        append("{\n  \"lines\": [\n")
                        lines.forEachIndexed { idx, line ->
                            append("    ")
                            append(quote(line))
                            if (idx < lines.lastIndex) append(',')
                            append('\n')
                        }
                        append("  ]\n}")
                    }
                }
            }

            JsonOutputMode.PARAGRAPHS -> {
                val paragraphs = normalized
                    .trim()
                    .split(Regex("\n{2,}"))
                    .map { block ->
                        block.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
                    }
                    .filter { it.isNotEmpty() }

                if (paragraphs.isEmpty()) {
                    "{\n  \"paragraphs\": []\n}"
                } else {
                    buildString {
                        append("{\n  \"paragraphs\": [\n")
                        paragraphs.forEachIndexed { idx, text ->
                            append("    {\n")
                            append("      \"id\": ${idx + 1},\n")
                            append("      \"text\": ${quote(text)}\n")
                            append("    }")
                            if (idx < paragraphs.lastIndex) append(',')
                            append('\n')
                        }
                        append("  ]\n}")
                    }
                }
            }
        }
    }

    /**
     * Escapes a string into a valid JSON string literal.
     */
    fun quote(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format("\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }
}
