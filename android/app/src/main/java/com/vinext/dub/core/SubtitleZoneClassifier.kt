package com.vinext.dub.core

enum class SubtitleRole {
    CHARACTER_DIALOGUE,
    NARRATOR_CAPTION
}

/**
 * Classifies OCR text blocks by normalized screen coordinates:
 * - Lower band (including long dialogue lines stretching near side logos) -> CHARACTER_DIALOGUE
 * - Upper / outer side annotations -> NARRATOR_CAPTION
 */
object SubtitleZoneClassifier {

    fun classify(region: TextRegion): SubtitleRole {
        val centerY = region.centerY()
        val width = region.right - region.left
        // Bottom region or wide subtitle lines near the lower half are dialogue.
        return if (centerY >= 0.60f || (centerY >= 0.50f && width >= 0.55f)) {
            SubtitleRole.CHARACTER_DIALOGUE
        } else {
            SubtitleRole.NARRATOR_CAPTION
        }
    }
}
