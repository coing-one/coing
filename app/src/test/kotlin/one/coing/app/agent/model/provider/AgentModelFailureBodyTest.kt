package one.coing.app.agent.model.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** HTTP 失败信息里响应体的安全留存：网关页摘标题、空白标注、原文永不回显。 */
class AgentModelFailureBodyTest {
    @Test
    fun gatewayHtml413KeepsPageTitle() {
        val nginxPage = """
            <html>
            <head><title>413 Request Entity Too Large</title></head>
            <body>
            <center><h1>413 Request Entity Too Large</h1></center>
            <hr><center>nginx</center>
            </body>
            </html>
        """.trimIndent()
        val failure = AgentModelFailure.http(413, nginxPage)
        assertEquals("HTTP_413", failure.code)
        assertFalse(failure.retryable)
        val message = failure.message.orEmpty()
        assertTrue(message.contains("413"))
        assertTrue("应摘出网关页标题，实际=$message", message.contains("413 Request Entity Too Large"))
    }

    @Test
    fun blankBodyIsMarkedAsNoBody() {
        val failure = AgentModelFailure.http(413, "")
        val message = failure.message.orEmpty()
        assertTrue("空白响应体应明确标注，实际=$message", message.contains("服务端未返回正文"))
    }

    @Test
    fun opaquePlainTextBodyNeverLeaksContent() {
        val failure = AgentModelFailure.http(503, "secret request text")
        val message = failure.message.orEmpty()
        assertFalse(message.contains("secret"))
        assertTrue("不可解析正文应只报字节数，实际=$message", message.contains("无法解析"))
        assertTrue(failure.retryable)
    }

    @Test
    fun jsonBodyKeepsStructuredMessageWithoutSuffix() {
        val body = """{"error":{"code":"invalid_request","param":"input[0].type"}}"""
        assertEquals(
            AgentModelFailure.http(400, "{}").message,
            AgentModelFailure.http(400, body).message,
        )
    }
}
