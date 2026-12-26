package one.coing.app.ui.components.chat

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LayerOutsets
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import one.coing.app.R
import one.coing.app.agent.browser.AgentBrowserSession
import one.coing.app.agent.browser.BrowserSessionSnapshot
import one.coing.app.agent.imagegen.ImageGenToolCatalog
import one.coing.app.agent.videogen.VideoGenToolCatalog
import one.coing.app.data.db.EtaDatabase
import one.coing.app.data.model.ReasoningEffort
import one.coing.app.data.repository.ConversationBranchBoundary
import one.coing.app.ui.components.SpeechAutoReadAloud
import one.coing.app.ui.components.SpeechPlaybackHost
import one.coing.app.ui.components.browser.BrowserCompanionPane
import one.coing.app.ui.components.browser.ChatBrowserDockStage
import one.coing.app.ui.components.currentGlassOverlayBackdrop
import one.coing.app.ui.layout.DockedConversationPaneMinWidth
import one.coing.app.ui.layout.MaxChatContentWidth
import one.coing.app.ui.layout.horizontalCutoutPadding
import one.coing.app.ui.layout.rememberFloatingBottomBarInsets
import one.coing.app.ui.layout.rememberWindowWidthDp
import one.coing.app.ui.markdown.StreamingMarkdownStateCache
import one.coing.app.ui.model.AgentChatMessageUi
import one.coing.app.ui.model.AgentContextUsageUi
import one.coing.app.ui.model.AgentMessageUi
import one.coing.app.ui.model.AgentModelPickerUiState
import one.coing.app.ui.model.ConversationHistoryLoadState
import one.coing.app.ui.model.InteractionMessageUi
import one.coing.app.ui.model.InteractionStatus
import one.coing.app.ui.model.LiveTurnUsageUi
import one.coing.app.ui.model.MessageEditUiState
import one.coing.app.ui.model.PendingFileReferenceUi
import one.coing.app.ui.model.PendingImageUi
import one.coing.app.ui.model.QueuedMessageUi
import one.coing.app.ui.model.RunTraceMessageUi
import one.coing.app.ui.model.SessionStatsPrefixState
import one.coing.app.ui.model.SuggestionChipsMessageUi
import one.coing.app.ui.model.SystemNoticeCode
import one.coing.app.ui.model.SystemNoticeMessageUi
import one.coing.app.ui.model.ThinkingMessageUi
import one.coing.app.ui.model.ToolActivityMessageUi
import one.coing.app.agent.voice.character.CharacterVoicePlaybackController
import one.coing.app.ui.model.ToolSummaryMessageUi
import one.coing.app.ui.model.UserMessageUi
import one.coing.app.ui.model.branchMessageOutline
import one.coing.app.ui.model.latestContextUsage
import one.coing.app.ui.model.MediaKind
import one.coing.app.ui.model.MediaMessageUi
import one.coing.app.ui.state.AgentConversationRevisionReducer
import one.coing.app.ui.state.CharacterVoiceBridge
import one.coing.app.ui.state.orderVoiceBeforeText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.glassPress
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ArrowDown
import top.yukonga.miuix.kmp.icon.symbol.Computer
import top.yukonga.miuix.kmp.icon.symbol.GlobalVpn
import top.yukonga.miuix.kmp.icon.symbol.Rocket
import top.yukonga.miuix.kmp.icon.symbol.Scan
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import one.coing.app.ui.components.CharacterAvatar
import one.coing.app.ui.components.LocalAgentBrowserSession
import one.coing.app.ui.components.LocalRoleplayChat
import one.coing.app.ui.components.captureGlassBackdrop
import one.coing.app.ui.components.color
import one.coing.app.ui.components.rememberGlassBackdrop
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * 聊天主体：消息流 + 底部输入框。
 *
 * AI 对话使用正向时间线：第一条消息从对话区顶部开始，后续回复顺序向下追加。
 * 空 assistant 占位不参与布局，避免刚发送时出现一个无内容消息节点。
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun AgentChatBody(
    messages: List<AgentChatMessageUi>,
    conversationId: String = "",
    modelPickerState: AgentModelPickerUiState,
    isCompacting: Boolean,
    isBranching: Boolean,
    input: String,
    isStreaming: Boolean,
    reasoningEffort: ReasoningEffort,
    availableReasoningEfforts: List<ReasoningEffort>,
    pendingImages: List<PendingImageUi>,
    pendingFileReferences: List<PendingFileReferenceUi>,
    queuedMessages: List<QueuedMessageUi> = emptyList(),
    commands: List<one.coing.app.ui.model.AgentCommand> = emptyList(),
    inputSyncVersion: Int = 0,
    focusInputOnSync: Boolean = true,
    messageEdit: MessageEditUiState?,
    onReasoningEffortChange: (ReasoningEffort) -> Unit,
    onCompactContext: () -> Unit,
    canCompactContext: Boolean,
    onModelSelected: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onInterruptAndSubmit: (String) -> Unit = onSubmit,
    onSteerQueuedMessage: (String) -> Unit = {},
    onRecallQueuedMessage: (String, String) -> Unit = { _, _ -> },
    onRemoveQueuedMessage: (String) -> Unit = {},
    onStop: () -> Unit,
    onAttachImage: (String) -> Unit,
    onAttachVideo: (String) -> Unit,
    onRemoveImage: (String) -> Unit,
    onAttachFiles: (List<String>) -> Unit,
    onAttachFolder: (String) -> Unit,
    onAttachFilePath: (String) -> Unit,
    onRemoveFileReference: (String) -> Unit,
    onEditMessage: (String) -> Unit,
    onCancelMessageEdit: () -> Unit,
    onDeleteMessage: (String) -> Unit,
    onDeleteTurn: (String) -> Unit = {},
    onRegenerateMessage: (String) -> Unit,
    onBranchMessage: (String) -> Unit,
    onSelectReplyCandidate: (String, Int) -> Unit,
    onSuggestionClick: (String) -> Unit,
    onRunTraceClick: () -> Unit,
    onOpenBrowser: () -> Unit,
    onBrowserCompanionVisibilityChanged: (Boolean) -> Unit = {},
    hasEarlierMessages: Boolean = false,
    messageStartIndex: Int = 0,
    conversationCreatedAtMillis: Long = 0L,
    earlierStatsPrefix: SessionStatsPrefixState = SessionStatsPrefixState.Empty,
    liveTurnUsage: LiveTurnUsageUi? = null,
    historyLoadState: ConversationHistoryLoadState = ConversationHistoryLoadState.Idle,
    onLoadEarlierMessages: () -> Unit = {},
    onHistoryViewportChanged: (Boolean) -> Unit = {},
    isDrawerOpen: Boolean = false,
    topInset: Dp = 0.dp,
    emptyContent: (@Composable (Modifier) -> Unit)? = null,
    inputPlaceholderOverride: String? = null,
    modifier: Modifier = Modifier,
) {
    val hiddenVoiceTextIds by CharacterVoiceBridge.hiddenTextIds.collectAsStateWithLifecycle()
    val visibleMessages = remember(
        messages,
        messageEdit?.targetMessageId,
        messageEdit?.preserveFollowingMessages,
        hiddenVoiceTextIds,
    ) {
        orderVoiceBeforeText(
            AgentConversationRevisionReducer.visibleMessagesForEdit(
                messages = messages,
                targetMessageId = messageEdit?.takeUnless { it.preserveFollowingMessages }?.targetMessageId,
            ).filterNot { message ->
                (message is AgentMessageUi && message.content.isBlank()) ||
                    (message is AgentMessageUi && "voice-${message.id}" in hiddenVoiceTextIds)
            },
        )
    }
    // 轮次导航读全库用户消息：消息本身是分页加载的，按已加载消息切轮次会少算前面的轮。
    val appContext = LocalContext.current.applicationContext
    var allTurns by remember(conversationId) { mutableStateOf<List<ChatTurnEntry>>(emptyList()) }
    LaunchedEffect(conversationId, isStreaming) {
        if (conversationId.isBlank()) return@LaunchedEffect
        val digests = withContext(Dispatchers.IO) {
            runCatching {
                EtaDatabase.get(appContext).conversationDao().userMessageDigests(conversationId)
            }.getOrDefault(emptyList())
        }
        allTurns = digests.mapIndexed { index, digest ->
            ChatTurnEntry(
                index = index + 1,
                firstMessageId = digest.id,
                preview = digest.content.trim(),
                timestampMillis = digest.createdAt,
            )
        }
    }
    val initialScrollIndex = remember {
        visibleMessages.toTimelineEntries().size + if (hasEarlierMessages) 1 else 0
    }
    val scrollState = rememberLazyListState(initialFirstVisibleItemIndex = initialScrollIndex)
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val isKeyboardVisible = imeBottomPx > 0
    val wechat = LocalWeChatChat.current
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(conversationId) {
        CharacterVoicePlaybackController.stop()
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) CharacterVoicePlaybackController.stop()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val browserSession = LocalAgentBrowserSession.current
    val browserSnapshot = browserSession?.snapshots?.collectAsStateWithLifecycle()?.value
        ?: BrowserSessionSnapshot()
    val windowWidthDp = rememberWindowWidthDp()
    val isCompanionSupported = windowWidthDp >= DockedConversationPaneMinWidth
    var companionDismissed by rememberSaveable(browserSession.hashCode()) { mutableStateOf(false) }
    var companionHadStreaming by remember(browserSession) { mutableStateOf(isStreaming) }
    var companionActiveInTurn by remember(browserSession) { mutableStateOf(browserSnapshot.isAgentActive) }
    LaunchedEffect(isStreaming) {
        if (isStreaming) {
            companionActiveInTurn = browserSnapshot.isAgentActive || browserSnapshot.needsUserAttention
        }
    }
    LaunchedEffect(browserSnapshot.isAgentActive, browserSnapshot.needsUserAttention) {
        if (browserSnapshot.isAgentActive || browserSnapshot.needsUserAttention) {
            companionActiveInTurn = true
            companionDismissed = false
        }
    }
    LaunchedEffect(
        isCompanionSupported,
        isStreaming,
        browserSnapshot.available,
        browserSnapshot.isUserControlling,
        browserSnapshot.needsUserAttention,
    ) {
        if (!isCompanionSupported || browserSession == null) return@LaunchedEffect
        if (isStreaming) {
            companionHadStreaming = true
            return@LaunchedEffect
        }
        if (!companionHadStreaming || !browserSnapshot.available) return@LaunchedEffect
        if (browserSnapshot.isUserControlling || browserSnapshot.needsUserAttention) {
            browserSession.setIdlePaused(false)
            companionHadStreaming = false
            return@LaunchedEffect
        }
        if (companionActiveInTurn) {
            delay(1_100L)
        }
        companionDismissed = true
        companionHadStreaming = false
        companionActiveInTurn = false
        delay(280L)
        browserSession.setIdlePaused(true)
        delay(90_000L)
        browserSession.releaseIdlePageAsync()
    }
    // 微信模式不挂浏览器伴随窗格，避免挤压微信界面。
    val showCompanionPane = wechat == null && isCompanionSupported &&
        browserSession != null &&
        browserSnapshot.available &&
        !companionDismissed &&
        (companionActiveInTurn || browserSnapshot.isAgentActive || browserSnapshot.isUserControlling || browserSnapshot.needsUserAttention)
    LaunchedEffect(showCompanionPane) {
        onBrowserCompanionVisibilityChanged(showCompanionPane)
    }
    val contextUsage = remember(messages, earlierStatsPrefix, liveTurnUsage, modelPickerState.selectedModel) {
        latestContextUsage(
            messages = messages,
            selectedModel = modelPickerState.selectedModel,
            earlierStatsPrefix = earlierStatsPrefix,
            liveTurnUsage = liveTurnUsage,
        )
    }
    val currentBrowserMessageId = remember(
        visibleMessages,
        browserSnapshot.available,
        browserSnapshot.lastAgentRunId,
        browserSnapshot.lastAgentToolCallId,
    ) {
        val runId = browserSnapshot.lastAgentRunId
        val toolCallId = browserSnapshot.lastAgentToolCallId
        if (!browserSnapshot.available || runId == null || toolCallId == null) {
            null
        } else {
            visibleMessages.lastOrNull { message ->
                message is ToolActivityMessageUi &&
                    message.toolName == "browser_use" &&
                    message.id.startsWith("$runId-tool-") &&
                    message.id.endsWith("-$toolCallId")
            }?.id
        }
    }
    var sentFromKeyboard by remember { mutableStateOf(false) }
    var keepBottomAnchored by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(isStreaming) {
        if (isStreaming && sentFromKeyboard) {
            keyboard?.hide()
            sentFromKeyboard = false
        }
    }

    LaunchedEffect(isDrawerOpen) {
        if (isDrawerOpen) {
            keyboard?.hide()
        }
    }

    SpeechPlaybackHost {
        SpeechAutoReadAloud(messages = messages, isStreaming = isStreaming)
        Row(modifier = modifier.fillMaxSize()) {
            AgentChatScaffold(
                visibleMessages = visibleMessages,
                hasMessages = visibleMessages.isNotEmpty() || hasEarlierMessages,
                scrollState = scrollState,
                input = input,
                modelPickerState = modelPickerState,
                isCompacting = isCompacting,
                isBranching = isBranching,
                isDrawerOpen = isDrawerOpen,
                contextUsage = contextUsage,
                isStreaming = isStreaming,
                reasoningEffort = reasoningEffort,
                availableReasoningEfforts = availableReasoningEfforts,
                pendingImages = pendingImages,
                pendingFileReferences = pendingFileReferences,
                queuedMessages = queuedMessages,
                commands = commands,
                inputSyncVersion = inputSyncVersion,
                focusInputOnSync = focusInputOnSync,
                messageEdit = messageEdit,
                showEmptySuggestions = !isKeyboardVisible,
                keepBottomAnchored = keepBottomAnchored,
                onBottomAnchorChanged = { keepBottomAnchored = it },
                onSubmit = { text ->
                    sentFromKeyboard = true
                    // 发送即重新锚定底部：用户从历史上方直接发送时，同帧内 isStreaming 与
                    // 新消息一起到位，立即回到底部并恢复后续的流式平滑跟底。
                    keepBottomAnchored = true
                    onSubmit(text)
                },
                onInterruptAndSubmit = { text ->
                    sentFromKeyboard = true
                    keepBottomAnchored = true
                    onInterruptAndSubmit(text)
                },
                onSteerQueuedMessage = { id ->
                    keepBottomAnchored = true
                    onSteerQueuedMessage(id)
                },
                onRecallQueuedMessage = onRecallQueuedMessage,
                onRemoveQueuedMessage = onRemoveQueuedMessage,
                onReasoningEffortChange = onReasoningEffortChange,
                onCompactContext = onCompactContext,
                canCompactContext = canCompactContext,
                onModelSelected = onModelSelected,
                onStop = onStop,
                onAttachImage = onAttachImage,
                onAttachVideo = onAttachVideo,
                onRemoveImage = onRemoveImage,
                onAttachFiles = onAttachFiles,
                onAttachFolder = onAttachFolder,
                onAttachFilePath = onAttachFilePath,
                onRemoveFileReference = onRemoveFileReference,
                onEditMessage = onEditMessage,
                onCancelMessageEdit = onCancelMessageEdit,
                onDeleteMessage = onDeleteMessage,
                onDeleteTurn = onDeleteTurn,
                allTurns = allTurns,
                onRegenerateMessage = onRegenerateMessage,
                onBranchMessage = onBranchMessage,
                onSelectReplyCandidate = onSelectReplyCandidate,
                onSuggestionClick = onSuggestionClick,
                onRunTraceClick = onRunTraceClick,
                onOpenBrowser = {
                    if (isCompanionSupported && browserSession != null && browserSnapshot.available && companionDismissed) {
                        companionDismissed = false
                    } else {
                        onOpenBrowser()
                    }
                },
                browserSession = browserSession,
                browserSnapshot = browserSnapshot,
                isKeyboardVisible = isKeyboardVisible,
                suppressedByCompanionPane = showCompanionPane,
                currentBrowserMessageId = currentBrowserMessageId,
                conversationCreatedAtMillis = conversationCreatedAtMillis,
                hasEarlierMessages = hasEarlierMessages,
                messageStartIndex = messageStartIndex,
                historyLoadState = historyLoadState,
                onLoadEarlierMessages = onLoadEarlierMessages,
                onHistoryViewportChanged = onHistoryViewportChanged,
                topInset = topInset,
                emptyContent = emptyContent,
                inputPlaceholderOverride = inputPlaceholderOverride,
                modifier = Modifier.weight(1f),
            )
            if (isCompanionSupported && browserSession != null) {
                val companionWidth = (windowWidthDp * 0.44f).coerceIn(380.dp, 540.dp)
                AnimatedVisibility(
                    visible = showCompanionPane,
                    enter = fadeIn(tween(180)) + expandHorizontally(
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                        expandFrom = Alignment.End,
                    ),
                    exit = fadeOut(tween(140)) + shrinkHorizontally(
                        animationSpec = spring(dampingRatio = 0.92f, stiffness = 460f),
                        shrinkTowards = Alignment.End,
                    ),
                ) {
                    BrowserCompanionPane(
                        session = browserSession,
                        snapshot = browserSnapshot,
                        topInset = topInset,
                        onOpenFullBrowser = onOpenBrowser,
                        onDismiss = {
                            browserSession.setInlineUserControl(false)
                            companionDismissed = true
                            if (!isStreaming && !browserSnapshot.isAgentActive) {
                                browserSession.releaseIdlePageAsync()
                            }
                        },
                        modifier = Modifier.width(companionWidth),
                    )
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun AgentChatScaffold(
    visibleMessages: List<AgentChatMessageUi>,
    hasMessages: Boolean,
    scrollState: LazyListState,
    input: String,
    modelPickerState: AgentModelPickerUiState,
    isCompacting: Boolean,
    isBranching: Boolean,
    isDrawerOpen: Boolean,
    contextUsage: AgentContextUsageUi,
    isStreaming: Boolean,
    reasoningEffort: ReasoningEffort,
    availableReasoningEfforts: List<ReasoningEffort>,
    pendingImages: List<PendingImageUi>,
    pendingFileReferences: List<PendingFileReferenceUi>,
    queuedMessages: List<QueuedMessageUi>,
    commands: List<one.coing.app.ui.model.AgentCommand> = emptyList(),
    inputSyncVersion: Int,
    focusInputOnSync: Boolean,
    messageEdit: MessageEditUiState?,
    showEmptySuggestions: Boolean,
    keepBottomAnchored: Boolean,
    onBottomAnchorChanged: (Boolean) -> Unit,
    onSubmit: (String) -> Unit,
    onInterruptAndSubmit: (String) -> Unit,
    onSteerQueuedMessage: (String) -> Unit,
    onRecallQueuedMessage: (String, String) -> Unit,
    onRemoveQueuedMessage: (String) -> Unit,
    onReasoningEffortChange: (ReasoningEffort) -> Unit,
    onCompactContext: () -> Unit,
    canCompactContext: Boolean,
    onModelSelected: (String) -> Unit,
    onStop: () -> Unit,
    onAttachImage: (String) -> Unit,
    onAttachVideo: (String) -> Unit,
    onRemoveImage: (String) -> Unit,
    onAttachFiles: (List<String>) -> Unit,
    onAttachFolder: (String) -> Unit,
    onAttachFilePath: (String) -> Unit,
    onRemoveFileReference: (String) -> Unit,
    onEditMessage: (String) -> Unit,
    onCancelMessageEdit: () -> Unit,
    onDeleteMessage: (String) -> Unit,
    onDeleteTurn: (String) -> Unit,
    allTurns: List<ChatTurnEntry>,
    onRegenerateMessage: (String) -> Unit,
    onBranchMessage: (String) -> Unit,
    onSelectReplyCandidate: (String, Int) -> Unit,
    onSuggestionClick: (String) -> Unit,
    onRunTraceClick: () -> Unit,
    onOpenBrowser: () -> Unit,
    browserSession: AgentBrowserSession?,
    browserSnapshot: BrowserSessionSnapshot,
    isKeyboardVisible: Boolean,
    suppressedByCompanionPane: Boolean,
    currentBrowserMessageId: String?,
    conversationCreatedAtMillis: Long,
    hasEarlierMessages: Boolean,
    messageStartIndex: Int,
    historyLoadState: ConversationHistoryLoadState,
    onLoadEarlierMessages: () -> Unit,
    onHistoryViewportChanged: (Boolean) -> Unit,
    topInset: Dp,
    emptyContent: (@Composable (Modifier) -> Unit)? = null,
    inputPlaceholderOverride: String? = null,
    modifier: Modifier = Modifier,
) {
    val chatBackdrop = rememberGlassBackdrop()
    // 微信模式：聊天区背景色/背景图与长按空白区设置背景。长按只挂在背景层，
    // 消息气泡的长按菜单与文本选择在子层先消费手势，列表滚动是拖动、与长按不冲突。
    val wechat = LocalWeChatChat.current
    // 操作行显隐统一状态：长按气泡显示，3 秒自动收起；滚动/新消息到达时收起不串扰。
    val revealState = remember(wechat?.characterId) { WeChatActionRevealState() }
    // 微信长按菜单浮层的实测可视区（窗口坐标 px），由下方内容容器 + insets/IME/顶栏/输入栏计算。
    val actionMenuVisibleArea = remember { WeChatActionMenuVisibleArea() }
    LaunchedEffect(revealState.revealSerial) {
        if (revealState.revealSerial > 0) {
            delay(WeChatMetrics.ActionRevealMillis)
            revealState.hide()
        }
    }
    LaunchedEffect(scrollState.isScrollInProgress) {
        if (scrollState.isScrollInProgress) revealState.hide()
    }
    LaunchedEffect(visibleMessages.size, isStreaming) {
        if (isStreaming) revealState.hide()
    }
    val context = LocalContext.current
    val backgroundScope = rememberCoroutineScope()
    var backgroundVersion by remember(wechat?.characterId) { mutableIntStateOf(0) }
    var showBackgroundMenu by remember(wechat?.characterId) { mutableStateOf(false) }
    val backgroundPath = remember(wechat?.characterId, backgroundVersion) {
        wechat?.let { WeChatBackgroundStore.pathIfExists(context, it.characterId) }
    }
    val backgroundBitmap = backgroundPath?.let { rememberChatImageBitmap(it, maxDimensionPx = 1600) }
    // 背景长按避让气泡长按：气泡长按会先记录时刻，背景菜单延迟打开并复查，
    // 600ms 内有气泡长按则不弹背景菜单。上一轮长按挂在背景层被 LazyColumn
    // 覆盖导致空白区不灵，这次挂到列表本身（见 AgentConversationMessages）。
    val requestBackgroundMenu: () -> Unit = {
        backgroundScope.launch {
            delay(180)
            if (SystemClock.elapsedRealtime() - revealState.lastBubbleLongPressAtMillis > 600) {
                showBackgroundMenu = true
            }
        }
    }
    val backgroundPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        val characterId = wechat?.characterId ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            backgroundScope.launch {
                val copied = withContext(Dispatchers.IO) {
                    WeChatBackgroundStore.copyFromUri(context, characterId, uri)
                }
                if (copied) backgroundVersion += 1
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = wechat?.palette?.chatBackground ?: Color.Transparent,
        contentWindowInsets = WindowInsets(
            left = 0.dp,
            top = 0.dp,
            right = 0.dp,
            bottom = 0.dp,
        ),
        bottomBar = {
            val isStreamingReplyText = isStreaming && visibleMessages.lastOrNull() is AgentMessageUi
            AgentChatBottomBar(
                input = input,
                imeAvoidanceEnabled = !isDrawerOpen,
                isCompacting = isCompacting,
                contextUsage = contextUsage,
                showContextUsage = hasMessages,
                isStreaming = isStreaming,
                isStreamingReplyText = isStreamingReplyText,
                reasoningEffort = reasoningEffort,
                availableReasoningEfforts = availableReasoningEfforts,
                pendingImages = pendingImages,
                pendingFileReferences = pendingFileReferences,
                queuedMessages = queuedMessages,
                commands = commands,
                modelGroups = modelPickerState.providerGroups,
                onModelSelected = onModelSelected,
                inputSyncVersion = inputSyncVersion,
                focusInputOnSync = focusInputOnSync,
                messageEdit = messageEdit,
                glassBackdrop = chatBackdrop,
                onSubmit = onSubmit,
                onInterruptAndSubmit = onInterruptAndSubmit,
                onSteerQueuedMessage = onSteerQueuedMessage,
                onRecallQueuedMessage = onRecallQueuedMessage,
                onRemoveQueuedMessage = onRemoveQueuedMessage,
                onReasoningEffortChange = onReasoningEffortChange,
                onCompactContext = onCompactContext,
                canCompactContext = canCompactContext,
                onStop = onStop,
                onAttachImage = onAttachImage,
                onAttachVideo = onAttachVideo,
                onRemoveImage = onRemoveImage,
                onAttachFiles = onAttachFiles,
                onAttachFolder = onAttachFolder,
                onAttachFilePath = onAttachFilePath,
                onRemoveFileReference = onRemoveFileReference,
                onCancelMessageEdit = onCancelMessageEdit,
                browserSession = browserSession,
                browserSnapshot = browserSnapshot,
                isKeyboardVisible = isKeyboardVisible,
                suppressedByCompanionPane = suppressedByCompanionPane,
                onOpenBrowser = onOpenBrowser,
                placeholderOverride = inputPlaceholderOverride,
            )
        },
    ) { innerPadding ->
        val bottomPadding = innerPadding.calculateBottomPadding()
        val menuDensity = LocalDensity.current
        val menuLayoutDirection = LocalLayoutDirection.current
        var menuContentBounds by remember { mutableStateOf<IntRect?>(null) }
        val menuSafeInsets = WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .union(WindowInsets.ime)
        val menuInsetLeft = menuSafeInsets.getLeft(menuDensity, menuLayoutDirection)
        val menuInsetTop = menuSafeInsets.getTop(menuDensity)
        val menuInsetRight = menuSafeInsets.getRight(menuDensity, menuLayoutDirection)
        val menuInsetBottom = menuSafeInsets.getBottom(menuDensity)
        val menuTopInsetPx = with(menuDensity) { topInset.roundToPx() }
        val menuBottomInsetPx = with(menuDensity) { bottomPadding.roundToPx() }
        val menuVisibleBounds = menuContentBounds?.let { bounds ->
            val left = bounds.left + menuInsetLeft
            val top = maxOf(bounds.top + menuInsetTop, bounds.top + menuTopInsetPx)
            val right = bounds.right - menuInsetRight
            val bottom = minOf(bounds.bottom - menuInsetBottom, bounds.bottom - menuBottomInsetPx)
            if (right > left && bottom > top) IntRect(left, top, right, bottom) else null
        }
        SideEffect { actionMenuVisibleArea.bounds = menuVisibleBounds }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coordinates ->
                    if (coordinates.isAttached) {
                        val rect = coordinates.boundsInWindow()
                        val intRect = IntRect(
                            rect.left.roundToInt(),
                            rect.top.roundToInt(),
                            rect.right.roundToInt(),
                            rect.bottom.roundToInt(),
                        )
                        if (intRect != menuContentBounds) menuContentBounds = intRect
                    }
                }
                .then(
                    if (wechat != null) {
                        Modifier
                            .background(wechat.palette.chatBackground)
                            .then(
                                // 有消息时长按挂在 LazyColumn 上；空状态没有列表，挂在背景层。
                                if (!hasMessages) {
                                    Modifier.pointerInput(wechat.characterId) {
                                        detectTapGestures(onLongPress = { requestBackgroundMenu() })
                                    }
                                } else {
                                    Modifier
                                },
                            )
                    } else {
                        Modifier
                    },
                )
                .captureGlassBackdrop(chatBackdrop),
        ) {
          CompositionLocalProvider(
              LocalWeChatActionReveal provides revealState,
              LocalWeChatActionMenuVisibleArea provides actionMenuVisibleArea,
          ) {
            if (wechat != null && backgroundBitmap != null) {
                Image(
                    bitmap = backgroundBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!hasMessages && wechat != null) {
                // 微信空状态：只有微信背景（可长按设置），无头像/建议等非微信元素。
                Box(modifier = Modifier.fillMaxSize())
            } else if (!hasMessages) {
                val emptyModifier = Modifier
                    .fillMaxSize()
                    .padding(top = topInset, bottom = bottomPadding)
                if (emptyContent != null) {
                    emptyContent(emptyModifier)
                } else {
                    EmptyChatState(
                        showSuggestions = showEmptySuggestions,
                        onSuggestionClick = onSuggestionClick,
                        modifier = emptyModifier,
                    )
                }
            } else {
                AgentConversationMessages(
                    visibleMessages = visibleMessages,
                    scrollState = scrollState,
                    isStreaming = isStreaming,
                    topInset = topInset,
                    bottomInset = bottomPadding,
                    keepBottomAnchored = keepBottomAnchored,
                    onBottomAnchorChanged = onBottomAnchorChanged,
                    onSuggestionClick = onSuggestionClick,
                    onRunTraceClick = onRunTraceClick,
                    onOpenBrowser = onOpenBrowser,
                    onEditMessage = onEditMessage,
                    onDeleteMessage = onDeleteMessage,
                    onDeleteTurn = onDeleteTurn,
                    allTurns = allTurns,
                    onRegenerateMessage = onRegenerateMessage,
                    onBranchMessage = onBranchMessage,
                    onSelectReplyCandidate = onSelectReplyCandidate,
                    onEditGeneratedImage = onAttachImage,
                    messageActionsEnabled = !isStreaming && !isCompacting && messageEdit == null,
                    editTargetMessageId = messageEdit?.targetMessageId,
                    currentBrowserMessageId = currentBrowserMessageId,
                    conversationCreatedAtMillis = conversationCreatedAtMillis,
                    hasEarlierMessages = hasEarlierMessages,
                    messageStartIndex = messageStartIndex,
                    historyLoadState = historyLoadState,
                    onLoadEarlierMessages = onLoadEarlierMessages,
                    onHistoryViewportChanged = onHistoryViewportChanged,
                    onBackgroundLongPress = if (wechat != null) requestBackgroundMenu else null,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (wechat != null) {
                GlassDialog(
                    show = showBackgroundMenu,
                    backdrop = currentGlassOverlayBackdrop(),
                    title = stringResource(R.string.wechat_chat_background_title),
                    onDismissRequest = { showBackgroundMenu = false },
                ) {
                    Column {
                        ArrowPreference(
                            title = stringResource(R.string.wechat_chat_set_background),
                            onClick = {
                                showBackgroundMenu = false
                                backgroundPicker.launch("image/*")
                            },
                        )
                        ArrowPreference(
                            title = stringResource(R.string.wechat_chat_restore_background),
                            onClick = {
                                showBackgroundMenu = false
                                backgroundScope.launch {
                                    withContext(Dispatchers.IO) {
                                        WeChatBackgroundStore.clear(context, wechat.characterId)
                                    }
                                    backgroundVersion += 1
                                }
                            },
                        )
                    }
                }
            }
          }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun AgentConversationMessages(
    visibleMessages: List<AgentChatMessageUi>,
    scrollState: LazyListState,
    isStreaming: Boolean,
    bottomInset: Dp,
    keepBottomAnchored: Boolean,
    onBottomAnchorChanged: (Boolean) -> Unit,
    assistantOverlay: Boolean = false,
    topInset: Dp = 0.dp,
    onSuggestionClick: (String) -> Unit = {},
    onRunTraceClick: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onEditMessage: (String) -> Unit = {},
    onDeleteMessage: (String) -> Unit = {},
    onDeleteTurn: (String) -> Unit = {},
    allTurns: List<ChatTurnEntry> = emptyList(),
    onRegenerateMessage: (String) -> Unit = {},
    onBranchMessage: (String) -> Unit = {},
    onSelectReplyCandidate: (String, Int) -> Unit = { _, _ -> },
    onEditGeneratedImage: ((String) -> Unit)? = null,
    messageActionsEnabled: Boolean = false,
    editTargetMessageId: String? = null,
    currentBrowserMessageId: String? = null,
    conversationCreatedAtMillis: Long = 0L,
    hasEarlierMessages: Boolean = false,
    messageStartIndex: Int = 0,
    earlierStatsPrefix: SessionStatsPrefixState = SessionStatsPrefixState.Empty,
    liveTurnUsage: LiveTurnUsageUi? = null,
    historyLoadState: ConversationHistoryLoadState = ConversationHistoryLoadState.Idle,
    onLoadEarlierMessages: () -> Unit = {},
    onHistoryViewportChanged: (Boolean) -> Unit = {},
    onBackgroundLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val wechat = LocalWeChatChat.current?.takeUnless { assistantOverlay }
    val voiceQueue = remember(visibleMessages) {
        visibleMessages.filterIsInstance<MediaMessageUi>()
            .filter { it.kind == MediaKind.Audio && it.status == "ready" && it.filePath.isNotBlank() }
            .map { it.id to it.filePath }
    }
    // 上一版条目只作复用比对，不参与组合观察。
    val timelineCache = remember { TimelineEntriesCache() }
    val timelineEntries = remember(visibleMessages) {
        visibleMessages.toTimelineEntries(previous = timelineCache.entries)
    }
    SideEffect { timelineCache.entries = timelineEntries }
    val activeWorkProcessKey = if (isStreaming) {
        (timelineEntries.lastOrNull() as? AgentTimelineEntry.WorkProcess)?.key
    } else {
        null
    }
    // 复制按钮只出现在每轮对话的最终结果上，中间步骤的过渡文本不提供复制入口。
    // 流式进行中当前这一轮尚未收尾，此时的“最后一条正文”只是中间步骤，不标记。
    val finalResultMessageIds = remember(visibleMessages, isStreaming) {
        resolveFinalResultMessageIds(visibleMessages, isStreaming = isStreaming)
    }
    val branchMessageIds = remember(visibleMessages, isStreaming) {
        ConversationBranchBoundary.eligibleMessageIds(visibleMessages.branchMessageOutline(), running = isStreaming)
    }
    // 流式消息的渲染会话按 id 提升到列表层持有：item 滚出视口被 LazyColumn 销毁后，
    // 滑回时复用同一解析会话与打字机进度，避免整段内容重新解析并重放显现动画。
    val streamingMarkdownCache = remember { StreamingMarkdownStateCache() }
    val streamingMarkdownStates = streamingMarkdownCache.states
    val streamingMessageIds = remember(visibleMessages) {
        visibleMessages.mapNotNullTo(mutableSetOf()) { message ->
            when (message) {
                is AgentMessageUi -> message.id.takeIf { message.isStreaming }
                is ThinkingMessageUi -> message.id.takeIf { message.isStreaming }
                else -> null
            }
        }.also { ids ->
            ids.forEach { streamingMarkdownCache.getOrCreate(it) }
        }
    }
    LaunchedEffect(streamingMarkdownCache, streamingMessageIds) {
        snapshotFlow { streamingMarkdownCache.unusedMessageIds(streamingMessageIds) }
            .collect { unused ->
                if (unused.isNotEmpty()) streamingMarkdownCache.discardUnused(streamingMessageIds)
            }
    }
    // 微信模式隐藏工作过程/思考/工具/建议/运行记录/压缩标记/已终态交互，
    // 只留用户与角色消息、媒体、待答复交互和系统提示，间距不被隐藏条目撑开。
    val displayedEntries = remember(timelineEntries, wechat != null) {
        if (wechat == null) {
            timelineEntries
        } else {
            timelineEntries.filter { entry ->
                when (entry) {
                    is AgentTimelineEntry.WorkProcess -> false
                    is AgentTimelineEntry.Message -> when (val m = entry.message) {
                        is ThinkingMessageUi, is ToolSummaryMessageUi,
                        is RunTraceMessageUi, is SuggestionChipsMessageUi -> false
                        is SystemNoticeMessageUi ->
                            m.code != SystemNoticeCode.ContextCompaction
                        is InteractionMessageUi -> m.status == InteractionStatus.Pending
                        is ToolActivityMessageUi ->
                            m.toolName == ImageGenToolCatalog.TOOL_NAME
                        else -> true
                    }
                }
            }
        }
    }
    // 微信时间戳：间隔 ≥30 分钟或首条显示，基于实际展示条目计算，
    // 隐藏的思考/工具条目不占基准；流式中时间戳不随内容更新跳动（时间在创建时定格）。
    val weChatTimestamps = remember(displayedEntries, wechat != null, conversationCreatedAtMillis, hasEarlierMessages) {
        if (wechat == null) {
            emptyMap()
        } else {
            weChatTimestampLabels(
                messages = displayedEntries.mapNotNull { entry ->
                    (entry as? AgentTimelineEntry.Message)?.message?.let { it.id to it.createdAtMillis }
                },
                // 有更早历史未加载时，窗口首条不是会话首条，不用会话创建时间兜底。
                conversationCreatedAtMillis = if (hasEarlierMessages) 0L else conversationCreatedAtMillis,
                nowMillis = System.currentTimeMillis(),
            )
        }
    }
    val showWeChatTyping = wechat != null && isStreaming &&
        (visibleMessages.lastOrNull() as? AgentMessageUi)?.let {
            !(it.isStreaming && it.content.isNotBlank())
        } != false
    val earlierMessagesItemCount = if (hasEarlierMessages) 1 else 0
    val bottomItemIndex = displayedEntries.size + earlierMessagesItemCount +
        if (showWeChatTyping) 1 else 0
    val isUserDragging by scrollState.interactionSource.collectIsDraggedAsState()
    val isAtBottom by remember(scrollState) {
        derivedStateOf { !scrollState.canScrollForward }
    }
    val isListMeasured by remember(scrollState) {
        derivedStateOf {
            scrollState.layoutInfo.let { it.totalItemsCount > 0 && it.viewportEndOffset > it.viewportStartOffset }
        }
    }
    val densityScale = LocalDensity.current.density
    val coroutineScope = rememberCoroutineScope()
    var expandSuppressVersion by remember { mutableIntStateOf(0) }
    var suppressAutoReanchor by remember { mutableStateOf(false) }

    LaunchedEffect(expandSuppressVersion) {
        if (expandSuppressVersion == 0) return@LaunchedEffect
        suppressAutoReanchor = true
        delay(EXPAND_REANCHOR_SUPPRESS_MS)
        suppressAutoReanchor = false
    }

    val onExpandItem = remember(onBottomAnchorChanged) {
        {
            suppressAutoReanchor = true
            expandSuppressVersion += 1
            onBottomAnchorChanged(false)
        }
    }

    LaunchedEffect(
        isListMeasured,
        isUserDragging,
        isAtBottom,
        keepBottomAnchored,
        suppressAutoReanchor,
        historyLoadState,
    ) {
        if (!isListMeasured) return@LaunchedEffect
        val next = resolveKeepBottomAnchored(
            current = keepBottomAnchored,
            isUserDragging = isUserDragging,
            isAtBottom = isAtBottom,
            suppressAutoReanchor = suppressAutoReanchor || historyLoadState == ConversationHistoryLoadState.Loading,
        )
        if (next != keepBottomAnchored) {
            onBottomAnchorChanged(next)
        }
    }

    val tailMessage = visibleMessages.lastOrNull() as? AgentMessageUi
    val currentTailMessage by rememberUpdatedState(tailMessage)
    // 显现进度属于尾部条目的高频状态；列表作用域只观察离散化后的布尔值。
    val isTailRendering by remember {
        derivedStateOf {
            currentTailMessage?.let { message ->
                streamingMarkdownStates[message.id]?.let { state ->
                    state.revealedContent != message.content
                }
            } == true
        }
    }
    var isBottomSettling by remember { mutableStateOf(isStreaming) }

    LaunchedEffect(isStreaming, isTailRendering, keepBottomAnchored, isUserDragging) {
        if (!keepBottomAnchored || isUserDragging) {
            isBottomSettling = false
        } else if (isStreaming || isTailRendering) {
            isBottomSettling = true
        } else if (isBottomSettling) {
            // 显现完成后还会切换稳定排版并插入操作行，等其完成测量并对齐底部后收口。
            withFrameNanos { }
            withFrameNanos { }
            withTimeoutOrNull(BOTTOM_SETTLE_TIMEOUT_MS) {
                snapshotFlow { !scrollState.canScrollForward }.first { it }
            }
            isBottomSettling = false
        }
    }

    val historyPaging = rememberChatHistoryPaging(
        scrollState = scrollState,
        entries = timelineEntries,
        messageStartIndex = messageStartIndex,
        messageCount = visibleMessages.size,
        hasEarlier = hasEarlierMessages,
        loadState = historyLoadState,
        // 流式运行期间允许只读前插不可变历史前缀，仅禁止自动释放旧页，避免打断阅读或竞态改写尾部。
        enabled = editTargetMessageId == null,
        canReleasePages = !isStreaming && !isTailRendering && !isBottomSettling,
        keepBottomAnchored = keepBottomAnchored,
        onBottomAnchorChanged = { anchored ->
            if (!anchored) {
                suppressAutoReanchor = true
                expandSuppressVersion += 1
            }
            onBottomAnchorChanged(anchored)
        },
        onLoadEarlier = onLoadEarlierMessages,
        onViewportChanged = onHistoryViewportChanged,
    )

    val shouldFollowBottom by rememberUpdatedState(
        resolveBottomFollowEnabled(
            isStreaming = isStreaming,
            keepBottomAnchored = keepBottomAnchored,
            isUserDragging = isUserDragging,
            isBottomSettling = isBottomSettling,
        )
    )
    val currentBottomItemIndex by rememberUpdatedState(bottomItemIndex)
    val bottomFollowDecisions = remember(scrollState) {
        Channel<BottomFollowDecision>(Channel.CONFLATED)
    }

    // 键盘弹起/收起、表情面板、多行输入长高都会改变底部输入栏高度，
    // 经 bottomInset 进入列表 afterContentPadding。LazyColumn 增加底部
    // 内边距不会自动补偿滚动，末条会被键盘/输入栏遮住；底部锚定状态下
    // 跟随顶起保持末条完整可见，上翻看历史（未锚定）时不拽回底部。
    LaunchedEffect(bottomInset) {
        if (shouldFollowBottomInsetChange(
                keepBottomAnchored = keepBottomAnchored,
                isUserDragging = isUserDragging,
                isListMeasured = isListMeasured,
            )
        ) {
            scrollState.requestScrollToItem(currentBottomItemIndex)
        }
    }

    LaunchedEffect(isStreaming, keepBottomAnchored) {
        if (isStreaming && keepBottomAnchored) {
            suppressAutoReanchor = false
        }
        if (shouldRequestInitialBottom(
                isStreaming = isStreaming,
                keepBottomAnchored = keepBottomAnchored,
                isUserDragging = isUserDragging,
            )
        ) {
            scrollState.requestScrollToItem(currentBottomItemIndex)
        }
    }

    // 流式输出及渲染收尾期间发布最新的跟底距离。历史消息中的步骤/思考展开同样会改变
    // 列表高度，但那是用户主动查看内容，不能被误判成尾部文字增长。
    LaunchedEffect(scrollState) {
        snapshotFlow {
            val layoutInfo = scrollState.layoutInfo
            val sentinel = layoutInfo.visibleItemsInfo.firstOrNull { item ->
                item.key == ChatBottomSentinelKey
            }
            BottomFollowLayout(
                enabled = shouldFollowBottom,
                bottomItemIndex = currentBottomItemIndex,
                sentinelBottom = sentinel?.let { it.offset + it.size },
                // 输入器高度属于滚动内容的 bottom inset，而不是滚动容器高度。
                // 跟底目标应是 afterContentPadding 之前的正文边界。
                viewportEnd = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding,
                lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index,
            )
        }
            .distinctUntilChanged()
            .collect { layout ->
                val decision = resolveBottomFollowDecision(
                    enabled = layout.enabled,
                    bottomItemIndex = layout.bottomItemIndex,
                    sentinelBottom = layout.sentinelBottom,
                    viewportEnd = layout.viewportEnd,
                    lastVisibleIndex = layout.lastVisibleIndex,
                )
                bottomFollowDecisions.trySend(decision)
            }
    }

    // 一个持续存在的帧时钟从当前屏幕位置追向最新目标。新字符继续到达时只更新目标，
    // 不取消并重启动画，因此速度连续；用户开始拖动后，enabled=false 会立即停止跟随。
    LaunchedEffect(scrollState, bottomFollowDecisions) {
        var remainingDistancePx = 0f
        var requestIndex: Int? = null
        var previousFrameNanos = 0L

        fun accept(decision: BottomFollowDecision) {
            remainingDistancePx = decision.scrollByPx.toFloat()
            requestIndex = decision.requestIndex
        }

        while (currentCoroutineContext().isActive) {
            if (remainingDistancePx <= 0f && requestIndex == null) {
                accept(bottomFollowDecisions.receive())
                previousFrameNanos = 0L
            }
            while (true) {
                val latest = bottomFollowDecisions.tryReceive().getOrNull() ?: break
                accept(latest)
            }

            if (!shouldFollowBottom) {
                remainingDistancePx = 0f
                requestIndex = null
                continue
            }

            val targetIndex = requestIndex
            if (targetIndex != null) {
                scrollState.requestScrollToItem(targetIndex)
                requestIndex = null
                remainingDistancePx = 0f
                continue
            }
            if (remainingDistancePx <= 0f) continue

            val frameNanos = withFrameNanos { it }
            val elapsedSeconds = if (previousFrameNanos == 0L) {
                1f / 60f
            } else {
                ((frameNanos - previousFrameNanos) / 1_000_000_000f).fastCoerceIn(0f, 0.05f)
            }
            previousFrameNanos = frameNanos

            while (true) {
                val latest = bottomFollowDecisions.tryReceive().getOrNull() ?: break
                accept(latest)
            }
            if (!shouldFollowBottom || requestIndex != null || remainingDistancePx <= 0f) continue

            val step = smoothBottomFollowStep(
                distancePx = remainingDistancePx,
                elapsedSeconds = elapsedSeconds,
                density = densityScale,
            )
            var consumedStep = 0f
            try {
                scrollState.scroll {
                    scrollBy(step)
                    consumedStep = step
                }
                remainingDistancePx = if (consumedStep > 0f) {
                    (remainingDistancePx - consumedStep).coerceAtLeast(0f)
                } else {
                    0f
                }
            } catch (cancelled: CancellationException) {
                if (!currentCoroutineContext().isActive) throw cancelled
                remainingDistancePx = 0f
            }
        }
    }

    // 滚动层保持整屏，输入器作为后绘制浮层；输入器高度进入列表的
    // afterContentPadding，确保跟到底部时最后一行停在输入器上方。
    val messagesBackdrop = if (assistantOverlay) null else rememberGlassBackdrop()
    CompositionLocalProvider(LocalOnChatItemExpand provides onExpandItem) {
        BoxWithConstraints(
            modifier = modifier
                .clipToBounds()
                .then(if (!assistantOverlay && wechat == null) Modifier.horizontalCutoutPadding() else Modifier),
        ) {
            // 列表本身保持全宽接收滚动手势，仅通过 contentPadding 将宽屏消息流收敛在居中列内。
            val sidePadding = if (assistantOverlay) {
                0.dp
            } else {
                ((maxWidth - MaxChatContentWidth) / 2).coerceAtLeast(0.dp)
            }
            LazyColumn(
                state = scrollState,
                // 微信：消息间距 12dp（真微信截图量取），底部哨兵前不加间距。
                verticalArrangement = if (wechat != null) {
                    Arrangement.spacedBy(WeChatMetrics.MessageSpacingDp.dp)
                } else {
                    Arrangement.Top
                },
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (wechat != null && onBackgroundLongPress != null) {
                            // 长按空白区（消息间空白、列表下方空白、背景图区）设置聊天背景。
                            // 挂在列表本身才能收到空白区手势；拖动滚动会取消长按，
                            // 气泡长按由时刻避让（requestBackgroundMenu）区分。
                            Modifier.pointerInput(wechat.characterId) {
                                detectTapGestures(onLongPress = { onBackgroundLongPress() })
                            }
                        } else {
                            Modifier
                        },
                    )
                    .captureGlassBackdrop(messagesBackdrop)
                    .scrollEndHaptic()
                    .nestedScroll(historyPaging.scrollConnection)
                    .overScrollVertical(),
                contentPadding = if (wechat != null) {
                    // fake-world 列表 p-3：四周 12dp（顶部再叠顶栏 inset，底部叠输入栏 inset）
                    PaddingValues(
                        start = WeChatMetrics.ListPaddingDp.dp,
                        end = WeChatMetrics.ListPaddingDp.dp,
                        top = topInset + WeChatMetrics.ListPaddingDp.dp,
                        // 哨兵前有消息间距，底部内边距相应抵消，末条距输入栏约 12dp
                        bottom = bottomInset + WeChatMetrics.ListPaddingDp.dp -
                            WeChatMetrics.MessageSpacingDp.dp,
                    )
                } else {
                    PaddingValues(
                        start = sidePadding,
                        top = topInset + if (assistantOverlay) 8.dp else 10.dp,
                        end = sidePadding,
                        bottom = bottomInset + 14.dp,
                    )
                },
                overscrollEffect = null,
            ) {
                if (hasEarlierMessages) {
                    item(key = ChatHistoryBoundaryKey) {
                        if (wechat != null) {
                            Spacer(modifier = Modifier.height(1.dp))
                        } else AgentHistoryLoadStatus(
                            state = historyLoadState,
                            enabled = editTargetMessageId == null,
                            onRetry = historyPaging.retry,
                        )
                    }
                }
                items(
                    items = displayedEntries,
                    key = { it.key },
                    contentType = { it.contentType() },
                ) { entry ->
                    val itemModifier = Modifier.animateItem(
                        fadeInSpec = tween(durationMillis = 180),
                        placementSpec = null,
                        // 历史轮次被编辑、删除或重新生成时必须立即退出；退出动画会让已从
                        // 状态中裁掉的旧消息继续绘制，并与同位置的新流式消息短暂重叠。
                        fadeOutSpec = null,
                    )
                    when (entry) {
                        is AgentTimelineEntry.Message -> {
                            val message = entry.message
                            Column {
                            weChatTimestamps[message.id]?.let { label ->
                                Text(
                                    text = label,
                                    fontSize = WeChatMetrics.TimestampTextSp.sp,
                                    color = wechat?.palette?.secondaryText
                                        ?: androidx.compose.ui.graphics.Color.Gray,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp, bottom = 12.dp),
                                )
                            }
                            ChatMessageItem(
                                message = message,
                                assistantOverlay = assistantOverlay,
                                retainedStreamingState = (message as? AgentMessageUi)
                                    ?.let { streamingMarkdownStates[it.id] },
                                onSuggestionClick = onSuggestionClick,
                                onRunTraceClick = onRunTraceClick,
                                onOpenBrowser = onOpenBrowser,
                                showBrowserShortcut = message is ToolActivityMessageUi &&
                                    message.toolName == "browser_use" &&
                                    message.id == currentBrowserMessageId,
                                showCopyAction = message !is AgentMessageUi ||
                                    message.characterEditable || message.id in finalResultMessageIds,
                                showMessageActions = !assistantOverlay && (
                                    message.id in finalResultMessageIds ||
                                        (message is AgentMessageUi && message.characterEditable)
                                    ),
                                messageActionsEnabled = messageActionsEnabled,
                                showBranchAction = !assistantOverlay && message.id in branchMessageIds,
                                onBranchMessage = onBranchMessage,
                                isEditing = message.id == editTargetMessageId,
                                onEditMessage = onEditMessage,
                                onDeleteMessage = onDeleteMessage,
                                onRegenerateMessage = onRegenerateMessage,
                                onSelectReplyCandidate = onSelectReplyCandidate,
                                onEditGeneratedImage = if (!assistantOverlay) onEditGeneratedImage else null,
                                voiceQueue = voiceQueue,
                                modifier = itemModifier,
                            )
                            }
                        }

                        is AgentTimelineEntry.WorkProcess -> {
                            AgentWorkProcess(
                                id = entry.key,
                                active = entry.key == activeWorkProcessKey,
                                messages = entry.messages,
                                assistantOverlay = assistantOverlay,
                                onOpenBrowser = onOpenBrowser,
                                currentBrowserMessageId = currentBrowserMessageId,
                                retainedStreamingStates = streamingMarkdownStates,
                                modifier = itemModifier,
                            )
                        }
                    }
                }
                if (showWeChatTyping && wechat != null) {
                    item(key = "wechat-typing") {
                        WeChatOtherRow(wechat = wechat) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(WeChatMetrics.BubbleCornerDp.dp))
                                    .background(
                                        wechat.palette.otherBubble,
                                        RoundedCornerShape(WeChatMetrics.BubbleCornerDp.dp),
                                    )
                                    .padding(horizontal = WeChatMetrics.BubblePaddingHorizontalDp.dp, vertical = WeChatMetrics.BubblePaddingVerticalDp.dp),
                            ) {
                                Text(
                                    text = "…",
                                    style = weChatBubbleTextStyle(wechat.palette.secondaryText),
                                )
                            }
                        }
                    }
                }
                item(key = ChatBottomSentinelKey) {
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp),
                    )
                }
            }

            val showScrollToBottom = wechat == null && !keepBottomAnchored && !isAtBottom
            val scrollButtonTransition = updateTransition(
                targetState = showScrollToBottom,
                label = "scrollToBottomButton",
            )
            val scrollButtonAlpha = scrollButtonTransition.animateFloat(
                transitionSpec = { if (targetState) tween(160) else tween(100) },
                label = "scrollToBottomAlpha",
            ) { visible -> if (visible) 1f else 0f }
            val scrollButtonScale = scrollButtonTransition.animateFloat(
                transitionSpec = { if (targetState) tween(180) else tween(120) },
                label = "scrollToBottomScale",
            ) { visible -> if (visible) 1f else 0.84f }

            if (scrollButtonTransition.currentState || scrollButtonTransition.targetState) {
                val shadow = GlassShadows.Regular
                val shadowOutsets = remember(shadow) {
                    val reach = (shadow.radius / GlassDefaults.SourceDensity).dp
                    val offsetX = (shadow.offsetX / GlassDefaults.SourceDensity).dp
                    val offsetY = (shadow.offsetY / GlassDefaults.SourceDensity).dp
                    LayerOutsets(
                        left = (reach - offsetX).coerceAtLeast(0.dp),
                        top = (reach - offsetY).coerceAtLeast(0.dp),
                        right = (reach + offsetX).coerceAtLeast(0.dp),
                        bottom = (reach + offsetY).coerceAtLeast(0.dp),
                    )
                }
                val scrollToBottom: () -> Unit = {
                    suppressAutoReanchor = false
                    onBottomAnchorChanged(true)
                    coroutineScope.launch {
                        scrollState.animateScrollToItem(bottomItemIndex)
                    }
                }
                // 淡入淡出期间离屏层需通过 outsets 扩出阴影边界，避免 GlassShadows.Regular 被裁出方形四边。
                GlassIconButton(
                    onClick = scrollToBottom,
                    backdrop = messagesBackdrop,
                    shadow = shadow,
                    size = 40.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = bottomInset + 8.dp)
                        .graphicsLayer {
                            alpha = scrollButtonAlpha.value
                            scaleX = scrollButtonScale.value
                            scaleY = scrollButtonScale.value
                            outsets = shadowOutsets
                        },
                ) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.ArrowDown),
                        contentDescription = stringResource(R.string.ui_back_to_bottom_32282e),
                        modifier = Modifier.size(18.dp),
                        tint = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    )
                }
            }

            if (wechat == null && !assistantOverlay) {
                val latestEntries = rememberUpdatedState(timelineEntries)
                val latestHasEarlier = rememberUpdatedState(hasEarlierMessages)
                ChatTurnNavigator(
                    messages = visibleMessages,
                    allTurns = allTurns,
                    onDeleteTurn = { messageId ->
                        fun present(): Boolean = latestEntries.value.any { entry ->
                            when (entry) {
                                is AgentTimelineEntry.Message -> entry.message.id == messageId
                                is AgentTimelineEntry.WorkProcess -> entry.messages.any { it.id == messageId }
                            }
                        }
                        coroutineScope.launch {
                            var guard = 0
                            while (!present() && latestHasEarlier.value && guard++ < 80) {
                                onLoadEarlierMessages()
                                delay(250)
                            }
                            if (present()) onDeleteTurn(messageId)
                        }
                    },
                    onJumpToMessage = { messageId ->
                        fun indexOfTarget(): Int = latestEntries.value.indexOfFirst { entry ->
                            when (entry) {
                                is AgentTimelineEntry.Message -> entry.message.id == messageId
                                is AgentTimelineEntry.WorkProcess -> entry.messages.any { it.id == messageId }
                            }
                        }
                        coroutineScope.launch {
                            var guard = 0
                            while (indexOfTarget() < 0 && latestHasEarlier.value && guard++ < 80) {
                                onLoadEarlierMessages()
                                delay(250)
                            }
                            val index = indexOfTarget()
                            if (index >= 0) {
                                scrollState.animateScrollToItem(index + if (latestHasEarlier.value) 1 else 0)
                            }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = (bottomInset - 6.dp).coerceAtLeast(0.dp)),
                )
            }
        }
    }
}

