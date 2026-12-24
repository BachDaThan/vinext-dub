package com.vinext.dub

import com.vinext.dub.core.SubtitleRole
import com.vinext.dub.core.SubtitleZoneClassifier
import com.vinext.dub.core.TextRegion
import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleZoneClassifierTest {

    @Test
    fun bottomLineIsCharacterDialogue() {
        val bottom = TextRegion(0.1f, 0.80f, 0.9f, 0.92f)
        assertEquals(SubtitleRole.CHARACTER_DIALOGUE, SubtitleZoneClassifier.classify(bottom))
    }

    @Test
    fun topSideAnnotationIsNarratorCaption() {
        val topCorner = TextRegion(0.02f, 0.08f, 0.25f, 0.15f)
        assertEquals(SubtitleRole.NARRATOR_CAPTION, SubtitleZoneClassifier.classify(topCorner))
    }
}
