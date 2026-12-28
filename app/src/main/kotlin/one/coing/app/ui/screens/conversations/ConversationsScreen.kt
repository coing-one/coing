package one.coing.app.ui.screens.conversations

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import one.coing.app.R
import one.coing.app.config.Prefs
import one.coing.app.ui.app.LocalHorizontalCutoutSides
import one.coing.app.ui.components.CharacterAvatar
import one.coing.app.ui.model.ConversationPaneUiState
import one.coing.app.ui.model.ConversationSummaryUi
import one.coing.app.ui.wechat.WeChatAvatarShape
import one.coing.app.ui.wechat.WeChatCardShape
import one.coing.app.ui.wechat.WeChatCardSpacingDp
import one.coing.app.ui.wechat.WeChatChipShape
import one.coing.app.ui.wechat.WeChatControlShape
import one.coing.app.ui.wechat.WeChatFrostedMenuColumn
import one.coing.app.ui.wechat.WeChatFrostedMenuItem
import one.coing.app.ui.wechat.WeChatMenuAnchorAlignment
import one.coing.app.ui.wechat.WeChatMuteBellIcon
import one.coing.app.ui.wechat.WeChatUiPalette
import one.coing.app.ui.wechat.weChatDockContentInset
import one.coing.app.ui.wechat.weChatUnreadBadge
import one.coing.app.ui.wechat.rememberWeChatAnchoredMenuConfig
import one.coing.app.ui.wechat.rememberWeChatMenuPopupConfig
import one.coing.app.ui.wechat.rememberWeChatUiPalette
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

/** 会话分组 chip：默认=无角色会话，角色=有角色会话。声明顺序即初始顺序。 */
internal enum class ConversationChip { Default, All, Unread, Pinned, Character }

internal val DefaultConversationChipOrder: List<ConversationChip> = ConversationChip.entries

/** 清洗持久化的 chip 顺序：丢未知/重复项，缺失项按默认序补尾。 */
internal fun sanitizeConversationChipOrder(raw: String?): List<ConversationChip> {
    val parsed = raw.orEmpty().split(',')
        .mapNotNull { name -> ConversationChip.entries.firstOrNull { it.name == name.trim() } }
        .distinct()
    return parsed + DefaultConversationChipOrder.filter { it !in parsed }
}

internal fun encodeConversationChipOrder(order: List<ConversationChip>): String =
    order.joinToString(",") { it.name }

/** 把 fromIndex 的 chip 移到 toIndex（拖动换位纯逻辑，越界原样返回）。 */
internal fun moveConversationChip(
    order: List<ConversationChip>,
    fromIndex: Int,
    toIndex: Int,
): List<ConversationChip> {
    if (fromIndex !in order.indices || toIndex !in order.indices || fromIndex == toIndex) return order
    return order.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
}