private data class BottomFollowLayout(
    val enabled: Boolean,
    val bottomItemIndex: Int,
    val sentinelBottom: Int?,
    val viewportEnd: Int,
    val lastVisibleIndex: Int?,
)

internal data class BottomFollowDecision(
    val scrollByPx: Int = 0,
    val requestIndex: Int? = null,
)

internal fun resolveBottomFollowDecision(
    enabled: Boolean,
    bottomItemIndex: Int,
    sentinelBottom: Int?,
    viewportEnd: Int,
    lastVisibleIndex: Int?,
): BottomFollowDecision {
    if (!enabled) return BottomFollowDecision()
    val overflow = sentinelBottom?.minus(viewportEnd)
    return when {
        overflow != null && overflow > 0 -> BottomFollowDecision(scrollByPx = overflow)
        sentinelBottom == null &&
            lastVisibleIndex != null &&
            lastVisibleIndex < bottomItemIndex -> BottomFollowDecision(requestIndex = bottomItemIndex)
        else -> BottomFollowDecision()
    }
}

internal fun smoothBottomFollowStep(
    distancePx: Float,
    elapsedSeconds: Float,
    density: Float,
): Float {
    if (distancePx <= 0f || elapsedSeconds <= 0f) return 0f
    if (distancePx <= BOTTOM_FOLLOW_SNAP_DISTANCE_PX) return distancePx

    val frameSeconds = elapsedSeconds.coerceAtMost(BOTTOM_FOLLOW_MAX_FRAME_SECONDS)
    val easedStep = distancePx * (1f - exp(-frameSeconds / BOTTOM_FOLLOW_RESPONSE_SECONDS))
    val speedLimitedStep = BOTTOM_FOLLOW_MAX_SPEED_DP_PER_SECOND * density * frameSeconds
    return min(distancePx, min(easedStep.coerceAtLeast(BOTTOM_FOLLOW_MIN_STEP_PX), speedLimitedStep))
}

