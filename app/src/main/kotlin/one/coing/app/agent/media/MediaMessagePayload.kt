package one.coing.app.agent.media

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * `send_media` 工具结果经 `ToolResult.command` / `AgentEvent.ToolFinished.command` 通道
 * 传给 UI 的展示负载：只保存媒体文件的引用与元信息，媒体本体不进模型历史。
 * UI 侧据此把工具活动条目转换为独立的 [one.coing.app.ui.model.MediaMessageUi]，
 * 持久化时负载 JSON 直接存入 conversation_messages 的 content 列。
 */
@Immutable
@Serializable
internal data class MediaMessagePayload(
    val version: Int = VERSION,
    /** "image" 或 "video"（视频自阶段 5 起支持）。 */
    val kind: String = KIND_IMAGE,
    val filePath: String = "",
    val mimeType: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val byteSize: Long = 0L,
    /** 视频封面帧图片路径（落盘时生成）；图片消息为空。 */
    val coverPath: String = "",
    /** 视频时长（毫秒）；图片消息为 0。 */
    val durationMs: Long = 0L,
) {
    fun encode(): String = json.encodeToString(this)

    companion object {
        const val VERSION = 1
        const val KIND_IMAGE = "image"
        const val KIND_VIDEO = "video"

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun decode(raw: String?): MediaMessagePayload? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            if (!trimmed.startsWith("{")) return null
            return runCatching {
                json.decodeFromString<MediaMessagePayload>(trimmed)
            }.getOrNull()?.takeIf { it.filePath.isNotBlank() }
        }
    }
}
