package com.vinext.dub.core

data class TtsStyle(
    val speechRate: Float,
    val pitch: Float
)

/**
 * Adjusts TTS speechRate and pitch according to punctuation and subtitle role.
 */
object TtsEmotionStylist {

    fun styleFor(
        text: String,
        role: SubtitleRole,
        archetype: SpeakerArchetype,
        baseRate: Float
    ): TtsStyle {
        val trimmed = text.trim()
        var rate = baseRate
        var pitch = when (archetype) {
            SpeakerArchetype.MONSTER -> 0.65f
            SpeakerArchetype.ELDER -> 0.85f
            SpeakerArchetype.MALE -> 0.94f
            SpeakerArchetype.FEMALE -> 1.12f
            SpeakerArchetype.CHILD -> 1.32f
            SpeakerArchetype.NARRATOR -> 1.0f
        }

        if (role == SubtitleRole.NARRATOR_CAPTION) {
            pitch = 1.0f
            rate *= 1.05f
        }

        // Inner thought wrapped in parentheses: lower pitch, slightly calmer
        if ((trimmed.startsWith("(") && trimmed.endsWith(")")) ||
            (trimmed.startsWith("（") && trimmed.endsWith("）"))
        ) {
            pitch *= 0.88f
            rate *= 0.94f
        }

        // Exclamation: faster, slightly higher energy
        if (trimmed.contains('!') || trimmed.contains('！')) {
            rate *= 1.12f
            pitch *= 1.06f
        }

        // Hesitation / trailing off: slower
        if (trimmed.contains("...") || trimmed.contains("…")) {
            rate *= 0.86f
        }

        return TtsStyle(
            speechRate = rate.coerceIn(0.6f, 2.0f),
            pitch = pitch.coerceIn(0.5f, 1.8f)
        )
    }
}
