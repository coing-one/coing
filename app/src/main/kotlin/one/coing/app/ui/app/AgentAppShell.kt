package one.coing.app.ui.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import one.coing.app.R
import one.coing.app.data.model.TtsProvider
import one.coing.app.data.repository.SpeechSettingsRepository
import one.coing.app.ui.components.AdaptiveTopAppBar
import one.coing.app.ui.components.AgentTopBarChatHeader
import one.coing.app.ui.components.ChatImagePreviewHost
import one.coing.app.ui.components.LocalChatImagePreviewer
import one.coing.app.ui.components.RoleplayChatUi
import one.coing.app.ui.components.TopBarBackButton
import one.coing.app.ui.components.TopBarBackdrop
import one.coing.app.ui.components.TopLayer
import one.coing.app.ui.components.captureGlassBackdrop
import one.coing.app.ui.components.chat.WeChatBackIcon
import one.coing.app.ui.components.chat.WeChatMetrics
import one.coing.app.ui.components.chat.WeChatMoreIcon
import one.coing.app.ui.components.chat.WeChatPalette
import one.coing.app.ui.components.chat.rememberWeChatPalette
import one.coing.app.ui.components.chat.rememberWeChatUiEnabled
import one.coing.app.ui.components.currentGlassOverlayBackdrop
import one.coing.app.ui.components.pane.ConversationPaneState
import one.coing.app.ui.components.pane.ConversationSidePaneScaffold
import one.coing.app.ui.components.pane.LocalConversationPaneProgress
import one.coing.app.ui.components.progressiveTopBarBackdrop
import one.coing.app.ui.components.rememberGlassBackdrop
import one.coing.app.ui.layout.DockedConversationPaneMinWidth
import one.coing.app.ui.layout.rememberIsWideScreen
import one.coing.app.ui.layout.rememberWindowWidthDp
import one.coing.app.ui.model.AgentModelPickerUiState
import one.coing.app.ui.model.ConversationPaneUiState
import one.coing.app.ui.model.ConversationSummaryUi
import one.coing.app.ui.navigation.AppRoute
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import one.coing.app.ui.components.rememberSymbolVector
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Computer
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.GlobalVpn
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.NewMessage
import top.yukonga.miuix.kmp.icon.symbol.Sidebar
import top.yukonga.miuix.kmp.icon.symbol.VolumeOff
import top.yukonga.miuix.kmp.icon.symbol.VolumeUp
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Agent App 统一壳层。
 *
 * - 负责全局 Scaffold、状态栏/横向安全边距、顶层工具栏。
 * - 首页工具栏只保留历史入口与溢出菜单，保持聊天舞台干净。
 * - 非首页子路由统一提供返回按钮与标题，避免每个页面各自像独立设置页。
 * - Settings 由标准二级页骨架自己提供 TopAppBar，壳层在此路由不重复绘制。
 */
