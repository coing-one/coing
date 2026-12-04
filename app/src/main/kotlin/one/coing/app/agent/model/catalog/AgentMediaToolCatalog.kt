package one.coing.app.agent.model.catalog

import org.json.JSONArray
import org.json.JSONObject

/**
 * `send_media` 工具 Schema：把设备上已有的媒体文件作为一条独立消息发送到当前对话。
 *
 * 与 `generate_image` 一样不在 [AgentToolCatalog] 主目录内，由
 * `AgentRuntimeRunExecutor.buildRunTools` 在聊天操作下单独追加。
 */
internal object AgentMediaToolCatalog {
    const val TOOL_NAME = "send_media"

    val names: Set<String> = setOf(TOOL_NAME)

    fun appendTo(target: JSONArray) {
        val properties = JSONObject()
            .put(
                "path",
                JSONObject()
                    .put("type", "string")
                    .put(
                        "description",
                        "要发送的媒体文件位置：本地绝对路径、file:// URI 或 content:// URI。当前仅支持图片文件。",
                    ),
            )
        target.put(
            AgentToolSchema.function(
                name = TOOL_NAME,
                description = "把设备上已有的一个图片文件作为一条独立的图片消息直接发送到当前对话，图片会以独立气泡出现在消息流中，而不是普通文字回复的一部分。适合发送截图、已下载或已生成的文件图片；需要生成新图片时用 generate_image。发送后只需用极短文字确认，不要在正文中复述或伪造图片链接。",
                parameters = JSONObject()
                    .put("type", "object")
                    .put("properties", properties)
                    .put("required", JSONArray(listOf("path"))),
            ),
        )
    }
}
