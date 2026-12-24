package com.vinext.dub

import com.vinext.dub.core.SubtitleSplitter
import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleSplitterTest {

    @Test
    fun splitsDashedDialogueLines() {
        val raw = "- Are you ready?\n— Yes, let's go!"
        val parts = SubtitleSplitter.splitLines(raw)
        assertEquals(listOf("Are you ready?", "Yes, let's go!"), parts)
    }

    @Test
    fun splitsInlineDashedDialogue() {
        val raw = "Stop! - Wait for me!"
        val parts = SubtitleSplitter.splitLines(raw)
        assertEquals(listOf("Stop!", "Wait for me!"), parts)
    }
}
