package one.coing.app.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import one.coing.app.BuildConfig
import one.coing.app.R
import one.coing.app.agent.accessibility.AccessibilityProtectionClient
import one.coing.app.config.Prefs
import one.coing.app.data.model.ProviderAuthModes
import one.coing.app.data.model.ReasoningEffort
import one.coing.app.data.model.StartupConversationMode
import one.coing.app.data.model.enabledModel
import one.coing.app.data.repository.ProviderRepository
import one.coing.app.data.repository.RuntimeConfigRepository
import one.coing.app.data.update.AppLatestRelease
import one.coing.app.data.update.AppUpdateChecker
import one.coing.app.ui.components.DialogActions
import one.coing.app.ui.components.LanguagePreference
import one.coing.app.ui.components.ScaffoldPage
import one.coing.app.ui.components.UsageStatsDialog
import one.coing.app.ui.components.currentGlassOverlayBackdrop
import one.coing.app.ui.model.AgentModelPickerProjector
import one.coing.app.ui.navigation.AppRoute
import one.coing.app.ui.wechat.WeChatPageHorizontalMarginDp
import one.coing.app.ui.wechat.rememberWeChatUiPalette
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

@Composable
internal fun SettingsGroupScreen(
    groupId: String,
    onNavigate: (AppRoute) -> Unit,
    onBack: () -> Unit,
) {
    val group = SettingsGroupId.fromWire(groupId)
    val title = group?.let { stringResource(it.titleRes) } ?: stringResource(R.string.wechat_me_title)
    ScaffoldPage(title = title, onBack = onBack) {
        item(key = "group_content") {
            // 二级页卡片与一级「我」页同边距（14dp），不贴边、不太满。
            Column(modifier = Modifier.padding(horizontal = WeChatPageHorizontalMarginDp.dp)) {
            when (group) {
                SettingsGroupId.ConversationAppearance -> ConversationAppearanceGroup(onNavigate)
                SettingsGroupId.CapabilitiesTools -> CapabilitiesToolsGroup(onNavigate)
                SettingsGroupId.SystemPermissions -> SystemPermissionsGroup(onNavigate)
                SettingsGroupId.Data -> DataGroup(onNavigate)
                SettingsGroupId.About -> AboutGroup()
                null -> Unit
            }
            }
        }
    }
}

