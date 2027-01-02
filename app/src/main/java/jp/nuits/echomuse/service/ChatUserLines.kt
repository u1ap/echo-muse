package jp.nuits.echomuse.service

import org.json.JSONObject

/** Something the user said. A later line with the same [id] replaces the text. */
internal data class UserLine(val id: String, val text: String)

/**
 * Reads what the user said from the chat of a call.
 * The SDK's LiveUsers reports each message once, but a spoken message can start as a placeholder and get its text later.
 */
internal class ChatUserLines {
    private val texts = linkedMapOf<String, String>()

    /** Returns null if the event brings no new text of the user. */
    fun feed(event: JSONObject): UserLine? {
        if (event.opt("type") != "event" || event.opt("event") != "message.user") return null
        val payload = event.optJSONObject("payload") ?: return null
        if (!payload.isNull("role") && payload.opt("role") != "user") return null
        val id = payload.text("message_id") ?: event.text("message_id") ?: payload.text("id")
        val text = if (payload.opt("display_text_ready") == false) "" else spoken(payload)
        if (id == null || id.length > 512 || text.isEmpty()) {
            CallDiagnostics.record(OPERATION, "no_text")
            return null
        }
        if (texts[id] == text) return null
        CallDiagnostics.record(OPERATION, if (id in texts) "updated" else "received")
        texts[id] = text
        if (texts.size > 256) texts.remove(texts.keys.first())
        return UserLine(id, text)
    }

    private fun spoken(payload: JSONObject): String {
        val raw = keys.firstNotNullOfOrNull { payload.text(it) } ?: return ""
        val text = raw.lineSequence().filterNot { it.startsWith("[file:") }.joinToString("\n")
        return sanitizeDisplayText(text).trim().takeIf { it != PLACEHOLDER }.orEmpty().take(MAX_CHARS)
    }

    companion object {
        const val OPERATION = "chat.user"
        /** Stands for a recording that has no transcript yet. */
        private const val PLACEHOLDER = "[Voice note]"
        private const val MAX_CHARS = 1_000
        private val keys = listOf("display_text", "content", "text", "transcript")
    }
}

private fun JSONObject.text(key: String) = (opt(key) as? String)?.takeIf { it.isNotEmpty() }