@Composable
internal fun AgentAppShell(
    currentRoute: AppRoute?,
    isCurrentRoute: Boolean,
    conversationPaneState: ConversationPaneUiState?,
    conversationPaneController: ConversationPaneState,
    onBack: () -> Unit,
    onSearchConversations: (String) -> Unit,
    onNewConversation: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenBrowser: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onConversationTogglePin: (ConversationSummaryUi) -> Unit,
    onConversationRename: (ConversationSummaryUi) -> Unit,
    onConversationExport: (ConversationSummaryUi) -> Unit,
    onConversationDelete: (ConversationSummaryUi) -> Unit,
    onConversationsDelete: (List<ConversationSummaryUi>, () -> Unit) -> Unit = { _, _ -> },
    onCreateProject: () -> Unit = {},
    onProjectNewConversation: (String) -> Unit = {},
    onProjectEdit: (String) -> Unit = {},
    onProjectDelete: (String) -> Unit = {},
    onOpenWorkspaceFiles: () -> Unit = {},
    onConversationMoveToProject: (ConversationSummaryUi) -> Unit = {},
    onConversationRemoveFromProject: (ConversationSummaryUi) -> Unit = {},
    onConversationsMoveToProject: (List<ConversationSummaryUi>, () -> Unit) -> Unit = { _, _ -> },
    onOpenScheduledTasks: () -> Unit = {},
    onOpenPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenModelProviders: () -> Unit,
    onOpenCharacters: () -> Unit = {},
    modifier: Modifier = Modifier,
    homeTitle: String? = null,
    homeCharacter: RoleplayChatUi? = null,
    homeModelPickerState: AgentModelPickerUiState? = null,
    isHomeStreaming: Boolean = false,
    hasPermissionAttention: Boolean = false,
    onHomeModelSelected: (String) -> Unit = {},
    onOpenCharacter: () -> Unit = {},
    onHomeNewConversationInContext: (() -> Unit)? = null,
    onEditCurrentProject: (() -> Unit)? = null,
    isDockedPaneExpanded: Boolean = true,
    onToggleDockedPane: (() -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val isDockedMode = conversationPaneState != null &&
        currentRoute is AppRoute.Home &&
        rememberWindowWidthDp() >= DockedConversationPaneMinWidth
    val paneScope = rememberCoroutineScope()
    val handleToggleConversationPane: () -> Unit = {
        if (isDockedMode && onToggleDockedPane != null) {
            onToggleDockedPane()
        } else {
            paneScope.launch {
                if (conversationPaneController.isOpen || conversationPaneController.isRevealed) {
                    conversationPaneController.close()
                } else {
                    conversationPaneController.open()
                }
            }
        }
    }

    val pageContent: @Composable () -> Unit = {
        // 首页顶栏高度固定，不参与折叠；未绑定顶栏的滚动行为会吞掉聊天列表的单向滑动。
        val scrollBehavior = if (currentRoute is AppRoute.Home) null else MiuixScrollBehavior()
        val pageBackdrop = rememberGlassBackdrop()
        val horizontalCutoutSides = LocalHorizontalCutoutSides.current
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Top + horizontalCutoutSides,
            ),
            topBar = {
                if (currentRoute !is AppRoute.Settings) {
                    AgentTopBar(
                        route = currentRoute,
                        isCurrentRoute = isCurrentRoute,
                        scrollBehavior = scrollBehavior,
                        backdrop = pageBackdrop,
                        onBack = onBack,
                        onOpenConversationPane = handleToggleConversationPane,
                        isDockedSidebarExpanded = isDockedMode && isDockedPaneExpanded,
                        onNewConversation = onHomeNewConversationInContext ?: onNewConversation,
                        onOpenTerminal = onOpenTerminal,
                        onOpenBrowser = onOpenBrowser,
                        homeTitle = homeTitle,
                        homeCharacter = homeCharacter,
                        homeModelPickerState = homeModelPickerState,
                        isHomeStreaming = isHomeStreaming,
                        onHomeModelSelected = onHomeModelSelected,
                        onOpenCharacter = onOpenCharacter,
                        onEditCurrentProject = onEditCurrentProject,
                    )
                }
            },
        ) { padding ->
            CompositionLocalProvider(LocalGlassPageBackdrop provides pageBackdrop) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .captureGlassBackdrop(pageBackdrop)
                        .then(
                            if (scrollBehavior != null) Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
                            else Modifier,
                        ),
                ) {
                    content(padding)
                }
            }
        }
    }

    val shellContent: @Composable () -> Unit = {
        if (conversationPaneState != null && currentRoute is AppRoute.Home) {
            ConversationSidePaneScaffold(
                state = conversationPaneState,
                paneState = conversationPaneController,
                backHandlerEnabled = isCurrentRoute,
                onSearchChange = onSearchConversations,
                onNewConversation = onNewConversation,
                onConversationSelected = onSelectConversation,
                onConversationTogglePin = onConversationTogglePin,
                onConversationRename = onConversationRename,
                onConversationExport = onConversationExport,
                onConversationDelete = onConversationDelete,
                onConversationsDelete = onConversationsDelete,
                onCreateProject = onCreateProject,
                onProjectNewConversation = onProjectNewConversation,
                onProjectEdit = onProjectEdit,
                onProjectDelete = onProjectDelete,
                onOpenWorkspaceFiles = onOpenWorkspaceFiles,
                onOpenTerminal = onOpenTerminal,
                onConversationMoveToProject = onConversationMoveToProject,
                onConversationRemoveFromProject = onConversationRemoveFromProject,
                onConversationsMoveToProject = onConversationsMoveToProject,
                onOpenSettings = onOpenSettings,
                onOpenModelProviders = onOpenModelProviders,
                onOpenCharacters = onOpenCharacters,
                onOpenScheduledTasks = onOpenScheduledTasks,
                onOpenPermissions = onOpenPermissions,
                hasPermissionAttention = hasPermissionAttention,
                dockedExpanded = isDockedPaneExpanded,
                onToggleDocked = onToggleDockedPane,
            ) {
                pageContent()
            }
        } else {
            pageContent()
        }
    }

    if (LocalChatImagePreviewer.current != null) {
        Box(modifier = modifier.fillMaxSize()) {
            shellContent()
        }
    } else {
        ChatImagePreviewHost(modifier = modifier) {
            shellContent()
        }
    }
}

