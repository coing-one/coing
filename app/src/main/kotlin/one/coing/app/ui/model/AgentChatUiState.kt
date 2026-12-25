package one.coing.app.ui.model

import androidx.compose.runtime.Immutable
import one.coing.app.agent.model.AgentFileReference
import one.coing.app.agent.model.provider.AgentModelClient
import one.coing.app.agent.roleplay.RoleplayBinding
import one.coing.app.agent.roleplay.RoleplayMessageState
import one.coing.app.agent.roleplay.wechatUiEnabledInSnapshot
import one.coing.app.data.model.ReasoningEffort
import one.coing.app.ui.components.RoleplayChatUi

@Immutable
internal data class AgentChatUiState(
    val messages: List<AgentChatMessageUi>,
    val history: List<AgentModelClient.ConversationMessage> = emptyList(),
    // 完整脱敏历史独立于模型投影；摘要替换 history 时不覆盖 journal。
    val journal: List<AgentModelClient.ConversationMessage> = emptyList(),
    val input: String,
    val isStreaming: Boolean,
    val isCompacting: Boolean = false,
    val thinkingEnabled: Boolean,
    val reasoningEffort: ReasoningEffort = ReasoningEffort.fromLegacy(thinkingEnabled),
    val availableReasoningEfforts: List<ReasoningEffort> = emptyList(),
    val pendingImages: List<PendingImageUi> = emptyList(),
    val pendingFileReferences: List<PendingFileReferenceUi> = emptyList(),
    val queuedMessages: List<QueuedMessageUi> = emptyList(),
    val inputSyncVersion: Int = 0,
    val focusInputOnSync: Boolean = true,
    val appliedRuntimeRunIds: List<String> = emptyList(),
    val messageEdit: MessageEditUiState? = null,
    val roleplay: RoleplayBinding? = null,
    val roleplayMessages: RoleplayMessageState = RoleplayMessageState(),
    /** 窗口外但参与正文修订的同批消息原文；仅按需加载，不写入会话元数据。 */
    val roleplayOriginalContents: Map<String, String> = emptyMap(),
    /** 会话最近一次发送使用的本地 Model.id；null 表示尚未绑定，跟随默认模型。 */
    val modelId: String? = null,
    /** 未打开的会话仅保留侧栏预览，不能把占位状态写回消息和上下文。 */
    val isConversationLoaded: Boolean = true,
    /** 当前展示窗口首条消息的持久化 sort_index，保存只更新这一位置之后的后缀。 */
    val messageStartIndex: Int = 0,
    val hasEarlierMessages: Boolean = false,
    /** 当前窗口之前（sort_index < messageStartIndex）已持久化消息的全量统计前缀。 */
    val earlierStatsPrefix: SessionStatsPrefixState = SessionStatsPrefixState.Empty,
    /** 活跃 run 当前段尚未落盘到消息气泡的在途累计统计。 */
    val liveTurnUsage: LiveTurnUsageUi? = null,
    val conversationCharacterId: String? = null,
    val conversationCharacterName: String? = null,
    val conversationCharacterAvatarPath: String? = null,
    /** 会话创建时间；微信时间戳在首条消息无记录时间时兜底，0 表示未知。 */
    val conversationCreatedAtMillis: Long = 0L,
) {
    val canCompactContext: Boolean get() = !isStreaming && messageEdit == null && history.any {
        !it.contextSummary && (it.role == "assistant" || it.role == "tool")
    }
}

@Immutable
sealed interface AgentChatMessageUi {
    val id: String

    /** 消息产生时刻（epoch 毫秒）；0 表示旧数据未记录，微信时间戳不编造、不显示。 */
    val createdAtMillis: Long get() = 0L
}

@Immutable
data class UserMessageUi(
    override val id: String,
    val content: String,
    val images: List<String> = emptyList(),
    val isEdited: Boolean = false,
    override val createdAtMillis: Long = 0L,
    /**
     * 提问卡答复的展示消息：只进界面与持久化，答复已随工具结果回给模型，
     * 历史重建/上下文组装不得再计入一条 user 消息。
     */
    val displayOnly: Boolean = false,
) : AgentChatMessageUi

@Immutable
data class MessageSourceUi(
    val url: String,
    val title: String = "",
)

