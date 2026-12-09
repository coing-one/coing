package one.coing.app.agent.interaction

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject

/**
 * `ask_user` / `request_approval` 工具与 UI 之间的结构化负载：
 * 经 `AgentEvent.ToolStarted.command`（开始时，status=pending）与
 * `ToolResult.command` / `ToolFinished.command`（结束时，带最终 status 与 answer）
 * 两次传递。UI 侧据此把工具活动条目转换为独立的交互卡片消息并持久化
 * （conversation_messages 的 content 列存本负载 JSON）。
 */
@Immutable
@Serializable
internal data class UserInteractionPayload(
    val version: Int = VERSION,
    /** 工具调用 id，同时是注册表与卡片应答的键。 */
    val requestId: String = "",
    /** [KIND_QUESTION] 或 [KIND_APPROVAL]。 */
    val kind: String = KIND_QUESTION,
    /** 提问正文或审批事项摘要。 */
    val prompt: String = "",
    /** 审批事项的补充说明（提问卡不用）。 */
    val details: String = "",
    /** 可选项（提问卡）；审批卡为空，按钮固定为批准/拒绝。 */
    val options: List<String> = emptyList(),
    /** 是否允许文本回复（提问卡默认允许；审批卡不允许）。 */
    val allowText: Boolean = true,
    /** [STATUS_PENDING] / [STATUS_ANSWERED] / [STATUS_UNANSWERED]。 */
    val status: String = STATUS_PENDING,
    /** 用户的答复（选项文本、自由文本，或审批的 approved/rejected 标记值）。 */
    val answer: String = "",
) {
    fun encode(): String = json.encodeToString(this)

    companion object {
        const val VERSION = 1
        const val KIND_QUESTION = "question"
        const val KIND_APPROVAL = "approval"
        const val STATUS_PENDING = "pending"
        const val STATUS_ANSWERED = "answered"
        const val STATUS_UNANSWERED = "unanswered"
        const val ANSWER_APPROVED = "approved"
        const val ANSWER_REJECTED = "rejected"
        const val MAX_OPTIONS = 6

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun decode(raw: String?): UserInteractionPayload? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            if (!trimmed.startsWith("{")) return null
            return runCatching {
                json.decodeFromString<UserInteractionPayload>(trimmed)
            }.getOrNull()?.takeIf {
                it.prompt.isNotBlank() && (it.kind == KIND_QUESTION || it.kind == KIND_APPROVAL)
            }
        }

        /**
         * 从工具参数构建 pending 负载，供 TraceFormatter.displayCommand 在
         * ToolStarted 时生成 UI 载荷（requestId 由投影层用 toolCallId 回填）。
         */
        fun initialFromArguments(toolName: String, argumentsJson: String): UserInteractionPayload? =
            runCatching {
                val args = JSONObject(argumentsJson)
                when (toolName) {
                    "ask_user" -> {
                        val prompt = args.optString("question").trim()
                        if (prompt.isBlank()) return null
                        val rawOptions = args.optJSONArray("options")
                        val options = buildList {
                            if (rawOptions != null) {
                                for (index in 0 until rawOptions.length()) {
                                    val value = rawOptions.optString(index).trim()
                                    if (value.isNotBlank()) add(value)
                                }
                            }
                        }.distinct().take(MAX_OPTIONS)
                        UserInteractionPayload(
                            kind = KIND_QUESTION,
                            prompt = prompt,
                            options = options,
                            allowText = if (args.has("allow_text")) {
                                args.optBoolean("allow_text", true)
                            } else {
                                true
                            },
                        )
                    }
                    "request_approval" -> {
                        val prompt = args.optString("summary").trim()
                        if (prompt.isBlank()) return null
                        UserInteractionPayload(
                            kind = KIND_APPROVAL,
                            prompt = prompt,
                            details = args.optString("details").trim(),
                            options = emptyList(),
                            allowText = false,
                        )
                    }
                    else -> null
                }
            }.getOrNull()

        /** 模型侧结果 JSON 里 answer 数组的还原（仅测试与日志用）。 */
        fun optionsToJsonArray(options: List<String>): JSONArray =
            JSONArray(options)
    }
}