@Composable
private fun ConversationAppearanceGroup(onNavigate: (AppRoute) -> Unit) {
    val context = LocalContext.current
    val palette = rememberWeChatUiPalette()
    val scope = rememberCoroutineScope()
    val agentPrefs = remember { Prefs.localAgentPreferences() }
    val initialProviders = remember { ProviderRepository.cachedProviders() }
    val initialProviderId = remember { RuntimeConfigRepository.cachedSelectedProviderId() }
    val initialModelId = remember { RuntimeConfigRepository.cachedSelectedModelId() }
    val initialStartupMode = remember {
        RuntimeConfigRepository.cachedStartupConversationMode() ?: StartupConversationMode.NEW_CONVERSATION
    }
    val providers by ProviderRepository.providersFlow().collectAsStateWithLifecycle(initialValue = initialProviders)
    val selectedProviderId by RuntimeConfigRepository.selectedProviderIdFlow()
        .collectAsStateWithLifecycle(initialValue = initialProviderId)
    val selectedModelId by RuntimeConfigRepository.selectedModelIdFlow()
        .collectAsStateWithLifecycle(initialValue = initialModelId)
    val startupConversationMode by RuntimeConfigRepository.startupConversationModeFlow()
        .collectAsStateWithLifecycle(initialValue = initialStartupMode)
    val startupModes = StartupConversationMode.entries
    val startupItems = listOf(
        stringResource(R.string.settings_startup_conversation_new),
        stringResource(R.string.settings_startup_conversation_resume),
    )
    val onStartupSelect: (Int) -> Unit = { index ->
        startupModes.getOrNull(index)?.let { mode ->
            scope.launch { RuntimeConfigRepository.setStartupConversationMode(mode) }
        }
    }
    var newChatModelId by remember(agentPrefs) {
        mutableStateOf(agentPrefs?.getString(Prefs.Keys.NEW_CHAT_MODEL_ID, "").orEmpty())
    }
    var newChatEffort by remember(agentPrefs) {
        mutableStateOf(agentPrefs?.getString(Prefs.Keys.NEW_CHAT_REASONING_EFFORT, "").orEmpty())
    }
    val enabledModels = providers.filter {
        it.isEnabled && (ProviderAuthModes.isOAuth(it.authMode) ||
            (it.authMode == ProviderAuthModes.API_KEY && it.apiKey.isNotBlank()))
    }.flatMap { provider ->
        provider.models.filter { it.isEnabled }.map { model -> model.id to "${provider.name} / ${model.displayName}" }
    }
    val unavailableModel = newChatModelId.isNotBlank() && enabledModels.none { it.first == newChatModelId }
    val modelChoices = listOf("" to stringResource(R.string.new_chat_follow_current_model)) +
        (if (unavailableModel) listOf(newChatModelId to stringResource(R.string.new_chat_model_unavailable)) else emptyList()) +
        enabledModels
    val effortChoices = listOf("" to stringResource(R.string.new_chat_follow_thinking_setting)) +
        ReasoningEffort.entries.map { it.wireValue to it.displayName }
    val modelIndex = modelChoices.indexOfFirst { it.first == newChatModelId }.coerceAtLeast(0)
    val effortIndex = effortChoices.indexOfFirst { it.first == newChatEffort }.coerceAtLeast(0)
    val setModel: (Int) -> Unit = { index ->
        modelChoices.getOrNull(index)?.let {
            agentPrefs?.edit()?.putString(Prefs.Keys.NEW_CHAT_MODEL_ID, it.first)?.apply()
            newChatModelId = it.first
        }
    }
    val setEffort: (Int) -> Unit = { index ->
        effortChoices.getOrNull(index)?.let {
            agentPrefs?.edit()?.putString(Prefs.Keys.NEW_CHAT_REASONING_EFFORT, it.first)?.apply()
            newChatEffort = it.first
        }
    }
    val pickerState = remember(providers, selectedProviderId, selectedModelId) {
        AgentModelPickerProjector.project(providers, selectedProviderId, selectedModelId)
    }
    val effectivePrimary = remember(providers, pickerState.selectedModel?.id) {
        providers.enabledModel(pickerState.selectedModel?.id)
    }
    val effectiveCapabilities = remember(effectivePrimary) {
        effectivePrimary?.let { (provider, model) ->
            RuntimeConfigRepository.reasoningCapabilities(provider, model)
        }
    }
    val effortOptions = remember(effectiveCapabilities) { effectiveCapabilities?.selectableEfforts.orEmpty() }
    val providerDefaultLabel = stringResource(R.string.conversation_title_settings_reasoning_provider_default)
    val settingsWriteFailedMessage = stringResource(R.string.settings_write_failed)
    val effortLabels = remember(effortOptions, providerDefaultLabel) {
        effortOptions.map { effort ->
            if (effort == ReasoningEffort.DEFAULT) providerDefaultLabel else effort.displayName
        }
    }
    var savedDefaultEffort by remember(agentPrefs) {
        mutableStateOf(Prefs.defaultReasoningEffort(agentPrefs))
    }
    val effectiveSelectedEffort = remember(effectiveCapabilities, savedDefaultEffort) {
        effectiveCapabilities?.normalize(savedDefaultEffort) ?: ReasoningEffort.DEFAULT
    }
    val selectedEffortIndex = remember(effortOptions, effectiveSelectedEffort) {
        effortOptions.indexOf(effectiveSelectedEffort).takeIf { it >= 0 } ?: 0
    }
    val onDefaultEffortSelect: (Int) -> Unit = { index ->
        val chosen = effortOptions.getOrNull(index)
        val targetPrefs = agentPrefs
        if (chosen != null && targetPrefs != null) {
            if (putStringSyncMe(targetPrefs, Prefs.Keys.AGENT_DEFAULT_REASONING_EFFORT, chosen.wireValue)) {
                savedDefaultEffort = chosen
                Prefs.reconcileAgentPreferences(one.coing.app.EtaApp.serviceInstance)
            } else {
                Toast.makeText(
                    context.applicationContext,
                    settingsWriteFailedMessage,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val defaultEffortTitle = stringResource(R.string.settings_default_reasoning_effort)
    val defaultEffortUnsupported = stringResource(R.string.conversation_title_settings_reasoning_unsupported)

    MeSettingsCard(palette) {
        MeSettingsRow(
            title = stringResource(R.string.appearance_title),
            summary = stringResource(R.string.appearance_summary),
            onClick = { onNavigate(AppRoute.AppearanceSettings) },
            palette = palette,
        )
        MeDivider(palette)
        LanguagePreference()
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.conversation_title_settings_title),
            onClick = { onNavigate(AppRoute.ConversationTitleSettings) },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.speech_settings_title),
            onClick = { onNavigate(AppRoute.SpeechSettings) },
            palette = palette,
        )
        MeDivider(palette)
        MeSwitchPref(
            context = context,
            prefs = agentPrefs,
            title = stringResource(R.string.settings_keep_screen_on),
            key = Prefs.Keys.AGENT_KEEP_SCREEN_ON_ENABLED,
        )
        MeDivider(palette)
        MeSwitchPref(
            context = context,
            prefs = agentPrefs,
            title = stringResource(R.string.settings_auto_compaction),
            summary = stringResource(R.string.settings_auto_compaction_summary),
            key = Prefs.Keys.AGENT_AUTO_COMPACTION_ENABLED,
        )
    }
    Spacer(Modifier.padding(4.dp))
    MeSettingsCard(palette) {
        GlassDropdownPreference(
            title = stringResource(R.string.settings_startup_conversation),
            items = startupItems,
            selectedIndex = startupModes.indexOf(startupConversationMode).coerceAtLeast(0),
            backdrop = currentGlassOverlayBackdrop(),
            onSelectedIndexChange = onStartupSelect,
        )
        MeDivider(palette)
        GlassDropdownPreference(
            title = stringResource(R.string.new_chat_default_model),
            items = modelChoices.map { it.second },
            selectedIndex = modelIndex,
            onSelectedIndexChange = setModel,
            backdrop = currentGlassOverlayBackdrop(),
            enabled = agentPrefs != null,
        )
        MeDivider(palette)
        GlassDropdownPreference(
            title = stringResource(R.string.new_chat_default_effort),
            summary = stringResource(R.string.new_chat_effort_summary),
            items = effortChoices.map { it.second },
            selectedIndex = effortIndex,
            onSelectedIndexChange = setEffort,
            backdrop = currentGlassOverlayBackdrop(),
            enabled = agentPrefs != null,
        )
        MeDivider(palette)
        if (effortOptions.size > 1) {
            GlassDropdownPreference(
                title = defaultEffortTitle,
                items = effortLabels,
                selectedIndex = selectedEffortIndex,
                backdrop = currentGlassOverlayBackdrop(),
                enabled = agentPrefs != null,
                onSelectedIndexChange = onDefaultEffortSelect,
            )
        } else {
            MeSettingsRow(
                title = defaultEffortTitle,
                summary = defaultEffortUnsupported,
                palette = palette,
            )
        }
    }
}

@Composable
private fun CapabilitiesToolsGroup(onNavigate: (AppRoute) -> Unit) {
    val context = LocalContext.current
    val palette = rememberWeChatUiPalette()
    val agentPrefs = remember { Prefs.localAgentPreferences() }
    MeSettingsCard(palette) {
        MeSettingsRow(
            title = stringResource(R.string.route_mcp_servers),
            summary = stringResource(R.string.settings_mcp_servers_summary),
            onClick = { onNavigate(AppRoute.McpServers) },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.ui_misc_route_subagents),
            summary = stringResource(R.string.settings_subagents_summary),
            onClick = { onNavigate(AppRoute.Subagents) },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.route_remote_agents),
            summary = stringResource(R.string.settings_remote_agents_summary),
            onClick = { onNavigate(AppRoute.RemoteAgents) },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.settings_tools_list),
            onClick = { onNavigate(AppRoute.Tools) },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.web_tools_settings_title),
            onClick = { onNavigate(AppRoute.WebToolsSettings) },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.image_gen_settings_title),
            onClick = { onNavigate(AppRoute.ImageGenSettings) },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.route_terminal),
            onClick = { onNavigate(AppRoute.Terminal) },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.ui_linux_tool_environment_314d22),
            onClick = { onNavigate(AppRoute.LinuxEnvironment) },
            palette = palette,
        )
        MeDivider(palette)
        MeSwitchPref(
            context = context,
            prefs = agentPrefs,
            title = stringResource(R.string.settings_virtual_display_title),
            summary = stringResource(R.string.settings_virtual_display_summary),
            key = Prefs.Keys.AGENT_VIRTUAL_DISPLAY_ENABLED,
        )
    }
}

