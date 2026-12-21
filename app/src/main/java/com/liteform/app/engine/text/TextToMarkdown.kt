package com.liteform.app.engine.text

class TextToMarkdown {

    fun convert(input: String, autoDetect: Boolean = true): String {
        val normalized = input.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (normalized.isEmpty()) return ""

        if (!autoDetect) {
            return normalized
        }

        val blocks = normalized.split(Regex("\n{2,}"))
        val out = mutableListOf<String>()

        for (rawBlock in blocks) {
            val lines = rawBlock.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue

            when {
                lines.size == 1 && isAllCapsHeading(lines[0]) -> {
                    val heading = lines[0].lowercase().replaceFirstChar { it.titlecase() }
                    out.add("## $heading")
                }
                lines.size == 1 && isShortHeading(lines[0]) -> {
                    out.add("### ${lines[0]}")
                }
                lines.all { BULLET_REGEX.containsMatchIn(it) } -> {
                    val listLines = lines.map { line ->
                        "- " + BULLET_REGEX.replaceFirst(line, "")
                    }
                    out.add(listLines.joinToString("\n"))
                }
                lines.all { NUMBERED_REGEX.containsMatchIn(it) } -> {
                    out.add(lines.joinToString("\n"))
                }
                else -> {
                    // Join hard-wrapped lines inside the same paragraph block.
                    out.add(lines.joinToString(" "))
                }
            }
        }

        return out.joinToString("\n\n")
    }

    private fun isAllCapsHeading(line: String): Boolean {
        if (line.length > 72) return false
        val letters = line.filter { it.isLetter() }
        if (letters.isEmpty()) return false
        return letters.all { it.isUpperCase() }
    }

    private fun isShortHeading(line: String): Boolean {
        if (line.length > 40) return false
        if (line.endsWith('.') || line.endsWith(':') || line.endsWith('?') || line.endsWith('!')) return false
        if (BULLET_REGEX.containsMatchIn(line) || NUMBERED_REGEX.containsMatchIn(line)) return false
        return true
    }

    companion object {
        private val BULLET_REGEX = Regex("^[-*•]\\s+")
        private val NUMBERED_REGEX = Regex("^\\d+[.)]\\s+")
    }
}
