package jp.nuits.echomuse.service

import jp.nuits.muse.protocol.LinkSession
import jp.nuits.muse.protocol.subscribeChat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import org.json.JSONObject

/** Reads the chat of a video call, because the call itself only carries sound and pictures. */
internal class CallChat(
    private val threadId: String?,
    private val session: () -> LinkSession?,
    private val onUserLine: (UserLine) -> Unit,
    private val onReplyLine: (ReplyLine) -> Unit,
) {
    private val userLines = ChatUserLines()
    private val replyLines = ChatReplyLines(threadId)

    /** Runs until cancelled. Never fails, so a chat problem cannot end the call. */
    suspend fun run() {
        while (true) {
            val link = session()
            if (link != null) try {
                replyLines.opened()
                link.subscribeChat(threadId, onOpen = { CallDiagnostics.record(OPERATION, "started") }) { event ->
                    if (!ofThisChat(event)) return@subscribeChat
                    userLines.feed(event)?.let(onUserLine)
                    replyLines.feed(event)?.let(onReplyLine)
                }
            } catch (_: TimeoutCancellationException) {
                CallDiagnostics.record(OPERATION, "timeout")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                CallDiagnostics.record(OPERATION, "failed")
            }
            delay(RETRY_MS)
        }
    }

    private fun ofThisChat(event: JSONObject): Boolean {
        val chat = (event.optJSONObject("payload")?.opt("session_id") ?: event.opt("session_id")) as? String
        return threadId == null || chat.isNullOrEmpty() || chat == threadId
    }

    companion object {
        const val OPERATION = "chat.events"
        private const val RETRY_MS = 3_000L
    }
}
