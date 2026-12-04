package one.coing.app.agent.message

import one.coing.app.agent.model.provider.AgentModelClient
import org.json.JSONObject

/**
 * `send_message` 执行器（展示类工具）：本身不做 I/O，只把待发送文本经
 * `ToolResult.command` 交给 UI 落条为一条独立的助手消息。
 * 给模型的结果只有极短确认，不回显正文，避免模型在后续回复中重复发送。
 */
internal class SendMessageToolExecutor {
    fun execute(call: AgentModelClient.ToolCall): AgentModelClient.ToolResult {
        val args = runCatching { JSONObject(call.argumentsJson) }.getOrElse {
            return failure("INVALID_ARGUMENTS", "send_message 工具参数不是合法的 JSON")
        }
        val text = args.optString("text")
        if (text.isBlank()) {
            return failure("EMPTY_TEXT", "send_message 的 text 不能为空")
        }
        val payload = SendMessagePayload(text = text)
        val content = JSONObject()
            .put("ok", true)
            .put("note", "该内容已作为一条独立消息发送给用户，不要在后续回复中重复它。")
            .toString()
        return AgentModelClient.ToolResult(content = content, command = payload.encode())
    }

    private fun failure(code: String, message: String): AgentModelClient.ToolResult =
        AgentModelClient.ToolResult(
            JSONObject()
                .put("ok", false)
                .put("code", code)
                .put("message", message)
                .toString(),
        )
}
