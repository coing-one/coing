package one.coing.app.agent.model.catalog

import org.json.JSONArray
import org.json.JSONObject

/**
 * `ask_user` / `request_approval` 工具 Schema：在会话流里落交互卡片向用户提问或请求审批。
 *
 * 与 `send_message` 一样不在 [AgentToolCatalog] 主目录内，
 * 由 `AgentRuntimeRunExecutor.buildRunTools` 单独追加。
 */
internal object AgentAskUserToolCatalog {
    const val ASK_TOOL_NAME = "ask_user"
    const val APPROVAL_TOOL_NAME = "request_approval"

    val names: Set<String> = setOf(ASK_TOOL_NAME, APPROVAL_TOOL_NAME)

    fun appendTo(target: JSONArray) {
        val askProperties = JSONObject()
            .put(
                "question",
                JSONObject()
                    .put("type", "string")
                    .put("description", "要向用户提出的问题，完整一句话。"),
            )
            .put(
                "options",
                JSONObject()
                    .put("type", "array")
                    .put("items", JSONObject().put("type", "string"))
                    .put("description", "可选的候选答案（最多 6 个）；给出选项时用户点选即可答复。没有明确候选时省略。"),
            )
            .put(
                "allow_text",
                JSONObject()
                    .put("type", "boolean")
                    .put("description", "是否允许用户输入文本答复，默认 true；选项已完备且不接受其它答案时设为 false。"),
            )
        target.put(
            AgentToolSchema.function(
                name = ASK_TOOL_NAME,
                description = "在当前对话里向用户弹出一张提问卡并等待答复：当继续执行所必需的信息只有用户能提供（多选一、确认口径、补充信息）时调用。用户点选选项或输入文本后，答复会作为工具结果返回；用户超时未答复时会返回未答复结果，此时不要替用户猜测。不要用它问能自行查到的问题。",
                parameters = JSONObject()
                    .put("type", "object")
                    .put("properties", askProperties)
                    .put("required", JSONArray(listOf("question"))),
            ),
        )
        val approvalProperties = JSONObject()
            .put(
                "summary",
                JSONObject()
                    .put("type", "string")
                    .put("description", "要请用户审批的操作，一句话说清做什么。"),
            )
            .put(
                "details",
                JSONObject()
                    .put("type", "string")
                    .put("description", "可选补充说明：影响范围、不可逆点等，供用户判断。"),
            )
        target.put(
            AgentToolSchema.function(
                name = APPROVAL_TOOL_NAME,
                description = "在当前对话里向用户弹出一张审批卡并等待批准或拒绝：执行敏感、不可逆或影响范围大的操作前调用。用户批准后才可继续执行该操作；被拒绝、超时未答复或无人值守运行时都按未批准处理，不要执行。",
                parameters = JSONObject()
                    .put("type", "object")
                    .put("properties", approvalProperties)
                    .put("required", JSONArray(listOf("summary"))),
            ),
        )
    }
}