internal sealed interface AgentTimelineEntry {
    val key: String

    data class Message(
        val message: AgentChatMessageUi,
    ) : AgentTimelineEntry {
        override val key: String = message.id
    }

    data class WorkProcess(
        override val key: String,
        val messages: List<AgentChatMessageUi>,
    ) : AgentTimelineEntry
}

/**
 * 投影层只替换真正变化的消息实例；工作过程分组若成员实例全部未变，就复用上一版条目，
 * 让已结束的分组在正文流式刷新时保持参数同一性并跳过重组。
 */
internal fun List<AgentChatMessageUi>.toTimelineEntries(
    previous: List<AgentTimelineEntry> = emptyList(),
): List<AgentTimelineEntry> = buildList {
    val previousWorkByMessageId = previous.asSequence()
        .filterIsInstance<AgentTimelineEntry.WorkProcess>()
        .flatMap { entry -> entry.messages.asSequence().map { it.id to entry } }
        .toMap()
    val workMessages = mutableListOf<AgentChatMessageUi>()

    fun flushWorkProcess() {
        if (workMessages.isEmpty()) return
        // 历史页可能从同一工作过程的中间开始；前插补齐后保留已显示分组的身份和滚动锚点。
        val messageIds = workMessages.mapTo(HashSet()) { it.id }
        val previousEntry = workMessages.firstNotNullOfOrNull { previousWorkByMessageId[it.id] }
            ?.takeIf { entry -> entry.messages.all { it.id in messageIds } }
        val key = previousEntry?.key ?: "work-${workMessages.first().id}"
        val reusable = previousEntry?.takeIf { entry ->
            entry.messages.size == workMessages.size &&
                entry.messages.indices.all { index -> entry.messages[index] === workMessages[index] }
        }
        add(reusable ?: AgentTimelineEntry.WorkProcess(key = key, messages = workMessages.toList()))
        workMessages.clear()
    }

    this@toTimelineEntries.forEach { message ->
        if (message is ThinkingMessageUi && !message.isVisible) {
            return@forEach
        }
        if (message.isWorkProcessMessage()) {
            workMessages += message
        } else {
            flushWorkProcess()
            add(AgentTimelineEntry.Message(message))
        }
    }
    flushWorkProcess()
}

