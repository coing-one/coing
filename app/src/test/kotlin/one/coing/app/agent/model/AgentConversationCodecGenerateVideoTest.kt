package one.coing.app.agent.model

import one.coing.app.agent.model.provider.AgentModelClient
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentConversationCodecGenerateVideoTest {
    @Test
    fun generateVideoLocalPathsAreRedactedInStoredTranscript() {
        val toolCalls = JSONArray().put(
            JSONObject()
                .put("id", "call-video-1")
                .put("type", "function")
                .put(
                    "function",
                    JSONObject()
                        .put("name", "generate_video")
                        .put(
                            "arguments",
                            JSONObject()
                                .put("prompt", "一只猫在海边奔跑")
                                .put("initial_frame", "/storage/emulated/0/Pictures/first-frame.png")
                                .put("source_video", "file:///storage/emulated/0/Movies/source.mp4")
                                .put(
                                    "reference_images",
                                    JSONArray()
                                        .put("/storage/emulated/0/Pictures/ref.png")
                                        .put("latest_user_image"),
                                )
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

        assertFalse(stored.contains("first-frame.png"))
        assertFalse(stored.contains("source.mp4"))
        assertFalse(stored.contains("ref.png"))
        assertFalse(stored.contains("/storage/emulated/0"))
        assertTrue(stored.contains("<redacted_local_path>"))
        assertTrue(stored.contains("generate_video"))
        // 非路径参数与符号引用保持原样。
        assertTrue(stored.contains("latest_user_image"))
        assertTrue(stored.contains("一只猫在海边奔跑"))
    }
}
