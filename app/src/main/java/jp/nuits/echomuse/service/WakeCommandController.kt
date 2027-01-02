package jp.nuits.echomuse.service

import jp.nuits.echomuse.customwake.WakeEngine
import jp.nuits.echomuse.customwake.WakeLibrary
import jp.nuits.echomuse.customwake.WakeProfile
import jp.nuits.echomuse.customwake.WakeSensitivity
import jp.nuits.echomuse.customwake.checkedWakeLabel
import jp.nuits.muse.protocol.Command
import jp.nuits.muse.protocol.CommandFailure
import jp.nuits.muse.protocol.JsonType
import jp.nuits.muse.protocol.Parameter
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

enum class WakeEnrollmentMode(val wireName: String) {
    NEW("new"),
    ADD_MEMBER("add_member"),
    SIMILAR_PHRASE("similar_phrase");

    companion object {
        fun parse(raw: String?): WakeEnrollmentMode? = when (raw?.trim()?.lowercase()) {
            "new" -> NEW
            "add_member" -> ADD_MEMBER
            "similar_phrase" -> SIMILAR_PHRASE
            else -> null
        }
    }
}

/** Handoff payload emitted when Muse asks Echo Muse to open local on-device recording after a call. */
data class WakeEnrollmentRequest(
    val id: Long,
    val mode: WakeEnrollmentMode,
    val memberName: String = "",
    val phrase: String = "",
)

/** The app keeps one custom wake word, whether or not it is the one in use. */
internal fun WakeLibrary.primaryCustomProfile(): WakeProfile? = active ?: profiles.firstOrNull()

/**
 * Echo Muse application-layer controller for Muse `wakeword.*` device commands during regular
 * voice conversations (status, mode switching, sensitivity, member rename/removal, and
 * voice-triggered local recording).
 */
