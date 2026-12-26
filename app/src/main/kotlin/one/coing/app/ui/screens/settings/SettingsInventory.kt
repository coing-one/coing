package one.coing.app.ui.screens.settings

import androidx.annotation.StringRes
import one.coing.app.R

/** 「我」页五个二级分组。 */
internal enum class SettingsGroupId(
    val wireValue: String,
    @StringRes val titleRes: Int,
) {
    ConversationAppearance("conversation", R.string.wechat_me_group_conversation),
    CapabilitiesTools("capabilities", R.string.wechat_me_group_capabilities),
    SystemPermissions("system", R.string.wechat_me_group_system),
    Data("data", R.string.wechat_me_group_data),
    About("about", R.string.wechat_me_group_about),
    ;

    companion object {
        fun fromWire(value: String?): SettingsGroupId? =
            entries.firstOrNull { it.wireValue == value }
    }
}

/**
 * 旧设置页与相关二级页的全部条目清单（用于零丢失映射与自动完整性校验）。
 * placement 描述新落点：highfreq / group:<wire> / tab:<name> / sub:<name>。
 */
internal enum class SettingsEntryId(val placement: String) {
    ModelProviders("highfreq:model_providers"),
    UsageStats("group:data"),
    NewChatDefaultModel("group:conversation"),
    NewChatDefaultEffort("group:conversation"),
    DefaultReasoningEffort("group:conversation"),
    StartupConversationMode("group:conversation"),
    AutoCompaction("group:conversation"),
    ConversationTitle("group:conversation"),
    Memory("highfreq:memory"),
    Skills("highfreq:skills"),
    McpServers("group:capabilities"),
    Subagents("group:capabilities"),
    RemoteAgents("group:capabilities"),
    Characters("tab:characters"),
    ScheduledTasks("highfreq:scheduled_tasks"),
    ToolsList("group:capabilities"),
    WebTools("group:capabilities"),
    ImageGen("group:capabilities"),
    VirtualDisplay("group:capabilities"),
    LinuxEnvironment("group:capabilities"),
    Terminal("group:capabilities"),
    Appearance("group:conversation"),
    Language("group:conversation"),
    KeepScreenOn("group:conversation"),
    DataBackup("group:data"),
    SharedFolders("group:data"),
    Workspace("group:data"),
    SystemAssistant("sub:default_assistant"),
    AssistantOverlay("group:system"),
    PowerKeyAssistant("sub:default_assistant"),
    AutoDefaultAssistant("sub:default_assistant"),
    CircleToSearchGestureBar("sub:default_assistant"),
    CircleToSearchTwoFinger("sub:default_assistant"),
    PermissionHealth("group:system"),
    AccessibilityEnhancement("group:system"),
    AccessibilityProtection("group:system"),
    SystemEnhance("group:system"),
    AboutVersion("group:about"),
    AboutUpdate("group:about"),
    AboutFeedback("group:about"),
    AboutSource("group:about"),
    SpeechSettings("group:conversation"),
    SpeechRecognition("sub:speech"),
    SpeechSynthesis("sub:speech"),
    SpeechOss("sub:speech"),
}
