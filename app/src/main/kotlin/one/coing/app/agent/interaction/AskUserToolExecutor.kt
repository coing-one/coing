package one.coing.app.agent.interaction

import one.coing.app.agent.model.provider.AgentModelClient
import one.coing.app.agent.runtime.AgentRunController
import org.json.JSONObject

/**
 * `ask_user` / `request_approval` 执行器：在会话流里落一张交互卡片（投影层在
 * ToolStarted 时凭 command 负载建卡），然后阻塞等待用户在卡片上应答，
 * 答复作为工具结果回给模型继续运行。
 *
 * 边界：等待上限 [TIMEOUT_MS]，超时或运行被取消都按「未答复」收尾，卡片落为
 * 未答复终态，不留悬空状态；无人值守运行（定时任务）不落卡等待，直接返回
 * 未答复（审批类等价于默认拒绝），避免把定时任务挂死。
 */
internal class AskUserToolExecutor(
    private val runController: AgentRunController,
    private val unattended: Boolean,
) {
    fun execute(call: AgentModelClient.ToolCall): AgentModelClient.ToolResult {
        val payload = UserInteractionPayload.initialFromArguments(call.name, call.argumentsJson)
            ?.copy(requestId = call.id)
            ?: return failure("INVALID_ARGUMENTS", "工具参数不合法：缺少问题/审批摘要")
        if (unattended) {
            return unanswered(payload, unattended = true)
        }
        val entry = UserInteractionRegistry.register(call.id)
        val answer = UserInteractionRegistry.awaitAnswer(
            requestId = call.id,
            entry = entry,
            timeoutMs = TIMEOUT_MS,
            isCancelled = { runController.isCancelled },
        )
        return if (answer != null) {
            answered(payload, answer)
        } else {
            unanswered(payload, unattended = false)
        }
    }

    private fun answered(
        payload: UserInteractionPayload,
        answer: String,
    ): AgentModelClient.ToolResult {
        val finalPayload = payload.copy(
            status = UserInteractionPayload.STATUS_ANSWERED,
            answer = answer,
        )
        val content = JSONObject().put("ok", true)
        if (payload.kind == UserInteractionPayload.KIND_APPROVAL) {
            content.put("approved", answer == UserInteractionPayload.ANSWER_APPROVED)
            content.put(
                "note",
                if (answer == UserInteractionPayload.ANSWER_APPROVED) {
                    "用户已在审批卡上批准，请继续执行。"
                } else {
                    "用户已在审批卡上拒绝，不要执行该操作，向用户说明已停手。"
                },
            )
        } else {
            content.put("answer", answer)
            content.put("note", "用户已在提问卡上答复，按答复继续。")
        }
        return AgentModelClient.ToolResult(
            content = content.toString(),
            command = finalPayload.encode(),
        )
    }

    private fun unanswered(
        payload: UserInteractionPayload,
        unattended: Boolean,
    ): AgentModelClient.ToolResult {
        val finalPayload = payload.copy(status = UserInteractionPayload.STATUS_UNANSWERED)
        val content = JSONObject()
            .put("ok", false)
            .put("code", "UNANSWERED")
            .put(
                "message",
                when {
                    unattended && payload.kind == UserInteractionPayload.KIND_APPROVAL ->
                        "无人值守运行未获审批，按默认拒绝处理，不要执行该操作。"
                    unattended ->
                        "无人值守运行没有用户可答复，本次提问未获答复。"
                    payload.kind == UserInteractionPayload.KIND_APPROVAL ->
                        "用户未在时限内答复审批卡，按未批准处理，不要执行该操作。"
                    else ->
                        "用户未在时限内答复提问卡，不要替用户猜测答案。"
                },
            )
        return AgentModelClient.ToolResult(
            content = content.toString(),
            command = finalPayload.encode(),
        )
    }

    private fun failure(code: String, message: String): AgentModelClient.ToolResult =
        AgentModelClient.ToolResult(
            JSONObject()
                .put("ok", false)
                .put("code", code)
                .put("message", message)
                .toString(),
        )

    companion object {
        /** 交互等待上限：5 分钟。超时落未答复终态，运行继续。 */
        const val TIMEOUT_MS = 5 * 60 * 1000L
    }
}