internal class WakeCommandController(
    private val engineProvider: () -> WakeEngine?,
    private val standardWakeLabel: () -> String,
    private val defaultMemberLabel: (Int) -> String,
    private val onEnrollmentRequested: (WakeEnrollmentRequest) -> Unit,
    private val onMemberRemovedRetrain: (modelNumber: Int) -> Unit,
    private val onAllMembersRemoved: () -> Unit = {},
    private val onStandardSelected: () -> Unit = {},
) {
    private val nextEnrollmentId = AtomicLong(0L)

    fun execute(name: String, params: JSONObject): JSONObject = when (name) {
        "wakeword.status" -> executeStatus()
        "wakeword.start_enrollment" -> executeStartEnrollment(params)
        "wakeword.select" -> executeSelect(params)
        "wakeword.set_sensitivity" -> executeSetSensitivity(params)
        "wakeword.rename" -> executeRename(params)
        "wakeword.remove_member" -> executeRemoveMember(params)
        else -> throw CommandFailure("unsupported", "unknown command: $name")
    }

    private fun requireEngine(): WakeEngine =
        engineProvider() ?: throw CommandFailure("unavailable", "device unavailable")

    private fun requireReadableLibrary(engine: WakeEngine): WakeLibrary {
        if (engine.store.loadFailed) {
            throw CommandFailure("unavailable", "wake-word data could not be read")
        }
        return engine.store.library
    }

    private fun strictIntParam(params: JSONObject, key: String): Int? {
        if (!params.has(key) || params.isNull(key)) return null
        val raw = params.opt(key)
        if (raw is Boolean || raw !is Number) {
            throw CommandFailure("invalid_params", "$key must be an integer")
        }
        val d = raw.toDouble()
        if (!d.isFinite() || d % 1.0 != 0.0 || d < Int.MIN_VALUE || d > Int.MAX_VALUE) {
            throw CommandFailure("invalid_params", "$key must be an integer")
        }
        return d.toInt()
    }

    private fun optionalLabel(params: JSONObject, key: String): String? {
        if (!params.has(key) || params.isNull(key)) return null
        val raw = params.opt(key)
        if (raw !is String) {
            throw CommandFailure("invalid_params", "$key must be a string")
        }
        return try {
            raw.checkedWakeLabel()
        } catch (_: IllegalArgumentException) {
            throw CommandFailure("invalid_params", "$key must be up to 40 valid characters")
        }
    }

    private fun statusPayload(lib: WakeLibrary): JSONObject {
        val std = standardWakeLabel()
        val custom = lib.primaryCustomProfile()
        val active = lib.active
        val out = JSONObject()
            .put("standard_name", std)
            .put("active_mode", if (active != null) "custom" else "standard")
            .put("active_name", active?.let { lib.modelLabel(it.number, std) } ?: std)
            .put("household_sounds", lib.householdSounds.size)
        if (custom != null) {
            out.put(
                "custom",
                JSONObject()
                    .put("name", custom.name)
                    .put("trained", custom.model != null)
                    .put("threshold", custom.threshold)
                    .put("sensitivity_level", custom.sensitivityLevel)
                    .put("similar_phrases", custom.similarPhrases.size)
                    .put(
                        "members",
                        JSONArray(
                            custom.speakers.mapIndexed { idx, sp ->
                                JSONObject()
                                    .put("member_number", idx + 1)
                                    .put("name", sp.alias.ifBlank { defaultMemberLabel(idx + 1) })
                                    .put("clips", sp.clips.size)
                            },
                        ),
                    ),
            )
        } else {
            out.put("custom", JSONObject.NULL)
        }
        return out
    }

    private fun executeStatus(): JSONObject {
        val engine = requireEngine()
        return statusPayload(requireReadableLibrary(engine))
    }

    private fun executeStartEnrollment(params: JSONObject): JSONObject {
        val engine = requireEngine()
        val lib = requireReadableLibrary(engine)
        val mode = WakeEnrollmentMode.parse(params.opt("mode") as? String)
            ?: throw CommandFailure("invalid_params", "mode must be new, add_member, or similar_phrase")
        val memberName = optionalLabel(params, "member_name").orEmpty()
        val phrase = optionalLabel(params, "phrase").orEmpty()
        if ((mode == WakeEnrollmentMode.ADD_MEMBER || mode == WakeEnrollmentMode.SIMILAR_PHRASE) &&
            lib.primaryCustomProfile() == null
        ) {
            throw CommandFailure("not_found", "no custom wake word is configured yet")
        }
        val request = WakeEnrollmentRequest(
            id = nextEnrollmentId.incrementAndGet(),
            mode = mode,
            memberName = memberName,
            phrase = phrase,
        )
        onEnrollmentRequested(request)
        return JSONObject()
            .put("ok", true)
            .put("mode", request.mode.wireName)
            .put("member_name", request.memberName)
            .put("phrase", request.phrase)
            .put("next_step", "Say one short closing sentence that local recording is starting, then stop speaking.")
    }

    private fun executeSelect(params: JSONObject): JSONObject {
        val engine = requireEngine()
        val lib = requireReadableLibrary(engine)
        val mode = (params.opt("mode") as? String)?.trim()?.lowercase()
            ?: throw CommandFailure("invalid_params", "mode must be standard or custom")
        val updated = when (mode) {
            "standard" -> {
                onStandardSelected()
                engine.selectProfile(null)
            }
            "custom" -> {
                val target = lib.primaryCustomProfile()
                    ?: throw CommandFailure("not_found", "no custom wake word is configured")
                if (target.model == null) {
                    throw CommandFailure("untrained", "custom wake word is not trained yet")
                }
                engine.selectProfile(target.number)
            }
            else -> throw CommandFailure("invalid_params", "mode must be standard or custom")
        }
        return statusPayload(updated)
    }

    private fun executeSetSensitivity(params: JSONObject): JSONObject {
        val engine = requireEngine()
        val lib = requireReadableLibrary(engine)
        val level = strictIntParam(params, "level")
            ?: throw CommandFailure("invalid_params", "level must be an integer from 1 to 5")
        if (level !in WakeSensitivity.MIN_LEVEL..WakeSensitivity.MAX_LEVEL) {
            throw CommandFailure("invalid_params", "level must be an integer from 1 to 5")
        }
        val target = lib.primaryCustomProfile()
            ?: throw CommandFailure("not_found", "no custom wake word is configured")
        val updated = engine.setSensitivityLevel(target.number, level)
        return statusPayload(updated)
    }

    private fun executeRename(params: JSONObject): JSONObject {
        val engine = requireEngine()
        val lib = requireReadableLibrary(engine)
        val target = lib.primaryCustomProfile()
            ?: throw CommandFailure("not_found", "no custom wake word is configured")
        val newWake = optionalLabel(params, "wake_name")
        val oldMember = optionalLabel(params, "member_name")
        val newMember = optionalLabel(params, "new_member_name")
        if (newWake == null && oldMember == null) {
            throw CommandFailure("invalid_params", "provide wake_name and/or member_name with new_member_name")
        }
        var updated = lib
        if (newWake != null) {
            if (newWake.isBlank()) throw CommandFailure("invalid_params", "wake_name must not be blank")
            updated = engine.renameProfile(target.number, newWake)
        }
        if (oldMember != null) {
            if (newMember == null || newMember.isBlank()) {
                throw CommandFailure("invalid_params", "new_member_name must not be blank")
            }
            val currentProfile = updated.profile(target.number)
            val speaker = currentProfile.speakerByLabelOrNull(oldMember)
                ?: currentProfile.speakers.withIndex().firstOrNull { (idx, sp) ->
                    defaultMemberLabel(idx + 1).equals(oldMember, ignoreCase = true) ||
                        defaultMemberLabel(sp.number).equals(oldMember, ignoreCase = true)
                }?.value
                ?: throw CommandFailure("not_found", "unknown member: $oldMember")
            updated = engine.renameSpeaker(target.number, speaker.number, newMember)
        }
        return statusPayload(updated)
    }

    private fun executeRemoveMember(params: JSONObject): JSONObject {
        val engine = requireEngine()
        val lib = requireReadableLibrary(engine)
        val target = lib.primaryCustomProfile()
            ?: throw CommandFailure("not_found", "no custom wake word is configured")
        val memberName = optionalLabel(params, "member_name")
        if (memberName.isNullOrBlank()) {
            throw CommandFailure("invalid_params", "member_name must not be blank")
        }
        val speaker = target.speakerByLabelOrNull(memberName)
            ?: target.speakers.withIndex().firstOrNull { (idx, sp) ->
                defaultMemberLabel(idx + 1).equals(memberName, ignoreCase = true) ||
                    defaultMemberLabel(sp.number).equals(memberName, ignoreCase = true)
            }?.value
            ?: throw CommandFailure("not_found", "unknown member: $memberName")
        val updated = engine.removeSpeaker(target.number, speaker.number, removeEmptyProfile = true)
        val remaining = updated.profileOrNull(target.number)
        val retraining = remaining != null && updated.canTrain(remaining)
        if (remaining == null) {
            onAllMembersRemoved()
        } else if (retraining) {
            onMemberRemovedRetrain(target.number)
        }
        return statusPayload(updated)
            .put("removed_member", memberName)
            .put("retraining", retraining)
    }

    companion object {
        private val COMMAND_NAMES = setOf(
            "wakeword.status",
            "wakeword.start_enrollment",
            "wakeword.select",
            "wakeword.set_sensitivity",
            "wakeword.rename",
            "wakeword.remove_member",
        )

        fun isWakeCommandName(name: String): Boolean = name in COMMAND_NAMES

        fun deviceGuideSection(standardLabel: String = "Hey Muse"): String =
            "- Custom on-device wake word alongside \"$standardLabel\": use `wakeword.status`, `wakeword.start_enrollment`, `wakeword.select`, `wakeword.set_sensitivity` (1=fewest false triggers to 5=most responsive), `wakeword.rename`, and `wakeword.remove_member`.\n" +
                "- For false triggers or misses, offer sensitivity adjustment (`wakeword.set_sensitivity`) or recording a confusing phrase (`wakeword.start_enrollment(mode=similar_phrase, phrase=...)`). " +
                "After `wakeword.start_enrollment`, say one brief closing sentence that local recording is starting, then stop speaking."

        fun buildCommands(invokeGuarded: suspend (String, JSONObject) -> JSONObject): List<Command> = listOf(
            Command(
                name = "wakeword.status",
                description = "Inspect active wake word mode (standard or custom), sensitivity, and enrolled members.",
            ) { params -> invokeGuarded("wakeword.status", params) },
            Command(
                name = "wakeword.start_enrollment",
                description = "End the voice call cleanly after one closing sentence and open local on-device recording.",
                required = mapOf(
                    "mode" to Parameter(JsonType.STRING, "One of: new, add_member, similar_phrase."),
                ),
                optional = mapOf(
                    "member_name" to Parameter(JsonType.STRING, "Optional speaker label."),
                    "phrase" to Parameter(JsonType.STRING, "Confusing phrase to reject (for mode=similar_phrase)."),
                ),
            ) { params -> invokeGuarded("wakeword.start_enrollment", params) },
            Command(
                name = "wakeword.select",
                description = "Switch active wake word between standard (Hey Muse) and custom.",
                required = mapOf(
                    "mode" to Parameter(JsonType.STRING, "Either 'standard' or 'custom'."),
                ),
            ) { params -> invokeGuarded("wakeword.select", params) },
            Command(
                name = "wakeword.set_sensitivity",
                description = "Set custom wake-word responsiveness from 1 (fewest false triggers) to 5 (most responsive; 3 is standard).",
                required = mapOf(
                    "level" to Parameter(JsonType.INTEGER, "Integer from 1 to 5."),
                ),
            ) { params -> invokeGuarded("wakeword.set_sensitivity", params) },
            Command(
                name = "wakeword.rename",
                description = "Rename a family member's display label.",
                optional = mapOf(
                    "wake_name" to Parameter(JsonType.STRING, "Optional custom wake word label."),
                    "member_name" to Parameter(JsonType.STRING, "Existing member label from wakeword.status."),
                    "new_member_name" to Parameter(JsonType.STRING, "New display label for member_name."),
                ),
            ) { params -> invokeGuarded("wakeword.rename", params) },
            Command(
                name = "wakeword.remove_member",
                description = "Remove an enrolled member by label and retrain automatically in the background.",
                required = mapOf(
                    "member_name" to Parameter(JsonType.STRING, "Member label from wakeword.status."),
                ),
            ) { params -> invokeGuarded("wakeword.remove_member", params) },
        )
    }
}
