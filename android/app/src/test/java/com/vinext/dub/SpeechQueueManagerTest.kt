package com.vinext.dub

import com.vinext.dub.core.SpeakerArchetype
import com.vinext.dub.core.SpeechQueueManager
import com.vinext.dub.core.SubtitleRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechQueueManagerTest {

    @Test
    fun dropsStaleItemsOlderThanThreeSeconds() {
        val q = SpeechQueueManager(staleThresholdMs = 3_000L)
        q.enqueue("old", SubtitleRole.CHARACTER_DIALOGUE, SpeakerArchetype.MALE, nowMs = 1_000L)
        q.enqueue("fresh", SubtitleRole.CHARACTER_DIALOGUE, SpeakerArchetype.FEMALE, nowMs = 3_500L)

        val next = q.pollNext(nowMs = 4_500L)
        assertNotNull(next)
        assertEquals("fresh", next?.text)
    }

    @Test
    fun boostsCatchUpRateWhenBacklogged() {
        val q = SpeechQueueManager()
        q.enqueue("a", SubtitleRole.CHARACTER_DIALOGUE, SpeakerArchetype.MALE, 0L)
        q.enqueue("b", SubtitleRole.CHARACTER_DIALOGUE, SpeakerArchetype.FEMALE, 100L)
        assertTrue(q.computeCatchUpRate(1.0f, isOverlap = false) >= 1.25f)
    }
}