@Composable
private fun AgentTopBar(
    route: AppRoute?,
    isCurrentRoute: Boolean,
    scrollBehavior: ScrollBehavior?,
    backdrop: Backdrop?,
    onBack: () -> Unit,
    onOpenConversationPane: () -> Unit,
    isDockedSidebarExpanded: Boolean,
    onNewConversation: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenBrowser: () -> Unit,
    homeTitle: String?,
    homeCharacter: RoleplayChatUi?,
    homeModelPickerState: AgentModelPickerUiState?,
    isHomeStreaming: Boolean,
    onHomeModelSelected: (String) -> Unit,
    onOpenCharacter: () -> Unit,
    onEditCurrentProject: (() -> Unit)? = null,
) {
    val isHome = route is AppRoute.Home
    if (isHome && homeModelPickerState != null) {
        val wechatEnabled = rememberWeChatUiEnabled(
            characterId = homeCharacter?.characterId,
            snapshotEnabled = homeCharacter?.wechatUiEnabled == true,
        )
        val wechatPalette = rememberWeChatPalette()
        if (wechatEnabled && homeCharacter != null) {
            // 微信顶栏：扁平、与聊天区同色、无横线；左按钮保持微信返回箭头
            // 外观，功能与普通模式一致展开会话侧栏；手势返回才回角色库。
            // 中只显示角色名、右横向「···」。
            // 模型切换收进长按标题，侧栏仍可从角色库/手势进入，功能不丢。
            WeChatTopBar(
                palette = wechatPalette,
                isCurrentRoute = isCurrentRoute,
                onOpenConversationPane = onOpenConversationPane,
                onOpenTerminal = onOpenTerminal,
                onOpenBrowser = onOpenBrowser,
                onEditCurrentProject = onEditCurrentProject,
            ) {
                AgentTopBarChatHeader(
                    conversationTitle = homeTitle,
                    character = homeCharacter,
                    state = homeModelPickerState,
                    isStreaming = isHomeStreaming,
                    onModelSelected = onHomeModelSelected,
                    onOpenCharacter = onOpenCharacter,
                    wechatNameOnly = true,
                    wechatTextColor = wechatPalette.text,
                )
            }
            return
        }
        HomeTopBar(
            backdrop = backdrop,
            isCurrentRoute = isCurrentRoute,
            onOpenConversationPane = onOpenConversationPane,
            isDockedSidebarExpanded = isDockedSidebarExpanded,
            onNewConversation = onNewConversation,
            onOpenTerminal = onOpenTerminal,
            onOpenBrowser = onOpenBrowser,
            onEditCurrentProject = onEditCurrentProject,
        ) { topBarBackdrop ->
            AgentTopBarChatHeader(
                conversationTitle = homeTitle,
                character = homeCharacter,
                state = homeModelPickerState,
                isStreaming = isHomeStreaming,
                onModelSelected = onHomeModelSelected,
                onOpenCharacter = onOpenCharacter,
                backdrop = topBarBackdrop,
            )
        }
        return
    }

    AdaptiveTopAppBar(
        title = titleForRoute(route),
        backdrop = backdrop,
        expandable = route !is AppRoute.Terminal && !rememberIsWideScreen(),
        scrollBehavior = scrollBehavior,
        navigationIcon = { TopBarBackButton(onClick = onBack) },
        actions = {},
    )
}

@Composable
private fun WeChatTopBar(
    palette: WeChatPalette,
    isCurrentRoute: Boolean,
    onOpenConversationPane: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenBrowser: () -> Unit,
    onEditCurrentProject: (() -> Unit)? = null,
    centerContent: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.chatBackground)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .padding(
                    horizontal = WeChatMetrics.TopBarHorizontalPaddingDp.dp,
                    vertical = WeChatMetrics.TopBarVerticalPaddingDp.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onOpenConversationPane,
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                Icon(
                    imageVector = WeChatBackIcon,
                    contentDescription = stringResource(R.string.action_conversation_history),
                    modifier = Modifier.size(WeChatMetrics.TopBarIconDp.dp),
                    tint = palette.iconTint,
                )
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                centerContent()
            }
            TopBarOverflowMenu(
                backdrop = null,
                isCurrentRoute = isCurrentRoute,
                onOpenTerminal = onOpenTerminal,
                onOpenBrowser = onOpenBrowser,
                wechatPalette = palette,
                onEditCurrentProject = onEditCurrentProject,
            )
        }
        // 真微信顶栏无横线，与聊天背景同色融为一体。
    }
}

