package one.coing.app.agent.message

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * `send_message` 工具结果经 `ToolResult.command` 通道传给 UI 的展示负载。
 * UI 侧据此把工具活动条目原位转换为一条普通的助手文本消息（AgentMessageUi），
 * 持久化走既有的 assistant 实体路径，不新增存储格式。
 */
@Immutable
@Serializable
internal data class SendMessagePayload(
    val version: Int = VERSION,
    val text: String = "",
) {
    fun encode(): String = json.encodeToString(this)

    companion object {
        const val VERSION = 1

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun decode(raw: String?): SendMessagePayload? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            if (!trimmed.startsWith("{")) return null
            return runCatching {
                json.decodeFromString<SendMessagePayload>(trimmed)
            }.getOrNull()?.takeIf { it.text.isNotBlank() }
        }
    }
}