/** chip 过滤谓词：默认=无角色名，角色=有角色名。 */
internal fun conversationChipMatches(
    chip: ConversationChip,
    characterName: String?,
    unreadCount: Int,
    isPinned: Boolean,
): Boolean = when (chip) {
    ConversationChip.Default -> characterName.isNullOrBlank()
    ConversationChip.All -> true
    ConversationChip.Unread -> unreadCount > 0
    ConversationChip.Pinned -> isPinned
    ConversationChip.Character -> !characterName.isNullOrBlank()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ConversationsScreen(
    state: ConversationPaneUiState,
    onSelectConversation: (String) -> Unit,
    onNewConversation: (String?) -> Unit,
    onNewCharacterConversation: () -> Unit,
    onTogglePin: (ConversationSummaryUi) -> Unit,
    onToggleMute: (ConversationSummaryUi) -> Unit,
    onRename: (ConversationSummaryUi) -> Unit,
    onDelete: (ConversationSummaryUi) -> Unit,
    onExport: (ConversationSummaryUi) -> Unit,
    onMoveToProject: (ConversationSummaryUi) -> Unit,
    onCreateProject: () -> Unit,
    onRenameProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
) {
    val palette = rememberWeChatUiPalette()
    var query by rememberSaveable { mutableStateOf("") }
    val chipPrefs = remember { Prefs.localAgentPreferences() }
    val chipOrderState = remember {
        mutableStateOf(
            sanitizeConversationChipOrder(
                chipPrefs?.getString(Prefs.Keys.CONVERSATION_CHIP_ORDER, null),
            ),
        )
    }
    val chipOrder = chipOrderState.value
    // 初始选中 = 顺序第一项（默认序为「默认」；拖动改序后下次进来按新第一项）。
    var chipName by rememberSaveable { mutableStateOf(chipOrder.first().name) }
    val chip = ConversationChip.entries.firstOrNull { it.name == chipName } ?: chipOrder.first()
    val draggingChipState = remember { mutableStateOf<ConversationChip?>(null) }
    val chipDragOffsetState = remember { mutableFloatStateOf(0f) }
    val chipWidths = remember { mutableStateMapOf<ConversationChip, Int>() }
    val haptic = LocalHapticFeedback.current
    val chipSpacingPx = with(LocalDensity.current) { 4.dp.toPx() }
    var projectFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var showModeMenu by remember { mutableStateOf(false) }
    var showPlusMenu by remember { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<ConversationSummaryUi?>(null) }
    val dockInset = weChatDockContentInset()
    val menuConfig = rememberWeChatMenuPopupConfig()
    val modeMenuConfig = rememberWeChatAnchoredMenuConfig(WeChatMenuAnchorAlignment.Start)
    val plusMenuConfig = rememberWeChatAnchoredMenuConfig(WeChatMenuAnchorAlignment.End)
    val activeProjectFilter = projectFilter?.takeIf { id -> state.projects.any { it.id == id } }

    val base = remember(state.conversations, query, activeProjectFilter) {
        val q = query.trim()
        state.conversations.filter { item ->
            (activeProjectFilter == null || item.projectId == activeProjectFilter) &&
                (q.isBlank() ||
                    item.title.contains(q, ignoreCase = true) ||
                    item.preview.contains(q, ignoreCase = true))
        }
    }
    val visible = remember(base, chip) {
        base.filter {
            conversationChipMatches(chip, it.characterName, it.unreadCount, it.isPinned)
        }
    }
    val chipCounts = remember(base) {
        ConversationChip.entries.associateWith { entry ->
            base.count {
                conversationChipMatches(entry, it.characterName, it.unreadCount, it.isPinned)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(palette.page)) {
        val layoutDirection = LocalLayoutDirection.current
        val cutout = WindowInsets.displayCutout
            .union(WindowInsets.navigationBars)
            .only(LocalHorizontalCutoutSides.current)
            .asPaddingValues()
        val startPadding = cutout.calculateStartPadding(layoutDirection)
        val endPadding = cutout.calculateEndPadding(layoutDirection)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(start = startPadding, end = endPadding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .height(42.dp)
                        .clip(WeChatControlShape)
                        .background(palette.controlBackground)
                        .border(1.dp, palette.controlBorder, WeChatControlShape)
                        .clickable { showModeMenu = true }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val label = activeProjectFilter?.let { id ->
                            state.projects.firstOrNull { it.id == id }?.name
                        } ?: stringResource(R.string.wechat_mode_conversations)
                        Text(
                            text = label,
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(64.dp),
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }

                    // 模式菜单锚定在「会话」按钮正下方展开（左缘对齐），Popup 放在按钮 Box 内。
                    if (showModeMenu) {
                        Popup(
                            popupPositionProvider = modeMenuConfig.positionProvider,
                            onDismissRequest = { showModeMenu = false },
                            properties = PopupProperties(focusable = true),
                        ) {
                            MenuColumn(palette, modeMenuConfig.maxHeight, modeMenuConfig.maxWidth) {
                                MenuItem(stringResource(R.string.wechat_mode_all)) {
                                    showModeMenu = false
                                    projectFilter = null
                                }
                                state.projects.forEach { project ->
                                    MenuItem(project.name) {
                                        showModeMenu = false
                                        projectFilter = project.id
                                    }
                                }
                                if (activeProjectFilter != null) {
                                    MenuItem(stringResource(R.string.wechat_project_rename)) {
                                        showModeMenu = false
                                        onRenameProject(activeProjectFilter)
                                    }
                                    MenuItem(stringResource(R.string.wechat_project_delete), destructive = true) {
                                        showModeMenu = false
                                        onDeleteProject(activeProjectFilter)
                                    }
                                }
                                MenuItem(stringResource(R.string.wechat_menu_new_project)) {
                                    showModeMenu = false
                                    onCreateProject()
                                }
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(WeChatControlShape)
                        .background(palette.controlBackground)
                        .border(1.dp, palette.controlBorder, WeChatControlShape)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = palette.textFaint,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.wechat_search_hint),
                                    color = palette.textFaint,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(palette.controlBackground)
                        .border(1.dp, palette.controlBorder, CircleShape)
                        .combinedClickable(
                            onClick = { onNewConversation(activeProjectFilter) },
                            onLongClick = { showPlusMenu = true },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = stringResource(R.string.wechat_new_chat),
                        tint = palette.textPrimary,
                        modifier = Modifier.size(21.dp),
                    )

                    // + 长按菜单同样锚定在其按钮下方（右缘对齐）。
                    if (showPlusMenu) {
                        Popup(
                            popupPositionProvider = plusMenuConfig.positionProvider,
                            onDismissRequest = { showPlusMenu = false },
                            properties = PopupProperties(focusable = true),
                        ) {
                            MenuColumn(palette, plusMenuConfig.maxHeight, plusMenuConfig.maxWidth) {
                                MenuItem(stringResource(R.string.wechat_new_chat)) {
                                    showPlusMenu = false
                                    onNewConversation(activeProjectFilter)
                                }
                                MenuItem(stringResource(R.string.wechat_new_character_chat)) {
                                    showPlusMenu = false
                                    onNewCharacterConversation()
                                }
                            }
                        }
                    }
                }
            }

            // 分组 chips：默认/全部/未读/置顶/角色（初始序），长按横向拖动排序、松手持久化；
            // 拖动期间禁用横滚防手势打架，计数基于当前搜索/项目过滤后的 base。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(top = 12.dp, bottom = 4.dp)
                    .clip(WeChatCardShape)
                    .background(palette.groupBar)
                    .horizontalScroll(
                        rememberScrollState(),
                        enabled = draggingChipState.value == null,
                    )
                    .padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                chipOrder.forEach { entry ->
                    ConversationChipItem(
                        text = stringResource(
                            when (entry) {
                                ConversationChip.Default -> R.string.wechat_chip_default
                                ConversationChip.All -> R.string.wechat_chip_all
                                ConversationChip.Unread -> R.string.wechat_chip_unread
                                ConversationChip.Pinned -> R.string.wechat_chip_pinned
                                ConversationChip.Character -> R.string.wechat_chip_character
                            },
                        ),
                        count = chipCounts[entry] ?: 0,
                        selected = chip == entry,
                        dragging = draggingChipState.value == entry,
                        dragOffsetPx = if (draggingChipState.value == entry) {
                            chipDragOffsetState.floatValue
                        } else {
                            0f
                        },
                        palette = palette,
                        onClick = { chipName = entry.name },
                        onMeasured = { widthPx -> chipWidths[entry] = widthPx },
                        onDragStart = {
                            draggingChipState.value = entry
                            chipDragOffsetState.floatValue = 0f
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDrag = { deltaPx ->
                            chipDragOffsetState.floatValue += deltaPx
                            // 中心越过邻居中心即换位，并补偿布局位移保持视觉连续。
                            val spacingPx = chipSpacingPx
                            var guard = 0
                            while (guard++ < ConversationChip.entries.size) {
                                val order = chipOrderState.value
                                val index = order.indexOf(entry)
                                if (index < 0) break
                                val widths = order.map { chipWidths[it] ?: 0 }
                                if (widths.any { it <= 0 }) break
                                val centers = widths.indices.map { i ->
                                    widths.take(i).sum() + spacingPx * i + widths[i] / 2f
                                }
                                val draggedCenter = centers[index] + chipDragOffsetState.floatValue
                                when {
                                    index < order.lastIndex && draggedCenter > centers[index + 1] -> {
                                        chipOrderState.value = moveConversationChip(order, index, index + 1)
                                        chipDragOffsetState.floatValue -= widths[index + 1] + spacingPx
                                    }
                                    index > 0 && draggedCenter < centers[index - 1] -> {
                                        chipOrderState.value = moveConversationChip(order, index, index - 1)
                                        chipDragOffsetState.floatValue += widths[index - 1] + spacingPx
                                    }
                                    else -> break
                                }
                            }
                        },
                        onDragEnd = {
                            chipPrefs?.edit()
                                ?.putString(
                                    Prefs.Keys.CONVERSATION_CHIP_ORDER,
                                    encodeConversationChipOrder(chipOrderState.value),
                                )
                                ?.apply()
                            draggingChipState.value = null
                            chipDragOffsetState.floatValue = 0f
                        },
                    )
                }
            }

            if (visible.isEmpty()) {
                ConversationEmptyState(
                    palette = palette,
                    isSearching = query.isNotBlank() || activeProjectFilter != null || base.isNotEmpty(),
                    onNewConversation = { onNewConversation(activeProjectFilter) },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        top = 10.dp,
                        bottom = dockInset,
                    ),
                    verticalArrangement = Arrangement.spacedBy(WeChatCardSpacingDp.dp),
                ) {
                    items(visible, key = { it.id }) { conversation ->
                        ConversationSwipeCard(
                            conversation = conversation,
                            palette = palette,
                            onClick = {
                                if (menuTarget == null) onSelectConversation(conversation.id)
                            },
                            onLongClick = { menuTarget = conversation },
                            onTogglePin = { onTogglePin(conversation) },
                            onDelete = { onDelete(conversation) },
                        )
                    }
                }
            }
        }
    }

    menuTarget?.let { target ->
        Popup(
            popupPositionProvider = menuConfig.positionProvider,
            onDismissRequest = { menuTarget = null },
            properties = PopupProperties(focusable = true),
        ) {
            MenuColumn(palette, menuConfig.maxHeight, menuConfig.maxWidth) {
                MenuItem(
                    stringResource(if (target.isPinned) R.string.wechat_menu_unpin else R.string.wechat_menu_pin),
                ) {
                    menuTarget = null
                    onTogglePin(target)
                }
                MenuItem(
                    stringResource(if (target.isMuted) R.string.wechat_menu_unmute else R.string.wechat_menu_mute),
                ) {
                    menuTarget = null
                    onToggleMute(target)
                }
                MenuItem(stringResource(R.string.wechat_menu_rename)) {
                    menuTarget = null
                    onRename(target)
                }
                MenuItem(stringResource(R.string.wechat_menu_export)) {
                    menuTarget = null
                    onExport(target)
                }
                if (target.projectId != null || state.projects.isNotEmpty()) {
                    MenuItem(stringResource(R.string.wechat_menu_move_project)) {
                        menuTarget = null
                        onMoveToProject(target)
                    }
                }
                MenuItem(stringResource(R.string.wechat_menu_delete), destructive = true) {
                    menuTarget = null
                    onDelete(target)
                }
            }
        }
    }
}

@Composable
private fun ConversationChipItem(
    text: String,
    count: Int,
    selected: Boolean,
    dragging: Boolean,
    dragOffsetPx: Float,
    palette: WeChatUiPalette,
    onClick: () -> Unit,
    onMeasured: (Int) -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val chipColor by animateColorAsState(
        targetValue = if (selected || dragging) palette.chipSelected else Color.Transparent,
        animationSpec = tween(durationMillis = 180),
        label = "conversationChip",
    )
    Row(
        modifier = Modifier
            .offset { IntOffset(dragOffsetPx.roundToInt(), 0) }
            .zIndex(if (dragging) 1f else 0f)
            .height(34.dp)
            .onGloballyPositioned { coordinates -> onMeasured(coordinates.size.width) }
            .clip(WeChatChipShape)
            .background(chipColor)
            .border(
                1.dp,
                if (selected || dragging) palette.cardBorder else Color.Transparent,
                WeChatChipShape,
            )
            // 长按才进入拖动；普通点击仍是切换筛选（移动超 slop 后 clickable 自动取消）。
            .pointerInput(text) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { onDragStart() },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x)
                    },
                )
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = text,
            color = if (selected) palette.textPrimary else palette.chipText,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
        )
        Text(
            text = count.toString(),
            color = palette.chipCount,
            fontSize = 12.5.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun ConversationEmptyState(
    palette: WeChatUiPalette,
    isSearching: Boolean,
    onNewConversation: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(72.dp).clip(CircleShape).background(palette.card),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(
                if (isSearching) R.string.wechat_empty_search_title else R.string.wechat_empty_title,
            ),
            color = palette.textPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(
                if (isSearching) R.string.wechat_empty_search_summary else R.string.wechat_empty_summary,
            ),
            color = palette.textSecondary,
            fontSize = 13.sp,
        )
        if (!isSearching) {
            Spacer(Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .clip(WeChatControlShape)
                    .background(palette.accent)
                    .clickable(onClick = onNewConversation)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text(
                    text = stringResource(R.string.wechat_new_chat),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationSwipeCard(
    conversation: ConversationSummaryUi,
    palette: WeChatUiPalette,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
) {
    val density = LocalDensity.current
    val actionsWidthPx = with(density) { 148.dp.toPx() }
    val offset = remember(conversation.id) { Animatable(0f) }
    val unreadBadge = weChatUnreadBadge(conversation.unreadCount, conversation.isMuted)
    val scope = rememberCoroutineScope()
    val dragState = rememberDraggableState { delta ->
        scope.launch {
            offset.snapTo((offset.value + delta).coerceIn(-actionsWidthPx, 0f))
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WeChatCardShape),
    ) {
        Row(
            modifier = Modifier
                .matchParentSize()
                .clip(WeChatCardShape)
                .background(palette.card)
                .clickable {
                    if (offset.value < -1f) {
                        scope.launch { offset.animateTo(0f) }
                    }
                },
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(74.dp)
                    .fillMaxHeight()
                    .background(palette.controlBackground)
                    .clickable {
                        scope.launch { offset.animateTo(0f) }
                        onTogglePin()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(if (conversation.isPinned) R.string.wechat_menu_unpin else R.string.wechat_swipe_pin),
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                )
            }
            Box(
                modifier = Modifier
                    .width(74.dp)
                    .fillMaxHeight()
                    .background(palette.unreadDot)
                    .clickable {
                        scope.launch { offset.animateTo(0f) }
                        onDelete()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.wechat_swipe_delete),
                    color = Color.White,
                    fontSize = 13.sp,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .clip(WeChatCardShape)
                .background(if (conversation.isPinned) palette.cardPinned else palette.card)
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    onDragStopped = {
                        scope.launch {
                            offset.animateTo(
                                if (offset.value < -actionsWidthPx / 2f) -actionsWidthPx else 0f,
                            )
                        }
                    },
                )
                .combinedClickable(
                    onClick = {
                        if (offset.value < -1f) {
                            scope.launch { offset.animateTo(0f) }
                        } else {
                            onClick()
                        }
                    },
                    onLongClick = {
                        if (offset.value < -1f) {
                            scope.launch { offset.animateTo(0f) }
                        } else {
                            onLongClick()
                        }
                    },
                )
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(48.dp)) {
                CharacterAvatar(
                    name = conversation.characterName ?: conversation.title.ifBlank { "?" },
                    avatarPath = conversation.characterAvatarPath,
                    size = 48.dp,
                    shape = WeChatAvatarShape,
                )
                if (unreadBadge.showDot) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(palette.unreadDot)
                            .border(2.dp, palette.card, CircleShape),
                    )
                }
            }
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = conversation.title,
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (conversation.isPinned) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.wechat_pinned_label),
                            color = palette.accent,
                            fontSize = 10.sp,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = conversation.preview.ifBlank { stringResource(R.string.wechat_preview_empty) },
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.height(48.dp),
            ) {
                Text(
                    text = conversation.timeLabel,
                    color = palette.textFaint,
                    fontSize = 11.5.sp,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (conversation.isMuted) {
                        Icon(
                            imageVector = WeChatMuteBellIcon,
                            contentDescription = stringResource(R.string.wechat_muted_label),
                            tint = palette.textFaint,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    if (unreadBadge.count > 0) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 34.dp)
                                .clip(CircleShape)
                                .background(palette.unreadPillBackground)
                                .padding(horizontal = 9.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (unreadBadge.count > 99) "99+" else unreadBadge.count.toString(),
                                color = palette.unreadPillText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuColumn(
    palette: WeChatUiPalette,
    maxHeight: Dp,
    maxWidth: Dp,
    content: @Composable () -> Unit,
) {
    WeChatFrostedMenuColumn(palette, maxHeight, maxWidth, content)
}

@Composable
private fun MenuItem(text: String, destructive: Boolean = false, onClick: () -> Unit) {
    val palette = rememberWeChatUiPalette()
    WeChatFrostedMenuItem(text, palette, destructive, onClick)
}
