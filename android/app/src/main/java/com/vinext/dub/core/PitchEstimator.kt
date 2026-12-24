package com.vinext.dub.core

import kotlin.math.sqrt

/**
 * Estimates fundamental frequency F0 (Hz) from 16-bit PCM mono audio samples
 * in RAM using normalized autocorrelation. Returns 0f when silent or unvoiced.
 */
object PitchEstimator {

    fun estimateF0Hz(samples: ShortArray, sampleRateHz: Int = 16000): Float {
        if (samples.size < 256 || sampleRateHz <= 0) return 0f

        var energy = 0.0
        for (s in samples) {
            val v = s.toDouble() / 32768.0
            energy += v * v
        }
        val rms = sqrt(energy / samples.size)
        if (rms < 0.015) return 0f // silence / very quiet background

        val minLag = (sampleRateHz / 450).coerceAtLeast(1) // max ~450 Hz
        val maxLag = (sampleRateHz / 55).coerceAtMost(samples.size / 2) // min ~55 Hz
        if (minLag >= maxLag) return 0f

        var bestLag = -1
        var bestCorr = 0.0

        for (lag in minLag..maxLag) {
            var num = 0.0
            var denomA = 0.0
            var denomB = 0.0
            val limit = samples.size - lag
            for (i in 0 until limit) {
                val a = samples[i].toDouble()
                val b = samples[i + lag].toDouble()
                num += a * b
                denomA += a * a
                denomB += b * b
            }
            val denom = sqrt(denomA * denomB)
            val corr = if (denom > 0.0) num / denom else 0.0
            if (corr > bestCorr) {
                bestCorr = corr
                bestLag = lag
            }
        }

        if (bestLag <= 0 || bestCorr < 0.45) return 0f
        return sampleRateHz.toFloat() / bestLag.toFloat()
    }
}
