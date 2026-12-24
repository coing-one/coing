package one.coing.app.ui.screens.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import one.coing.app.data.repository.PersonaAvatarStore
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import one.coing.app.agent.browser.BrowserSessionRegistry
import one.coing.app.ui.components.LocalAgentBrowserSession
import one.coing.app.ui.components.LocalRoleplayChat
import one.coing.app.ui.components.chat.AgentChatBody
import one.coing.app.ui.components.chat.AgentConversationLoadState
import one.coing.app.ui.components.chat.LocalCompactionHistorySummaries
import one.coing.app.ui.components.chat.LocalWeChatChat
import one.coing.app.ui.components.chat.WeChatChatUi
import one.coing.app.ui.components.chat.chatConversationCompositionKey
import one.coing.app.ui.components.chat.extractCompactionHistoryIndex
import one.coing.app.ui.components.chat.rememberWeChatPalette
import one.coing.app.ui.components.chat.rememberWeChatUiEnabled
import one.coing.app.ui.model.AgentChatHomeUiState
import one.coing.app.ui.model.AgentHomeAction
import one.coing.app.ui.model.AgentModelPickerUiState
import one.coing.app.ui.model.ConversationHistoryLoadState
import one.coing.app.ui.model.roleplayChatUi

/**
 * AgentChatHome：首屏为聊天主舞台。
 *
 * 顶部入口统一由 [one.coing.app.ui.app.AgentAppShell] 提供，
 * 本 Screen 只负责消息流、Run trace、工具摘要和底部输入框。
 */
