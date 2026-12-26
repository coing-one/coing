package one.coing.app.ui.screens.conversations

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import one.coing.app.ui.app.LocalHorizontalCutoutSides
import one.coing.app.ui.components.CharacterAvatar
import one.coing.app.ui.model.ConversationPaneUiState
import one.coing.app.ui.model.ConversationSummaryUi
import one.coing.app.ui.wechat.WeChatAvatarShape
import one.coing.app.ui.wechat.WeChatCardShape
import one.coing.app.ui.wechat.WeChatCardSpacingDp
import one.coing.app.ui.wechat.WeChatChipShape
import one.coing.app.ui.wechat.WeChatControlShape
import one.coing.app.ui.wechat.WeChatMuteBellIcon
import one.coing.app.ui.wechat.WeChatUiPalette
import one.coing.app.ui.wechat.weChatDockContentInset
import one.coing.app.ui.wechat.weChatUnreadBadge
import one.coing.app.ui.wechat.rememberWeChatMenuPopupConfig
import one.coing.app.ui.wechat.rememberWeChatUiPalette
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

private enum class ConversationChip { All, Unread, Pinned }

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
    var chipName by rememberSaveable { mutableStateOf(ConversationChip.All.name) }
    val chip = ConversationChip.entries.firstOrNull { it.name == chipName } ?: ConversationChip.All
    var projectFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var showModeMenu by remember { mutableStateOf(false) }
    var showPlusMenu by remember { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<ConversationSummaryUi?>(null) }
    val dockInset = weChatDockContentInset()
    val menuConfig = rememberWeChatMenuPopupConfig()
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
        when (chip) {
            ConversationChip.All -> base
            ConversationChip.Unread -> base.filter { it.unreadCount > 0 }
            ConversationChip.Pinned -> base.filter { it.isPinned }
        }
    }
    val allCount = base.size
    val unreadCount = base.count { it.unreadCount > 0 }
    val pinnedCount = base.count { it.isPinned }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(palette.page)) {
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
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(top = 12.dp, bottom = 4.dp)
                    .clip(WeChatCardShape)
                    .background(palette.groupBar)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConversationChipItem(
                    text = stringResource(R.string.wechat_chip_all),
                    count = allCount,
                    selected = chip == ConversationChip.All,
                    palette = palette,
                    onClick = { chipName = ConversationChip.All.name },
                )
                ConversationChipItem(
                    text = stringResource(R.string.wechat_chip_unread),
                    count = unreadCount,
                    selected = chip == ConversationChip.Unread,
                    palette = palette,
                    onClick = { chipName = ConversationChip.Unread.name },
                )
                ConversationChipItem(
                    text = stringResource(R.string.wechat_chip_pinned),
                    count = pinnedCount,
                    selected = chip == ConversationChip.Pinned,
                    palette = palette,
                    onClick = { chipName = ConversationChip.Pinned.name },
                )
            }

            if (visible.isEmpty()) {
                ConversationEmptyState(
                    palette = palette,
                    isSearching = query.isNotBlank() || chip != ConversationChip.All || activeProjectFilter != null,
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

    if (showModeMenu) {
        Popup(
            popupPositionProvider = menuConfig.positionProvider,
            onDismissRequest = { showModeMenu = false },
            properties = PopupProperties(focusable = true),
        ) {
            MenuColumn(palette, menuConfig.maxHeight) {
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
    if (showPlusMenu) {
        Popup(
            popupPositionProvider = menuConfig.positionProvider,
            onDismissRequest = { showPlusMenu = false },
            properties = PopupProperties(focusable = true),
        ) {
            MenuColumn(palette, menuConfig.maxHeight) {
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
    menuTarget?.let { target ->
        Popup(
            popupPositionProvider = menuConfig.positionProvider,
            onDismissRequest = { menuTarget = null },
            properties = PopupProperties(focusable = true),
        ) {
            MenuColumn(palette, menuConfig.maxHeight) {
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
    palette: WeChatUiPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(WeChatChipShape)
            .background(if (selected) palette.chipSelected else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = text,
            color = if (selected) palette.textPrimary else palette.chipText,
            fontSize = 14.5.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        )
        Text(
            text = count.toString(),
            color = palette.chipCount,
            fontSize = 13.5.sp,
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
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(220.dp)
            .heightIn(max = maxHeight)
            .clip(WeChatCardShape)
            .background(palette.card)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 6.dp),
    ) {
        content()
    }
}

@Composable
private fun MenuItem(text: String, destructive: Boolean = false, onClick: () -> Unit) {
    val palette = rememberWeChatUiPalette()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
    ) {
        Text(
            text = text,
            color = if (destructive) palette.unreadDot else palette.textPrimary,
            fontSize = 15.sp,
        )
    }
}
