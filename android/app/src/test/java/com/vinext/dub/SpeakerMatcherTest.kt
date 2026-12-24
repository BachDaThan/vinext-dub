package com.vinext.dub

import com.vinext.dub.core.SpeakerArchetype
import com.vinext.dub.core.SpeakerMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerMatcherTest {

    @Test
    fun classifiesPitchRangesAndDetectsMusic() {
        val matcher = SpeakerMatcher()
        assertEquals(SpeakerArchetype.MONSTER, matcher.classifyByPitch(70f))
        assertEquals(SpeakerArchetype.ELDER, matcher.classifyByPitch(100f))
        assertEquals(SpeakerArchetype.MALE, matcher.classifyByPitch(130f))
        assertEquals(SpeakerArchetype.FEMALE, matcher.classifyByPitch(210f))
        assertEquals(SpeakerArchetype.CHILD, matcher.classifyByPitch(310f))
        assertTrue(matcher.isMusicSubtitle("♪ Singing in the rain ♪"))
    }

    @Test
    fun assignsDistinctVoicesForOverlappingLines() {
        val matcher = SpeakerMatcher()
        val roles = matcher.assignDistinctForOverlap(2, 130f)
        assertEquals(2, roles.size)
        assertNotEquals(roles[0], roles[1])
    }
}
