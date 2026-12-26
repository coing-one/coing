package one.coing.app.ui.app

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastRoundToInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import one.coing.app.EtaApp
import one.coing.app.R
import one.coing.app.agent.browser.BrowserSessionRegistry
import one.coing.app.agent.device.BoundedRootCommandExecutor
import one.coing.app.agent.device.DeviceLocationProvider
import one.coing.app.agent.device.RootAccess
import one.coing.app.core.AndroidAgentLogger
import one.coing.app.data.model.Project
import one.coing.app.data.repository.RuntimeConfigRepository
import one.coing.app.ui.IncomingShareRequest
import one.coing.app.ui.components.ChatImagePreviewHost
import one.coing.app.ui.components.DialogActions
import one.coing.app.ui.components.LocalChatImagePreviewer
import one.coing.app.ui.components.currentGlassOverlayBackdrop
import one.coing.app.ui.components.captureGlassBackdrop
import one.coing.app.ui.components.rememberGlassBackdrop
import one.coing.app.ui.components.pane.rememberConversationPaneState
import one.coing.app.ui.layout.rememberHorizontalSafeInsets
import one.coing.app.ui.layout.rememberWindowWidthDp
import one.coing.app.ui.model.AgentHomeAction
import one.coing.app.ui.model.AgentMemoryAction
import one.coing.app.ui.model.AgentMessageUi
import one.coing.app.ui.model.AgentSkillsAction
import one.coing.app.ui.model.AgentSystemEnhanceAction
import one.coing.app.ui.model.AgentToolsAction
import one.coing.app.ui.model.ConversationSummaryUi
import one.coing.app.ui.model.LOCAL_NETWORK_PERMISSION_ITEM_ID
import one.coing.app.ui.model.PermissionHealthAction
import one.coing.app.ui.model.roleplayChatUi
import one.coing.app.ui.navigation.AgentNavigator
import one.coing.app.ui.navigation.AppTab
import one.coing.app.ui.navigation.AppRoute
import one.coing.app.ui.navigation.TabBackAction
import one.coing.app.ui.navigation.resolveTabBack
import one.coing.app.ui.navigation.shouldShowWeChatDock
import one.coing.app.ui.screens.settings.RemoteAgentsScreen
import one.coing.app.ui.screens.backup.DataBackupScreen
import one.coing.app.ui.screens.browser.AgentBrowserActivity
import one.coing.app.ui.screens.characters.CharacterDetailScreen
import one.coing.app.ui.screens.characters.CharacterEditorScreen
import one.coing.app.ui.screens.characters.CharactersTabScreen
import one.coing.app.ui.screens.characters.CharacterMemoryScreen
import one.coing.app.ui.screens.characters.CharacterPersonaScreen
import one.coing.app.ui.screens.enhance.SystemEnhanceScreen
import one.coing.app.ui.screens.home.AgentHomeScreen
import one.coing.app.ui.screens.conversations.ConversationsScreen
import one.coing.app.ui.screens.spaces.SpaceViewerScreen
import one.coing.app.ui.screens.spaces.SpacesTabScreen
import one.coing.app.ui.screens.imagegen.ImageGenGalleryScreen
import one.coing.app.ui.screens.imagegen.ImageGenSettingsScreen
import one.coing.app.ui.screens.mcp.McpServerCallsScreen
import one.coing.app.ui.screens.mcp.McpServerDetailScreen
import one.coing.app.ui.screens.mcp.McpServerHostScreen
import one.coing.app.ui.screens.mcp.McpServersScreen
import one.coing.app.ui.screens.memory.AgentMemoryScreen
import one.coing.app.ui.screens.permissions.PermissionHealthScreen
import one.coing.app.ui.screens.projects.MoveToProjectSheet
import one.coing.app.ui.screens.projects.ProjectEditorSheet
import one.coing.app.ui.screens.projects.ProjectEmptyChatState
import one.coing.app.ui.screens.providers.CommunityCatalogProviderScreen
import one.coing.app.ui.screens.providers.CommunityCatalogScreen
import one.coing.app.ui.screens.providers.ModelProviderDetailScreen
import one.coing.app.ui.screens.providers.VoiceProviderEditorScreen
import one.coing.app.ui.screens.providers.ModelProviderListScreen
import one.coing.app.ui.screens.providers.ProviderModelEditScreen
import one.coing.app.ui.screens.scheduled.ScheduledTaskDetailScreen
import one.coing.app.ui.screens.scheduled.ScheduledTaskEditorScreen
import one.coing.app.ui.screens.scheduled.ScheduledTasksScreen
import one.coing.app.ui.screens.settings.AppearanceSettingsScreen
import one.coing.app.ui.screens.settings.AssistantOverlaySettingsScreen
import one.coing.app.ui.screens.settings.ConversationTitleSettingsScreen
import one.coing.app.ui.screens.settings.DefaultAssistantSettingsScreen
import one.coing.app.ui.screens.settings.MeScreen
import one.coing.app.ui.screens.settings.SettingsGroupScreen
import one.coing.app.ui.screens.skills.AgentSkillsScreen
import one.coing.app.ui.screens.subagent.SubagentSettingsScreen
import one.coing.app.ui.screens.terminal.LinuxEnvironmentScreen
import one.coing.app.ui.screens.terminal.LinuxFilesScreen
import one.coing.app.ui.screens.terminal.SharedFoldersScreen
import one.coing.app.ui.screens.terminal.TerminalEntryScreen
import one.coing.app.ui.screens.terminal.WorkspaceScreen
import one.coing.app.ui.screens.tools.AgentToolsScreen
import one.coing.app.ui.screens.tools.WebToolsSettingsScreen
import one.coing.app.ui.screens.voice.SpeechOssScreen
import one.coing.app.ui.screens.voice.SpeechRecognitionScreen
import one.coing.app.ui.screens.voice.SpeechSettingsScreen
import one.coing.app.ui.screens.voice.SpeechSynthesisScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavEntryBuilder
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavMotion
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.navGraphicsTransition
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import one.coing.app.ui.state.ArchivedConversationRequest
import one.coing.app.ui.state.CharacterLibraryViewModel
import one.coing.app.ui.state.CommunityCatalogViewModel
import one.coing.app.ui.state.ConversationMarkdownExporter
import one.coing.app.ui.state.TerminalProjectTarget
import one.coing.app.ui.state.SpacesViewModel
import one.coing.app.ui.state.buildToolsState
import one.coing.app.ui.wechat.WeChatDock
import one.coing.app.ui.wechat.rememberWeChatUiPalette
import one.coing.app.ui.wechat.weChatDockContentInset

/**
 * Agent App 根组件：持有本地导航栈，并把 Screen actions 交给 [AgentAppState]。
 */