private fun AgentTimelineEntry.contentType(): Any = when (this) {
    is AgentTimelineEntry.WorkProcess -> AgentTimelineEntry.WorkProcess::class
    is AgentTimelineEntry.Message -> message::class
}

private fun AgentChatMessageUi.isWorkProcessMessage(): Boolean =
    this is ThinkingMessageUi ||
        this is ToolSummaryMessageUi ||
        (this is ToolActivityMessageUi && toolName != ImageGenToolCatalog.TOOL_NAME &&
            toolName != VideoGenToolCatalog.TOOL_NAME)

/**
 * 一轮对话（两条用户消息之间）里最后一条终态结果（Agent 正文或停止/报错等系统结果提示）
 * 视为最终结果，其余为中间步骤。流式传输期间当前轮次尚未结束，最后一轮不标记，
 * 等传输结束后操作栏才出现；之前已结束轮次的最终结果不受影响。
 */
internal fun resolveFinalResultMessageIds(
    messages: List<AgentChatMessageUi>,
    isStreaming: Boolean = false,
): Set<String> {
    val ids = LinkedHashSet<String>()
    var lastResultMessageId: String? = null
    messages.forEach { message ->
        when (message) {
            is UserMessageUi -> {
                lastResultMessageId?.let(ids::add)
                lastResultMessageId = null
            }
            is AgentMessageUi -> lastResultMessageId = message.id
            is SystemNoticeMessageUi -> if (message.isTurnTerminalNotice()) {
                lastResultMessageId = message.id
            }
            else -> Unit
        }
    }
    if (!isStreaming) {
        lastResultMessageId?.let(ids::add)
    }
    return ids
}