@Immutable
data class AgentMessageUi(
    override val id: String,
    val content: String,
    val isStreaming: Boolean = false,
    val renderMarkdown: Boolean = true,
    val usage: TokenUsageUi? = null,
    val characterEditable: Boolean = false,
    val candidateCount: Int = 1,
    val selectedCandidate: Int = 0,
    val sources: List<MessageSourceUi> = emptyList(),
    override val createdAtMillis: Long = 0L,
) : AgentChatMessageUi

enum class SystemNoticeCode(val wireValue: String) {
    Stopped("stopped"),
    EmptyResult("empty_result"),
    RuntimeFailed("runtime_failed"),
    ModelRetry("model_retry"),
    ContextCompaction("context_compaction"),
    Interrupted("interrupted");

    companion object {
        fun fromWireValue(value: String): SystemNoticeCode? = entries.firstOrNull {
            it.wireValue == value
        }
    }
}

/** 上下文压缩的持久化终态；与运行期 [SystemNoticeMessageUi.running] 正交。 */
enum class CompactionOutcome(val wireValue: String) {
    Succeeded("succeeded"),
    Failed("failed");

    companion object {
        fun fromWireValue(value: String?): CompactionOutcome? = entries.firstOrNull {
            it.wireValue == value
        }
    }
}

/** coing 自己生成的消息只保存稳定状态码，展示时再按当前语言解析。 */
@Immutable
data class SystemNoticeMessageUi(
    override val id: String,
    val code: SystemNoticeCode,
    val detail: String? = null,
    val contextTokens: Int? = null,
    /** 仅运行期存在的进行中标记，不随消息持久化；恢复的历史通知始终视为已结束。 */
    val running: Boolean = false,
    val usage: TokenUsageUi? = null,
    val archiveId: String = "",
    val tokensBefore: Int? = null,
    val summaryText: String? = null,
    val coveredUserTurns: Int? = null,
    override val createdAtMillis: Long = 0L,
    val compactionOutcome: CompactionOutcome? = null,
) : AgentChatMessageUi

@Immutable
data class TokenUsageUi(
    val contextTokens: Int? = null,
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val reasoningTokens: Int? = null,
    val cachedTokens: Int? = null,
    val cacheWriteTokens: Int? = null,
    val requestKind: String? = null,
    val stepCount: Int? = null,
    val llmMs: Long? = null,
    val toolMs: Long? = null,
    val ttftMs: Long? = null,
    val ttftSteps: Int? = null,
    val decodeMs: Long? = null,
    val decodeTokens: Int? = null,
) {
    val isEmpty: Boolean
        get() = contextTokens == null &&
            inputTokens == null &&
            outputTokens == null &&
            reasoningTokens == null &&
            cachedTokens == null &&
            cacheWriteTokens == null &&
            stepCount == null &&
            llmMs == null &&
            toolMs == null &&
            ttftMs == null &&
            ttftSteps == null &&
            decodeMs == null &&
            decodeTokens == null

    val hasPerformanceStats: Boolean
        get() = (llmMs != null && llmMs > 0L) ||
            (toolMs != null && toolMs > 0L) ||
            (ttftMs != null && (ttftSteps ?: 1) > 0) ||
            (decodeMs != null && decodeMs > 0L && (decodeTokens ?: outputTokens ?: 0) > 0)
}

@Immutable
data class ThinkingMessageUi(
    override val id: String,
    val content: String,
    val isStreaming: Boolean,
    val elapsedSeconds: Int? = null,
    val collapsed: Boolean = false,
    override val createdAtMillis: Long = 0L,
) : AgentChatMessageUi {
    /** 仅在流式进行中或存在非空白内容时视为可见思考，统一过滤空壳历史记录。 */
    val isVisible: Boolean
        get() = isStreaming || content.isNotBlank()
}

/**
 * 首页的 Run trace 入口卡片：展示 Agent 当前可调用的能力分组。
 */
@Immutable
data class RunTraceMessageUi(
    override val id: String,
    val capabilities: List<CapabilityUi>,
) : AgentChatMessageUi

@Immutable
data class CapabilityUi(
    val title: String,
    val items: List<String>,
)

/**
 * 工具调用摘要：出现在消息流中，显示当前/最近一步调用了哪些工具。
 */
