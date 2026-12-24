package com.vinext.dub.core

import kotlin.math.abs

/**
 * Lightweight frame-difference detector on RAM luminance samples.
 * Skips OCR when consecutive frames have negligible visual change.
 */
class FrameDiff(
    private val thresholdPerPixel: Int = 14,
    private val changedRatioTrigger: Float = 0.018f
) {
    private var previousSample: ByteArray? = null

    fun hasSignificantChange(currentSample: ByteArray): Boolean {
        val prev = previousSample
        if (prev == null || prev.size != currentSample.size || currentSample.isEmpty()) {
            previousSample = currentSample.copyOf()
            return true
        }

        var changedCount = 0
        for (i in currentSample.indices) {
            val a = prev[i].toInt() and 0xFF
            val b = currentSample[i].toInt() and 0xFF
            if (abs(a - b) >= thresholdPerPixel) {
                changedCount++
            }
        }

        val ratio = changedCount.toFloat() / currentSample.size.toFloat()
        return if (ratio >= changedRatioTrigger) {
            previousSample = currentSample.copyOf()
            true
        } else {
            false
        }
    }

    fun reset() {
        previousSample = null
    }
}