@Composable
private fun HomeTopBar(
    backdrop: Backdrop?,
    isCurrentRoute: Boolean,
    onOpenConversationPane: () -> Unit,
    isDockedSidebarExpanded: Boolean,
    onNewConversation: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenBrowser: () -> Unit,
    onEditCurrentProject: (() -> Unit)? = null,
    centerContent: @Composable (Backdrop?) -> Unit,
) {
    val surfaceColor = MiuixTheme.colorScheme.surface
    val horizontalCutoutSides = LocalHorizontalCutoutSides.current
    val sidebarIconTint by animateColorAsState(
        targetValue = if (isDockedSidebarExpanded) {
            MiuixTheme.colorScheme.primary
        } else {
            MiuixTheme.colorScheme.onSurface
        },
        animationSpec = tween(durationMillis = 180),
        label = "HomeSidebarButtonTint",
    )
    val progressiveSource = progressiveTopBarBackdrop(backdrop)
    val bandBrush = remember(surfaceColor) { GlassTopAppBarDefaults.bandBrush(surfaceColor) }
    var backgroundCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val progressiveBackdrop = if (progressiveSource != null) {
        rememberLayerBackdrop(
            onDrawUnderlay = {
                val coordinates = backgroundCoordinates?.takeIf { it.isAttached }
                with(progressiveSource) { drawBackdrop(this@rememberLayerBackdrop, coordinates) }
            },
        )
    } else {
        null
    }
    val buttonBackdrop = progressiveBackdrop ?: backdrop
    val captureModifier = if (progressiveBackdrop != null) {
        Modifier
            .onGloballyPositioned { backgroundCoordinates = it }
            .layerBackdrop(progressiveBackdrop)
    } else {
        Modifier
    }

    TopBarBackdrop(
        progressiveBackdrop = progressiveSource,
        backgroundColor = surfaceColor,
        fallbackBrush = bandBrush,
        captureModifier = captureModifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout.only(horizontalCutoutSides))
                .windowInsetsPadding(WindowInsets.navigationBars.only(horizontalCutoutSides))
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
                .height(60.dp)
                .pointerInput(Unit) {
                    detectTapGestures { }
                }
                .padding(horizontal = GlassTopAppBarDefaults.HorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 展开侧栏的按钮随侧栏展开进度淡出：完全展开时不可见，收起时恢复。
            // 进度只在绘制阶段读取，不触发重组；展开态下舞台已有点击收起层与语义隔离兜底。
            // 淡出图层必须声明圆形形状并裁剪：graphicsLayer 默认是矩形图层，玻璃按钮
            // 自带的阴影/背板会按图层的矩形边界显形，在按钮底部留下一块正方形残影；
            // 改为 CircleShape + clip 后，阴影被裁进按钮的圆形轮廓、随 alpha 同步淡出，
            // 不再有矩形残影（按钮本体即圆形玻璃按钮，圆形与之同形）。
            val paneProgress = LocalConversationPaneProgress.current
            GlassIconButton(
                onClick = onOpenConversationPane,
                backdrop = buttonBackdrop,
                modifier = if (paneProgress != null) {
                    Modifier.graphicsLayer {
                        alpha = 1f - paneProgress()
                        shape = CircleShape
                        clip = true
                    }
                } else {
                    Modifier
                },
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Sidebar),
                    modifier = Modifier.size(28.dp),
                    tint = sidebarIconTint,
                    contentDescription = stringResource(R.string.action_conversation_history),
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                centerContent(buttonBackdrop)
            }
            GlassIconButton(
                onClick = onNewConversation,
                backdrop = buttonBackdrop,
                modifier = Modifier.padding(end = 6.dp),
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.NewMessage),
                    modifier = Modifier.size(28.dp),
                    tint = MiuixTheme.colorScheme.onSurface,
                    contentDescription = stringResource(R.string.action_new_conversation),
                )
            }
            TopBarOverflowMenu(
                backdrop = buttonBackdrop,
                isCurrentRoute = isCurrentRoute,
                onOpenTerminal = onOpenTerminal,
                onOpenBrowser = onOpenBrowser,
                onEditCurrentProject = onEditCurrentProject,
            )
        }
    }
}

