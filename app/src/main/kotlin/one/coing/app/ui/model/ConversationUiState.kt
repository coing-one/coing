package one.coing.app.ui.model

import androidx.compose.runtime.Immutable

@Immutable
data class ConversationPaneUiState(
    val conversations: List<ConversationSummaryUi>,
    val selectedConversationId: String?,
    val searchQuery: String,
    val projects: List<ProjectSummaryUi> = emptyList(),
    val activeProjectId: String? = null,
)

@Immutable
data class ProjectSummaryUi(
    val id: String,
    val name: String,
    val workingDirLabel: String? = null,
    val hasInstructions: Boolean = false,
    val conversationCount: Int = 0,
)

@Immutable
data class ConversationSummaryUi(
    val id: String,
    val title: String,
    val preview: String,
    val timeLabel: String,
    val updatedAtMillis: Long = 0L,
    val mode: ConversationModeUi,
    val isPinned: Boolean = false,
    val isActiveRun: Boolean = false,
    val runStatus: String? = null,
    val characterName: String? = null,
    val characterAvatarPath: String? = null,
    /** 非角色会话默认头像用的模型品牌标识：Model.modelId 与服务商 sourceType，null 时走兜底图标。 */
    val modelBrandModelId: String? = null,
    val modelBrandSourceType: String? = null,
    val projectId: String? = null,
    val projectName: String? = null,
    val isMuted: Boolean = false,
    val unreadCount: Int = 0,
)

@Immutable
enum class ConversationModeUi {
    Chat,
    PhoneAgent,
    Terminal,
    Automation,
}
