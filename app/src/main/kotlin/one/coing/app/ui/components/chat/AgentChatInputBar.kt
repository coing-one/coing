package one.coing.app.ui.components.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import one.coing.app.R
import one.coing.app.data.model.ReasoningEffort
import one.coing.app.data.repository.SpeechSettingsRepository
import one.coing.app.ui.markdown.EditorialLineHeightStyle
import one.coing.app.ui.model.AgentCommand
import one.coing.app.ui.model.AgentCommands
import one.coing.app.ui.model.AgentContextUsageUi
import one.coing.app.ui.model.AgentModelProviderGroupUi
import one.coing.app.ui.model.PendingFileReferenceUi
import one.coing.app.ui.model.PendingImageUi
import one.coing.app.ui.model.QueuedMessageUi
import one.coing.app.ui.components.SpeechDictationButton
import one.coing.app.ui.components.SpeechInputFeedback
import one.coing.app.ui.components.rememberSpeechInput
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPress
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Send
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme
import one.coing.app.ui.components.LocalChatImagePreviewer
import one.coing.app.ui.components.LocalRoleplayChat
import one.coing.app.ui.components.StatusError
import one.coing.app.ui.components.TopLayer
import one.coing.app.ui.components.color
import one.coing.app.ui.components.currentGlassOverlayBackdrop
import one.coing.app.ui.components.label
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

private val SendButtonVisualSize = ChatInputActionIconSize
private val SendIconSize = 16.dp
private val StopIconSize = 13.dp

