package jp.nuits.echomuse.service

import jp.nuits.muse.protocol.CallSilenceTimer
import jp.nuits.muse.protocol.VoiceCallEvent
import jp.nuits.muse.rtc.VideoCallEvent
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

class CallCoordinatorTest {
    private val state = MutableStateFlow(EchoMuseUiState(callPhase = CallPhase.CONNECTING))
    private var active = true
    private var chimes = 0
    private var clock = 0L
    private var sound = false
    private val events =
        CallCoordinator(state, { active }, CallSilenceTimer {}, { sound }, { clock }) { chimes++ }

    private fun quiet(ms: Long, rms: Int = 10) {
        events.onVoice(VoiceCallEvent.AudioLevel(rms, false))
        clock += ms
        events.onVoice(VoiceCallEvent.AudioLevel(rms, false))
    }

    @Test fun levelsDoNotSignalReadinessOrEndThinking() {
        events.onVideo(VideoCallEvent.AudioLevel(10, false))
        assertEquals(CallPhase.CONNECTING, state.value.callPhase)
        events.onVoice(VoiceCallEvent.Ready)
        events.onVoice(VoiceCallEvent.WorkingChanged(true))
        events.onVoice(VoiceCallEvent.AudioLevel(5, false))
        assertEquals(CallPhase.THINKING, state.value.callPhase)
        events.onVoice(VoiceCallEvent.AudioLevel(0, true))
        assertEquals(CallPhase.SPEAKING, state.value.callPhase)
        events.onVoice(VoiceCallEvent.WorkingChanged(false))
        quiet(CallCoordinator.VOICE_SETTLE_MS - 1)
        assertEquals(CallPhase.SPEAKING, state.value.callPhase)
        quiet(1)
        assertEquals(CallPhase.LISTENING, state.value.callPhase)
    }

    @Test fun workingStateArrivingWhileSpeakingSwitchesToThinkingAfterSpeech() {
        events.onVoice(VoiceCallEvent.Ready)
        assertEquals(1, chimes)
        events.onVoice(VoiceCallEvent.AudioLevel(0, true))
        events.onVoice(VoiceCallEvent.WorkingChanged(true))
        assertEquals(CallPhase.SPEAKING, state.value.callPhase)
        quiet(CallCoordinator.VOICE_SETTLE_MS - 1)
        assertEquals(CallPhase.SPEAKING, state.value.callPhase)
        quiet(1)
        assertEquals(CallPhase.THINKING, state.value.callPhase)
        assertEquals(1, chimes)
        events.onVoice(VoiceCallEvent.WorkingChanged(false))
        quiet(CallCoordinator.VOICE_SETTLE_MS)
        assertEquals(CallPhase.LISTENING, state.value.callPhase)
        assertEquals(2, chimes)
    }

    @Test fun workThatOutlastsAReplyReturnsToThinkingWithoutPlayingTurnChime() {
        events.onVoice(VoiceCallEvent.Ready)
        assertEquals(1, chimes)
        events.onVoice(VoiceCallEvent.WorkingChanged(true))
        assertEquals(CallPhase.THINKING, state.value.callPhase)
        events.onVoice(VoiceCallEvent.AudioLevel(0, true))
        assertEquals(CallPhase.SPEAKING, state.value.callPhase)
        quiet(CallCoordinator.VOICE_SETTLE_MS)
        assertEquals(CallPhase.THINKING, state.value.callPhase)
        assertEquals(1, chimes)
        events.onVoice(VoiceCallEvent.AudioLevel(0, true))
        assertEquals(CallPhase.SPEAKING, state.value.callPhase)
        events.onVoice(VoiceCallEvent.WorkingChanged(false))
        quiet(CallCoordinator.VOICE_SETTLE_MS)
        assertEquals(CallPhase.LISTENING, state.value.callPhase)
        assertEquals(2, chimes)
    }

    @Test fun interruptedReplyKeepsListeningEvenWhileWorkFlagIsSet() {
        events.onVoice(VoiceCallEvent.Ready)
        events.onVoice(VoiceCallEvent.WorkingChanged(true))
        events.onVoice(VoiceCallEvent.AudioLevel(0, true))
        events.onVoice(VoiceCallEvent.PlaybackFlushed(listOf("r")))
        assertEquals(CallPhase.LISTENING, state.value.callPhase)
        quiet(1_000)
        assertEquals(CallPhase.LISTENING, state.value.callPhase)
        events.onVoice(VoiceCallEvent.AudioLevel(0, true))
        quiet(CallCoordinator.VOICE_SETTLE_MS)
        assertEquals(CallPhase.THINKING, state.value.callPhase)
    }

    @Test fun videoCallsShowTheCaptionsOfTheChat() {
        events.onVideoReplyLine(ReplyLine("old", "またね", true))
        events.onVideo(VideoCallEvent.Connected("udp"))
        events.onVideoUserLine(UserLine("a", "天気は?"))
        events.onVideoReplyLine(ReplyLine("b", "晴れ", false))
        events.onVideoReplyLine(ReplyLine("b", "晴れです。", true))
        events.onVideoUserLine(UserLine("c", "明日は?"))
        events.onVideoReplyLine(ReplyLine("d", "雨です。", true))
        assertEquals("天気は?\n\n晴れです。\n\n明日は?\n\n雨です。", state.value.transcriptText)
        assertEquals(listOf("天気は?", "明日は?"), state.value.transcriptUserParts.map {
            state.value.transcriptText.substring(it)
        })
    }