private fun SystemNoticeMessageUi.isTurnTerminalNotice(): Boolean =
    code != SystemNoticeCode.ContextCompaction && !id.startsWith("rewrite-result-")

@Composable
internal fun AgentChatBottomBar(
    imeAvoidanceEnabled: Boolean,
    input: String,
    isCompacting: Boolean,
    contextUsage: AgentContextUsageUi,
    showContextUsage: Boolean,
    isStreaming: Boolean,
    isStreamingReplyText: Boolean = false,
    reasoningEffort: ReasoningEffort,
    availableReasoningEfforts: List<ReasoningEffort>,
    pendingImages: List<PendingImageUi>,
    pendingFileReferences: List<PendingFileReferenceUi>,
    queuedMessages: List<QueuedMessageUi>,
    commands: List<one.coing.app.ui.model.AgentCommand> = emptyList(),
    modelGroups: List<one.coing.app.ui.model.AgentModelProviderGroupUi> = emptyList(),
    onModelSelected: (String) -> Unit = {},
    inputSyncVersion: Int,
    focusInputOnSync: Boolean,
    messageEdit: MessageEditUiState?,
    glassBackdrop: Backdrop?,
    onSubmit: (String) -> Unit,
    onInterruptAndSubmit: (String) -> Unit,
    onSteerQueuedMessage: (String) -> Unit,
    onRecallQueuedMessage: (String, String) -> Unit,
    onRemoveQueuedMessage: (String) -> Unit,
    onReasoningEffortChange: (ReasoningEffort) -> Unit,
    onCompactContext: () -> Unit,
    canCompactContext: Boolean,
    onStop: () -> Unit,
    onAttachImage: (String) -> Unit,
    onAttachVideo: (String) -> Unit,
    onRemoveImage: (String) -> Unit,
    onAttachFiles: (List<String>) -> Unit,
    onAttachFolder: (String) -> Unit,
    onAttachFilePath: (String) -> Unit,
    onRemoveFileReference: (String) -> Unit,
    onCancelMessageEdit: () -> Unit,
    browserSession: AgentBrowserSession? = null,
    browserSnapshot: BrowserSessionSnapshot = BrowserSessionSnapshot(),
    isKeyboardVisible: Boolean = false,
    suppressedByCompanionPane: Boolean = false,
    onOpenBrowser: () -> Unit = {},
    placeholderOverride: String? = null,
) {
    val surface = MiuixTheme.colorScheme.surface
    val wechat = LocalWeChatChat.current
    // 横向安全区统一由内层 horizontalCutoutPadding 按当前窗格归属侧消费，底部 Insets 仅取底边以避免三键横屏重复留白。
    val bottomBarInsets = rememberFloatingBottomBarInsets(
        baseInsets = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom),
        fixedBottomPadding = 10.dp,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (imeAvoidanceEnabled) Modifier.imePadding() else Modifier),
    ) {
        if (wechat == null && browserSession != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalCutoutPadding(),
            ) {
                ChatBrowserDockStage(
                    session = browserSession,
                    snapshot = browserSnapshot,
                    isStreaming = isStreaming,
                    isStreamingReplyText = isStreamingReplyText,
                    isKeyboardVisible = isKeyboardVisible,
                    hasInputDeckConflict = queuedMessages.isNotEmpty() ||
                        pendingImages.isNotEmpty() ||
                        pendingFileReferences.isNotEmpty() ||
                        messageEdit != null,
                    suppressedByCompanionPane = suppressedByCompanionPane,
                    glassBackdrop = glassBackdrop,
                    onOpenFullBrowser = onOpenBrowser,
                    modifier = Modifier
                        .widthIn(max = MaxChatContentWidth)
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 14.dp),
                )
            }
        }
        if (wechat != null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (wechat != null) {
                        // 微信输入栏整幅贴边：只避让系统导航栏本身，不套悬浮胶囊的
                        // 圆角抬升 inset（那会把栏底多抬约 7dp，框底距屏底从参考图
                        // 的约 9dp 变成约 15dp）；栏内上下 8dp 内边距即全部留白，
                        // 顶部也不再加透明间隔，栏顶与参考图同高。
                        Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    } else {
                        Modifier
                            .windowInsetsPadding(bottomBarInsets)
                            .padding(top = 14.dp, start = 14.dp, end = 14.dp, bottom = 10.dp)
                    },
                ),
        ) {
            AgentChatInputBar(
                input = input,
                isCompacting = isCompacting,
                contextUsage = contextUsage,
                showContextUsage = showContextUsage,
                isStreaming = isStreaming,
                reasoningEffort = reasoningEffort,
                availableReasoningEfforts = availableReasoningEfforts,
                pendingImages = pendingImages,
                pendingFileReferences = pendingFileReferences,
                queuedMessages = queuedMessages,
                commands = commands,
                modelGroups = modelGroups,
                onModelSelected = onModelSelected,
                inputSyncVersion = inputSyncVersion,
                focusInputOnSync = focusInputOnSync,
                isEditingMessage = messageEdit != null,
                editHasLaterTurns = messageEdit?.hasLaterTurns == true,
                preserveFollowingMessages = messageEdit?.preserveFollowingMessages == true,
                onSubmit = onSubmit,
                onInterruptAndSubmit = onInterruptAndSubmit,
                onSteerQueuedMessage = onSteerQueuedMessage,
                onRecallQueuedMessage = onRecallQueuedMessage,
                onRemoveQueuedMessage = onRemoveQueuedMessage,
                onReasoningEffortChange = onReasoningEffortChange,
                onCompactContext = onCompactContext,
                canCompactContext = canCompactContext,
                onStop = onStop,
                onAttachImage = onAttachImage,
                onAttachVideo = onAttachVideo,
                onRemoveImage = onRemoveImage,
                onAttachFiles = onAttachFiles,
                onAttachFolder = onAttachFolder,
                onAttachFilePath = onAttachFilePath,
                onRemoveFileReference = onRemoveFileReference,
                onCancelMessageEdit = onCancelMessageEdit,
                glassBackdrop = glassBackdrop,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        } else {
            Box(modifier = Modifier.fillMaxWidth()) {
                // 底部以连续垂直渐隐承接悬浮输入胶囊，上方灵动浏览器舞台保持玻璃通透悬浮。
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.26f to surface.copy(alpha = 0.86f),
                                0.55f to surface.copy(alpha = 0.98f),
                                1.0f to surface,
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalCutoutPadding(),
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = MaxChatContentWidth)
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(bottomBarInsets)
                            .padding(top = 12.dp, start = 14.dp, end = 14.dp, bottom = 10.dp),
                    ) {
                        AgentChatInputBar(
                            input = input,
                            isCompacting = isCompacting,
                            contextUsage = contextUsage,
                            showContextUsage = showContextUsage,
                            isStreaming = isStreaming,
                            reasoningEffort = reasoningEffort,
                            availableReasoningEfforts = availableReasoningEfforts,
                            pendingImages = pendingImages,
                            pendingFileReferences = pendingFileReferences,
                            queuedMessages = queuedMessages,
                            commands = commands,
                            modelGroups = modelGroups,
                            onModelSelected = onModelSelected,
                            inputSyncVersion = inputSyncVersion,
                            focusInputOnSync = focusInputOnSync,
                            isEditingMessage = messageEdit != null,
                            editHasLaterTurns = messageEdit?.hasLaterTurns == true,
                            preserveFollowingMessages = messageEdit?.preserveFollowingMessages == true,
                            onSubmit = onSubmit,
                            onInterruptAndSubmit = onInterruptAndSubmit,
                            onSteerQueuedMessage = onSteerQueuedMessage,
                            onRecallQueuedMessage = onRecallQueuedMessage,
                            onRemoveQueuedMessage = onRemoveQueuedMessage,
                            onReasoningEffortChange = onReasoningEffortChange,
                            onCompactContext = onCompactContext,
                            canCompactContext = canCompactContext,
                            onStop = onStop,
                            onAttachImage = onAttachImage,
                            onAttachVideo = onAttachVideo,
                            onRemoveImage = onRemoveImage,
                            onAttachFiles = onAttachFiles,
                            onAttachFolder = onAttachFolder,
                            onAttachFilePath = onAttachFilePath,
                            onRemoveFileReference = onRemoveFileReference,
                            onCancelMessageEdit = onCancelMessageEdit,
                            glassBackdrop = glassBackdrop,
                            placeholderOverride = placeholderOverride,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

private const val BOTTOM_FOLLOW_RESPONSE_SECONDS = 0.085f
private const val BOTTOM_FOLLOW_MAX_FRAME_SECONDS = 0.05f
private const val BOTTOM_FOLLOW_MAX_SPEED_DP_PER_SECOND = 720f
private const val BOTTOM_FOLLOW_MIN_STEP_PX = 0.5f
private const val BOTTOM_FOLLOW_SNAP_DISTANCE_PX = 0.75f
private const val EXPAND_REANCHOR_SUPPRESS_MS = 350L
private const val BOTTOM_SETTLE_TIMEOUT_MS = 600L

private class TimelineEntriesCache {
    var entries: List<AgentTimelineEntry> = emptyList()
}

internal fun resolveKeepBottomAnchored(
    current: Boolean,
    isUserDragging: Boolean,
    isAtBottom: Boolean,
    suppressAutoReanchor: Boolean = false,
): Boolean = when {
    isUserDragging -> isAtBottom
    suppressAutoReanchor -> current
    isAtBottom -> true
    else -> current
}

internal fun resolveBottomFollowEnabled(
    isStreaming: Boolean,
    keepBottomAnchored: Boolean,
    isUserDragging: Boolean,
    isBottomSettling: Boolean = false,
): Boolean = (isStreaming || isBottomSettling) && keepBottomAnchored && !isUserDragging

/** 底部 inset（键盘/面板/多行输入）变化时是否跟随保持底部锚定。 */
internal fun shouldFollowBottomInsetChange(
    keepBottomAnchored: Boolean,
    isUserDragging: Boolean,
    isListMeasured: Boolean,
): Boolean = keepBottomAnchored && !isUserDragging && isListMeasured

internal fun shouldRequestInitialBottom(
    isStreaming: Boolean,
    keepBottomAnchored: Boolean,
    isUserDragging: Boolean,
): Boolean = isStreaming && keepBottomAnchored && !isUserDragging

private val EmptyChatMaxContentWidth = 620.dp
private val EmptyChatCompactHeightThreshold = 420.dp
private const val EmptyChatHeaderVerticalBias = 0.42f

internal data class EmptyChatVerticalPlacement(
    val headerTop: Int,
    val suggestionsTop: Int,
    val layoutHeight: Int,
)

internal fun computeEmptyChatVerticalPlacement(
    viewportHeightPx: Int,
    verticalPaddingPx: Int,
    headerHeightPx: Int,
    activeSuggestionsHeightPx: Int,
): EmptyChatVerticalPlacement {
    val totalActiveHeight = headerHeightPx + activeSuggestionsHeightPx
    val opticalTop = ((viewportHeightPx - headerHeightPx) * EmptyChatHeaderVerticalBias).roundToInt()
    val maxTopForActiveContent = (viewportHeightPx - verticalPaddingPx - totalActiveHeight)
        .coerceAtLeast(verticalPaddingPx)
    val headerTop = opticalTop
        .coerceAtMost(maxTopForActiveContent)
        .coerceAtLeast(verticalPaddingPx)
    val suggestionsTop = headerTop + headerHeightPx
    val layoutHeight = maxOf(
        viewportHeightPx,
        suggestionsTop + activeSuggestionsHeightPx + verticalPaddingPx,
    )
    return EmptyChatVerticalPlacement(
        headerTop = headerTop,
        suggestionsTop = suggestionsTop,
        layoutHeight = layoutHeight,
    )
}

@Composable
private fun EmptyChatLayout(
    viewportHeightPx: Int,
    verticalPaddingPx: Int,
    showSuggestions: Boolean,
    header: @Composable () -> Unit,
    suggestions: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            Box(contentAlignment = Alignment.Center) { header() }
            Box(contentAlignment = Alignment.TopCenter) { suggestions() }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val contentConstraints = constraints.copy(minHeight = 0)
        val headerPlaceable = measurables[0].measure(contentConstraints)
        val suggestionsPlaceable = measurables[1].measure(contentConstraints)
        val activeSuggestionsHeight = if (showSuggestions) suggestionsPlaceable.height else 0
        val placement = computeEmptyChatVerticalPlacement(
            viewportHeightPx = viewportHeightPx,
            verticalPaddingPx = verticalPaddingPx,
            headerHeightPx = headerPlaceable.height,
            activeSuggestionsHeightPx = activeSuggestionsHeight,
        )
        val layoutWidth = constraints.maxWidth
        layout(layoutWidth, placement.layoutHeight) {
            headerPlaceable.placeRelative(
                x = (layoutWidth - headerPlaceable.width) / 2,
                y = placement.headerTop,
            )
            suggestionsPlaceable.placeRelative(
                x = (layoutWidth - suggestionsPlaceable.width) / 2,
                y = placement.suggestionsTop,
            )
        }
    }
}

@Composable
private fun EmptyChatState(
    showSuggestions: Boolean,
    onSuggestionClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val character = LocalRoleplayChat.current
    val isCharacterConversation = character != null
    val suggestions = listOf(
        SuggestionItem(
            title = stringResource(R.string.ui_analyze_current_screen_ebf08f),
            icon = MiuixIcons.Symbol.Scan,
            prompt = stringResource(R.string.suggestion_analyze_screen_prompt),
        ),
        SuggestionItem(
            title = stringResource(R.string.ui_open_wechat_6b2c28),
            icon = MiuixIcons.Symbol.Rocket,
            prompt = stringResource(R.string.suggestion_open_wechat_prompt),
        ),
        SuggestionItem(
            title = stringResource(R.string.ui_browse_the_web_da7afb),
            icon = MiuixIcons.Symbol.GlobalVpn,
            prompt = stringResource(R.string.suggestion_browse_web_prompt),
        ),
        SuggestionItem(
            title = stringResource(R.string.ui_check_memory_pressure_2d9600),
            icon = MiuixIcons.Symbol.Computer,
            prompt = stringResource(R.string.suggestion_memory_pressure_prompt),
        ),
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .horizontalCutoutPadding(),
    ) {
        val density = LocalDensity.current
        // 紧凑态按不含软键盘的可用高度判断，避免键盘抬起经过阈值时瞬时切换内边距与卡片尺寸。
        val imeBottomDp = with(density) { WindowInsets.ime.getBottom(this).toDp() }
        val isCompactHeight = (maxHeight + imeBottomDp) < EmptyChatCompactHeightThreshold
        val viewportHeightPx = with(density) { maxHeight.roundToPx() }
        val verticalPaddingPx = with(density) { (if (isCompactHeight) 12.dp else 20.dp).roundToPx() }
        // 标题按可用视口高度的光学中点独立定位，不随建议卡片退场卸载重算居中；
        // 横屏矮视口或超出高度时自动转为纵向可滚动，防止标题顶穿顶栏。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            EmptyChatLayout(
                viewportHeightPx = viewportHeightPx,
                verticalPaddingPx = verticalPaddingPx,
                showSuggestions = showSuggestions && !isCharacterConversation,
                modifier = Modifier
                    .widthIn(max = EmptyChatMaxContentWidth)
                    .fillMaxWidth(),
                header = {
                    if (character != null) {
                        val isDark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CharacterAvatar(
                                name = character.characterName,
                                avatarPath = character.avatarPath,
                                size = if (isCompactHeight) 52.dp else 68.dp,
                                shape = CircleShape,
                                borderWidth = 0.5.dp,
                                borderColor = if (isDark) {
                                    Color.White.copy(alpha = 0.14f)
                                } else {
                                    Color.Black.copy(alpha = 0.08f)
                                },
                            )
                            Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 14.dp))
                            Text(
                                text = character.characterName,
                                style = MiuixTheme.textStyles.title2.copy(
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.2).sp,
                                ),
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(if (isCompactHeight) 4.dp else 6.dp))
                            Text(
                                text = stringResource(R.string.chat_character_story_start),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.ui_how_can_i_help_you_e75391),
                            style = MiuixTheme.textStyles.title2.copy(
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.2).sp,
                            ),
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
                suggestions = {
                    AnimatedVisibility(
                        visible = showSuggestions && !isCharacterConversation,
                        enter = fadeIn(
                            animationSpec = tween(durationMillis = 220)
                        ) + slideInVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            initialOffsetY = { it / 3 },
                        ),
                        exit = fadeOut(
                            animationSpec = tween(durationMillis = 130)
                        ) + slideOutVertically(
                            animationSpec = tween(durationMillis = 180),
                            targetOffsetY = { it / 4 },
                        ),
                    ) {
                        val cardSpacing = if (isCompactHeight) 8.dp else 10.dp
                        Column(
                            modifier = Modifier.padding(
                                top = if (isCompactHeight) 14.dp else 26.dp,
                                start = 20.dp,
                                end = 20.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(cardSpacing),
                        ) {
                            suggestions.chunked(2).forEach { rowItems ->
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    rowItems.forEach { item ->
                                        SuggestionCard(
                                            item = item,
                                            compact = isCompactHeight,
                                            onClick = { onSuggestionClick(item.prompt) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun SuggestionCard(
    item: SuggestionItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val isDark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val ink = MiuixTheme.colorScheme.onSurface.copy(alpha = 1f)
    val fill = ink.copy(alpha = if (isDark) 0.055f else 0.028f)
    val border = ink.copy(alpha = if (isDark) 0.10f else 0.065f)
    val interactionSource = remember { MutableInteractionSource() }
    val shapeModifier = Modifier
        .glassPress(interactionSource)
        .squircleSurface(color = fill, cornerRadius = 15.dp)
        .squircleBorder(width = 0.5.dp, color = border, cornerRadius = 15.dp)
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
    Row(
        modifier = modifier
            .then(shapeModifier)
            .padding(horizontal = 12.dp, vertical = if (compact) 10.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.primary.copy(alpha = if (isDark) 0.16f else 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = rememberSymbolPainter(item.icon),
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = MiuixTheme.colorScheme.primary,
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = item.title,
            style = MiuixTheme.textStyles.body2.copy(
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.88f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private data class SuggestionItem(
    val title: String,
    val icon: VariableSymbol,
    val prompt: String,
)