/**
 * Agent 输入器始终保持同一空间结构，聚焦、输入和执行过程只改变状态，不搬动操作入口。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AgentChatInputBar(
    input: String,
    isCompacting: Boolean,
    contextUsage: AgentContextUsageUi,
    showContextUsage: Boolean,
    isStreaming: Boolean,
    reasoningEffort: ReasoningEffort,
    availableReasoningEfforts: List<ReasoningEffort>,
    pendingImages: List<PendingImageUi>,
    pendingFileReferences: List<PendingFileReferenceUi>,
    queuedMessages: List<QueuedMessageUi> = emptyList(),
    commands: List<AgentCommand> = emptyList(),
    modelGroups: List<AgentModelProviderGroupUi> = emptyList(),
    onModelSelected: (String) -> Unit = {},
    inputSyncVersion: Int = 0,
    focusInputOnSync: Boolean = true,
    isEditingMessage: Boolean,
    editHasLaterTurns: Boolean,
    preserveFollowingMessages: Boolean,
    onReasoningEffortChange: (ReasoningEffort) -> Unit,
    onCompactContext: () -> Unit,
    canCompactContext: Boolean,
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
    onCancelMessageEdit: () -> Unit,
    glassBackdrop: Backdrop? = null,
    placeholderOverride: String? = null,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val hapticFeedback = LocalHapticFeedback.current
    val focusRequester = remember { FocusRequester() }
    val textFieldState = rememberTextFieldState(initialText = input)
    val speechSettings by remember { SpeechSettingsRepository.settingsFlow() }.collectAsStateWithLifecycle(initialValue = null)
    val recognitionEnabled = speechSettings?.recognitionEnabled == true
    val dictation = rememberSpeechInput(
        onHoldResult = { recognized ->
            val spoken = recognized.trim()
            if (spoken.isEmpty()) return@rememberSpeechInput
            val draft = textFieldState.text.toString()
            val toSubmit = if (draft.isBlank()) {
                spoken
            } else {
                textFieldState.edit {
                    val range = selection
                    replace(range.min, range.max, spoken)
                    selection = TextRange(range.min + spoken.length)
                }
                textFieldState.text.toString().trim()
            }
            textFieldState.clearText()
            onSubmit(toSubmit)
        },
        onResult = { recognized ->
            textFieldState.edit {
                val range = selection
                replace(range.min, range.max, recognized)
                selection = TextRange(range.min + recognized.length)
            }
        },
    )
    val dictationState by dictation.state.collectAsStateWithLifecycle()
    var holdCancelling by remember { mutableStateOf(false) }
    val isHoldingSpeech =
        dictationState.active && dictationState.holdToTalk &&
            dictationState.phase != one.coing.app.agent.voice.ui.EtaSpeechPhase.RECOGNIZING
    LaunchedEffect(isHoldingSpeech) {
        if (!isHoldingSpeech) holdCancelling = false
    }
    LaunchedEffect(isEditingMessage, recognitionEnabled) { dictation.cancel() }
    var wasEditingMessage by remember { mutableStateOf(isEditingMessage) }
    var syncedVersion by remember { mutableIntStateOf(inputSyncVersion) }
    val canSend = textFieldState.text.isNotBlank() ||
        pendingImages.isNotEmpty() ||
        pendingFileReferences.isNotEmpty()
    val wechat = LocalWeChatChat.current
    var showEmojiPanel by remember { mutableStateOf(false) }
    // 表情面板打开时返回先关面板（注册晚于壳层微信返回处理，优先消费），
    // 关掉后再返回才回角色库。
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = wechat != null && showEmojiPanel,
        onBackCompleted = { showEmojiPanel = false },
    )

    LaunchedEffect(isEditingMessage, inputSyncVersion) {
        // 编辑态与排队消息撤回由外部业务状态驱动；普通输入只保留在本地，避免每个字符把聊天舞台
        // 的消息流、滚动和 Markdown 一起带入重组。
        val versionChanged = inputSyncVersion != syncedVersion
        if (isEditingMessage || wasEditingMessage || versionChanged) {
            textFieldState.setTextAndPlaceCursorAtEnd(input)
        }
        if (isEditingMessage || (versionChanged && input.isNotEmpty() && focusInputOnSync)) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
        wasEditingMessage = isEditingMessage
        syncedVersion = inputSyncVersion
    }

    Column(
        modifier = modifier
            .fillMaxWidth(),
    ) {
        if (recognitionEnabled) SpeechInputFeedback(dictation, holdCancelling = holdCancelling)
        // 斜杠命令面板：文本以 / 开头（非 // 转义）时贴在输入栏上方展开；
        // 选 /model 后原地切换为模型列表，选技能则把命令词留在输入框等待补任务。
        var showCommandModels by remember { mutableStateOf(false) }
        val commandDraft = textFieldState.text.toString()
        val commandQuery = commandDraft.removePrefix("/")
        val filteredCommands = if (
            !isEditingMessage && commandDraft.startsWith("/") && !commandDraft.startsWith("//")
        ) {
            AgentCommands.filter(commandQuery, commands)
        } else {
            emptyList()
        }
        val effectiveShowCommandModels = showCommandModels && commandDraft.startsWith("/")
        AnimatedVisibility(
            visible = !isEditingMessage && commandDraft.startsWith("/") && !commandDraft.startsWith("//") &&
                (effectiveShowCommandModels || filteredCommands.isNotEmpty()),
            enter = fadeIn(tween(160)) + expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                expandFrom = Alignment.Bottom,
            ),
            exit = fadeOut(tween(100)) + shrinkVertically(tween(150)),
        ) {
            AgentCommandPalette(
                commands = filteredCommands,
                modelGroups = modelGroups,
                showModels = effectiveShowCommandModels,
                onCommandSelected = { command ->
                    if (command.kind == AgentCommand.Kind.BuiltIn &&
                        command.name == AgentCommands.MODEL_COMMAND_NAME
                    ) {
                        showCommandModels = true
                    } else {
                        showCommandModels = false
                        textFieldState.setTextAndPlaceCursorAtEnd("/${command.name} ")
                    }
                },
                onModelSelected = { modelId ->
                    onModelSelected(modelId)
                    showCommandModels = false
                    textFieldState.setTextAndPlaceCursorAtEnd("")
                },
                modifier = Modifier.padding(start = if (wechat != null) 12.dp else 0.dp, end = if (wechat != null) 12.dp else 0.dp, bottom = 8.dp),
            )
        }
        AnimatedVisibility(
            visible = queuedMessages.isNotEmpty(),
            enter = fadeIn(tween(160)) + expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                expandFrom = Alignment.Bottom,
            ),
            exit = fadeOut(tween(100)) + shrinkVertically(tween(150)),
        ) {
            AgentChatQueueStrip(
                queuedMessages = queuedMessages,
                isStreaming = isStreaming,
                onSteer = onSteerQueuedMessage,
                onRecall = { id -> onRecallQueuedMessage(id, textFieldState.text.toString()) },
                onRemove = onRemoveQueuedMessage,
                modifier = Modifier.padding(start = if (wechat != null) 12.dp else 0.dp, end = if (wechat != null) 12.dp else 0.dp, bottom = 8.dp),
            )
        }
        AnimatedVisibility(
            visible = pendingFileReferences.isNotEmpty(),
            enter = fadeIn(tween(180)) + expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                expandFrom = Alignment.Bottom,
            ),
            exit = fadeOut(tween(120)) + shrinkVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                shrinkTowards = Alignment.Bottom,
            ),
        ) {
            PendingFileReferenceStrip(
                references = pendingFileReferences,
                onRemoveReference = onRemoveFileReference,
                modifier = Modifier.padding(start = if (wechat != null) 12.dp else 0.dp, end = if (wechat != null) 12.dp else 0.dp, bottom = 8.dp),
            )
        }

        AnimatedVisibility(
            visible = pendingImages.isNotEmpty(),
            enter = fadeIn(tween(180)) + expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                expandFrom = Alignment.Bottom,
            ),
            exit = fadeOut(tween(120)) + shrinkVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                shrinkTowards = Alignment.Bottom,
            ),
        ) {
            PendingImageStrip(
                images = pendingImages,
                onRemoveImage = onRemoveImage,
                modifier = Modifier.padding(start = if (wechat != null) 12.dp else 0.dp, end = if (wechat != null) 12.dp else 0.dp, bottom = 8.dp),
            )
        }

        AnimatedVisibility(
            visible = isEditingMessage,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(100)) + shrinkVertically(tween(140)),
        ) {
            Text(
                text = if (preserveFollowingMessages) {
                    stringResource(R.string.chat_edit_preserve_following)
                } else if (editHasLaterTurns) {
                    stringResource(R.string.chat_edit_replace_later)
                } else {
                    stringResource(R.string.chat_edit_replace_message)
                },
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                // 与输入框内正文同一起点（容器 10dp + 文本 8dp）。
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 8.dp),
            )
        }

        val isDark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
        val inputBg = if (!isDark && MiuixTheme.colorScheme.surfaceContainer == MiuixTheme.colorScheme.surface) {
            Color(0xFFF5F6F8)
        } else {
            MiuixTheme.colorScheme.surfaceContainer
        }
        val defaultInputBorderColor = MiuixTheme.colorScheme.outline.copy(alpha = 0.5f)
        val inputBorderColor by animateColorAsState(
            targetValue = when {
                isHoldingSpeech && holdCancelling -> StatusError.copy(alpha = 0.45f)
                isHoldingSpeech -> MiuixTheme.colorScheme.primary.copy(alpha = 0.38f)
                else -> defaultInputBorderColor
            },
            animationSpec = tween(durationMillis = 180),
            label = "input_container_border",
        )
        val inputBorderWidth by animateDpAsState(
            targetValue = if (isHoldingSpeech) 1.dp else 0.5.dp,
            animationSpec = tween(durationMillis = 160),
            label = "input_container_border_width",
        )
        val inputShape = remember { GlassShape(24.dp) }
        var inputContainerTopPx by remember { mutableFloatStateOf(0f) }

        // 输入框本体两套布局共用：微信模式换白底圆角与文字色，输入状态与斜杠命令逻辑不变。
        val inputField: @Composable (Modifier) -> Unit = { fieldModifier ->
            Box(
                modifier = fieldModifier
                    .defaultMinSize(minHeight = if (wechat != null) WeChatMetrics.InputFieldMinHeightDp.dp else 36.dp)
                    .padding(
                        horizontal = if (wechat != null) 12.dp else 6.dp,
                        vertical = if (wechat != null) 8.dp else 5.dp,
                    ),
                // 微信输入框单行时占位字与正文在框高内垂直居中；多行时框体长高，
                // 内容仍居中排布与真微信一致。
                contentAlignment = if (wechat != null) Alignment.CenterStart else Alignment.TopStart,
            ) {
                // 占位文字与输入正文共用同一行高，首字输入时基线不跳动。
                val inputTextStyle = if (wechat != null) {
                    // 行高盒严格 24sp（去字体内边距、上下裁剪）：上下内边距各 8dp
                    // 时单行框高恰为参考图的 40dp，不再被字体度量撑到约 43dp。
                    MiuixTheme.textStyles.body1.copy(
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.Both,
                        ),
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    )
                } else {
                    MiuixTheme.textStyles.body1.copy(
                        lineHeight = 22.sp,
                        lineHeightStyle = EditorialLineHeightStyle,
                    )
                }
                val character = LocalRoleplayChat.current
                if (textFieldState.text.isBlank()) {
                    val hintColor by animateColorAsState(
                        targetValue = when {
                            isHoldingSpeech && holdCancelling -> StatusError
                            isHoldingSpeech -> MiuixTheme.colorScheme.primary
                            wechat != null -> wechat.palette.secondaryText
                            else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                        animationSpec = tween(durationMillis = 150),
                        label = "input_hint_color",
                    )
                    Text(
                        text = when {
                            isHoldingSpeech && holdCancelling ->
                                stringResource(R.string.speech_hold_release_to_cancel)
                            isHoldingSpeech -> stringResource(R.string.voice_release_to_send)
                            // 角色对话的占位文字跟随角色；微信模式流式中也保持
                            // 「对XX说点什么…」，正在输入指示在气泡里。
                            character != null && isStreaming && wechat == null ->
                                stringResource(R.string.chat_character_typing, character.characterName)
                            character != null -> stringResource(R.string.chat_character_input_hint, character.characterName)
                            isStreaming -> stringResource(R.string.chat_eta_working)
                            wechat == null && !placeholderOverride.isNullOrBlank() -> placeholderOverride
                            else -> stringResource(R.string.chat_input_hint)
                        },
                        style = inputTextStyle,
                        color = hintColor,
                    )
                }
                BasicTextField(
                    state = textFieldState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                    textStyle = inputTextStyle.copy(
                        color = wechat?.palette?.text ?: MiuixTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(
                        wechat?.palette?.sendGreen ?: MiuixTheme.colorScheme.primary,
                    ),
                    lineLimits = TextFieldLineLimits.MultiLine(
                        minHeightInLines = 1,
                        maxHeightInLines = 6,
                    ),
                )
            }
        }

        // 既有入口逐个保留：附件（加号）、思考强度、上下文用量、语音、停止/发送（含长按打断）。
        val attachmentButton: @Composable () -> Unit = {
            // 微信模式：深度思考/上下文用量不露出，收进加号面板。
            // 思考强度点一次切到下一档（循环），压缩上下文带当前用量百分比。
            val wechatExtraOptions = if (wechat != null && !isEditingMessage) {
                buildList {
                    // 微信模式底部栏表面不出现停止键；流式中停止生成收进加号面板。
                    if (isStreaming) {
                        add(stringResource(R.string.chat_stop_generation) to onStop)
                    }
                    if (availableReasoningEfforts.isNotEmpty() && !isStreaming) {
                        add(
                            stringResource(
                                R.string.chat_reasoning_effort,
                                reasoningEffort.displayName,
                            ) to {
                                val idx = availableReasoningEfforts.indexOf(reasoningEffort)
                                val next = availableReasoningEfforts[
                                    (idx + 1).mod(availableReasoningEfforts.size)
                                ]
                                onReasoningEffortChange(next)
                            },
                        )
                    }
                    if (showContextUsage && contextUsage.contextTokens != null &&
                        canCompactContext && !isStreaming
                    ) {
                        val percent = contextUsage.progress?.let { " · ${(it * 100).toInt()}%" } ?: ""
                        add(
                            (stringResource(R.string.context_compact_action) + percent) to
                                onCompactContext,
                        )
                    }
                }
            } else {
                emptyList()
            }
            AgentAttachmentPickerButton(
                glassBackdrop = glassBackdrop,
                inputContainerTopPx = inputContainerTopPx,
                onAttachImage = onAttachImage,
                onAttachVideo = onAttachVideo,
                onAttachFiles = onAttachFiles,
                onAttachFolder = onAttachFolder,
                onAttachFilePath = onAttachFilePath,
                wechatIconTint = wechat?.palette?.iconTint,
                extraOptions = wechatExtraOptions,
            )
        }
        val thinkingChip: @Composable () -> Unit = {
            if (availableReasoningEfforts.isNotEmpty()) {
                ThinkingEffortChip(
                    effort = reasoningEffort,
                    options = availableReasoningEfforts,
                    enabled = !isStreaming,
                    glassBackdrop = glassBackdrop,
                    inputContainerTopPx = inputContainerTopPx,
                    onEffortChange = onReasoningEffortChange,
                )
            }
        }
        val contextButton: @Composable () -> Unit = {
            if (showContextUsage && contextUsage.contextTokens != null) {
                AgentContextUsageButton(
                    usage = contextUsage,
                    inputContainerTopPx = inputContainerTopPx,
                    onCompact = onCompactContext,
                    canCompact = canCompactContext && !isStreaming,
                )
            }
        }
        val speechButton: @Composable () -> Unit = {
            if (recognitionEnabled) {
                SpeechDictationButton(
                    controller = dictation,
                    enabled = !isCompacting,
                    holdCancelling = holdCancelling,
                    onHoldCancellingChange = { holdCancelling = it },
                    idleIcon = if (wechat != null) WeChatVoiceIcon else null,
                    idleIconTint = wechat?.palette?.iconTint,
                    idleSlotWidth = WeChatMetrics.InputIconDp.dp,
                    idleSlotHeight = WeChatMetrics.InputFieldMinHeightDp.dp,
                    idleIconRenderSize = WeChatMetrics.InputIconRenderDp.dp,
                )
            } else if (wechat != null) {
                // 语音识别在设置里关着时只留微信式语音图标占位，不绕过用户设置。
                // 槽位与表情/加号统一 28×40dp，图标渲染 33.6dp 使视觉直径为 28dp。
                Box(
                    modifier = Modifier.size(
                        WeChatMetrics.InputIconDp.dp,
                        WeChatMetrics.InputFieldMinHeightDp.dp,
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = WeChatVoiceIcon,
                        contentDescription = stringResource(R.string.speech_dictation),
                        modifier = Modifier.requiredSize(WeChatMetrics.InputIconRenderDp.dp),
                        tint = wechat.palette.iconTint.copy(alpha = 0.35f),
                    )
                }
            }
        }
        val cancelEditButton: @Composable () -> Unit = {
            IconButton(
                onClick = onCancelMessageEdit,
                minWidth = if (wechat != null) WeChatMetrics.InputIconDp.dp else ChatInputActionSize,
                minHeight = if (wechat != null) {
                    WeChatMetrics.InputFieldMinHeightDp.dp
                } else {
                    ChatInputActionSize
                },
            ) {
                if (wechat != null) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                        contentDescription = stringResource(R.string.ui_cancel_edit_c698df),
                        modifier = Modifier.size(ChatInputActionIconSize),
                        tint = wechat.palette.iconTint,
                    )
                } else {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                        contentDescription = stringResource(R.string.ui_cancel_edit_c698df),
                        modifier = Modifier.size(ChatInputActionIconSize),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        val showStreamingSend = isStreaming && !isCompacting && canSend
        val submitCurrentDraft: (Boolean) -> Unit = { interrupt ->
            if (canSend) {
                dictation.cancel()
                val submittedText = textFieldState.text.toString()
                textFieldState.clearText()
                if (interrupt) {
                    onInterruptAndSubmit(submittedText)
                } else {
                    onSubmit(submittedText)
                }
            }
        }
        val sendArea: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedVisibility(
                    visible = showStreamingSend && wechat == null,
                    enter = fadeIn(tween(140)) + scaleIn(tween(160), initialScale = 0.78f) + expandHorizontally(tween(160)),
                    exit = fadeOut(tween(100)) + scaleOut(tween(120), targetScale = 0.78f) + shrinkHorizontally(tween(140)),
                ) {
                    IconButton(
                        onClick = onStop,
                        minWidth = ChatInputActionSize,
                        minHeight = ChatInputActionSize,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(SendButtonVisualSize)
                                .clip(CircleShape)
                                .background(
                                    wechat?.palette?.inputFieldBackground
                                        ?: MiuixTheme.colorScheme.surfaceContainerHigh,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                                contentDescription = stringResource(R.string.chat_stop),
                                modifier = Modifier.size(StopIconSize),
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                val showPrimaryStop = isStreaming && !showStreamingSend
                if (wechat != null && showPrimaryStop) {
                    // 微信模式底部栏不出现停止键：流式中无草稿时行布局恢复加号，
                    // 停止生成收进加号面板。此分支仅作防御，不渲染任何按钮。
                    Box(
                        modifier = Modifier.size(
                            WeChatMetrics.InputIconDp.dp,
                            WeChatMetrics.InputFieldMinHeightDp.dp,
                        ),
                    )
                } else if (wechat != null && canSend && !showPrimaryStop) {
                    // 微信式绿色「发送」按钮；流式中长按仍是打断并发送，与原发送键一致。
                    Box(
                        modifier = Modifier.height(WeChatMetrics.InputFieldMinHeightDp.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .height(WeChatMetrics.InputSendButtonHeightDp.dp)
                                .clip(RoundedCornerShape(WeChatMetrics.InputSendButtonCornerDp.dp))
                                .background(wechat.palette.sendGreen)
                                .combinedClickable(
                                    enabled = canSend,
                                    onClick = { submitCurrentDraft(false) },
                                    onLongClick = if (showStreamingSend) {
                                        {
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                            submitCurrentDraft(true)
                                        }
                                    } else {
                                        null
                                    },
                                )
                                .padding(
                                    horizontal = WeChatMetrics.InputSendButtonHorizontalPaddingDp.dp,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(
                                    if (isEditingMessage && preserveFollowingMessages) {
                                        R.string.chat_save_message
                                    } else {
                                        R.string.chat_send
                                    },
                                ),
                                style = MiuixTheme.textStyles.body1.copy(fontSize = 15.sp),
                                color = Color.White,
                            )
                        }
                    }
                } else {
                    val sendCircleSize = 32.dp
                    val ink = MiuixTheme.colorScheme.onSurface.copy(alpha = 1f)
                    val sendButtonColor by animateColorAsState(
                        targetValue = when {
                            showPrimaryStop -> MiuixTheme.colorScheme.onSurface
                            canSend -> MiuixTheme.colorScheme.primary
                            else -> ink.copy(alpha = if (isDark) 0.10f else 0.06f)
                        },
                        animationSpec = tween(durationMillis = 160),
                        label = "send_button_color",
                    )
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .combinedClickable(
                                enabled = isStreaming || canSend,
                                onClick = {
                                    if (showPrimaryStop) {
                                        onStop()
                                    } else {
                                        submitCurrentDraft(false)
                                    }
                                },
                                onLongClick = if (showStreamingSend) {
                                    {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                        submitCurrentDraft(true)
                                    }
                                } else {
                                    null
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(sendCircleSize)
                                .clip(CircleShape)
                                .background(sendButtonColor),
                            contentAlignment = Alignment.Center,
                        ) {
                            AnimatedContent(
                                targetState = showPrimaryStop,
                                transitionSpec = {
                                    (fadeIn(tween(130)) + scaleIn(tween(160), initialScale = 0.72f))
                                        .togetherWith(
                                            fadeOut(tween(90)) +
                                                scaleOut(tween(110), targetScale = 0.72f)
                                        )
                                },
                                label = "send_stop_icon",
                            ) { stopIcon ->
                                Icon(
                                    painter = rememberSymbolPainter(
                                        if (stopIcon) {
                                            MiuixIcons.Symbol.Close1
                                        } else {
                                            MiuixIcons.Symbol.Send
                                        },
                                    ),
                                    contentDescription = when {
                                        stopIcon -> stringResource(R.string.chat_stop)
                                        isEditingMessage && preserveFollowingMessages -> stringResource(R.string.chat_save_message)
                                        else -> stringResource(R.string.chat_send)
                                    },
                                    modifier = Modifier.size(if (stopIcon) 15.dp else 17.dp),
                                    tint = when {
                                        stopIcon -> MiuixTheme.colorScheme.surface
                                        canSend -> MiuixTheme.colorScheme.onPrimary
                                        else -> MiuixTheme.colorScheme.disabledOnSurface
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (wechat != null) {
            // 微信输入栏（真微信截图像素量取）：背景 #F7F7F7、无顶部横线、左右边距
            // 11dp、上下 8dp、间距语音-框 11/框-表情 11/表情-加号 14dp；三图标
            // 槽位统一 28×40dp、视觉直径 28dp、与输入框同中心线（行底对齐，
            // 单行时槽高=框高故中心重合，多行时图标贴最后一行）；输入框高
            // 40dp、圆角 6dp。深度思考、上下文用量等辅助入口收进加号面板。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(wechat.palette.inputBarBackground)
                    .onGloballyPositioned { coordinates ->
                        inputContainerTopPx = coordinates.boundsInWindow().top
                    },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = WeChatMetrics.InputBarHorizontalPaddingDp.dp,
                            vertical = WeChatMetrics.InputBarVerticalPaddingDp.dp,
                        ),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    if (isEditingMessage) cancelEditButton() else speechButton()
                    Spacer(modifier = Modifier.width(WeChatMetrics.InputBarGapDp.dp))
                    inputField(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(WeChatMetrics.InputFieldCornerDp.dp))
                            .background(wechat.palette.inputFieldBackground),
                    )
                    Spacer(modifier = Modifier.width(WeChatMetrics.InputBarGapDp.dp))
                    Box(
                        modifier = Modifier
                            .size(
                                WeChatMetrics.InputIconDp.dp,
                                WeChatMetrics.InputFieldMinHeightDp.dp,
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                            ) {
                                showEmojiPanel = !showEmojiPanel
                                if (showEmojiPanel) keyboard?.hide()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (showEmojiPanel) WeChatKeyboardIcon else WeChatEmojiIcon,
                            contentDescription = stringResource(R.string.wechat_chat_emoji),
                            modifier = Modifier.requiredSize(WeChatMetrics.InputIconRenderDp.dp),
                            tint = wechat.palette.iconTint,
                        )
                    }
                    val hasDraftText = textFieldState.text.isNotBlank()
                    when {
                        // 有文字：绿色发送出现、加号隐藏（真微信）；流式中有草稿照常
                        // 显示发送（点按排队、长按打断发送）。流式中无草稿走下方
                        // 加号分支，底部栏恢复微信原样，不出现停止键。
                        hasDraftText -> {
                            Spacer(modifier = Modifier.width(WeChatMetrics.InputBarTrailingGapDp.dp))
                            sendArea()
                        }
                        // 无文字但有待发附件：加号保留（继续加附件），发送同时出现。
                        canSend -> {
                            Spacer(modifier = Modifier.width(WeChatMetrics.InputBarTrailingGapDp.dp))
                            if (!isEditingMessage) attachmentButton()
                            Spacer(modifier = Modifier.width(WeChatMetrics.InputBarGapDp.dp))
                            sendArea()
                        }
                        else -> {
                            Spacer(modifier = Modifier.width(WeChatMetrics.InputBarTrailingGapDp.dp))
                            if (!isEditingMessage) attachmentButton()
                        }
                    }
                }
                // 表情面板在输入栏下方（fake-world 形态），底色 #ECECEC。
                AnimatedVisibility(
                    visible = showEmojiPanel,
                    enter = fadeIn(tween(160)) + expandVertically(tween(160), expandFrom = Alignment.Top),
                    exit = fadeOut(tween(100)) + shrinkVertically(tween(140)),
                ) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (wechat.palette.dark) {
                                    wechat.palette.inputBarBackground
                                } else {
                                    Color(0xFFECECEC)
                                },
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itemsIndexed(WeChatEmojiPanelItems) { _, emoji ->
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        textFieldState.edit {
                                            val range = selection
                                            replace(range.min, range.max, emoji)
                                            selection = TextRange(range.min + emoji.length)
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(text = emoji, style = MiuixTheme.textStyles.body1.copy(fontSize = 22.sp))
                            }
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coordinates ->
                        inputContainerTopPx = coordinates.boundsInWindow().top
                    },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassPanel(
                            backdrop = glassBackdrop,
                            shape = inputShape,
                            style = GlassDefaults.style(isDark),
                            material = GlassMaterials.puredThinGlass(isDark),
                            stroke = GlassEdgeStrokes.forTheme(
                                isDark = isDark,
                                light = GlassEdgeStrokes.SmallLight,
                                dark = GlassEdgeStrokes.SmallDark,
                            ),
                            shadow = GlassShadows.Regular,
                            shading = false,
                            fallback = Modifier
                                .squircleSurface(
                                    color = inputBg,
                                    cornerRadius = 24.dp,
                                )
                                .squircleBorder(
                                    width = inputBorderWidth,
                                    color = inputBorderColor,
                                    cornerRadius = 24.dp,
                                ),
                        )
                        .then(
                            if (isHoldingSpeech && glassBackdrop != null && isRuntimeShaderSupported()) {
                                Modifier.border(inputBorderWidth, inputBorderColor, inputShape)
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    inputField(Modifier.fillMaxWidth())

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isEditingMessage) {
                            cancelEditButton()
                        } else {
                            attachmentButton()
                            Spacer(modifier = Modifier.width(2.dp))
                            thinkingChip()
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        contextButton()
                        if (showContextUsage && contextUsage.contextTokens != null) {
                            Spacer(modifier = Modifier.width(2.dp))
                        }

                        if (recognitionEnabled) {
                            speechButton()
                            Spacer(modifier = Modifier.width(2.dp))
                        }

                        sendArea()
                    }
                }
            }
        }
    }

}

private val WeChatEmojiPanelItems = listOf(
    "😀", "😁", "😂", "🤣", "😊", "😍", "😘", "😎", "🤔", "😅",
    "😭", "😡", "👍", "👏", "🙏", "💪", "🎉", "❤️", "🌹", "☕",
    "🍺", "🎂", "🐶", "🐱", "🌙", "⭐", "🔥", "💯", "✅", "❌",
)

/**
 * 思考强度胶囊：仅含开关两态时单击直接切换，支持多档强度时展开菜单并在胶囊上直接标明英文档位。
 */
