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
                        "要发送的媒体文件位置：本地绝对路径、file:// URI 或 content:// URI。支持图片与视频文件。文件不在 App 可读范围时，先用终端把它复制到 coing 媒体收件目录（App 专属目录 media_inbox，通常为 /storage/emulated/0/Android/data/one.coing.app/files/media_inbox/，确切路径以 send_media 错误消息为准）再对新路径发送；收件目录 App 无需任何权限即可读。",
                    ),
            )
        target.put(
            AgentToolSchema.function(
                name = TOOL_NAME,
                description = "把设备上已有的一个图片或视频文件作为一条独立的媒体消息直接发送到当前对话，媒体会以独立气泡出现在消息流中，而不是普通文字回复的一部分。适合发送截图、已下载或已生成的文件图片与视频；需要生成新图片时用 generate_image。视频仅供用户观看，你无法查看视频内容。发送后只需用极短文字确认，不要在正文中复述或伪造媒体链接。",
                parameters = JSONObject()
                    .put("type", "object")
                    .put("properties", properties)
                    .put("required", JSONArray(listOf("path"))),
            ),
        )
    }
}
