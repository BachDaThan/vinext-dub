package com.vinext.dub.core

import java.util.ArrayDeque

data class SpeechItem(
    val id: Long,
    val text: String,
    val role: SubtitleRole,
    val archetype: SpeakerArchetype,
    val timestampMs: Long,
    val isOverlap: Boolean = false
)

/**
 * Manages the TTS playback queue with:
 * - Dynamic Rate Catch-up (1.25x–1.45x when queue >= 2)
 * - Stale subtitle dropping (> 3000ms behind)
 * - Overlap speed boost (1.3x, 0ms gap)
 */
class SpeechQueueManager(
    private val staleThresholdMs: Long = 3_000L
) {
    private val queue = ArrayDeque<SpeechItem>()
    private var nextId = 1L

    @Synchronized
    fun enqueue(
        text: String,
        role: SubtitleRole,
        archetype: SpeakerArchetype,
        nowMs: Long,
        isOverlap: Boolean = false
    ): SpeechItem {
        val item = SpeechItem(
            id = nextId++,
            text = text,
            role = role,
            archetype = archetype,
            timestampMs = nowMs,
            isOverlap = isOverlap
        )
        queue.addLast(item)
        return item
    }

    @Synchronized
    fun pollNext(nowMs: Long): SpeechItem? {
        while (queue.isNotEmpty()) {
            val head = queue.removeFirst()
            if (nowMs - head.timestampMs <= staleThresholdMs) {
                return head
            }
        }
        return null
    }

    @Synchronized
    fun size(): Int = queue.size

    @Synchronized
    fun computeCatchUpRate(baseRate: Float, isOverlap: Boolean): Float {
        val backlog = queue.size
        val multiplier = when {
            backlog >= 4 -> 1.45f
            backlog == 3 -> 1.35f
            backlog == 2 -> 1.25f
            isOverlap -> 1.30f
            else -> 1.0f
        }
        return (baseRate * multiplier).coerceIn(0.6f, 2.0f)
    }

    @Synchronized
    fun clear() {
        queue.clear()
    }
}
