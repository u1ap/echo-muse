package jp.nuits.echomuse.service

/** Whose turn it is. Every voice screen shows these the same way, and only [GO] and [LAST] mean "speak now". */
enum class Turn {
    WAIT, COUNT, MUSE, GO, LAST, THINK, GOT, MISSED, TRAIN, OFF, WARN, BAD;

    val speakNow get() = this == GO || this == LAST
}

/** The turn during a call. A muted microphone or a playing sound takes the turn away from the user. */
internal val EchoMuseUiState.callTurn: Turn
    get() = when (callPhase) {
        CallPhase.IDLE, CallPhase.CONNECTING, CallPhase.WAKING_VM -> Turn.WAIT
        CallPhase.THINKING -> Turn.THINK
        CallPhase.SPEAKING -> Turn.MUSE
        CallPhase.LISTENING -> when {
            soundEffectActive -> Turn.MUSE
            hardwareMicMuted -> Turn.WARN
            hangupSeconds > 0 -> Turn.LAST
            else -> Turn.GO
        }
    }
