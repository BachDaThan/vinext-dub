package com.vinext.dub.core

enum class SpeakerArchetype(val labelVi: String) {
    MONSTER("Quái vật / Linh thú"),
    ELDER("Người già"),
    MALE("Nam"),
    FEMALE("Nữ"),
    CHILD("Trẻ em"),
    NARRATOR("Thuyết minh")
}

/**
 * Classifies speaker archetype from F0 pitch (Hz) and locks character-to-voice
 * mappings in a persistent Speaker Map for the duration of a viewing session.
 */
class SpeakerMatcher {

    private val speakerMap = linkedMapOf<String, SpeakerArchetype>()

    fun classifyByPitch(f0Hz: Float): SpeakerArchetype {
        return when {
            f0Hz <= 0f -> SpeakerArchetype.NARRATOR
            f0Hz < 85f -> SpeakerArchetype.MONSTER
            f0Hz < 115f -> SpeakerArchetype.ELDER
            f0Hz < 165f -> SpeakerArchetype.MALE
            f0Hz < 255f -> SpeakerArchetype.FEMALE
            else -> SpeakerArchetype.CHILD
        }
    }

    @Synchronized
    fun assignVoiceForSpeaker(speakerKey: String, f0Hz: Float): SpeakerArchetype {
        speakerMap[speakerKey]?.let { return it }
        val archetype = classifyByPitch(f0Hz)
        speakerMap[speakerKey] = archetype
        return archetype
    }

    @Synchronized
    fun assignDistinctForOverlap(lineCount: Int, baseF0Hz: Float): List<SpeakerArchetype> {
        val primary = classifyByPitch(baseF0Hz)
        if (lineCount <= 1) return listOf(primary)

        val cycle = listOf(
            primary,
            if (primary == SpeakerArchetype.MALE) SpeakerArchetype.FEMALE else SpeakerArchetype.MALE,
            SpeakerArchetype.CHILD,
            SpeakerArchetype.ELDER,
            SpeakerArchetype.MONSTER
        ).distinct()

        return List(lineCount) { idx -> cycle[idx % cycle.size] }
    }

    @Synchronized
    fun resetSession() {
        speakerMap.clear()
    }

    fun isMusicSubtitle(text: String): Boolean {
        return text.contains('♪') || text.contains('♫') || text.contains('♬')
    }
}
