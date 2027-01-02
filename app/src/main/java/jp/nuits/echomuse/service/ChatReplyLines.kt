package jp.nuits.echomuse.service

import jp.nuits.muse.protocol.LiveReplies
import org.json.JSONObject

/** The text of a reply of Muse so far. A later line with the same [id] replaces the text. */
internal data class ReplyLine(val id: String, val text: String, val done: Boolean)

/** Reads the replies of Muse from the chat of a video call, which itself only carries sound and pictures. */
internal class ChatReplyLines(private val threadId: String?) {
    private var replies = LiveReplies(threadId)
    private val shown = linkedMapOf<String, ReplyLine>()

    /** Call for each new subscription. */
    fun opened() {
        replies = LiveReplies(threadId)
    }

    /** Returns null if the event brings no new text of Muse. */
    fun feed(event: JSONObject): ReplyLine? {
        val reply = replies.feed(event) ?: return null
        val text = sanitizeDisplayText(notSpoken.replace(reply.text, "")).trim()
        val line = ReplyLine(reply.messageId, text, reply.done)
        val before = shown[line.id]
        if (text.isEmpty() || line == before) return null
        if (before == null) CallDiagnostics.record(OPERATION, "received")
        if (line.done && before?.done != true) CallDiagnostics.record(OPERATION, "completed")
        shown[line.id] = line
        if (shown.size > 64) shown.remove(shown.keys.first())
        return line
    }

    companion object {
        const val OPERATION = "chat.reply"
        /** Pictures and widgets in the text. */
        private val notSpoken = Regex("""!\[[^\]]*]\([^)]*\)|\[\[hatch_widget:[^\]]*]]""")
    }
}