@Composable
private fun SystemPermissionsGroup(onNavigate: (AppRoute) -> Unit) {
    val context = LocalContext.current
    val palette = rememberWeChatUiPalette()
    val remote = rememberRemotePrefsState(context)
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var accessibilityEnabled by remember { mutableStateOf(false) }
    var protectionEnabled by remember {
        mutableStateOf(AccessibilityProtectionClient.isEnabled(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val refresh = {
            scope.launch {
                accessibilityEnabled = withContext(Dispatchers.IO) { isAccessibilityServiceEnabled(context) }
            }
        }
        refresh()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refresh()
                protectionEnabled = AccessibilityProtectionClient.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var protectionPending by remember { mutableStateOf(false) }
    val protectionUnavailableMessage = stringResource(R.string.accessibility_protection_unavailable)
    val protectionRejectedMessage = stringResource(R.string.accessibility_protection_rejected)
    MeSettingsCard(palette) {
        MeSettingsRow(
            title = stringResource(R.string.ui_permission_health_3048bb),
            onClick = { onNavigate(AppRoute.Permissions) },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.ui_accessibility_enhancement_tools_8fd257),
            trailingText = stringResource(if (accessibilityEnabled) R.string.status_enabled else R.string.status_disabled),
            onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            },
            palette = palette,
        )
        if (remote.prefs != null || remote.hasConnectedFramework) {
            SwitchPreference(
                title = stringResource(R.string.ui_enforce_accessibility_55e838),
                summary = stringResource(R.string.settings_enforce_accessibility_summary),
                checked = protectionEnabled,
                onCheckedChange = { enabled ->
                    if (!protectionPending) {
                        protectionPending = true
                        AccessibilityProtectionClient.setEnabled(context, enabled) { result ->
                            protectionPending = false
                            protectionEnabled = result.enabled
                            val failure = when (result.status) {
                                AccessibilityProtectionClient.ControlStatus.APPLIED -> null
                                AccessibilityProtectionClient.ControlStatus.UNAVAILABLE ->
                                    protectionUnavailableMessage
                                AccessibilityProtectionClient.ControlStatus.REJECTED ->
                                    protectionRejectedMessage
                            }
                            if (failure != null) {
                                Toast.makeText(context.applicationContext, failure, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                },
                enabled = remote.prefs != null && !protectionPending,
            )
        }
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.capability_enhancements),
            onClick = { onNavigate(AppRoute.SystemEnhance) },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.wechat_me_default_assistant_wake),
            onClick = { onNavigate(AppRoute.DefaultAssistantSettings) },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.assistant_overlay_settings_title),
            onClick = { onNavigate(AppRoute.AssistantOverlaySettings) },
            palette = palette,
        )
    }
}

@Composable
private fun DataGroup(onNavigate: (AppRoute) -> Unit) {
    val palette = rememberWeChatUiPalette()
    var showUsageStats by remember { mutableStateOf(false) }
    MeSettingsCard(palette) {
        MeSettingsRow(
            title = stringResource(R.string.data_backup_title),
            onClick = { onNavigate(AppRoute.DataBackup) },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.route_shared_folders),
            onClick = { onNavigate(AppRoute.SharedFolders) },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.capability_workspace),
            onClick = { onNavigate(AppRoute.Workspace) },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.usage_stats_title),
            summary = stringResource(R.string.usage_stats_summary),
            onClick = { showUsageStats = true },
            palette = palette,
        )
    }
    if (showUsageStats) {
        UsageStatsDialog(onDismiss = { showUsageStats = false })
    }
}

