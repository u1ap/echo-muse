package jp.nuits.echomuse.ui

import org.junit.Assert.*
import org.junit.Test

class VoiceEndTest {
    private val voice = VoiceEnd()
    private var at = 1_000L

    private fun feed(rms: Int, ms: Int): Boolean {
        var ended = false
        repeat(ms / 20) {
            ended = voice.feed(rms, at)
            at += 20L
        }
        return ended
    }

    @Test fun endsAfterTheVoiceStops() {
        assertFalse(feed(100, 400))
        assertFalse(feed(2_000, 600))
        assertFalse(feed(100, 200))
        assertTrue(feed(100, 300))
    }

    @Test fun silenceAndAClickAreNotAVoice() {
        assertFalse(feed(100, 400))
        assertFalse(feed(3_000, 60))
        assertFalse(feed(100, 2_000))
    }
}
