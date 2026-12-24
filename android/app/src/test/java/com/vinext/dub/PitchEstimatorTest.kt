package com.vinext.dub

import com.vinext.dub.core.PitchEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class PitchEstimatorTest {

    @Test
    fun silenceReturnsZeroHz() {
        val silent = ShortArray(1024) { 0 }
        assertEquals(0f, PitchEstimator.estimateF0Hz(silent, 16000), 0.01f)
    }

    @Test
    fun detectsApproximateSineFrequency() {
        val sampleRate = 16000
        val targetHz = 200.0
        val samples = ShortArray(1024) { i ->
            (sin(2.0 * PI * targetHz * i / sampleRate) * 16000).toInt().toShort()
        }
        val detected = PitchEstimator.estimateF0Hz(samples, sampleRate)
        assertTrue("Expected ~200Hz, got $detected", detected in 180f..220f)
    }
}
