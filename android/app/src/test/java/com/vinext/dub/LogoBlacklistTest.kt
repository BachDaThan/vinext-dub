package com.vinext.dub

import com.vinext.dub.core.LogoBlacklist
import com.vinext.dub.core.TextRegion
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogoBlacklistTest {

    @Test
    fun staticWatermarkGetsBlacklistedAfterFiveSeconds() {
        val blacklist = LogoBlacklist(staticThresholdMs = 5_000L)
        val cornerLogo = TextRegion(0.02f, 0.02f, 0.14f, 0.08f)

        assertFalse(blacklist.observeAndIsBlacklisted("TV-LOGO", cornerLogo, 0L))
        assertFalse(blacklist.observeAndIsBlacklisted("TV-LOGO", cornerLogo, 3_000L))
        assertTrue(blacklist.observeAndIsBlacklisted("TV-LOGO", cornerLogo, 5_100L))
    }
}
