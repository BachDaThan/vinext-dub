package com.vinext.dub

import com.vinext.dub.core.SpeakerArchetype
import com.vinext.dub.core.SubtitleRole
import com.vinext.dub.core.TtsEmotionStylist
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsEmotionStylistTest {

    @Test
    fun exclamationSpeedsUpAndHesitationSlowsDown() {
        val excited = TtsEmotionStylist.styleFor(
            "Chạy mau lên!",
            SubtitleRole.CHARACTER_DIALOGUE,
            SpeakerArchetype.MALE,
            1.0f
        )
        val hesitant = TtsEmotionStylist.styleFor(
            "Tôi không chắc nữa...",
            SubtitleRole.CHARACTER_DIALOGUE,
            SpeakerArchetype.MALE,
            1.0f
        )
        assertTrue(excited.speechRate > 1.0f)
        assertTrue(hesitant.speechRate < 1.0f)
    }

    @Test
    fun innerThoughtLowersPitch() {
        val normal = TtsEmotionStylist.styleFor(
            "Hôm nay trời đẹp",
            SubtitleRole.CHARACTER_DIALOGUE,
            SpeakerArchetype.FEMALE,
            1.0f
        )
        val thought = TtsEmotionStylist.styleFor(
            "(Hôm nay trời đẹp)",
            SubtitleRole.CHARACTER_DIALOGUE,
            SpeakerArchetype.FEMALE,
            1.0f
        )
        assertTrue(thought.pitch < normal.pitch)
    }
}
