package one.coing.app.ui.navigation

import kotlinx.serialization.Serializable
import one.coing.app.agent.browser.BrowserSessionRegistry
import top.yukonga.miuix.kmp.nav.core.NavKey

@Serializable
sealed interface AppRoute : NavKey {
    /** 会话栏根页（冷启动默认页）。 */
    @Serializable
    data object Conversations : AppRoute

    @Serializable
    data object Home : AppRoute

    /** 空间栏根页与空间打开页。 */
    @Serializable
    data object Spaces : AppRoute

    @Serializable
    data class SpaceViewer(val spaceId: String) : AppRoute

    /** 「我」栏根页。 */
    @Serializable
    data object Me : AppRoute

    /** 「我」页分组二级菜单：group 见 SettingsGroupId.wireValue。 */
    @Serializable
    data class SettingsGroup(val group: String) : AppRoute

    /** 默认助理与唤起子页（电源键/手势等）。 */
    @Serializable
    data object DefaultAssistantSettings : AppRoute

    @Serializable
    data class Browser(val sessionKey: String = BrowserSessionRegistry.MANUAL_SESSION_KEY) : AppRoute

    @Serializable
    data object Terminal : AppRoute

    @Serializable
    data object Tools : AppRoute

    @Serializable
    data object WebToolsSettings : AppRoute

    @Serializable
    data object ImageGenSettings : AppRoute

    @Serializable
    data object ImageGenGallery : AppRoute

    @Serializable
    data object Skills : AppRoute

    @Serializable
    data object ScheduledTasks : AppRoute

    @Serializable
    data class ScheduledTaskDetail(val taskId: String) : AppRoute

    @Serializable
    data class ScheduledTaskEditor(
        val taskId: String? = null,
        val presetId: String? = null,
    ) : AppRoute

    @Serializable
    data object Subagents : AppRoute

    @Serializable
    data object RemoteAgents : AppRoute

    @Serializable
    data object ConversationTitleSettings : AppRoute

    @Serializable
    data object AssistantOverlaySettings : AppRoute

    @Serializable
    data object Characters : AppRoute

    @Serializable
    data class CharacterDetail(val characterId: String) : AppRoute

    @Serializable
    data class CharacterEditor(
        val characterId: String? = null,
        /** 从聊天页长按头像进入时保存后直接回聊天，不替换到角色详情。 */
        val returnToChat: Boolean = false,
    ) : AppRoute

    @Serializable
    data object CharacterPersona : AppRoute

    @Serializable
    data class CharacterMemory(val characterId: String) : AppRoute

    @Serializable
    data object Permissions : AppRoute

    @Serializable
    data object SystemEnhance : AppRoute

    @Serializable
    data object Settings : AppRoute

    @Serializable
    data object AppearanceSettings : AppRoute

    @Serializable
    data object SpeechSettings : AppRoute

    @Serializable
    data object SpeechRecognition : AppRoute

    @Serializable
    data object SpeechSynthesis : AppRoute

    @Serializable
    data object SpeechOss : AppRoute

    @Serializable
    data object DataBackup : AppRoute

    @Serializable
    data object Memory : AppRoute

    @Serializable
    data object LinuxEnvironment : AppRoute

    @Serializable
    data object SharedFolders : AppRoute

    @Serializable
    data object Workspace : AppRoute

    @Serializable
    data class LinuxFiles(val distribution: String) : AppRoute

    @Serializable
    data object ModelProviders : AppRoute

    @Serializable
    data object CommunityCatalog : AppRoute

    @Serializable
    data class CommunityCatalogProvider(val catalogId: String) : AppRoute

    @Serializable
    data object McpServers : AppRoute

    @Serializable
    data class McpServerDetail(val serverId: String) : AppRoute

    @Serializable
    data object McpServerHost : AppRoute

    @Serializable
    data object McpServerCalls : AppRoute

    @Serializable
    data class ModelProviderDetail(val providerId: String) : AppRoute

    @Serializable
    data class ModelProviderNew(val providerType: NewProviderType = NewProviderType.Custom) : AppRoute

    @Serializable
    data class SpeechProviderEdit(val providerId: String? = null) : AppRoute

    @Serializable
    data class VideoProviderEdit(val providerId: String? = null) : AppRoute

    @Serializable
    data class ModelEditor(val providerId: String, val modelId: String? = null) : AppRoute
}

@Serializable
enum class NewProviderType { Custom, OpenAiCompatible, Anthropic, Gemini }
