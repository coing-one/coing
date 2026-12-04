package one.coing.app.agent.model

import one.coing.app.agent.model.provider.AgentModelClient
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentConversationCodecSendMediaTest {
    @Test
    fun sendMediaLocalPathIsRedactedInStoredTranscript() {
        val toolCalls = JSONArray().put(
            JSONObject()
                .put("id", "call-media-1")
                .put("type", "function")
                .put(
                    "function",
                    JSONObject()
                        .put("name", "send_media")
                        .put(
                            "arguments",
                            JSONObject()
                                .put("path", "/storage/emulated/0/Pictures/secret-photo.png")
                                .toString(),
                        ),
                ),
        ).toString()
        val message = AgentModelClient.ConversationMessage(
            role = "assistant",
            content = "",
            toolCallsJson = toolCalls,
        )

        val stored = AgentConversationCodec.encodeTranscriptForStorage(listOf(message))

        assertFalse(stored.contains("secret-photo.png"))
        assertFalse(stored.contains("/storage/emulated/0"))
        assertTrue(stored.contains("<redacted_local_path>"))
        assertTrue(stored.contains("send_media"))
    }

    @Test
    fun otherToolCallsAreUntouched() {
        val toolCalls = JSONArray().put(
            JSONObject()
                .put("id", "call-1")
                .put("type", "function")
                .put(
                    "function",
                    JSONObject()
                        .put("name", "read_file")
                        .put("arguments", JSONObject().put("path", "/storage/emulated/0/notes.txt").toString()),
                ),
        ).toString()
        val message = AgentModelClient.ConversationMessage(
            role = "assistant",
            content = "",
            toolCallsJson = toolCalls,
        )

        val stored = AgentConversationCodec.encodeTranscriptForStorage(listOf(message))

        assertTrue(stored.contains("notes.txt"))
    }
}
