package one.coing.app.agent.model.catalog

import org.json.JSONArray
import org.json.JSONObject

/**
 * `send_message` 工具 Schema：把一段文本作为一条独立的助手消息立即发送到当前对话。
 *
 * 与 `generate_image`、`send_media` 一样不在 [AgentToolCatalog] 主目录内，
 * 由 `AgentRuntimeRunExecutor.buildRunTools` 单独追加。
 */
internal object AgentSendMessageToolCatalog {
    const val TOOL_NAME = "send_message"

    val names: Set<String> = setOf(TOOL_NAME)

    fun appendTo(target: JSONArray) {
        val properties = JSONObject()
            .put(
                "text",
                JSONObject()
                    .put("type", "string")
                    .put(
                        "description",
                        "要作为一条独立消息发送的完整文本，一次调用只发一条。",
                    ),
            )
        target.put(
            AgentToolSchema.function(
                name = TOOL_NAME,
                description = "把一段文本作为一条独立的助手消息立即发送到当前对话并展示给用户。需要分多条消息发送内容时逐条调用：每次调用产生一条独立消息，按调用顺序展示，可与普通回复、send_media 发送的图片交错排列。调用后不要在后续回复中重复这段文本；全部发完后最终答复只做简短收尾或直接结束。",
                parameters = JSONObject()
                    .put("type", "object")
                    .put("properties", properties)
                    .put("required", JSONArray(listOf("text"))),
            ),
        )
    }
}