@Composable
private fun TopBarOverflowMenu(
    backdrop: Backdrop?,
    isCurrentRoute: Boolean,
    onOpenTerminal: () -> Unit,
    onOpenBrowser: () -> Unit,
    wechatPalette: WeChatPalette? = null,
    onEditCurrentProject: (() -> Unit)? = null,
) {
    var showMenu by remember { mutableStateOf(false) }
    LaunchedEffect(isCurrentRoute) {
        if (!isCurrentRoute) showMenu = false
    }
    val moreAnchor = rememberGlassPopupAnchor()
    val scope = rememberCoroutineScope()
    val speechSettings by remember { SpeechSettingsRepository.settingsFlow() }.collectAsStateWithLifecycle(initialValue = null)
    val hasSpeechPlayback = speechSettings?.let { it.tts != TtsProvider.NONE } == true
    val autoReadEnabled = speechSettings?.chatAutoSpeak == true
    val openTerminalText = stringResource(R.string.action_open_terminal)
    val openBrowserText = stringResource(R.string.action_open_browser)
    val autoReadText = stringResource(
        if (autoReadEnabled) R.string.speech_disable_auto_read else R.string.speech_enable_auto_read,
    )
    val overlayBackdrop = currentGlassOverlayBackdrop() ?: backdrop

    if (wechatPalette != null) {
        // 微信顶栏右侧横向「···」，无圆形背板；菜单功能与原来一致。
        Box(
            modifier = Modifier
                .size(40.dp)
                .glassPopupAnchor(anchor = moreAnchor, cornerRadius = 6.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { showMenu = true },
                ),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Icon(
                imageVector = WeChatMoreIcon,
                modifier = Modifier
                    .size(WeChatMetrics.TopBarIconDp.dp)
                    .glassPopupAnchorContent(moreAnchor),
                tint = wechatPalette.iconTint,
                contentDescription = stringResource(R.string.action_more),
            )
        }
    } else {
        GlassIconButton(
            onClick = { showMenu = true },
            backdrop = backdrop,
            // 关阴影：默认 GlassShadows.Regular 的大半径软阴影会在圆钮底部积成阴影块
            // （用户 2026-12-10 圈注），只留玻璃材质与描边；弹窗锚点行为不受影响。
            shadow = null,
            modifier = Modifier.glassPopupAnchor(
                anchor = moreAnchor,
                cornerRadius = GlassTopAppBarDefaults.ButtonSize / 2,
                floating = true,
            ),
        ) {
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.More),
                modifier = Modifier
                    .size(28.dp)
                    .glassPopupAnchorContent(moreAnchor),
                tint = MiuixTheme.colorScheme.onSurface,
                contentDescription = stringResource(R.string.action_more),
            )
        }
    }

    if (isCurrentRoute) {
        TopLayer {
            GlassTransformPopup(
                show = showMenu,
                onDismissRequest = { showMenu = false },
                anchor = moreAnchor,
                backdrop = overlayBackdrop,
                anchorContent = {
                    if (wechatPalette != null) {
                        Icon(
                            imageVector = WeChatMoreIcon,
                            contentDescription = null,
                            modifier = Modifier.size(WeChatMetrics.TopBarIconDp.dp),
                            tint = wechatPalette.iconTint,
                        )
                    } else {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.More),
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            ) {
                if (onEditCurrentProject != null) {
                    GlassPopupItem(
                        text = stringResource(R.string.project_edit),
                        icon = rememberSymbolVector(MiuixIcons.Symbol.Edit),
                        onClick = {
                            showMenu = false
                            onEditCurrentProject()
                        },
                    )
                }
                GlassPopupItem(
                    text = openTerminalText,
                    icon = rememberSymbolVector(MiuixIcons.Symbol.Computer),
                    onClick = {
                        showMenu = false
                        onOpenTerminal()
                    },
                )
                GlassPopupItem(
                    text = openBrowserText,
                    icon = rememberSymbolVector(MiuixIcons.Symbol.GlobalVpn),
                    onClick = {
                        showMenu = false
                        onOpenBrowser()
                    },
                )
                if (hasSpeechPlayback) {
                    GlassPopupItem(
                        text = autoReadText,
                        icon = rememberSymbolVector(
                            if (autoReadEnabled) MiuixIcons.Symbol.VolumeUp else MiuixIcons.Symbol.VolumeOff,
                        ),
                        onClick = {
                            showMenu = false
                            speechSettings?.let { current ->
                                scope.launch {
                                    SpeechSettingsRepository.save(current.copy(chatAutoSpeak = !current.chatAutoSpeak))
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun titleForRoute(route: AppRoute?): String = when (route) {
    is AppRoute.Home, is AppRoute.Browser -> ""
    is AppRoute.Terminal -> stringResource(R.string.route_terminal)
    is AppRoute.Tools -> stringResource(R.string.route_tools)
    is AppRoute.WebToolsSettings -> stringResource(R.string.web_tools_settings_title)
    is AppRoute.ImageGenSettings -> stringResource(R.string.image_gen_settings_title)
    is AppRoute.ImageGenGallery -> stringResource(R.string.image_gen_gallery_title)
    is AppRoute.Skills -> stringResource(R.string.route_skills)
    is AppRoute.ScheduledTasks -> stringResource(R.string.route_scheduled_tasks)
    is AppRoute.ScheduledTaskDetail -> stringResource(R.string.route_scheduled_task_detail)
    is AppRoute.ScheduledTaskEditor -> stringResource(
        if (route.taskId.isNullOrBlank()) R.string.route_scheduled_task_new else R.string.route_scheduled_task_edit,
    )
    is AppRoute.Subagents -> stringResource(R.string.ui_misc_route_subagents)
    is AppRoute.RemoteAgents -> stringResource(R.string.route_remote_agents)
    is AppRoute.ConversationTitleSettings -> stringResource(R.string.conversation_title_settings_title)
    is AppRoute.AssistantOverlaySettings -> stringResource(R.string.assistant_overlay_settings_title)
    is AppRoute.Characters -> stringResource(R.string.conversation_dock_characters)
    is AppRoute.CharacterDetail -> stringResource(R.string.ui_misc_route_character_detail)
    is AppRoute.CharacterEditor -> stringResource(R.string.ui_misc_route_character_editor)
    is AppRoute.CharacterPersona -> stringResource(R.string.ui_misc_route_character_persona)
    is AppRoute.CharacterMemory -> stringResource(R.string.ui_misc_route_character_memory)
    is AppRoute.Permissions -> stringResource(R.string.route_permissions)
    is AppRoute.SystemEnhance -> stringResource(R.string.route_system_enhancements)
    is AppRoute.Settings -> stringResource(R.string.route_settings)
    is AppRoute.SpeechSettings -> stringResource(R.string.speech_settings_title)
    is AppRoute.SpeechRecognition -> stringResource(R.string.speech_recognition_title)
    is AppRoute.SpeechSynthesis -> stringResource(R.string.speech_synthesis_title)
    is AppRoute.SpeechOss -> stringResource(R.string.speech_oss_title)
    is AppRoute.AppearanceSettings -> stringResource(R.string.appearance_title)
    is AppRoute.DataBackup -> stringResource(R.string.data_backup_title)
    is AppRoute.Memory -> stringResource(R.string.route_memory)
    is AppRoute.LinuxEnvironment -> stringResource(R.string.route_linux_environment)
    is AppRoute.Workspace -> stringResource(R.string.capability_workspace)
    is AppRoute.SharedFolders -> stringResource(R.string.route_shared_folders)
    is AppRoute.LinuxFiles -> stringResource(R.string.route_linux_files)
    is AppRoute.ModelProviders -> stringResource(R.string.route_model_providers)
    is AppRoute.CommunityCatalog -> stringResource(R.string.catalog_i18n_title)
    is AppRoute.CommunityCatalogProvider -> stringResource(R.string.catalog_i18n_select_models)
    is AppRoute.McpServers -> stringResource(R.string.route_mcp_servers)
    is AppRoute.McpServerDetail -> stringResource(R.string.route_mcp_server_detail)
    is AppRoute.McpServerHost -> stringResource(R.string.mcp_host_title)
    is AppRoute.McpServerCalls -> stringResource(R.string.mcp_host_calls)
    is AppRoute.ModelProviderDetail -> stringResource(R.string.route_provider_details)
    is AppRoute.ModelProviderNew -> stringResource(R.string.route_new_provider)
    is AppRoute.ModelEditor -> stringResource(
        if (route.modelId.isNullOrBlank()) R.string.page_add_model_532a64 else R.string.page_edit_model_29e31e,
    )
    is AppRoute.SpeechProviderEdit -> stringResource(R.string.voice_provider_edit_speech)
    is AppRoute.VideoProviderEdit -> stringResource(R.string.voice_provider_edit_video)
    null -> stringResource(R.string.app_name)
}
