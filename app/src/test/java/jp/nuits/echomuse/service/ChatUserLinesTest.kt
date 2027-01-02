package jp.nuits.echomuse.service

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatUserLinesTest {
    private val lines = ChatUserLines()

    private fun feed(payload: String, name: String = "message.user") =
        lines.feed(JSONObject().put("type", "event").put("event", name).put("payload", JSONObject(payload)))

    @Test fun aSpokenMessageGetsItsTextLater() {
        assertNull(feed("""{"message_id":"a","display_text":"[Voice note]"}"""))
        assertNull(feed("""{"message_id":"a","display_text":"half","display_text_ready":false}"""))
        assertEquals(UserLine("a", "天気は?"), feed("""{"message_id":"a","display_text":"天気は?\n[file:audio/wav note]"}"""))
        assertNull(feed("""{"message_id":"a","display_text":"天気は?"}"""))
        assertEquals(UserLine("a", "明日の天気は?"), feed("""{"message_id":"a","content":"明日の天気は?"}"""))
    }

    @Test fun otherEventsAreIgnored() {
        assertNull(feed("""{"message_id":"a","display_text":"x"}""", "message.assistant"))
        assertNull(feed("""{"message_id":"a","display_text":"x","role":"assistant"}"""))
        assertNull(feed("""{"display_text":"x"}"""))
        assertNull(feed("""{"message_id":"a","display_text":"[file:image/png x]"}"""))
    }
}
