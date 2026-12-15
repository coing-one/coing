package one.coing.app.ui.state

import one.coing.app.agent.interaction.UserInteractionPayload
import one.coing.app.agent.runtime.ipc.AgentEvent
import one.coing.app.ui.model.AgentChatMessageUi
import one.coing.app.ui.model.InteractionKind
import one.coing.app.ui.model.InteractionMessageUi
import one.coing.app.ui.model.InteractionStatus
import one.coing.app.ui.model.UserMessageUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentRunMessageProjectorInteractionTest {

    private fun startAsk(
        projector: AgentRunMessageProjector,
        runId: String = "run-ask",
    ): List<AgentChatMessageUi> {
        var messages: List<AgentChatMessageUi> = listOf(
            UserMessageUi(id = "user-$runId", content = "帮我订机票"),
        )
        val pending = UserInteractionPayload.initialFromArguments(
            "ask_user",
            """{"question":"选哪个航班？","options":["上午","下午"],"allow_text":false}""",
        )!!
        messages = projector.startTool(
            runId,
            AgentEvent.ToolStarted(
                round = 1,
                toolCallId = "call_ask_1",
                name = "ask_user",
                argsPreview = "向用户提问",
                command = pending.encode(),
            ),
            messages,
        )
        return messages
    }

    @Test
    fun askUserStartCreatesPendingInteractionCard() {
        val projector = AgentRunMessageProjector(nowElapsedRealtime = { 1_000L })
        val messages = startAsk(projector)
        assertEquals(2, messages.size)
        val card = messages[1] as InteractionMessageUi
        assertEquals(InteractionKind.Question, card.kind)
        assertEquals("选哪个航班？", card.prompt)
        assertEquals(listOf("上午", "下午"), card.options)
        assertEquals(false, card.allowText)
        assertEquals(InteractionStatus.Pending, card.status)
        assertEquals("call_ask_1", card.requestId)
    }

    @Test
    fun askUserAnsweredFinishUpdatesCardInPlace() {
        val projector = AgentRunMessageProjector(nowElapsedRealtime = { 1_000L })
        var messages = startAsk(projector)
        val answered = UserInteractionPayload(
            requestId = "call_ask_1",
            kind = UserInteractionPayload.KIND_QUESTION,
            prompt = "选哪个航班？",
            options = listOf("上午", "下午"),
            allowText = false,
            status = UserInteractionPayload.STATUS_ANSWERED,
            answer = "下午",
        )
        messages = projector.finishTool(
            "run-ask",
            AgentEvent.ToolFinished(
                round = 1,
                toolCallId = "call_ask_1",
                name = "ask_user",
                resultSummary = "ok=true",
                imageCount = 0,
                imageBytes = 0,
                success = true,
                command = answered.encode(),
            ),
            messages,
        )
        assertEquals(3, messages.size)
        val card = messages[1] as InteractionMessageUi
        assertEquals(InteractionStatus.Answered, card.status)
        assertEquals("下午", card.answer)
        // 答复紧随卡片落一条展示用用户消息，不重复喂模型。
        val bubble = messages[2] as UserMessageUi
        assertEquals("下午", bubble.content)
        assertTrue(bubble.displayOnly)
        assertTrue(bubble.createdAtMillis > 0L)
        // 重复 finish 不产生第二条答复消息。
        val again = projector.finishTool(
            "run-ask",
            AgentEvent.ToolFinished(
                round = 1,
                toolCallId = "call_ask_1",
                name = "ask_user",
                resultSummary = "ok=true",
                imageCount = 0,
                imageBytes = 0,
                success = true,
                command = answered.encode(),
            ),
            messages,
        )
        assertEquals(3, again.size)
    }

    @Test
    fun askUserUnansweredFinishMarksCardUnanswered() {
        val projector = AgentRunMessageProjector(nowElapsedRealtime = { 1_000L })
        var messages = startAsk(projector)
        val unanswered = UserInteractionPayload(
            requestId = "call_ask_1",
            kind = UserInteractionPayload.KIND_QUESTION,
            prompt = "选哪个航班？",
            status = UserInteractionPayload.STATUS_UNANSWERED,
        )
        messages = projector.finishTool(
            "run-ask",
            AgentEvent.ToolFinished(
                round = 1,
                toolCallId = "call_ask_1",
                name = "ask_user",
                resultSummary = "ok=false, code=UNANSWERED",
                imageCount = 0,
                imageBytes = 0,
                success = false,
                command = unanswered.encode(),
            ),
            messages,
        )
        val card = messages[1] as InteractionMessageUi
        assertEquals(InteractionStatus.Unanswered, card.status)
        // 未答复不产生用户消息。
        assertEquals(2, messages.size)
    }

    @Test
    fun runFailureFinalizesPendingCardAsUnanswered() {
        val projector = AgentRunMessageProjector(nowElapsedRealtime = { 1_000L })
        val messages = startAsk(projector)
        val failed = projector.failRunningTools("运行失败", messages)
        val card = failed[1] as InteractionMessageUi
        assertEquals(InteractionStatus.Unanswered, card.status)
        assertTrue(failed.none { it is InteractionMessageUi && it.status == InteractionStatus.Pending })
    }

    @Test
    fun approvalArgumentsBuildApprovalPayload() {
        val payload = UserInteractionPayload.initialFromArguments(
            "request_approval",
            """{"summary":"删除下载目录中的 3 个文件","details":"不可恢复"}""",
        )!!
        assertEquals(UserInteractionPayload.KIND_APPROVAL, payload.kind)
        assertEquals("删除下载目录中的 3 个文件", payload.prompt)
        assertEquals("不可恢复", payload.details)
        assertEquals(false, payload.allowText)
        assertTrue(payload.options.isEmpty())
        // 编解码往返保持一致
        val decoded = UserInteractionPayload.decode(payload.encode())
        assertEquals(payload, decoded)
    }
}