@Composable
private fun ThinkingEffortChip(
    effort: ReasoningEffort,
    options: List<ReasoningEffort>,
    enabled: Boolean,
    glassBackdrop: Backdrop?,
    inputContainerTopPx: Float,
    onEffortChange: (ReasoningEffort) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPopup by remember { mutableStateOf(false) }
    var chipTopPx by remember { mutableFloatStateOf(0f) }
    var chipBottomPx by remember { mutableFloatStateOf(0f) }
    var measuredPopupHeightPx by remember { mutableFloatStateOf(0f) }
    val active = effort != ReasoningEffort.OFF
    val interactive = enabled && options.size > 1
    val binaryToggleTarget = remember(options, effort) {
        if (options.size == 2 && ReasoningEffort.OFF in options) {
            options.firstOrNull { it != effort }
        } else {
            null
        }
    }
    val popupAnchor = rememberGlassPopupAnchor()
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(interactive) {
        if (!interactive) showPopup = false
    }

    val colors = MiuixTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val ink = colors.onSurface.copy(alpha = 1f)
    val contentColor by animateColorAsState(
        targetValue = if (active) {
            colors.primary
        } else {
            ink.copy(alpha = if (isDark) 0.58f else 0.54f)
        },
        animationSpec = tween(durationMillis = 160),
        label = "thinking_content",
    )
    val bgColor by animateColorAsState(
        targetValue = if (active) {
            colors.primary.copy(alpha = if (isDark) 0.18f else 0.10f)
        } else {
            ink.copy(alpha = if (isDark) 0.06f else 0.038f)
        },
        animationSpec = tween(durationMillis = 160),
        label = "thinking_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) {
            colors.primary.copy(alpha = if (isDark) 0.30f else 0.22f)
        } else {
            ink.copy(alpha = if (isDark) 0.10f else 0.065f)
        },
        animationSpec = tween(durationMillis = 160),
        label = "thinking_border",
    )

    val chipLabel = when (effort) {
        ReasoningEffort.OFF -> stringResource(R.string.reasoning_chip_off)
        ReasoningEffort.DEFAULT -> stringResource(R.string.reasoning_chip_default)
        else -> effort.displayName
    }
    val accessibilityLabel = stringResource(R.string.chat_reasoning_effort, effort.displayName)
    val interactionSource = remember { MutableInteractionSource() }
    val useTransformPopup = binaryToggleTarget == null
    val popupLayout = rememberInputBarPopupLayout(
        inputContainerTopPx = inputContainerTopPx,
        anchorTopPx = chipTopPx,
        anchorBottomPx = chipBottomPx,
        measuredHeightPx = measuredPopupHeightPx,
    )
    val chipContent: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_atom),
                contentDescription = null,
                modifier = Modifier.size(14.5.dp),
                tint = contentColor,
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = chipLabel,
                style = MiuixTheme.textStyles.footnote1.copy(
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = contentColor,
                maxLines = 1,
            )
        }
    }

    Box(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .then(
                    if (useTransformPopup) {
                        Modifier
                            .glassPopupAnchor(
                                anchor = popupAnchor,
                                cornerRadius = 15.dp,
                            )
                            .onGloballyPositioned {
                                val bounds = it.boundsInWindow()
                                chipTopPx = bounds.top
                                chipBottomPx = bounds.bottom
                            }
                    } else {
                        Modifier
                    },
                )
                .heightIn(min = 30.dp)
                .clip(CircleShape)
                .background(bgColor, CircleShape)
                .border(0.5.dp, borderColor, CircleShape)
                .glassPress(interactionSource, enabled = interactive)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = interactive,
                    role = Role.Button,
                    onClick = {
                        if (binaryToggleTarget != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onEffortChange(binaryToggleTarget)
                        } else {
                            showPopup = true
                        }
                    },
                )
                .semantics {
                    contentDescription = accessibilityLabel
                }
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            chipContent()
        }
        if (binaryToggleTarget == null) {
            val overlayBackdrop = currentGlassOverlayBackdrop() ?: glassBackdrop
            TopLayer {
                GlassTransformPopup(
                    show = showPopup && interactive,
                    onDismissRequest = { showPopup = false },
                    anchor = popupAnchor,
                    backdrop = overlayBackdrop,
                    gap = popupLayout.gap,
                    sizing = GlassPopupSizing(maxHeight = popupLayout.maxHeight),
                    onMeasured = { measuredPopupHeightPx = it.height },
                    anchorContent = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .heightIn(min = 30.dp)
                                .clip(CircleShape)
                                .background(bgColor, CircleShape)
                                .border(0.5.dp, borderColor, CircleShape)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            chipContent()
                        }
                    },
                ) {
                    options.forEach { option ->
                        GlassPopupItem(
                            text = option.displayName,
                            selected = option == effort,
                            onClick = {
                                showPopup = false
                                onEffortChange(option)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingImageStrip(
    images: List<PendingImageUi>,
    onRemoveImage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val imagePreviewer = LocalChatImagePreviewer.current
    val itemBounds = remember { HashMap<String, Rect>() }
    var previousCount by remember { mutableIntStateOf(images.size) }
    LaunchedEffect(images.size) {
        if (images.size > previousCount && images.isNotEmpty()) {
            listState.animateScrollToItem(images.lastIndex)
        }
        previousCount = images.size
    }
    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(
            items = images,
            key = { _, item -> item.id },
        ) { index, image ->
            Box(
                modifier = Modifier
                    .animateItem(
                        fadeInSpec = null,
                        placementSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        fadeOutSpec = tween(durationMillis = 120),
                    )
                    .attachmentItemEntrance()
                    .size(64.dp)
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) itemBounds[image.id] = coords.boundsInWindow()
                    }
                    .graphicsLayer {
                        alpha = if (imagePreviewer?.isPresenting(PendingImagesGroupKey, index) == true) 0f else 1f
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainer)
                    .border(
                        width = 0.5.dp,
                        color = MiuixTheme.colorScheme.outline.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                    )
                    .then(
                        if (imagePreviewer != null) {
                            Modifier.clickable {
                                imagePreviewer.open(
                                    images = images.map { it.dataUrl },
                                    initialIndex = index,
                                    groupKey = PendingImagesGroupKey,
                                    sourceBoundsProvider = { page -> images.getOrNull(page)?.let { itemBounds[it.id] } },
                                    sourceCornerRadius = 12.dp,
                                )
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                rememberDataUrlBitmap(image.dataUrl)?.let { bitmap ->
                    Image(
                        bitmap = bitmap,
                        contentDescription = stringResource(R.string.chat_view_image),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                // 可见圆点保持小巧，触控区放大到右上角 32dp，避免误触缩略图。
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(32.dp)
                        .clickable(interactionSource = null, indication = null) { onRemoveImage(image.id) },
                    contentAlignment = Alignment.TopEnd,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (LocalWeChatChat.current != null) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.ui_remove_image_089db3),
                                modifier = Modifier.size(11.dp),
                                tint = Color.White,
                            )
                        } else {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                                contentDescription = stringResource(R.string.ui_remove_image_089db3),
                                modifier = Modifier.size(11.dp),
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val PendingImagesGroupKey = "pending_images_strip"