@Immutable
data class ToolSummaryMessageUi(
    override val id: String,
    val tools: List<String>,
    override val createdAtMillis: Long = 0L,
) : AgentChatMessageUi

@Immutable
data class ToolActivityMessageUi(
    override val id: String,
    val toolName: String,
    val status: ToolActivityStatusUi,
    val argumentsSummary: String,
    val command: String? = null,
    val resultSummary: String? = null,
    val imageCount: Int = 0,
    override val createdAtMillis: Long = 0L,
) : AgentChatMessageUi

enum class ToolActivityStatusUi {
    Running,
    Success,
    Failed,
    Unknown,
}

enum class MediaKind {
    Image,
    Video,
    Audio,
}

/**
 * 独立媒体消息：由 `send_media` 工具落条，只保存 App 私有目录中的文件引用与元信息，
 * 媒体本体不进模型历史。视频类型自阶段 5 起产生。
 */
@Immutable
data class MediaMessageUi(
    override val id: String,
    val kind: MediaKind,
    val filePath: String,
    val mimeType: String = "",
    val width: Int = 0,
    val height: Int = 0,
    /** 视频封面帧图片路径；图片消息为空。 */
    val coverPath: String = "",
    /** 视频时长（毫秒）；图片消息为 0。 */
    val durationMs: Long = 0L,
    /** 语音条关联的助手文字消息 ID、转写、供应商与音色。 */
    val assistantMessageId: String = "",
    val transcript: String = "",
    val provider: String = "",
    val voiceId: String = "",
    val excerpt: Boolean = false,
    val status: String = "ready",
    val error: String = "",
    override val createdAtMillis: Long = 0L,
) : AgentChatMessageUi

enum class InteractionKind {
    Question,
    Approval,
}

enum class InteractionStatus {
    Pending,
    Answered,
    Unanswered,
}

/**
 * 会话内交互卡片：由 `ask_user` / `request_approval` 工具落条，
 * 用户在卡片上点选或输入后答复回给模型继续运行；只保存问答的结构化记录，
 * 答复文本同时进入模型侧工具结果。
 */
@Immutable
data class InteractionMessageUi(
    override val id: String,
    val requestId: String,
    val kind: InteractionKind,
    val prompt: String,
    val details: String = "",
    val options: List<String> = emptyList(),
    val allowText: Boolean = true,
    val status: InteractionStatus = InteractionStatus.Pending,
    val answer: String = "",
    override val createdAtMillis: Long = 0L,
) : AgentChatMessageUi

/**
 * 建议语 chip 行。
 */
@Immutable
data class SuggestionChipsMessageUi(
    override val id: String,
    val prompts: List<String>,
) : AgentChatMessageUi

@Immutable
data class PendingImageUi(
    val id: String,
    val uri: String,
    val dataUrl: String,
    val mimeType: String,
)

@Immutable
data class PendingFileReferenceUi(
    val id: String,
    val reference: AgentFileReference,
)

@Immutable
internal data class QueuedMessageUi(
    val id: String,
    val content: String,
    val pendingImages: List<PendingImageUi> = emptyList(),
    val pendingFileReferences: List<PendingFileReferenceUi> = emptyList(),
    val immediateInterrupt: Boolean = false,
    /** 斜杠技能直调的本轮强制技能 id；出队分发时随运行带下去，steer 插话不带。 */
    val forcedSkillId: String? = null,
)

@Immutable
data class MessageEditUiState(
    val targetMessageId: String,
    val previousInput: String,
    val previousImages: List<PendingImageUi>,
    val previousFileReferences: List<PendingFileReferenceUi>,
    val hasLaterTurns: Boolean,
    val preserveFollowingMessages: Boolean = false,
)

/** 角色对话在界面上的身份投影；普通对话返回 null。 */
internal fun AgentChatHomeUiState.roleplayChatUi(): RoleplayChatUi? = roleplay?.let {
    RoleplayChatUi(
        characterName = it.characterName,
        avatarPath = it.avatarPath,
        userName = it.userName,
        characterId = it.characterId,
        wechatUiEnabled = it.wechatUiEnabledInSnapshot(),
        userAvatarPath = it.userAvatarPath,
    )
}
