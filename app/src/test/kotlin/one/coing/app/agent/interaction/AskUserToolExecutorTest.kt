package one.coing.app.agent.interaction

import one.coing.app.agent.model.provider.AgentModelClient
import one.coing.app.agent.runtime.AgentRunController
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.concurrent.thread

class AskUserToolExecutorTest {

    private fun call(name: String, args: String, id: String = "call_test_1") =
        AgentModelClient.ToolCall(id = id, name = name, argumentsJson = args, round = 1)

    @Test
    fun unattendedApprovalReturnsUnansweredImmediately() {
        val executor = AskUserToolExecutor(AgentRunController(), unattended = true)
        val result = executor.execute(
            call("request_approval", """{"summary":"格式化存储"}"""),
        )
        val json = JSONObject(result.content)
        assertFalse(json.getBoolean("ok"))
        assertEquals("UNANSWERED", json.getString("code"))
        val payload = UserInteractionPayload.decode(result.command)
        assertEquals(UserInteractionPayload.STATUS_UNANSWERED, payload?.status)
        assertFalse(UserInteractionRegistry.isPending("call_test_1"))
    }

    @Test
    fun answeredQuestionReturnsAnswerToModel() {
        val executor = AskUserToolExecutor(AgentRunController(), unattended = false)
        val responder = thread {
            // 等执行器完成注册后再应答
            var waited = 0L
            while (!UserInteractionRegistry.isPending("call_test_2") && waited < 5_000L) {
                Thread.sleep(20)
                waited += 20
            }
            assertTrue(UserInteractionRegistry.respond("call_test_2", "下午"))
        }
        val result = executor.execute(
            call(
                "ask_user",
                """{"question":"选哪个航班？","options":["上午","下午"]}""",
                id = "call_test_2",
            ),
        )
        responder.join(5_000)
        val json = JSONObject(result.content)
        assertTrue(json.getBoolean("ok"))
        assertEquals("下午", json.getString("answer"))
        val payload = UserInteractionPayload.decode(result.command)
        assertEquals(UserInteractionPayload.STATUS_ANSWERED, payload?.status)
        assertEquals("下午", payload?.answer)
    }

    @Test
    fun invalidArgumentsFailWithoutRegistering() {
        val executor = AskUserToolExecutor(AgentRunController(), unattended = false)
        val result = executor.execute(call("ask_user", """{"options":["a"]}""", id = "call_test_3"))
        val json = JSONObject(result.content)
        assertFalse(json.getBoolean("ok"))
        assertEquals("INVALID_ARGUMENTS", json.getString("code"))
        assertFalse(UserInteractionRegistry.isPending("call_test_3"))
    }
}
