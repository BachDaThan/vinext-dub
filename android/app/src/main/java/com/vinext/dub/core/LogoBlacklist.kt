package com.vinext.dub.core

import kotlin.math.abs

data class TextRegion(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun centerX(): Float = (left + right) / 2f
    fun centerY(): Float = (top + bottom) / 2f
    fun isNear(other: TextRegion, tolerance: Float = 0.03f): Boolean {
        return abs(centerX() - other.centerX()) <= tolerance &&
            abs(centerY() - other.centerY()) <= tolerance &&
            abs((right - left) - (other.right - other.left)) <= tolerance * 1.5f
    }
}

/**
 * Tracks normalized OCR text regions over time. Any text block staying static
 * in the same position for > 5 seconds is automatically blacklisted as a logo/watermark.
 */
class LogoBlacklist(
    private val staticThresholdMs: Long = 5_000L,
    private val expireUnseenMs: Long = 15_000L
) {
    private data class TrackedEntry(
        val text: String,
        val region: TextRegion,
        val firstSeenMs: Long,
        var lastSeenMs: Long,
        var blacklisted: Boolean = false
    )

    private val entries = mutableListOf<TrackedEntry>()

    @Synchronized
    fun observeAndIsBlacklisted(text: String, region: TextRegion, nowMs: Long): Boolean {
        prune(nowMs)
        val normalized = text.trim()
        if (normalized.isEmpty()) return true

        val existing = entries.firstOrNull {
            it.text.equals(normalized, ignoreCase = true) && it.region.isNear(region)
        }

        return if (existing != null) {
            existing.lastSeenMs = nowMs
            if (nowMs - existing.firstSeenMs >= staticThresholdMs) {
                existing.blacklisted = true
            }
            existing.blacklisted
        } else {
            entries.add(
                TrackedEntry(
                    text = normalized,
                    region = region,
                    firstSeenMs = nowMs,
                    lastSeenMs = nowMs
                )
            )
            false
        }
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    private fun prune(nowMs: Long) {
        entries.removeAll { nowMs - it.lastSeenMs > expireUnseenMs }
    }
}
