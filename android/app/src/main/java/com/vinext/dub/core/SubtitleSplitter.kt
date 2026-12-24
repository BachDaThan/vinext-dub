package com.vinext.dub.core

/**
 * Splits multi-speaker overlapping subtitles (lines prefixed with '-', '—', '–',
 * or separate lines) into independent utterances.
 */
object SubtitleSplitter {

    private val leadingDashRegex = Regex("""^[\-—–•]\s*""")

    fun splitLines(rawText: String): List<String> {
        val cleaned = rawText.replace("\r\n", "\n").trim()
        if (cleaned.isEmpty()) return emptyList()

        val lines = cleaned.split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (lines.size == 1) {
            val single = lines[0]
            // Handle inline " - " dialogue separators
            val inlineParts = single.split(Regex("""\s+[\-—–]\s+"""))
                .map { it.replace(leadingDashRegex, "").trim() }
                .filter { it.isNotEmpty() }
            return if (inlineParts.size > 1) inlineParts else listOf(
                single.replace(leadingDashRegex, "").trim()
            )
        }

        val hasDialogueDash = lines.any { leadingDashRegex.containsMatchIn(it) }
        return if (hasDialogueDash) {
            lines.map { it.replace(leadingDashRegex, "").trim() }
                .filter { it.isNotEmpty() }
        } else {
            lines
        }
    }
}
