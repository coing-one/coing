package one.coing.app.agent.message

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SendMessagePayloadTest {
    @Test
    fun encodeDecodeRoundTrip() {
        val payload = SendMessagePayload(text = "第一条消息\n带换行与 *Markdown*")
        assertEquals(payload, SendMessagePayload.decode(payload.encode()))
    }

    @Test
    fun decodeRejectsBlankTextAndGarbage() {
        assertNull(SendMessagePayload.decode(null))
        assertNull(SendMessagePayload.decode(""))
        assertNull(SendMessagePayload.decode("not json"))
        assertNull(SendMessagePayload.decode("""{"version":1,"text":"  "}"""))
    }

    @Test
    fun executorReturnsShortConfirmationWithoutEchoingText() {
        val call = one.coing.app.agent.model.provider.AgentModelClient.ToolCall(
            id = "call-1",
            name = "send_message",
            argumentsJson = """{"text":"机密正文不应回显"}""",
        )
        val result = SendMessageToolExecutor().execute(call)
        assertEquals(false, result.content.contains("机密正文不应回显"))
        assertEquals("机密正文不应回显", SendMessagePayload.decode(result.command)?.text)
    }

    @Test
    fun executorRejectsBlankText() {
        val call = one.coing.app.agent.model.provider.AgentModelClient.ToolCall(
            id = "call-2",
            name = "send_message",
            argumentsJson = """{"text":""}""",
        )
        val result = SendMessageToolExecutor().execute(call)
        assertEquals(true, result.content.contains("EMPTY_TEXT"))
        assertNull(result.command)
    }
}
