package com.vinext.dub

import com.vinext.dub.core.LruTranslationCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LruTranslationCacheTest {

    @Test
    fun evictsLeastRecentlyUsedWhenOverCapacity() {
        val cache = LruTranslationCache(maxSize = 2)
        cache.put("hello", "xin chào")
        cache.put("bye", "tạm biệt")
        // Access "hello" so "bye" becomes LRU
        assertEquals("xin chào", cache.get("hello"))
        cache.put("thanks", "cảm ơn")

        assertEquals(2, cache.size())
        assertNull(cache.get("bye"))
        assertEquals("xin chào", cache.get("hello"))
        assertEquals("cảm ơn", cache.get("thanks"))
    }
}
