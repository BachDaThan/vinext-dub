package com.vinext.dub.core

/**
 * Thread-safe in-memory LRU cache (default 200 entries) for instant 0ms
 * repeated subtitle translations.
 */
class LruTranslationCache(private val maxSize: Int = 200) {

    private val map = object : LinkedHashMap<String, String>(maxSize + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
            return size > maxSize
        }
    }

    @Synchronized
    fun get(key: String): String? = map[key.trim()]

    @Synchronized
    fun put(key: String, value: String) {
        val normalized = key.trim()
        if (normalized.isNotEmpty() && value.isNotBlank()) {
            map[normalized] = value
        }
    }

    @Synchronized
    fun size(): Int = map.size

    @Synchronized
    fun clear() {
        map.clear()
    }
}