@Composable
fun AgentAppRoot(
    assistantConversationKey: String? = null,
    requestedConversationId: String? = null,
    onRequestedConversationOpened: () -> Unit = {},
    requestedArchivedConversation: ArchivedConversationRequest? = null,
    onArchivedConversationOpened: () -> Unit = {},
    requestedScheduledTaskId: String? = null,
    onScheduledTaskOpened: () -> Unit = {},
    sharedContent: IncomingShareRequest? = null,
    onSharedContentAccepted: () -> Unit = {},
    openSpeechSettings: Boolean = false,
    openTerminal: Boolean = false,
    openMcpServerHost: Boolean = false,
    onTerminalOpened: () -> Unit = {},
    onSpeechSettingsOpened: () -> Unit = {},
    onMcpServerHostOpened: () -> Unit = {},
    onAssistantConversationOpened: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val weChatPalette = rememberWeChatUiPalette()
    val uiScope = rememberCoroutineScope()
    val conversationsStack = rememberNavBackStack<AppRoute>(AppRoute.Conversations)
    val charactersStack = rememberNavBackStack<AppRoute>(AppRoute.Characters)
    val spacesStack = rememberNavBackStack<AppRoute>(AppRoute.Spaces)
    val meStack = rememberNavBackStack<AppRoute>(AppRoute.Me)
    var currentTabName by rememberSaveable { mutableStateOf(AppTab.Conversations.name) }
    val activeTab = AppTab.fromName(currentTabName)
    val backStack = when (activeTab) {
        AppTab.Conversations -> conversationsStack
        AppTab.Characters -> charactersStack
        AppTab.Spaces -> spacesStack
        AppTab.Me -> meStack
    }
    val tabStateHolder = rememberSaveableStateHolder()
    val settingsDetailStack = rememberNavBackStack<AppRoute>()
    val navigator = remember(backStack) { AgentNavigator(backStack) }
    val detailNavigator = remember(settingsDetailStack) { AgentNavigator(settingsDetailStack) }
    val windowWidthDp = rememberWindowWidthDp()
    val isHomeDockedMode = false
    val safeInsets = rememberHorizontalSafeInsets()
    // 四栏重构后设置统一在「我」栏单栏呈现，不再启用旧设置双栏栈。
    val isSettingsDualPane = false
    var suppressNavTransition by remember { mutableStateOf(false) }
    var suppressDetailTransition by remember { mutableStateOf(false) }
    LaunchedEffect(suppressNavTransition) {
        if (suppressNavTransition) {
            withFrameNanos { }
            withFrameNanos { }
            suppressNavTransition = false
        }
    }
    LaunchedEffect(suppressDetailTransition) {
        if (suppressDetailTransition) {
            withFrameNanos { }
            withFrameNanos { }
            suppressDetailTransition = false
        }
    }
    fun tabStack(tab: AppTab) = when (tab) {
        AppTab.Conversations -> conversationsStack
        AppTab.Characters -> charactersStack
        AppTab.Spaces -> spacesStack
        AppTab.Me -> meStack
    }

    fun switchTab(tab: AppTab) {
        suppressNavTransition = false
        currentTabName = tab.name
    }

    fun popTabToRoot(tab: AppTab) {
        AgentNavigator(tabStack(tab)).popToRoot()
    }

    /** 深链/快捷入口：切到目标栏并用去重 push（已在栈中则回退到该页，不重复入栈）。 */
    fun revealRoute(tab: AppTab, route: AppRoute) {
        suppressNavTransition = false
        currentTabName = tab.name
        AgentNavigator(tabStack(tab)).pushOrReveal(route)
    }

    /** 进入聊天页：会话栈保留根会话列表，聊天页压在其上，返回即回列表。 */
    fun ensureConversationHome() {
        currentTabName = AppTab.Conversations.name
        while (conversationsStack.size > 1) conversationsStack.removeLastOrNull()
        if (conversationsStack.lastOrNull() != AppRoute.Home) {
            if (conversationsStack.isEmpty()) conversationsStack.add(AppRoute.Conversations)
            conversationsStack.add(AppRoute.Home)
        }
    }

    fun openMeRoot() {
        currentTabName = AppTab.Me.name
        while (meStack.size > 1) meStack.removeLastOrNull()
    }

    LaunchedEffect(openSpeechSettings) {
        if (openSpeechSettings) {
            revealRoute(AppTab.Me, AppRoute.SpeechSettings)
            onSpeechSettingsOpened()
        }
    }
    LaunchedEffect(openTerminal) {
        if (openTerminal) {
            revealRoute(activeTab, AppRoute.Terminal)
            onTerminalOpened()
        }
    }
    LaunchedEffect(openMcpServerHost) {
        if (openMcpServerHost) {
            revealRoute(AppTab.Me, AppRoute.McpServerHost)
            onMcpServerHostOpened()
        }
    }
    var navigationResetKey by rememberSaveable { mutableIntStateOf(0) }
    val appViewModel = viewModel<AgentAppViewModel>(factory = AgentAppViewModel.Factory)
    val agentState = appViewModel.state
    val skills = appViewModel.skills
    val memory = appViewModel.memory
    val permissionHealth = appViewModel.permissionHealth
    val configuration = LocalConfiguration.current
    val toolsState = remember(configuration) { buildToolsState(context) }
    val characterStore = viewModel<CharacterLibraryViewModel>().store
    val spacesViewModel = viewModel<SpacesViewModel>()
    val communityCatalogStore = viewModel<CommunityCatalogViewModel>().store
    val requestExecutionNotifications = rememberExecutionNotificationRequest()
    val requestLocalNetworkPermission = rememberLocalNetworkPermissionRequest(permissionHealth::refreshPermissionHealth)
    var runtimePermissionAttempt by remember { mutableStateOf<Pair<List<String>, Boolean>?>(null) }
    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val attempt = runtimePermissionAttempt
        runtimePermissionAttempt = null
        permissionHealth.refreshPermissionHealth()
        if (attempt != null) {
            val (requested, hadRationaleBefore) = attempt
            val stillDenied = requested.any { results[it] != true }
            val activity = context.findActivity()
            val hasRationaleAfter = activity != null &&
                requested.any { activity.shouldShowRequestPermissionRationale(it) }
            // 系统未弹出授权框（已勾选“不再询问”/永久拒绝）时直接跳转应用详情页。
            if (stillDenied && !hadRationaleBefore && !hasRationaleAfter) {
                openAppDetailsSettings(context)
            }
        }
    }
    val requestOrOpenRuntimePermissions: (Array<String>, Boolean) -> Unit = { permissions, alreadyGranted ->
        if (alreadyGranted) {
            openAppDetailsSettings(context)
        } else {
            val activity = context.findActivity()
            val hadRationaleBefore = activity != null &&
                permissions.any { activity.shouldShowRequestPermissionRationale(it) }
            runtimePermissionAttempt = permissions.toList() to hadRationaleBefore
            runtimePermissionLauncher.launch(permissions)
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                RootAccess.refresh(context)
                permissionHealth.refreshPermissionHealth()
                agentState.refreshRuntimeResults()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val conversationPaneController = rememberConversationPaneState()
    var dockedPaneExpanded by rememberSaveable { mutableStateOf(true) }
    var conversationRenameTarget by remember { mutableStateOf<ConversationSummaryUi?>(null) }
    var conversationDeleteTarget by remember { mutableStateOf<ConversationSummaryUi?>(null) }
    var conversationBatchDeleteTarget by remember { mutableStateOf<BatchConversationDeleteRequest?>(null) }
    var conversationExportTarget by remember { mutableStateOf<ConversationSummaryUi?>(null) }
    var projectEditorRequest by remember { mutableStateOf<ProjectEditorRequest?>(null) }
    var moveToProjectRequest by remember { mutableStateOf<MoveToProjectRequest?>(null) }
    var projectDeleteTarget by remember { mutableStateOf<Project?>(null) }
    var messageDeleteTarget by remember { mutableStateOf<MessageMutationTarget?>(null) }
    var messageTurnDeleteTarget by remember { mutableStateOf<MessageMutationTarget?>(null) }
    var messageRegenerateTarget by remember { mutableStateOf<MessageMutationTarget?>(null) }
    val conversationExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        val target = conversationExportTarget
        conversationExportTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        uiScope.launch {
            try {
                val markdown = agentState.exportConversationMarkdown(target.id)
                    ?: error(resources.getString(R.string.conversation_export_failed))
                val output = context.contentResolver.openOutputStream(uri)
                    ?: error(resources.getString(R.string.conversation_export_failed))
                withContext(Dispatchers.IO) {
                    output.use { it.write(markdown.toByteArray(Charsets.UTF_8)) }
                }
                Toast.makeText(
                    context,
                    resources.getString(R.string.conversation_exported),
                    Toast.LENGTH_SHORT,
                ).show()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                Toast.makeText(
                    context,
                    resources.getString(R.string.conversation_export_failed),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) {
        RuntimeConfigRepository.ensureDefaults(EtaApp.serviceInstance)
    }

    fun closeConversationPane(animate: Boolean = false) {
        uiScope.launch {
            if (animate && !isHomeDockedMode) {
                conversationPaneController.close()
            } else {
                conversationPaneController.snapTo(false)
            }
        }
    }

    LaunchedEffect(requestedArchivedConversation) {
        val request = requestedArchivedConversation ?: return@LaunchedEffect
        // 外部入口的结果要先导入归档才有会话；找不到时停在当前界面，不切到无关的会话。
        if (agentState.openArchivedConversation(request.source, request.conversationKey)) {
            closeConversationPane(animate = false)
            settingsDetailStack.clear()
            ensureConversationHome()
        }
        onArchivedConversationOpened()
    }

    LaunchedEffect(requestedScheduledTaskId) {
        val taskId = requestedScheduledTaskId ?: return@LaunchedEffect
        closeConversationPane(animate = false)
        revealRoute(AppTab.Me, AppRoute.ScheduledTaskDetail(taskId))
        onScheduledTaskOpened()
    }

    LaunchedEffect(assistantConversationKey) {
        val conversationKey = assistantConversationKey ?: return@LaunchedEffect
        val opened = agentState.openAssistantConversation(conversationKey)
        if (opened) {
            closeConversationPane(animate = false)
            settingsDetailStack.clear()
            // 接管落到主聊天舞台：切回会话栏并打开聊天页，返回回会话列表。
            ensureConversationHome()
        }
        onAssistantConversationOpened(opened)
    }

    LaunchedEffect(sharedContent) {
        val request = sharedContent ?: return@LaunchedEffect
        focusManager.clearFocus()
        closeConversationPane(animate = false)
        settingsDetailStack.clear()
        ensureConversationHome()
        navigationResetKey++
        agentState.acceptSharedContent(request)
        onSharedContentAccepted()
    }

    fun pushRoute(route: AppRoute) {
        suppressNavTransition = false
        when (route) {
            AppRoute.Settings -> openMeRoot()
            AppRoute.Me -> openMeRoot()
            AppRoute.Spaces -> switchTab(AppTab.Spaces)
            AppRoute.Characters -> switchTab(AppTab.Characters)
            AppRoute.Conversations -> switchTab(AppTab.Conversations)
            AppRoute.Home -> ensureConversationHome()
            else -> navigator.push(route)
        }
    }

    /** 从项目进入终端时新会话落在项目目录并复用该项目的会话；无项目入口只清除项目上下文。 */
    fun openTerminal(project: Project?) {
        val target = project?.let { TerminalProjectTarget.of(context, it) }
        appViewModel.terminalStore.focusProject(target)
        appViewModel.consoleStore.focusProject(target)
        pushRoute(AppRoute.Terminal)
    }

    fun popRoute() {
        suppressNavTransition = false
        val stack = backStack
        when (resolveTabBack(activeTab, stack.size)) {
            TabBackAction.PopWithinTab -> {
                if (activeTab == AppTab.Conversations && stack.lastOrNull() == AppRoute.Home) {
                    agentState.conversationPaneState.selectedConversationId?.let(agentState::markConversationRead)
                }
                stack.removeLastOrNull()
            }
            TabBackAction.SwitchToConversations -> switchTab(AppTab.Conversations)
            TabBackAction.ExitApp -> (context as? Activity)?.finish()
        }
    }

    // 非会话栏根页栈深 1 时 NavDisplay 不拦截系统返回，这里用 NavigationBackHandler 切回会话栏，
    // 与会话栏根页返回退出保持；使用的仍是预测返回同一套 navigationevent 管线。
    val rootBackState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = rootBackState,
        isBackEnabled = activeTab != AppTab.Conversations && backStack.size <= 1,
        onBackCompleted = { switchTab(AppTab.Conversations) },
    )

    // 未读清零只绑定聊天页在前台：route 为 Home 且该会话为当前选中会话。
    val foregroundRoute = backStack.lastOrNull()
    val foregroundConversationId = agentState.conversationPaneState.selectedConversationId
    LaunchedEffect(activeTab, foregroundRoute, foregroundConversationId) {
        agentState.setConversationChatForeground(
            activeTab == AppTab.Conversations && foregroundRoute == AppRoute.Home,
        )
    }

    fun selectConversation(conversationId: String) {
        focusManager.clearFocus()
        agentState.selectConversation(conversationId)
        settingsDetailStack.clear()
        ensureConversationHome()
        closeConversationPane(animate = false)
    }

    LaunchedEffect(requestedConversationId) {
        val conversationId = requestedConversationId ?: return@LaunchedEffect
        selectConversation(conversationId)
        onRequestedConversationOpened()
    }

    fun createConversation(projectId: String? = null) {
        focusManager.clearFocus()
        agentState.createConversation(projectId = projectId)
        settingsDetailStack.clear()
        ensureConversationHome()
        closeConversationPane(animate = false)
    }

    fun removeConversationFromProject(conversation: ConversationSummaryUi) {
        agentState.moveConversationsToProject(listOf(conversation.id), null)
        Toast.makeText(
            context,
            resources.getString(R.string.project_removed_toast),
            Toast.LENGTH_SHORT,
        ).show()
    }

    fun openConversationBrowser() {
        focusManager.clearFocus()
        val sessionKey = agentState.conversationPaneState.selectedConversationId
            ?: BrowserSessionRegistry.MANUAL_SESSION_KEY
        context.startActivity(AgentBrowserActivity.createIntent(context, sessionKey))
    }

    @Composable
    fun RoutedShell(
        route: AppRoute,
        applyShellPadding: Boolean = true,
        content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit,
    ) {
        val isHome = route is AppRoute.Home
        val currentProject = if (isHome) agentState.currentConversationProject else null
        AgentAppShell(
            currentRoute = route,
            isCurrentRoute = backStack.lastOrNull() == route,
            conversationPaneState = agentState.conversationPaneState,
            conversationPaneController = conversationPaneController,
            onBack = { popRoute() },
            onSearchConversations = { query -> agentState.updateSearchQuery(query) },
            onNewConversation = { createConversation() },
            onOpenTerminal = { openTerminal(currentProject) },
            onOpenBrowser = { openConversationBrowser() },
            onSelectConversation = { conversationId -> selectConversation(conversationId) },
            onConversationTogglePin = { conversation ->
                agentState.toggleConversationPin(conversation.id)
            },
            onConversationRename = { conversation ->
                conversationRenameTarget = conversation
            },
            onConversationExport = { conversation ->
                conversationExportTarget = conversation
                conversationExportLauncher.launch(
                    ConversationMarkdownExporter.defaultFileName(
                        title = conversation.title.ifBlank { conversation.preview },
                        fallback = resources.getString(R.string.conversation_export_default_name),
                    ),
                )
            },
            onConversationDelete = { conversation ->
                conversationDeleteTarget = conversation
            },
            onConversationsDelete = { conversations, onConfirmed ->
                if (conversations.isNotEmpty()) {
                    conversationBatchDeleteTarget = BatchConversationDeleteRequest(
                        conversations = conversations,
                        onConfirmed = onConfirmed,
                    )
                }
            },
            onCreateProject = {
                projectEditorRequest = ProjectEditorRequest(
                    editingProject = null,
                    openAfterCreate = true,
                )
            },
            onProjectNewConversation = { projectId -> createConversation(projectId = projectId) },
            onProjectEdit = { projectId ->
                agentState.projects.firstOrNull { it.id == projectId }?.let { project ->
                    projectEditorRequest = ProjectEditorRequest(
                        editingProject = project,
                        openAfterCreate = false,
                    )
                }
            },
            onProjectDelete = { projectId ->
                agentState.projects.firstOrNull { it.id == projectId }?.let { project ->
                    projectDeleteTarget = project
                }
            },
            onOpenWorkspaceFiles = { pushRoute(AppRoute.Workspace) },
            onConversationMoveToProject = { conversation ->
                moveToProjectRequest = MoveToProjectRequest(
                    conversations = listOf(conversation),
                    onCompleted = {},
                )
            },
            onConversationRemoveFromProject = { conversation ->
                removeConversationFromProject(conversation)
            },
            onConversationsMoveToProject = { conversations, onCompleted ->
                if (conversations.isNotEmpty()) {
                    moveToProjectRequest = MoveToProjectRequest(
                        conversations = conversations,
                        onCompleted = onCompleted,
                    )
                }
            },
            onOpenScheduledTasks = {
                revealRoute(AppTab.Me, AppRoute.ScheduledTasks)
            },
            onOpenSettings = { openMeRoot() },
            onOpenModelProviders = {
                revealRoute(AppTab.Me, AppRoute.ModelProviders)
            },
            onOpenCharacters = { switchTab(AppTab.Characters) },
            homeTitle = if (isHome) agentState.currentConversationTitle else null,
            homeCharacter = if (isHome) agentState.homeState.roleplayChatUi() else null,
            homeModelPickerState = if (isHome) agentState.modelPickerState else null,
            isHomeStreaming = isHome && agentState.homeState.isStreaming,
            onHomeModelSelected = agentState::selectModel,
            onOpenCharacter = {
                agentState.homeState.roleplay?.let { pushRoute(AppRoute.CharacterDetail(it.characterId)) }
            },
            onEditCurrentProject = currentProject?.let { project ->
                {
                    projectEditorRequest = ProjectEditorRequest(
                        editingProject = project,
                        openAfterCreate = false,
                    )
                }
            },
            isDockedPaneExpanded = dockedPaneExpanded,
            onToggleDockedPane = { dockedPaneExpanded = !dockedPaneExpanded },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (applyShellPadding) {
                            Modifier
                                .padding(padding)
                                .consumeWindowInsets(padding)
                        } else {
                            Modifier
                        },
                    )
            ) {
                content(padding)
            }
        }
    }

    fun NavEntryBuilder.registerSecondaryEntries(
        swipeDismiss: NavSwipeDirection?,
        currentRoute: () -> NavKey?,
        onPush: (AppRoute) -> Unit,
        onPop: () -> Unit,
        onReplace: (AppRoute) -> Unit,
        showTopBarBackButton: (AppRoute) -> Boolean = { true },
        enableTopBarBackButtonSemantics: (AppRoute) -> Boolean = { true },
    ) {
        secondaryEntry<AppRoute.Tools>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            AgentToolsScreen(
                state = toolsState,
                onAction = { action ->
                    when (action) {
                        AgentToolsAction.NavigateBack -> onPop()
                        AgentToolsAction.OpenBrowser -> openConversationBrowser()
                        AgentToolsAction.OpenWebToolsSettings -> onPush(AppRoute.WebToolsSettings)
                        AgentToolsAction.OpenImageGenSettings -> onPush(AppRoute.ImageGenSettings)
                        AgentToolsAction.OpenEnhancements -> onPush(AppRoute.SystemEnhance)
                        AgentToolsAction.OpenPermissions -> onPush(AppRoute.Permissions)
                    }
                },
            )
        }
        secondaryEntry<AppRoute.WebToolsSettings>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            WebToolsSettingsScreen(onBack = onPop)
        }
        secondaryEntry<AppRoute.ImageGenSettings>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            ImageGenSettingsScreen(
                onBack = onPop,
                onOpenGallery = { onPush(AppRoute.ImageGenGallery) },
            )
        }
        secondaryEntry<AppRoute.ImageGenGallery>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            ImageGenGalleryScreen(onBack = onPop)
        }
        secondaryEntry<AppRoute.Subagents>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            SubagentSettingsScreen(onBack = onPop)
        }
        secondaryEntry<AppRoute.ConversationTitleSettings>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            ConversationTitleSettingsScreen(onBack = onPop)
        }
        secondaryEntry<AppRoute.AssistantOverlaySettings>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            AssistantOverlaySettingsScreen(onBack = onPop)
        }
        secondaryEntry<AppRoute.Skills>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            LaunchedEffect(Unit) {
                skills.refreshSkills()
            }
            AgentSkillsScreen(
                state = skills.skillsState,
                onAction = { action ->
                    when (action) {
                        AgentSkillsAction.NavigateBack -> onPop()
                        is AgentSkillsAction.ImportZip -> skills.importSkillZip(action.uri)
                        AgentSkillsAction.ConfirmZipReplacement -> skills.confirmSkillZipReplacement()
                        AgentSkillsAction.CancelZipReplacement -> skills.cancelSkillZipReplacement()
                        AgentSkillsAction.DismissNotice -> skills.dismissSkillNotice()
                        is AgentSkillsAction.ToggleSkill -> skills.toggleSkill(action.skillId, action.enabled)
                        is AgentSkillsAction.DeleteSkill -> skills.deleteSkill(action.skillId)
                        is AgentSkillsAction.ReinstallBuiltin -> skills.reinstallBuiltin(action.skillId)
                    }
                },
            )
        }
        secondaryEntry<AppRoute.CharacterDetail>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) { route ->
            LaunchedEffect(route.characterId) {
                characterStore.loadDetail(route.characterId)
            }
            CharacterDetailScreen(
                route.characterId,
                characterStore,
                { if (currentRoute() == route) onPush(it) },
                onPop,
            ) { binding, greeting ->
                if (currentRoute() == route) {
                    agentState.startCharacterConversation(binding, greeting)
                    closeConversationPane(animate = false)
                    settingsDetailStack.clear()
                    ensureConversationHome()
                    // 开始新故事直接呈现首页；重置导航呈现态，避免多层退栈扫过角色列表。
                    navigationResetKey++
                }
            }
        }
        secondaryEntry<AppRoute.CharacterEditor>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) { route ->
            LaunchedEffect(route.characterId) {
                characterStore.loadEditor(route.characterId)
            }
            CharacterEditorScreen(route.characterId, characterStore, onPop) { id ->
                if (currentRoute() == route) {
                    // 从聊天长按头像进入：保存后回聊天；其余入口保持去详情。
                    if (route.returnToChat) onPop()
                    else onReplace(AppRoute.CharacterDetail(id))
                }
            }
        }
        secondaryEntry<AppRoute.CharacterPersona>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            LaunchedEffect(Unit) {
                characterStore.loadPersona()
            }
            CharacterPersonaScreen(characterStore) {
                if (currentRoute() == AppRoute.CharacterPersona) onPop()
            }
        }
        secondaryEntry<AppRoute.CharacterMemory>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) { route ->
            LaunchedEffect(route.characterId) {
                characterStore.loadMemory(route.characterId)
            }
            CharacterMemoryScreen(route.characterId, characterStore, onPop)
        }
        secondaryEntry<AppRoute.Permissions>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            LaunchedEffect(Unit) {
                permissionHealth.refreshPermissionHealth()
            }
            PermissionHealthScreen(
                state = permissionHealth.permissionHealthState,
                onAction = { action ->
                    when (action) {
                        PermissionHealthAction.NavigateBack -> onPop()
                        is PermissionHealthAction.OpenItemAction -> {
                            when (action.itemId) {
                                LOCAL_NETWORK_PERMISSION_ITEM_ID -> requestLocalNetworkPermission()
                                "all_files" -> {
                                    val opened = startActivityIfAvailable(
                                        context,
                                        Intent(
                                            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                            Uri.parse("package:${context.packageName}"),
                                        ),
                                    )
                                    if (!opened && !startActivityIfAvailable(
                                            context,
                                            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                                        )
                                    ) {
                                        openAppDetailsSettings(context)
                                    }
                                }
                                "exact_alarm" -> {
                                    if (!startActivityIfAvailable(
                                            context,
                                            Intent(
                                                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                                Uri.parse("package:${context.packageName}"),
                                            ),
                                        )
                                    ) {
                                        openAppDetailsSettings(context)
                                    }
                                }
                                "microphone" -> {
                                    val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                                        PackageManager.PERMISSION_GRANTED
                                    requestOrOpenRuntimePermissions(
                                        arrayOf(Manifest.permission.RECORD_AUDIO),
                                        granted,
                                    )
                                }
                                "calendar" -> {
                                    val granted = one.coing.app.agent.device.CalendarPermissions.granted(context, true)
                                    requestOrOpenRuntimePermissions(
                                        one.coing.app.agent.device.CalendarPermissions.requested,
                                        granted,
                                    )
                                }
                                "notification_policy" -> context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                                "accessibility" -> {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                    }
                                }
                                "overlay" -> {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:${context.packageName}")
                                            )
                                        )
                                    }
                                }
                                "background" -> {
                                    if (RootAccess.isGranted && Build.MANUFACTURER.lowercase() in setOf("oppo", "realme", "oneplus")) {
                                        uiScope.launch(Dispatchers.IO) {
                                            BoundedRootCommandExecutor(AndroidAgentLogger).use {
                                                it.execute(
                                                    "am start --user current -n " +
                                                        "com.oplus.battery/com.oplus.powermanager.fuelgaue.PowerControlActivity " +
                                                        "--es title coing --es pkgName one.coing.app --es drainType APP",
                                                )
                                            }
                                        }
                                    } else {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                        }
                                    }
                                }
                                "app_list" -> {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.parse("package:${context.packageName}")
                                            )
                                        )
                                    }
                                }
                                "location" -> {
                                    when (DeviceLocationProvider.accessState(context)) {
                                        DeviceLocationProvider.AccessState.DENIED -> {
                                            requestOrOpenRuntimePermissions(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                                ),
                                                false,
                                            )
                                        }
                                        DeviceLocationProvider.AccessState.FOREGROUND_ONLY -> {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(
                                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                        Uri.parse("package:${context.packageName}")
                                                    )
                                                )
                                            }
                                        }
                                        DeviceLocationProvider.AccessState.DISABLED -> {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                                )
                                            }
                                        }
                                        DeviceLocationProvider.AccessState.AVAILABLE -> {
                                            permissionHealth.refreshPermissionHealth()
                                        }
                                    }
                                }
                                "notification_history" -> {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                    }
                                }
                                "usage_access" -> {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                    }
                                }
                                "notifications" -> {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                                    )
                                }
                                "root" -> onPush(AppRoute.SystemEnhance)
                            }
                        }
                    }
                },
            )
        }
        secondaryEntry<AppRoute.SystemEnhance>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            SystemEnhanceScreen(
                onAction = { action ->
                    when (action) {
                        AgentSystemEnhanceAction.NavigateBack -> onPop()
                        AgentSystemEnhanceAction.RequestRoot -> { RootAccess.request(context) }
                        AgentSystemEnhanceAction.RefreshRoot -> { RootAccess.refresh(context) }
                    }
                },
            )
        }
        secondaryEntry<AppRoute.SpeechSettings>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            SpeechSettingsScreen(
                onBack = onPop,
                onNavigate = onPush,
            )
        }
        secondaryEntry<AppRoute.SpeechRecognition>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            SpeechRecognitionScreen(
                onBack = onPop,
                onOpenOss = { onPush(AppRoute.SpeechOss) },
            )
        }
        secondaryEntry<AppRoute.SpeechSynthesis>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            SpeechSynthesisScreen(onBack = onPop)
        }
        secondaryEntry<AppRoute.SpeechOss>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            SpeechOssScreen(onBack = onPop)
        }
        secondaryEntry<AppRoute.AppearanceSettings>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            AppearanceSettingsScreen(onBack = onPop)
        }
        secondaryEntry<AppRoute.DataBackup>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            DataBackupScreen(
                context = context,
                onBack = onPop,
                onExport = agentState::exportBackup,
                onImport = agentState::importBackup,
            )
        }
        secondaryEntry<AppRoute.Memory>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            LaunchedEffect(Unit) {
                memory.refreshMemory()
            }
            AgentMemoryScreen(
                state = memory.memoryState,
                onAction = { action ->
                    when (action) {
                        AgentMemoryAction.NavigateBack -> onPop()
                        is AgentMemoryAction.ToggleEnabled -> memory.setMemoryEnabled(action.enabled)
                        is AgentMemoryAction.DraftChanged -> memory.updateMemoryDraft(action.content)
                        AgentMemoryAction.Save -> memory.saveMemory()
                        AgentMemoryAction.Clear -> memory.clearMemory()
                        AgentMemoryAction.DismissNotice -> memory.dismissMemoryNotice()
                    }
                },
            )
        }
        secondaryEntry<AppRoute.LinuxEnvironment>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            LinuxEnvironmentScreen(
                context = context,
                onNavigate = onPush,
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.SharedFolders>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            SharedFoldersScreen(
                context = context,
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.LinuxFiles>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) { route ->
            LinuxFilesScreen(
                context = context,
                distribution = route.distribution,
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.ModelProviders>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            ModelProviderListScreen(
                onNavigate = onPush,
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.CommunityCatalog>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            CommunityCatalogScreen(
                store = communityCatalogStore,
                onNavigate = onPush,
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.CommunityCatalogProvider>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) { route ->
            CommunityCatalogProviderScreen(
                catalogId = route.catalogId,
                store = communityCatalogStore,
                onImported = { providerId -> onReplace(AppRoute.ModelProviderDetail(providerId)) },
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.McpServers>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            McpServersScreen(
                onNavigate = onPush,
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.McpServerHost>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            McpServerHostScreen(
                onNavigate = onPush,
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.McpServerCalls>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            McpServerCallsScreen(onBack = onPop)
        }
        secondaryEntry<AppRoute.McpServerDetail>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) { route ->
            McpServerDetailScreen(
                serverId = route.serverId,
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.RemoteAgents>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            RemoteAgentsScreen(onBack = onPop)
        }
        secondaryEntry<AppRoute.ScheduledTasks>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) {
            ScheduledTasksScreen(
                onNavigate = onPush,
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.ScheduledTaskDetail>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) { route ->
            ScheduledTaskDetailScreen(
                taskId = route.taskId,
                onNavigate = onPush,
                onOpenRun = { run, task, isLive ->
                    val archiveKey = run.archiveConversationKey?.takeIf { it.isNotBlank() }
                        ?: return@ScheduledTaskDetailScreen
                    uiScope.launch {
                        val opened = agentState.openScheduledTaskRun(
                            runId = run.id,
                            archiveConversationKey = archiveKey,
                            taskTitle = task.name,
                            taskPrompt = task.prompt,
                            isRunning = isLive,
                        )
                        if (opened) {
                            focusManager.clearFocus()
                            closeConversationPane(animate = false)
                            settingsDetailStack.clear()
                            ensureConversationHome()
                            navigationResetKey++
                        } else {
                            Toast.makeText(
                                context,
                                resources.getString(R.string.ui_misc_scheduled_run_no_conversation),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.ScheduledTaskEditor>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) { route ->
            ScheduledTaskEditorScreen(
                taskId = route.taskId,
                presetId = route.presetId,
                onSaved = { savedId ->
                    if (route.taskId.isNullOrBlank()) {
                        onReplace(AppRoute.ScheduledTaskDetail(savedId))
                    } else {
                        onPop()
                    }
                },
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.ModelProviderDetail>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) { route ->
            ModelProviderDetailScreen(
                providerId = route.providerId,
                onNavigate = onPush,
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.ModelProviderNew>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) { route ->
            ModelProviderDetailScreen(
                newType = route.providerType,
                onNavigate = onPush,
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.ModelEditor>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) { route ->
            ProviderModelEditScreen(
                providerId = route.providerId,
                modelId = route.modelId,
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.SpeechProviderEdit>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) { route ->
            VoiceProviderEditorScreen(
                isVideo = false,
                providerId = route.providerId,
                onBack = onPop,
            )
        }
        secondaryEntry<AppRoute.VideoProviderEdit>(swipeDismiss, showTopBarBackButton, enableTopBarBackButtonSemantics) { route ->
            VoiceProviderEditorScreen(
                isVideo = true,
                providerId = route.providerId,
                onBack = onPop,
            )
        }
    }

    val swipeBackDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) {
        NavSwipeDirection.RightToLeft
    } else {
        NavSwipeDirection.LeftToRight
    }
    ChatImagePreviewHost {
        val previewer = LocalChatImagePreviewer.current
        LaunchedEffect(previewer, navigationResetKey, activeTab) {
            snapshotFlow { backStack.lastOrNull() to settingsDetailStack.lastOrNull() }.collect {
                if (previewer?.request != null) {
                    previewer.closeImmediately()
                }
            }
        }
        val dockBackdropCandidate = rememberGlassBackdrop(weChatPalette.page)
        val dockInset = weChatDockContentInset()
        val currentRootRoute = backStack.lastOrNull() as? AppRoute
        val showDock = shouldShowWeChatDock(currentRootRoute)
        // dock 隐藏或用户关闭渐进模糊时既不录制整屏背景，也走 dock 的半透明底。
        val dockBackdrop = dockBackdropCandidate.takeIf {
            showDock && LocalAppearanceSettings.current.progressiveBlurEnabled
        }
        Box(modifier = Modifier.fillMaxSize().background(weChatPalette.page)) {
        CompositionLocalProvider(
            LocalTabDockInset provides if (showDock) dockInset else 0.dp,
        ) {
        Box(modifier = Modifier.fillMaxSize().captureGlassBackdrop(dockBackdrop)) {
        tabStateHolder.SaveableStateProvider(activeTab.name) {
        key(activeTab.name, navigationResetKey) {
            val activeSwipeDismiss = LocalAppearanceSettings.current.swipeDismissEnabled
                .let { enabled -> swipeBackDirection.takeIf { enabled } }
            val systemCornerRadius = rememberNavSystemCornerRadius()
            val rootNavTransition = if (suppressNavTransition) InstantNavTransition else RootOpaqueSlideTransition
            val rootNavEffects = if (suppressNavTransition) {
                NavDisplayEffects.None
            } else {
                NavDisplayEffects(
                    cornerClipRadius = systemCornerRadius,
                    backdropColor = MiuixTheme.colorScheme.surface,
                )
            }
            val settingsEntrySwipeDismiss = activeSwipeDismiss
            NavDisplay(
                backStack = backStack,
                onBack = { popRoute() },
                transition = rootNavTransition,
                effects = rootNavEffects,
            ) {
                    val handleChatAction: (AgentHomeAction) -> Unit = { action ->
                        when (action) {
                            is AgentHomeAction.ReasoningEffortChanged ->
                                agentState.updateReasoningEffort(action.effort)
                            AgentHomeAction.CompactContext -> agentState.compactCurrentContext()
                            AgentHomeAction.LoadEarlierMessages -> agentState.loadEarlierMessages()
                            is AgentHomeAction.HistoryViewportChanged -> agentState.updateHistoryViewport(action.atLatest)
                            AgentHomeAction.RetryConversationLoad -> agentState.retryConversationLoad()
                            is AgentHomeAction.ModelSelected -> agentState.selectModel(action.modelId)
                            is AgentHomeAction.SubmitMessage -> { requestExecutionNotifications(); agentState.sendCurrentMessage(action.text) }
                            is AgentHomeAction.InterruptAndSubmitMessage -> { requestExecutionNotifications(); agentState.interruptAndSendCurrentMessage(action.text) }
                            is AgentHomeAction.SteerQueuedMessage -> { requestExecutionNotifications(); agentState.steerQueuedMessage(action.id) }
                            is AgentHomeAction.RecallQueuedMessage -> agentState.recallQueuedMessage(action.id, action.currentDraftText)
                            is AgentHomeAction.RemoveQueuedMessage -> agentState.removeQueuedMessage(action.id)
                            AgentHomeAction.StopRun -> agentState.stopCurrentRun()
                            is AgentHomeAction.ImageAttached -> agentState.attachImage(action.uri)
                            is AgentHomeAction.VideoAttached -> agentState.attachVideo(action.uri)
                            is AgentHomeAction.RemoveImage -> agentState.removePendingImage(action.id)
                            is AgentHomeAction.FilesAttached -> agentState.attachFiles(action.uris)
                            is AgentHomeAction.FolderAttached -> agentState.attachFolder(action.uri)
                            is AgentHomeAction.FilePathAttached -> agentState.attachFilePath(action.path)
                            is AgentHomeAction.RemoveFileReference ->
                                agentState.removePendingFileReference(action.id)
                            is AgentHomeAction.EditMessage -> agentState.beginMessageEdit(action.id)
                            AgentHomeAction.CancelMessageEdit -> agentState.cancelMessageEdit()
                            is AgentHomeAction.DeleteMessage -> {
                                // 只删这一条：不再按轮次边界计算影响，后面的对话保持不动。
                                messageDeleteTarget = MessageMutationTarget(action.id, 0)
                            }
                            is AgentHomeAction.DeleteTurn -> {
                                val impact = agentState.messageRevisionImpact(action.id)
                                messageTurnDeleteTarget = MessageMutationTarget(action.id, impact?.laterTurnCount ?: 0)
                            }
                            is AgentHomeAction.RegenerateMessage -> {
                                val impact = agentState.messageRevisionImpact(action.id)
                                val isRoleplayRewrite = agentState.homeState.roleplay != null &&
                                    agentState.homeState.messages.any { it.id == action.id && it is AgentMessageUi }
                                if (isRoleplayRewrite || impact?.laterTurnCount == 0) {
                                    agentState.regenerateMessage(action.id)
                                } else if (impact != null) {
                                    messageRegenerateTarget = MessageMutationTarget(action.id, impact.laterTurnCount)
                                }
                            }
                            is AgentHomeAction.BranchConversation ->
                                agentState.branchConversation(action.conversationId, action.messageId)
                            is AgentHomeAction.SelectReplyCandidate -> agentState.selectReplyCandidate(action.id, action.index)
                            AgentHomeAction.OpenTools -> pushRoute(AppRoute.Tools)
                            AgentHomeAction.OpenSkills -> pushRoute(AppRoute.Skills)
                            AgentHomeAction.OpenPermissions -> pushRoute(AppRoute.Permissions)
                            AgentHomeAction.OpenSystemEnhance -> pushRoute(AppRoute.SystemEnhance)
                            AgentHomeAction.OpenSettings -> pushRoute(AppRoute.Settings)
                            AgentHomeAction.OpenBrowser -> openConversationBrowser()
                            AgentHomeAction.ExpandRunTrace -> Unit
                        }
                    }
                    entry<AppRoute.Conversations> {
                        ConversationsScreen(
                            state = agentState.conversationPaneState,
                            onSelectConversation = { conversationId -> selectConversation(conversationId) },
                            onNewConversation = { projectId -> createConversation(projectId) },
                            onNewCharacterConversation = { switchTab(AppTab.Characters) },
                            onTogglePin = { conversation -> agentState.toggleConversationPin(conversation.id) },
                            onToggleMute = { conversation -> agentState.toggleConversationMute(conversation.id) },
                            onRename = { conversation -> conversationRenameTarget = conversation },
                            onDelete = { conversation -> conversationDeleteTarget = conversation },
                            onExport = { conversation ->
                                conversationExportTarget = conversation
                                conversationExportLauncher.launch(
                                    ConversationMarkdownExporter.defaultFileName(
                                        title = conversation.title.ifBlank { conversation.preview },
                                        fallback = resources.getString(R.string.conversation_export_default_name),
                                    ),
                                )
                            },
                            onMoveToProject = { conversation ->
                                moveToProjectRequest = MoveToProjectRequest(
                                    conversations = listOf(conversation),
                                    onCompleted = {},
                                )
                            },
                            onCreateProject = {
                                projectEditorRequest = ProjectEditorRequest(
                                    editingProject = null,
                                    openAfterCreate = true,
                                )
                            },
                            onRenameProject = { projectId ->
                                agentState.projects.firstOrNull { it.id == projectId }?.let { project ->
                                    projectEditorRequest = ProjectEditorRequest(
                                        editingProject = project,
                                        openAfterCreate = false,
                                    )
                                }
                            },
                            onDeleteProject = { projectId ->
                                agentState.projects.firstOrNull { it.id == projectId }?.let { project ->
                                    projectDeleteTarget = project
                                }
                            },
                        )
                    }
                    entry<AppRoute.Characters> {
                        CharactersTabScreen(
                            store = characterStore,
                            onOpenDetail = { characterId -> pushRoute(AppRoute.CharacterDetail(characterId)) },
                            onCreate = {
                                characterStore.prepareEditor(null)
                                pushRoute(AppRoute.CharacterEditor())
                            },
                            onStartConversation = { characterId ->
                                characterStore.startConversation(characterId) { binding, greeting ->
                                    agentState.startCharacterConversation(binding, greeting)
                                    closeConversationPane(animate = false)
                                    settingsDetailStack.clear()
                                    ensureConversationHome()
                                    navigationResetKey++
                                }
                            },
                        )
                    }
                    entry<AppRoute.Spaces> {
                        SpacesTabScreen(
                            viewModel = spacesViewModel,
                            onOpenSpace = { space ->
                                pushRoute(AppRoute.SpaceViewer(space.id))
                            },
                        )
                    }
                    entry<AppRoute.SpaceViewer> { route ->
                        LaunchedEffect(route.spaceId) { spacesViewModel.load() }
                        SpaceViewerScreen(
                            space = spacesViewModel.spaceById(route.spaceId),
                            loaded = spacesViewModel.loaded,
                            loadNotice = spacesViewModel.notice,
                            onBack = { popRoute() },
                            onDelete = { space -> spacesViewModel.delete(space) },
                        )
                    }
                    entry<AppRoute.Me> {
                        MeScreen(
                            context = context,
                            onNavigate = { route -> pushRoute(route) },
                            onBack = null,
                        )
                    }
                    entry<AppRoute.Settings> {
                        MeScreen(
                            context = context,
                            onNavigate = { route -> pushRoute(route) },
                            onBack = { popRoute() },
                        )
                    }
                    entry<AppRoute.SettingsGroup> { route ->
                        SettingsGroupScreen(
                            groupId = route.group,
                            onNavigate = { target -> pushRoute(target) },
                            onBack = { popRoute() },
                        )
                    }
                    entry<AppRoute.DefaultAssistantSettings> {
                        DefaultAssistantSettingsScreen(onBack = { popRoute() })
                    }
                    entry<AppRoute.Home>(swipeDismiss = activeSwipeDismiss) {
                        HomeChatTheme {
                            RoutedShell(route = AppRoute.Home, applyShellPadding = false) { shellPadding ->
                                val activeProject = agentState.currentConversationProject
                                val isBlankProjectDraft = activeProject != null &&
                                    agentState.homeState.messages.isEmpty() &&
                                    !agentState.homeState.hasEarlierMessages
                                // 平板常驻侧栏与聊天舞台并排同时可交互，不能复用窄屏模态抽屉状态抑制聊天区输入法避让。
                                AgentHomeScreen(
                                    state = agentState.homeState,
                                    modelPickerState = agentState.modelPickerState,
                                    commands = one.coing.app.ui.model.AgentCommands.build(
                                        skills = skills.skillsState.skills,
                                        modelSummary = stringResource(
                                            one.coing.app.R.string.command_model_summary,
                                        ),
                                        summaries = one.coing.app.ui.model.AgentCommands.BuiltInSummaries(
                                            newConversation = stringResource(one.coing.app.R.string.command_new_summary),
                                            clearConversation = stringResource(one.coing.app.R.string.command_clear_summary),
                                            rename = stringResource(one.coing.app.R.string.command_rename_summary),
                                            fluid = stringResource(one.coing.app.R.string.command_fluid_summary),
                                            status = stringResource(one.coing.app.R.string.command_status_summary),
                                            help = stringResource(one.coing.app.R.string.command_help_summary),
                                        ),
                                    ),
                                    isBranching = agentState.isBranchingCurrentConversation,
                                    conversationKey = agentState.conversationPaneState.selectedConversationId,
                                    onOpenCharacterEditor = { id ->
                                        pushRoute(AppRoute.CharacterEditor(id, returnToChat = true))
                                    },
                                    onOpenPersonaEditor = { pushRoute(AppRoute.CharacterPersona) },
                                    topInset = shellPadding.calculateTopPadding(),
                                    onAction = handleChatAction,
                                    isLoadingConversation = agentState.isLoadingConversation,
                                    conversationLoadFailed = agentState.conversationLoadFailed,
                                    historyLoadState = agentState.historyLoadState,
                                    isDrawerOpen = false,
                                    onBrowserCompanionVisibilityChanged = { visible ->
                                        // 侧栏已移除，宽屏不再折叠会话栏。
                                    },
                                    emptyContent = activeProject?.let { project ->
                                        { emptyModifier ->
                                            ProjectEmptyChatState(
                                                project = project,
                                                onEditProject = {
                                                    projectEditorRequest = ProjectEditorRequest(
                                                        editingProject = project,
                                                        openAfterCreate = false,
                                                    )
                                                },
                                                onOpenWorkspaceFiles = { pushRoute(AppRoute.Workspace) },
                                                onOpenTerminal = { openTerminal(project) },
                                                modifier = emptyModifier,
                                            )
                                        }
                                    },
                                    inputPlaceholderOverride = if (isBlankProjectDraft) {
                                        stringResource(R.string.project_hub_input_placeholder, activeProject.name)
                                    } else null,
                                )
                            }
                        }
                    }
                    entry<AppRoute.Browser> { route ->
                        // 保留已保存路由的恢复入口；新打开操作直接进入原生浏览器窗口。
                        LaunchedEffect(route) {
                            context.startActivity(AgentBrowserActivity.createIntent(context, route.sessionKey))
                            backStack.remove(route)
                            if (backStack.isEmpty()) backStack.add(AppRoute.Conversations)
                        }
                    }
                    entry<AppRoute.Terminal>(swipeDismiss = activeSwipeDismiss) {
                        LaunchedEffect(Unit) { requestExecutionNotifications() }
                        RoutedShell(route = AppRoute.Terminal) {
                            TerminalEntryScreen(
                                terminalStore = appViewModel.terminalStore,
                                consoleStore = appViewModel.consoleStore,
                                onOpenEnvironment = { pushRoute(AppRoute.LinuxEnvironment) },
                            )
                        }
                    }
                    entry<AppRoute.Workspace>(swipeDismiss = activeSwipeDismiss) {
                        CompositionLocalProvider(
                            LocalEnableTopBarBackButtonSemantics provides
                                (backStack.lastOrNull() == AppRoute.Workspace),
                        ) {
                            WorkspaceScreen(onBack = ::popRoute)
                        }
                    }
                    registerSecondaryEntries(
                        swipeDismiss = activeSwipeDismiss,
                        currentRoute = navigator::current,
                        onPush = { route -> pushRoute(route) },
                        onPop = ::popRoute,
                        onReplace = { route ->
                            suppressNavTransition = false
                            navigator.replace(route)
                        },
                        enableTopBarBackButtonSemantics = { route ->
                            backStack.lastOrNull() == route
                        },
                    )
            }
        }
        }
        }
        }
        if (showDock) {
            WeChatDock(
                selectedTab = activeTab,
                onSelectTab = { tab ->
                    if (tab == activeTab) popTabToRoot(tab) else switchTab(tab)
                },
                backdrop = dockBackdrop,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        }
        }

    val sceneBackdrop = currentGlassOverlayBackdrop()
    var retainedNotice by remember { mutableStateOf<String?>(null) }
    characterStore.notice?.let { retainedNotice = it }
    GlassDialog(
        show = characterStore.notice != null,
        backdrop = sceneBackdrop,
        title = stringResource(R.string.conversation_dock_characters),
        summary = retainedNotice,
        onDismissRequest = characterStore::dismissNotice,
        onDismissFinished = { if (characterStore.notice == null) retainedNotice = null },
    ) {
        GlassDialogButton(
            onClick = characterStore::dismissNotice,
            role = GlassDialogButtonRole.Normal,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.ui_misc_got_it),
                style = MiuixTheme.textStyles.button,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    var retainedRename by remember { mutableStateOf<ConversationSummaryUi?>(null) }
    conversationRenameTarget?.let { retainedRename = it }
    val renameInputState = remember(retainedRename?.id) {
        TextFieldState(retainedRename?.title.orEmpty())
    }
    GlassDialog(
        show = conversationRenameTarget != null,
        backdrop = sceneBackdrop,
        title = stringResource(R.string.conversation_rename_title),
        onDismissRequest = { conversationRenameTarget = null },
        onDismissFinished = { if (conversationRenameTarget == null) retainedRename = null },
    ) {
        Column {
            GlassTextField(
                state = renameInputState,
                lineLimits = TextFieldLineLimits.SingleLine,
                label = stringResource(R.string.conversation_rename_hint),
                modifier = Modifier.fillMaxWidth(),
            )
            DialogActions(
                confirmText = stringResource(R.string.action_save),
                confirmEnabled = renameInputState.text.isNotBlank() && retainedRename != null,
                onCancel = { conversationRenameTarget = null },
                onConfirm = {
                    retainedRename?.let { conversation ->
                        agentState.renameConversation(conversation.id, renameInputState.text.toString())
                    }
                    conversationRenameTarget = null
                },
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }

    var retainedDelete by remember { mutableStateOf<ConversationSummaryUi?>(null) }
    conversationDeleteTarget?.let { retainedDelete = it }
    val deleteMessage = stringResource(
        if (retainedDelete?.isActiveRun == true) {
            R.string.conversation_stop_and_delete_message
        } else {
            R.string.conversation_delete_message
        },
    )
    val deleteConfirmText = stringResource(
        if (retainedDelete?.isActiveRun == true) {
            R.string.conversation_stop_and_delete
        } else {
            R.string.action_delete
        },
    )
    GlassDialog(
        show = conversationDeleteTarget != null,
        backdrop = sceneBackdrop,
        title = stringResource(R.string.conversation_delete_title),
        summary = deleteMessage,
        onDismissRequest = { conversationDeleteTarget = null },
        onDismissFinished = { if (conversationDeleteTarget == null) retainedDelete = null },
    ) {
        DialogActions(
            confirmText = deleteConfirmText,
            destructive = true,
            onCancel = { conversationDeleteTarget = null },
            onConfirm = {
                retainedDelete?.let { conversation ->
                    if ((backStack.lastOrNull() as? AppRoute.Browser)?.sessionKey == conversation.id) {
                        popTabToRoot(activeTab)
                    }
                    agentState.deleteConversation(conversation.id)
                }
                conversationDeleteTarget = null
            },
        )
    }

    var retainedBatchDelete by remember { mutableStateOf<BatchConversationDeleteRequest?>(null) }
    conversationBatchDeleteTarget?.let { retainedBatchDelete = it }
    val batchDeleteCount = retainedBatchDelete?.conversations?.size ?: 0
    val batchHasActiveRun = retainedBatchDelete?.conversations?.any { it.isActiveRun } == true
    val batchDeleteSummary = if (batchDeleteCount > 0) {
        pluralStringResource(
            if (batchHasActiveRun) {
                R.plurals.conversation_batch_delete_active_body
            } else {
                R.plurals.conversation_batch_delete_body
            },
            batchDeleteCount,
            batchDeleteCount,
        )
    } else {
        ""
    }
    GlassDialog(
        show = conversationBatchDeleteTarget != null,
        backdrop = sceneBackdrop,
        title = pluralStringResource(
            R.plurals.conversation_batch_delete_title,
            batchDeleteCount.coerceAtLeast(1),
            batchDeleteCount,
        ),
        summary = batchDeleteSummary,
        onDismissRequest = { conversationBatchDeleteTarget = null },
        onDismissFinished = { if (conversationBatchDeleteTarget == null) retainedBatchDelete = null },
    ) {
        DialogActions(
            confirmText = stringResource(
                if (batchHasActiveRun) {
                    R.string.conversation_stop_and_delete
                } else {
                    R.string.action_delete
                },
            ),
            destructive = true,
            onCancel = { conversationBatchDeleteTarget = null },
            onConfirm = {
                retainedBatchDelete?.let { request ->
                    val ids = request.conversations.mapTo(linkedSetOf()) { it.id }
                    if ((backStack.lastOrNull() as? AppRoute.Browser)?.sessionKey in ids) {
                        popTabToRoot(activeTab)
                    }
                    agentState.deleteConversations(ids)
                    request.onConfirmed()
                }
                conversationBatchDeleteTarget = null
            },
        )
    }

    var retainedDeleteMessage by remember { mutableStateOf<MessageMutationTarget?>(null) }
    messageDeleteTarget?.let { retainedDeleteMessage = it }
    GlassDialog(
        show = messageDeleteTarget != null,
        backdrop = sceneBackdrop,
        title = stringResource(R.string.conversation_delete_message_title),
        summary = stringResource(R.string.conversation_delete_single_body),
        onDismissRequest = { messageDeleteTarget = null },
        onDismissFinished = { if (messageDeleteTarget == null) retainedDeleteMessage = null },
    ) {
        DialogActions(
            confirmText = stringResource(R.string.action_delete),
            destructive = true,
            onCancel = { messageDeleteTarget = null },
            onConfirm = {
                retainedDeleteMessage?.let { target ->
                    agentState.deleteSingleMessage(target.messageId)
                }
                messageDeleteTarget = null
            },
        )
    }

    var retainedTurnDelete by remember { mutableStateOf<MessageMutationTarget?>(null) }
    messageTurnDeleteTarget?.let { retainedTurnDelete = it }
    val turnDeleteSummary = retainedTurnDelete?.let { target ->
        if (target.laterTurnCount == 0) {
            stringResource(R.string.conversation_delete_turn_body)
        } else {
            pluralStringResource(
                R.plurals.conversation_delete_later_turns,
                target.laterTurnCount,
                target.laterTurnCount,
            )
        }
    }
    GlassDialog(
        show = messageTurnDeleteTarget != null,
        backdrop = sceneBackdrop,
        title = stringResource(R.string.conversation_delete_turn_title),
        summary = turnDeleteSummary,
        onDismissRequest = { messageTurnDeleteTarget = null },
        onDismissFinished = { if (messageTurnDeleteTarget == null) retainedTurnDelete = null },
    ) {
        DialogActions(
            confirmText = stringResource(R.string.action_delete),
            destructive = true,
            onCancel = { messageTurnDeleteTarget = null },
            onConfirm = {
                retainedTurnDelete?.let { target ->
                    agentState.deleteMessageTurn(target.messageId)
                }
                messageTurnDeleteTarget = null
            },
        )
    }

    var retainedRegenerate by remember { mutableStateOf<MessageMutationTarget?>(null) }
    messageRegenerateTarget?.let { retainedRegenerate = it }
    val regenerateSummary = retainedRegenerate?.let { target ->
        if (target.laterTurnCount == 0) {
            stringResource(R.string.conversation_regenerate_current_turn)
        } else {
            pluralStringResource(
                R.plurals.conversation_regenerate_later_turns,
                target.laterTurnCount,
                target.laterTurnCount,
            )
        }
    }
    GlassDialog(
        show = messageRegenerateTarget != null,
        backdrop = sceneBackdrop,
        title = stringResource(R.string.conversation_regenerate_title),
        summary = regenerateSummary,
        onDismissRequest = { messageRegenerateTarget = null },
        onDismissFinished = { if (messageRegenerateTarget == null) retainedRegenerate = null },
    ) {
        DialogActions(
            confirmText = stringResource(R.string.action_regenerate),
            destructive = true,
            onCancel = { messageRegenerateTarget = null },
            onConfirm = {
                retainedRegenerate?.let { target ->
                    agentState.regenerateMessage(target.messageId)
                }
                messageRegenerateTarget = null
            },
        )
    }

    val activeEditor = projectEditorRequest
    ProjectEditorSheet(
        show = activeEditor != null,
        editingProject = activeEditor?.editingProject,
        onDismiss = { projectEditorRequest = null },
        onSave = { draft ->
            val request = projectEditorRequest
            projectEditorRequest = null
            if (request == null) return@ProjectEditorSheet
            val editing = request.editingProject
            if (editing == null) {
                agentState.createProject(
                    name = draft.name,
                    workingDirKind = draft.workingDirKind,
                    workingDirPath = draft.workingDirPath,
                    createDirIfMissing = draft.createDirIfMissing,
                    openAfterCreate = request.openAfterCreate,
                    moveConversationIds = request.moveConversationIdsAfterCreate,
                    onCreated = { created ->
                        if (request.openAfterCreate) {
                            settingsDetailStack.clear()
                            ensureConversationHome()
                            closeConversationPane(animate = false)
                        }
                        if (request.moveConversationIdsAfterCreate.isNotEmpty()) {
                            Toast.makeText(
                                context,
                                resources.getString(R.string.project_moved_toast, created.name),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                        request.onCompleted()
                    },
                )
            } else {
                agentState.updateProject(
                    project = editing.copy(
                        name = draft.name,
                        workingDirKind = draft.workingDirKind,
                        workingDirPath = draft.workingDirPath,
                    ),
                    createDirIfMissing = draft.createDirIfMissing,
                )
                request.onCompleted()
            }
        },
    )

    val activeMove = moveToProjectRequest
    val moveCurrentProjectId = activeMove?.conversations
        ?.map { it.projectId }
        ?.distinct()
        ?.singleOrNull()
    val moveCanRemove = activeMove?.conversations?.any { it.projectId != null } == true
    MoveToProjectSheet(
        show = activeMove != null,
        projects = agentState.conversationPaneState.projects,
        currentProjectId = moveCurrentProjectId,
        canRemoveFromProject = moveCanRemove,
        onDismiss = { moveToProjectRequest = null },
        onSelectProject = { targetProjectId ->
            val request = moveToProjectRequest
            moveToProjectRequest = null
            if (request == null) return@MoveToProjectSheet
            val ids = request.conversations.map { it.id }
            agentState.moveConversationsToProject(ids, targetProjectId)
            val targetName = agentState.projects.firstOrNull { it.id == targetProjectId }?.name
            if (!targetName.isNullOrBlank()) {
                Toast.makeText(
                    context,
                    resources.getString(R.string.project_moved_toast, targetName),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            request.onCompleted()
        },
        onRemoveFromProject = {
            val request = moveToProjectRequest
            moveToProjectRequest = null
            if (request == null) return@MoveToProjectSheet
            val ids = request.conversations.map { it.id }
            agentState.moveConversationsToProject(ids, null)
            Toast.makeText(
                context,
                resources.getString(R.string.project_removed_toast),
                Toast.LENGTH_SHORT,
            ).show()
            request.onCompleted()
        },
        onCreateProjectAndMove = {
            val request = moveToProjectRequest
            moveToProjectRequest = null
            if (request == null) return@MoveToProjectSheet
            projectEditorRequest = ProjectEditorRequest(
                editingProject = null,
                openAfterCreate = false,
                moveConversationIdsAfterCreate = request.conversations.map { it.id },
                onCompleted = request.onCompleted,
            )
        },
    )

    var retainedProjectDelete by remember { mutableStateOf<Project?>(null) }
    projectDeleteTarget?.let { retainedProjectDelete = it }
    GlassDialog(
        show = projectDeleteTarget != null,
        backdrop = sceneBackdrop,
        title = retainedProjectDelete?.let {
            stringResource(R.string.project_delete_confirm_title, it.name)
        }.orEmpty(),
        summary = stringResource(R.string.project_delete_confirm_message),
        onDismissRequest = { projectDeleteTarget = null },
        onDismissFinished = { if (projectDeleteTarget == null) retainedProjectDelete = null },
    ) {
        DialogActions(
            confirmText = stringResource(R.string.action_delete),
            destructive = true,
            onCancel = { projectDeleteTarget = null },
            onConfirm = {
                retainedProjectDelete?.let { project ->
                    agentState.deleteProject(project.id)
                }
                projectDeleteTarget = null
            },
        )
    }
}

private fun startActivityIfAvailable(context: Context, intent: Intent): Boolean =
    try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

private fun openAppDetailsSettings(context: Context) {
    startActivityIfAvailable(
        context,
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ),
    )
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private data class BatchConversationDeleteRequest(
    val conversations: List<ConversationSummaryUi>,
    val onConfirmed: () -> Unit,
)

private data class ProjectEditorRequest(
    val editingProject: Project?,
    val openAfterCreate: Boolean = true,
    val moveConversationIdsAfterCreate: List<String> = emptyList(),
    val onCompleted: () -> Unit = {},
)

private data class MoveToProjectRequest(
    val conversations: List<ConversationSummaryUi>,
    val onCompleted: () -> Unit,
)

private data class MessageMutationTarget(
    val messageId: String,
    val laterTurnCount: Int,
)

// 保持根路由被覆盖页 alpha 恒为 1f（由 NavDisplayEffects.dimAmount 统一叠加黑幕压暗）：
// 若对含 LayerBackdrop + AGSL 渐进模糊的首页施加 0.9~1.0 alpha，转场结束拆除离屏层会导致深色侧栏颜色/亮度轻微闪跳。
private val RootOpaqueSlideTransition: NavTransition = navGraphicsTransition(opaqueDepth = 1f) { scope ->
    val width = scope.layoutSize.width.toFloat()
    val d = scope.relativeDepth
    val rtl = scope.layoutDirection == LayoutDirection.Rtl
    if (d <= 0f) {
        translationX = ((if (rtl) -1f else 1f) * (-d).coerceIn(0f, 1f) * width).fastRoundToInt().toFloat()
    } else {
        translationX = (if (rtl) 1f else -1f) * d.coerceIn(0f, 1f) * width * 0.25f
    }
}

private val InstantNavTransition: NavTransition = navGraphicsTransition(
    opaqueDepth = 1f,
    dismissDirection = NavSwipeDirection.None,
    motion = NavMotion(
        programmatic = NavSettleSpec.Tween(durationMillis = 0, easing = LinearEasing),
    ),
) {}

private inline fun <reified T : AppRoute> NavEntryBuilder.secondaryEntry(
    swipeDismiss: NavSwipeDirection?,
    noinline showTopBarBackButton: (AppRoute) -> Boolean,
    noinline enableTopBarBackButtonSemantics: (AppRoute) -> Boolean = { true },
    noinline content: @Composable (T) -> Unit,
) {
    entry<T>(swipeDismiss = swipeDismiss) { route ->
        CompositionLocalProvider(
            LocalShowTopBarBackButton provides showTopBarBackButton(route),
            LocalEnableTopBarBackButtonSemantics provides enableTopBarBackButtonSemantics(route),
        ) {
            content(route)
        }
    }
}

internal fun AppRoute.isSettingsDetailRoute(): Boolean = when (this) {
    AppRoute.Home,
    AppRoute.Conversations,
    AppRoute.Spaces,
    is AppRoute.SpaceViewer,
    AppRoute.Me,
    is AppRoute.Browser,
    AppRoute.Terminal,
    AppRoute.Workspace,
    AppRoute.Settings,
    -> false

    AppRoute.Tools,
    AppRoute.WebToolsSettings,
    AppRoute.ImageGenSettings,
    AppRoute.ImageGenGallery,
    AppRoute.Skills,
    AppRoute.ScheduledTasks,
    is AppRoute.ScheduledTaskDetail,
    is AppRoute.ScheduledTaskEditor,
    AppRoute.Subagents,
    AppRoute.ConversationTitleSettings,
    AppRoute.AssistantOverlaySettings,
    AppRoute.Characters,
    is AppRoute.CharacterDetail,
    is AppRoute.CharacterEditor,
    AppRoute.CharacterPersona,
    is AppRoute.CharacterMemory,
    AppRoute.Permissions,
    AppRoute.SystemEnhance,
    AppRoute.AppearanceSettings,
    AppRoute.SpeechSettings,
    AppRoute.SpeechRecognition,
    AppRoute.SpeechSynthesis,
    AppRoute.SpeechOss,
    AppRoute.DataBackup,
    AppRoute.Memory,
    AppRoute.LinuxEnvironment,
    AppRoute.SharedFolders,
    is AppRoute.LinuxFiles,
    AppRoute.ModelProviders,
    AppRoute.CommunityCatalog,
    is AppRoute.CommunityCatalogProvider,
    AppRoute.McpServers,
    is AppRoute.McpServerDetail,
    AppRoute.McpServerHost,
    AppRoute.McpServerCalls,
    AppRoute.RemoteAgents,
    is AppRoute.ModelProviderDetail,
    is AppRoute.ModelProviderNew,
    is AppRoute.ModelEditor,
    is AppRoute.SpeechProviderEdit,
    is AppRoute.VideoProviderEdit,
    is AppRoute.SettingsGroup,
    AppRoute.DefaultAssistantSettings,
    -> true
}
