package jp.nuits.echomuse.service

import android.media.session.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaControlsTest {
    private data class FakeSession(val pkg: String, val state: Int?)

    @Test fun selectSessionPrefersPlayingSession() {
        val sessions = listOf(
            FakeSession("com.paused", PlaybackState.STATE_PAUSED),
            FakeSession("com.playing", PlaybackState.STATE_PLAYING),
            FakeSession("com.stopped", PlaybackState.STATE_STOPPED),
        )
        val selected = MediaControls.selectSession(sessions) { it.state == PlaybackState.STATE_PLAYING }
        assertEquals("com.playing", selected?.pkg)
    }

    @Test fun selectSessionFallsBackToFirstWhenNonePlaying() {
        val sessions = listOf(
            FakeSession("com.first", PlaybackState.STATE_PAUSED),
            FakeSession("com.second", PlaybackState.STATE_STOPPED),
        )
        val selected = MediaControls.selectSession(sessions) { it.state == PlaybackState.STATE_PLAYING }
        assertEquals("com.first", selected?.pkg)
    }

    @Test fun selectSessionReturnsNullWhenEmpty() {
        val selected = MediaControls.selectSession(emptyList<FakeSession>()) { it.state == PlaybackState.STATE_PLAYING }
        assertNull(selected)
    }

    @Test fun supportedActionMaskAcceptsPlayPauseAlongsidePlayAndPause() {
        val playMask = requireNotNull(MediaControls.supportedActionMask("media.play"))
        assertTrue(playMask and PlaybackState.ACTION_PLAY != 0L)
        assertTrue(playMask and PlaybackState.ACTION_PLAY_PAUSE != 0L)
        assertTrue(playMask and PlaybackState.ACTION_PAUSE == 0L)

        val pauseMask = requireNotNull(MediaControls.supportedActionMask("media.pause"))
        assertTrue(pauseMask and PlaybackState.ACTION_PAUSE != 0L)
        assertTrue(pauseMask and PlaybackState.ACTION_PLAY_PAUSE != 0L)
        assertTrue(pauseMask and PlaybackState.ACTION_PLAY == 0L)

        assertEquals(PlaybackState.ACTION_SKIP_TO_NEXT, MediaControls.supportedActionMask("media.next"))
        assertEquals(PlaybackState.ACTION_SKIP_TO_PREVIOUS, MediaControls.supportedActionMask("media.previous"))
        assertNull(MediaControls.supportedActionMask("media.unknown"))
    }
}