    @Test fun onlyCompletedVideoQuestionsExtendTheSilenceTimeout() {
        val timer = CallSilenceTimer(jp.nuits.muse.protocol.CallSilenceConfig(
            initialTimeoutMs = 100, normalTimeoutMs = 200, questionTimeoutMs = 400,
        )) {}
        val video = CallCoordinator(state, { active }, timer) {}
        video.onVideo(VideoCallEvent.Connected("udp"))
        video.onVideoReplyLine(ReplyLine("a", "Ready?", false))
        assertFalse(timer.expired(false, 0))
        assertTrue(timer.expired(false, 100))
        video.onVideoReplyLine(ReplyLine("a", "Ready?", true))
        assertFalse(timer.expired(false, 200))
        assertFalse(timer.expired(false, 400))
        assertTrue(timer.expired(false, 600))
        video.onVideoReplyLine(ReplyLine("b", "Done.", true))
        assertFalse(timer.expired(false, 700))
        assertTrue(timer.expired(false, 900))
    }

    @Test fun videoCaptionsStayWithinTheActiveCall() {
        events.onVideo(VideoCallEvent.Connected("udp"))
        events.onVideoUserLine(UserLine("a", "またね"))
        assertEquals(CallPhase.LISTENING, state.value.callPhase)
        val before = state.value
        active = false
        events.onVideoUserLine(UserLine("b", "late"))
        events.onVideoReplyLine(ReplyLine("c", "late?", true))
        assertSame(before, state.value)
    }

    @Test fun eachUserTurnSoundsOnce() {
        events.onVoice(VoiceCallEvent.Ready)
        quiet(1_000)
        assertEquals(1, chimes)
        events.onVoice(VoiceCallEvent.AudioLevel(0, true))
        assertEquals(1, chimes)
        quiet(CallCoordinator.VOICE_SETTLE_MS)
        quiet(1_000)
        assertEquals(2, chimes)
    }

    @Test fun talkingRightAfterTheReplyIsNotCutByTheTurnSound() {
        events.onVoice(VoiceCallEvent.Ready)
        events.onVoice(VoiceCallEvent.AudioLevel(0, true))
        repeat(3) { events.onVoice(VoiceCallEvent.AudioLevel(3_000, false)) }
        assertEquals(CallPhase.LISTENING, state.value.callPhase)
        quiet(1_000)
        assertEquals(1, chimes)
    }

    @Test fun aPauseInsideAVideoReplyIsNotTheUsersTurn() {
        events.onVideo(VideoCallEvent.Connected("udp"))
        events.onVideo(VideoCallEvent.AudioLevel(0, true))
        events.onVideo(VideoCallEvent.AudioLevel(0, false))
        clock += CallCoordinator.VIDEO_SETTLE_MS - 1
        events.onVideo(VideoCallEvent.AudioLevel(0, false))
        assertEquals(CallPhase.SPEAKING, state.value.callPhase)
        clock += 1
        events.onVideo(VideoCallEvent.AudioLevel(0, false))
        assertEquals(CallPhase.LISTENING, state.value.callPhase)
        assertEquals(2, chimes)
    }

    @Test fun theTurnSoundWaitsForTheMicrophoneAndForSounds() {
        state.value = state.value.copy(hardwareMicMuted = true)
        events.onVoice(VoiceCallEvent.Ready)
        assertEquals(0, chimes)
        state.value = state.value.copy(hardwareMicMuted = false)
        sound = true
        quiet(100)
        assertEquals(0, chimes)
        sound = false
        quiet(100)
        assertEquals(1, chimes)
    }

    @Test fun closedAndReplacedCallsCannotUpdateTheScreenOrPlayReady() {
        events.onVideo(VideoCallEvent.Connected("udp"))
        assertEquals("udp", state.value.videoTransport)
        events.onVideo(VideoCallEvent.AudioLevel(30, true))
        assertEquals(CallPhase.SPEAKING, state.value.callPhase)
        active = false
        val before = state.value
        events.onVideo(VideoCallEvent.VideoFrame(320, 240))
        events.onVideo(VideoCallEvent.Connected("tcp"))
        assertSame(before, state.value)
        active = true
        state.value = EchoMuseUiState()
        events.onVoice(VoiceCallEvent.Ready)
        assertEquals(CallPhase.IDLE, state.value.callPhase)
        assertEquals(1, chimes)
    }

    @Test fun cachedTargetsRequireMatchingOwnerVmAndAge() {
        val target = LinkCoordinator.CachedVmTarget("a", "one", "", "", 10L)
        assertTrue(target.usableBy("a", null, 10L))
        assertTrue(target.usableBy("a", "one", 10L))
        assertFalse(target.usableBy("a", "two", 10L))
        assertFalse(target.usableBy("b", "one", 10L))
        assertFalse(target.usableBy("a", "one", 10L + 25 * 60_000L))
    }

    @Test fun onlyAnOpenMicrophoneWithoutSoundMeansSpeakNow() {
        val listening = EchoMuseUiState(callPhase = CallPhase.LISTENING)
        assertEquals(Turn.GO, listening.callTurn)
        assertEquals(Turn.GO, listening.copy(transcriptText = "Hello").callTurn)
        assertEquals(Turn.LAST, listening.copy(hangupSeconds = 3).callTurn)
        assertEquals(Turn.WARN, listening.copy(hardwareMicMuted = true, hangupSeconds = 3).callTurn)
        assertEquals(Turn.MUSE, listening.copy(soundEffectActive = true).callTurn)
        for (phase in CallPhase.entries - CallPhase.LISTENING) {
            assertFalse(phase.name, EchoMuseUiState(callPhase = phase).callTurn.speakNow)
        }
    }
}
