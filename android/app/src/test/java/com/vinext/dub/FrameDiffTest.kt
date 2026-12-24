package com.vinext.dub

import com.vinext.dub.core.FrameDiff
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameDiffTest {

    @Test
    fun firstFrameAlwaysChangesAndIdenticalFrameIsSkipped() {
        val diff = FrameDiff(thresholdPerPixel = 10, changedRatioTrigger = 0.05f)
        val frame = ByteArray(100) { 50 }
        assertTrue(diff.hasSignificantChange(frame))
        assertFalse(diff.hasSignificantChange(frame.copyOf()))
    }

    @Test
    fun modifiedFrameTriggersChange() {
        val diff = FrameDiff(thresholdPerPixel = 10, changedRatioTrigger = 0.05f)
        val frame1 = ByteArray(100) { 50 }
        assertTrue(diff.hasSignificantChange(frame1))

        val frame2 = frame1.copyOf()
        for (i in 0 until 10) {
            frame2[i] = 120.toByte()
        }
        assertTrue(diff.hasSignificantChange(frame2))
    }
}
