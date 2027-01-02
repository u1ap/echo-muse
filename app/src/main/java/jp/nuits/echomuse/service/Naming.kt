package jp.nuits.echomuse.service

import jp.nuits.muse.protocol.CommandFailure

enum class NamingKind { ADD_VOICE, RENAME_VOICE, NEW_CHAT }

enum class NamingStep { CONNECTING, ASKING, DECIDED, OFFLINE, NO_NAME }

/** One short conversation in which Muse asks for a name and sets it from the spoken answer. */
data class Naming(
    val kind: NamingKind,
    /** The name being replaced, for [NamingKind.RENAME_VOICE]. */
    val subject: String = "",
    val speaker: Int? = null,
    /** True when the answer starts a new set of voices, so the names in use now do not count as taken. */
    val startsOver: Boolean = false,
    val step: NamingStep = NamingStep.CONNECTING,
    val name: String = "",
    /** The last answer, when that name was already taken. */
    val duplicate: String = "",
    internal val id: Long = 0L,
) {
    fun turn(state: EchoMuseUiState): Turn = when (step) {
        NamingStep.DECIDED -> Turn.GOT
        NamingStep.OFFLINE, NamingStep.NO_NAME -> Turn.WARN
        NamingStep.CONNECTING -> if (state.hardwareMicMuted) Turn.WARN else Turn.WAIT
        // The call connects while the question is still being read out.
        NamingStep.ASKING -> when (state.callPhase) {
            CallPhase.IDLE -> Turn.MUSE
            CallPhase.CONNECTING, CallPhase.WAKING_VM -> if (state.soundEffectActive) Turn.MUSE else Turn.WAIT
            else -> state.callTurn
        }
    }

    companion object {
        const val MAX_LENGTH = 32
        private const val QUOTES = "「」『』\"“”'"

        fun clean(raw: String): String = raw.trim().trim { it in QUOTES }.trim()

        /** Returns the cleaned name, or fails with what Muse should do next. */
        fun check(raw: String, taken: Collection<String>): String {
            val name = clean(raw)
            if (name.isEmpty() || name.length > MAX_LENGTH ||
                name.any { it.isISOControl() || it in '\u202a'..'\u202e' || it in '\u2066'..'\u2069' }
            ) {
                throw CommandFailure("invalid_params", "name must be 1 to $MAX_LENGTH valid characters")
            }
            if (taken.any { it.equals(name, ignoreCase = true) }) {
                throw CommandFailure(
                    "duplicate_name",
                    "This name is already taken. Ask for a different name in one short sentence, then call name.set again.",
                )
            }
            return name
        }

        /** The chat message that makes Muse ask [question] and then set the name during the voice call that follows. */
        fun prompt(kind: NamingKind, question: String, subject: String): String {
            val what = when (kind) {
                NamingKind.ADD_VOICE -> "the person whose voice will be recorded next for the wake word"
                NamingKind.RENAME_VOICE -> "the person registered as \"$subject\", who gets a new name"
                NamingKind.NEW_CHAT -> "a new chat destination on this device"
            }
            val closing = when (kind) {
                NamingKind.ADD_VOICE -> "say the name back and ask that person to start the recording on the screen"
                NamingKind.RENAME_VOICE -> "say that the name was changed"
                NamingKind.NEW_CHAT -> "say the name back and ask the user to create the chat on the screen. Do not create it yourself"
            }
            return """
                [Echo Muse, sent by the device]
                Echo Muse needs a name for $what.
                Reply now with exactly this one sentence and nothing else, without calling a tool: $question
                The user answers in a voice call in this chat. In that call:
                1. Take only the name or nickname out of the answer. For example, "It's my grandma" gives "Grandma", and 「うちのおばあちゃんだよ」 gives 「おばあちゃん」. Write Japanese names in hiragana unless the user says how to write them.
                2. Call `name.set` with it right away. Do not ask for confirmation, and never say that it is set before the command succeeds.
                3. On duplicate_name, ask for a different name in one short sentence.
                4. If you cannot tell the name, ask once more in one short sentence.
                5. After `name.set` succeeds, $closing, in one short sentence. Then stop speaking.
                Speak the user's language.
            """.trimIndent()
        }
    }
}
