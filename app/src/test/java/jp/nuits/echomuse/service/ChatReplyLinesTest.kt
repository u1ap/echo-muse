package jp.nuits.echomuse.service

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatReplyLinesTest {
    private val lines = ChatReplyLines(null)

    private fun feed(payload: String, name: String = "message.assistant") =
        lines.feed(JSONObject().put("type", "event").put("event", name).put("payload", JSONObject(payload)))

    @Test fun finishedRepliesAreReadOnce() {
        val reply = """{"message_id":"a","display_text":"晴れです。![図](sandbox:/a.png)"}"""
        assertEquals(ReplyLine("a", "晴れです。", true), feed(reply))
        assertNull(feed(reply))
        lines.opened()
        assertNull(feed(reply))
    }

    @Test fun picturesAndTheUserAreIgnored() {
        assertNull(feed("""{"message_id":"a","display_text":"![図](sandbox:/a.png)"}"""))
        assertNull(feed("""{"message_id":"b","display_text":"天気は?"}""", "message.user"))
    }
}