@Composable
private fun AboutGroup() {
    val context = LocalContext.current
    val palette = rememberWeChatUiPalette()
    val scope = rememberCoroutineScope()
    val appVersionName = BuildConfig.VERSION_NAME
    val appVersionSummary = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    val openUrl: (String) -> Unit = { url ->
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    var checkingUpdate by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<AppLatestRelease?>(null) }
    var retainedUpdate by remember { mutableStateOf<AppLatestRelease?>(null) }
    if (availableUpdate != null) retainedUpdate = availableUpdate
    val updateCheckFailedMessage = stringResource(R.string.ui_update_check_failed)
    val updateAlreadyLatestMessage = stringResource(R.string.ui_update_already_latest)
    val checkForUpdate: () -> Unit = {
        if (!checkingUpdate) {
            checkingUpdate = true
            scope.launch {
                val release = runCatching {
                    withContext(Dispatchers.IO) { AppUpdateChecker.fetchLatest() }
                }.getOrNull()
                checkingUpdate = false
                when {
                    release == null -> Toast.makeText(
                        context.applicationContext,
                        updateCheckFailedMessage,
                        Toast.LENGTH_SHORT,
                    ).show()
                    AppUpdateChecker.isNewer(release.version, appVersionName) -> availableUpdate = release
                    else -> Toast.makeText(
                        context.applicationContext,
                        updateAlreadyLatestMessage,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }
    MeSettingsCard(palette) {
        MeSettingsRow(
            title = stringResource(R.string.ui_about_version_title),
            trailingText = appVersionSummary,
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.ui_about_update_title),
            summary = if (checkingUpdate) stringResource(R.string.ui_about_update_checking) else null,
            onClick = { if (!checkingUpdate) checkForUpdate() },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.ui_about_feedback_title),
            onClick = { openUrl("https://github.com/coing-one/coing/issues") },
            palette = palette,
        )
        MeDivider(palette)
        MeSettingsRow(
            title = stringResource(R.string.ui_about_github_star_title),
            summary = stringResource(R.string.ui_about_github_star_hint),
            onClick = { openUrl("https://github.com/coing-one/coing") },
            palette = palette,
        )
    }
    val activeUpdate = availableUpdate ?: retainedUpdate
    GlassDialog(
        show = availableUpdate != null,
        backdrop = currentGlassOverlayBackdrop(),
        title = stringResource(R.string.ui_update_available_title),
        summary = activeUpdate?.let { update ->
            stringResource(R.string.ui_update_available_message, update.version, appVersionName)
        },
        onDismissRequest = { availableUpdate = null },
        onDismissFinished = { if (availableUpdate == null) retainedUpdate = null },
    ) {
        DialogActions(
            confirmText = stringResource(R.string.ui_update_go_download),
            confirmEnabled = activeUpdate != null,
            onCancel = { availableUpdate = null },
            onConfirm = {
                val target = activeUpdate
                availableUpdate = null
                if (target != null) openUrl(target.url)
            },
        )
    }
}