@Composable
internal fun AgentHomeScreen(
    state: AgentChatHomeUiState,
    modelPickerState: AgentModelPickerUiState,
    conversationKey: String?,
    onAction: (AgentHomeAction) -> Unit,
    commands: List<one.coing.app.ui.model.AgentCommand> = emptyList(),
    isLoadingConversation: Boolean = false,
    conversationLoadFailed: Boolean = false,
    historyLoadState: ConversationHistoryLoadState = ConversationHistoryLoadState.Idle,
    isDrawerOpen: Boolean = false,
    isBranching: Boolean = false,
    onOpenCharacterEditor: (String) -> Unit = {},
    onOpenPersonaEditor: () -> Unit = {},
    topInset: Dp = 0.dp,
    onBrowserCompanionVisibilityChanged: (Boolean) -> Unit = {},
    emptyContent: (@Composable (Modifier) -> Unit)? = null,
    inputPlaceholderOverride: String? = null,
    modifier: Modifier = Modifier,
) {
    // key 内保持完整分支，避免提前返回遗留无法转换为 DEX 的编译器标记。
    key(chatConversationCompositionKey(conversationKey)) {
        val roleplayUiSnapshot = state.roleplayChatUi()
        // 人设头像实时解析：旧会话绑定快照里没有或已过期时，用当前人设头像校正，
        // 改头像后回到已有会话立即生效；文件失效回退快照/字标，不崩。
        val personaAvatarVersion by PersonaAvatarStore.version.collectAsState()
        val homeContext = LocalContext.current
        val liveUserAvatarPath = remember(personaAvatarVersion, roleplayUiSnapshot?.userAvatarPath) {
            PersonaAvatarStore.pathIfExists(homeContext)
                ?: roleplayUiSnapshot?.userAvatarPath?.takeIf { java.io.File(it).isFile }
        }
        val roleplayUi = roleplayUiSnapshot?.copy(userAvatarPath = liveUserAvatarPath)
        val wechatEnabled = rememberWeChatUiEnabled(
            characterId = roleplayUi?.characterId,
            snapshotEnabled = roleplayUi?.wechatUiEnabled == true,
        )
        val wechatPalette = rememberWeChatPalette()
        if (!state.isConversationLoaded) {
            AgentConversationLoadState(
                isLoading = isLoadingConversation,
                failed = conversationLoadFailed,
                onRetry = { onAction(AgentHomeAction.RetryConversationLoad) },
                modifier = modifier,
                wechatPalette = if (roleplayUi != null && wechatEnabled) wechatPalette else null,
            )
        } else {
            val browser = remember(conversationKey) {
                BrowserSessionRegistry.get(conversationKey ?: BrowserSessionRegistry.MANUAL_SESSION_KEY)
            }
            val wechatUi = if (roleplayUi != null && wechatEnabled) {
                WeChatChatUi(
                    characterId = roleplayUi.characterId,
                    characterName = roleplayUi.characterName,
                    avatarPath = roleplayUi.avatarPath,
                    userName = roleplayUi.userName,
                    userAvatarPath = roleplayUi.userAvatarPath,
                    palette = wechatPalette,
                    onLongPressCharacterAvatar = { onOpenCharacterEditor(roleplayUi.characterId) },
                    onLongPressUserAvatar = onOpenPersonaEditor,
                )
            } else {
                null
            }
            val compactionHistorySummaries = remember(state.history) {
                extractCompactionHistoryIndex(state.history)
            }
            CompositionLocalProvider(
                LocalRoleplayChat provides roleplayUi,
                LocalWeChatChat provides wechatUi,
                LocalAgentBrowserSession provides browser,
                LocalCompactionHistorySummaries provides compactionHistorySummaries,
            ) {
                AgentChatBody(
                    messages = state.messages,
                    conversationId = conversationKey.orEmpty(),
                    modelPickerState = modelPickerState,
                    topInset = topInset,
                    isCompacting = state.isCompacting,
                    isBranching = isBranching,
                    input = state.input,
                    isStreaming = state.isStreaming,
                    reasoningEffort = state.reasoningEffort,
                    availableReasoningEfforts = state.availableReasoningEfforts,
                    pendingImages = state.pendingImages,
                    pendingFileReferences = state.pendingFileReferences,
                    queuedMessages = state.queuedMessages,
                    commands = commands,
                    inputSyncVersion = state.inputSyncVersion,
                    focusInputOnSync = state.focusInputOnSync,
                    messageEdit = state.messageEdit,
                    onReasoningEffortChange = { onAction(AgentHomeAction.ReasoningEffortChanged(it)) },
                    onCompactContext = { onAction(AgentHomeAction.CompactContext) },
                    canCompactContext = state.canCompactContext,
                    onModelSelected = { onAction(AgentHomeAction.ModelSelected(it)) },
                    onSubmit = { text -> onAction(AgentHomeAction.SubmitMessage(text)) },
                    onInterruptAndSubmit = { text -> onAction(AgentHomeAction.InterruptAndSubmitMessage(text)) },
                    onSteerQueuedMessage = { id -> onAction(AgentHomeAction.SteerQueuedMessage(id)) },
                    onRecallQueuedMessage = { id, draft -> onAction(AgentHomeAction.RecallQueuedMessage(id, draft)) },
                    onRemoveQueuedMessage = { id -> onAction(AgentHomeAction.RemoveQueuedMessage(id)) },
                    onStop = { onAction(AgentHomeAction.StopRun) },
                    onAttachImage = { uri -> onAction(AgentHomeAction.ImageAttached(uri)) },
                    onAttachVideo = { uri -> onAction(AgentHomeAction.VideoAttached(uri)) },
                    onRemoveImage = { id -> onAction(AgentHomeAction.RemoveImage(id)) },
                    onAttachFiles = { uris -> onAction(AgentHomeAction.FilesAttached(uris)) },
                    onAttachFolder = { uri -> onAction(AgentHomeAction.FolderAttached(uri)) },
                    onAttachFilePath = { path -> onAction(AgentHomeAction.FilePathAttached(path)) },
                    onRemoveFileReference = { id -> onAction(AgentHomeAction.RemoveFileReference(id)) },
                    onEditMessage = { id -> onAction(AgentHomeAction.EditMessage(id)) },
                    onCancelMessageEdit = { onAction(AgentHomeAction.CancelMessageEdit) },
                    onDeleteMessage = { id -> onAction(AgentHomeAction.DeleteMessage(id)) },
                    onDeleteTurn = { id -> onAction(AgentHomeAction.DeleteTurn(id)) },
                    onRegenerateMessage = { id -> onAction(AgentHomeAction.RegenerateMessage(id)) },
                    onBranchMessage = { id ->
                        conversationKey?.let { onAction(AgentHomeAction.BranchConversation(it, id)) }
                    },
                    onSelectReplyCandidate = { id, index -> onAction(AgentHomeAction.SelectReplyCandidate(id, index)) },
                    onSuggestionClick = { prompt ->
                        onAction(AgentHomeAction.SubmitMessage(prompt))
                    },
                    onRunTraceClick = { onAction(AgentHomeAction.ExpandRunTrace) },
                    onOpenBrowser = { onAction(AgentHomeAction.OpenBrowser) },
                    conversationCreatedAtMillis = state.conversationCreatedAtMillis,
                    onBrowserCompanionVisibilityChanged = onBrowserCompanionVisibilityChanged,
                    hasEarlierMessages = state.hasEarlierMessages,
                    messageStartIndex = state.messageStartIndex,
                    earlierStatsPrefix = state.earlierStatsPrefix,
                    liveTurnUsage = state.liveTurnUsage,
                    historyLoadState = historyLoadState,
                    onLoadEarlierMessages = { onAction(AgentHomeAction.LoadEarlierMessages) },
                    onHistoryViewportChanged = { onAction(AgentHomeAction.HistoryViewportChanged(it)) },
                    isDrawerOpen = isDrawerOpen,
                    emptyContent = emptyContent,
                    inputPlaceholderOverride = inputPlaceholderOverride,
                    modifier = modifier,
                )
            }
        }
    }
}
