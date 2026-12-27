package one.coing.app.ui.screens.spaces

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Public
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import one.coing.app.R
import one.coing.app.data.db.SpaceEntity
import one.coing.app.ui.app.LocalHorizontalCutoutSides
import one.coing.app.ui.state.SpacesViewModel
import one.coing.app.ui.wechat.WeChatCardShape
import one.coing.app.ui.wechat.WeChatUiPalette
import one.coing.app.ui.wechat.weChatDockContentInset
import one.coing.app.ui.wechat.rememberWeChatUiPalette
import one.coing.app.ui.wechat.rememberWeChatMenuPopupConfig
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SpacesTabScreen(
    viewModel: SpacesViewModel,
    onOpenSpace: (SpaceEntity) -> Unit,
) {
    val palette = rememberWeChatUiPalette()
    val context = LocalContext.current
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<SpaceEntity?>(null) }
    var renameTarget by remember { mutableStateOf<SpaceEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<SpaceEntity?>(null) }
    var addName by rememberSaveable { mutableStateOf("") }
    var addUrl by rememberSaveable { mutableStateOf("") }
    val htmlPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addLocal(addName, uris) { created ->
                if (created != null) {
                    addName = ""
                    showAddDialog = false
                }
            }
        }
    }
    val cacheClearedMessage = stringResource(R.string.wechat_spaces_cache_cleared)
    val cachePartialMessage = stringResource(R.string.wechat_spaces_cache_partial)
    val cacheFailedMessage = stringResource(R.string.wechat_spaces_cache_failed)
    val spaceLoadFailedMessage = stringResource(R.string.wechat_spaces_load_failed)
    val spaceAddFailedMessage = stringResource(R.string.wechat_spaces_add_failed)
    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(viewModel.notice) {
        val notice = viewModel.notice ?: return@LaunchedEffect
        val message = when (notice) {
            "CACHE_CLEARED" -> cacheClearedMessage
            "CACHE_PARTIAL" -> cachePartialMessage
            "CACHE_FAILED" -> cacheFailedMessage
            "SPACE_LOAD_FAILED" -> spaceLoadFailedMessage
            else -> spaceAddFailedMessage
        }
        android.widget.Toast.makeText(context.applicationContext, message, android.widget.Toast.LENGTH_SHORT).show()
        viewModel.notice = null
    }
    val recent = remember(viewModel.spaces) {
        viewModel.spaces.sortedByDescending { it.lastUsedAt }.take(5)
    }
    val dockInset = weChatDockContentInset()
    val menuConfig = rememberWeChatMenuPopupConfig()

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(palette.page)) {
        val layoutDirection = LocalLayoutDirection.current
        val cutout = WindowInsets.displayCutout
            .union(WindowInsets.navigationBars)
            .only(LocalHorizontalCutoutSides.current)
            .asPaddingValues()
        val startPadding = cutout.calculateStartPadding(layoutDirection)
        val endPadding = cutout.calculateEndPadding(layoutDirection)
        val columns = if (maxWidth >= 600.dp) 3 else 2
        // chunked 计算放在 LazyColumn DSL 之外，避免在 LazyListScope 中调用 remember。
        val rows = remember(viewModel.spaces, columns) {
            val all: List<SpaceEntity?> = viewModel.spaces + listOf(null)
            all.chunked(columns)
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(
                start = startPadding + 14.dp,
                end = endPadding + 14.dp,
                top = 10.dp,
                bottom = dockInset + 18.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.wechat_tab_spaces),
                        color = palette.textPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(palette.controlBackground)
                            .border(1.dp, palette.controlBorder, CircleShape)
                            .clickable { showAddDialog = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = stringResource(R.string.wechat_spaces_add),
                            tint = palette.textPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
            if (viewModel.spaces.isEmpty() && viewModel.loaded) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 80.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier.size(72.dp).clip(CircleShape).background(palette.card),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Public,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.wechat_spaces_empty_title),
                            color = palette.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.wechat_spaces_empty_summary),
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(16.dp))
                        TextButton(
                            text = stringResource(R.string.wechat_spaces_add),
                            onClick = { showAddDialog = true },
                        )
                    }
                }
            } else {
                if (recent.isNotEmpty()) {
                    item(key = "recent_title") {
                        SectionLabel(stringResource(R.string.wechat_spaces_recent), palette)
                    }
                    item(key = "recent_row") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 2.dp),
                        ) {
                            items(recent, key = { "recent_${it.id}" }) { space ->
                                RecentSpaceItem(
                                    space = space,
                                    palette = palette,
                                    onClick = {
                                        viewModel.touch(space)
                                        onOpenSpace(space)
                                    },
                                    onLongClick = { menuTarget = space },
                                )
                            }
                        }
                    }
                }
                item(key = "all_title") {
                    SectionLabel(stringResource(R.string.wechat_spaces_all), palette)
                }
                items(rows, key = { row -> row.joinToString("|") { it?.id ?: "add" } }) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEach { space ->
                            if (space == null) {
                                AddSpaceTile(
                                    palette = palette,
                                    onClick = { showAddDialog = true },
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                SpaceGridCard(
                                    space = space,
                                    palette = palette,
                                    onClick = {
                                        viewModel.touch(space)
                                        onOpenSpace(space)
                                    },
                                    onLongClick = { menuTarget = space },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        repeat(columns - row.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddSpaceDialog(
            palette = palette,
            name = addName,
            url = addUrl,
            onNameChange = { addName = it },
            onUrlChange = { addUrl = it },
            onDismiss = { showAddDialog = false },
            onAddUrl = {
                viewModel.addUrl(addName, addUrl) { created ->
                    if (created != null) {
                        addName = ""
                        addUrl = ""
                        showAddDialog = false
                    }
                }
            },
            onPickHtml = { htmlPicker.launch(arrayOf("*/*")) },
        )
    }

    menuTarget?.let { target ->
        Popup(
            popupPositionProvider = menuConfig.positionProvider,
            onDismissRequest = { menuTarget = null },
            properties = PopupProperties(focusable = true),
        ) {
            Column(
                modifier = Modifier
                    .width(220.dp)
                    .heightIn(max = menuConfig.maxHeight)
                    .clip(WeChatCardShape)
                    .background(palette.card)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
            ) {
                SpaceMenuAction(
                    text = stringResource(
                        if (target.isPinned) R.string.wechat_spaces_unpin else R.string.wechat_spaces_pin,
                    ),
                ) {
                    menuTarget = null
                    viewModel.togglePin(target)
                }
                SpaceMenuAction(stringResource(R.string.wechat_spaces_rename)) {
                    menuTarget = null
                    renameTarget = target
                }
                SpaceMenuAction(stringResource(R.string.wechat_spaces_clear_cache)) {
                    menuTarget = null
                    viewModel.clearCache(target)
                }
                SpaceMenuAction(stringResource(R.string.wechat_spaces_delete), destructive = true) {
                    menuTarget = null
                    deleteTarget = target
                }
            }
        }
    }

    renameTarget?.let { target ->
        RenameSpaceDialog(
            palette = palette,
            initial = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                renameTarget = null
                viewModel.rename(target.id, name)
            },
        )
    }
    deleteTarget?.let { target ->
        SpaceConfirmDialog(
            palette = palette,
            title = stringResource(R.string.wechat_spaces_delete_confirm_title),
            body = stringResource(R.string.wechat_spaces_delete_confirm_body, target.name),
            confirmText = stringResource(R.string.wechat_spaces_delete),
            destructive = true,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                viewModel.delete(target)
            },
        )
    }
}

@Composable
private fun SectionLabel(text: String, palette: WeChatUiPalette) {
    Text(
        text = text,
        color = palette.textSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(top = 4.dp, start = 2.dp),
    )
}

@Composable
private fun SpaceIcon(space: SpaceEntity, size: Int) {
    val color = if (space.iconColor != 0) Color(space.iconColor) else Color(0xFF7FA7F5)
    Box(
        modifier = Modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp)).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = space.icon.ifBlank { space.name.trim().take(1) }.ifBlank { "空" },
            color = Color.White,
            fontSize = (size * 0.42f).sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentSpaceItem(
    space: SpaceEntity,
    palette: WeChatUiPalette,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(76.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SpaceIcon(space, 56)
        Spacer(Modifier.height(6.dp))
        Text(
            text = space.name,
            color = palette.textPrimary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpaceGridCard(
    space: SpaceEntity,
    palette: WeChatUiPalette,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(86.dp)
            .clip(WeChatCardShape)
            .background(if (space.isPinned) palette.cardPinned else palette.card)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpaceIcon(space, 44)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = space.name,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = if (space.isPinned) {
                    stringResource(R.string.wechat_spaces_pinned)
                } else {
                    if (space.type == "local") stringResource(R.string.wechat_spaces_type_local)
                    else stringResource(R.string.wechat_spaces_type_url)
                },
                color = palette.textFaint,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AddSpaceTile(
    palette: WeChatUiPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(86.dp)
            .clip(WeChatCardShape)
            .background(palette.card)
            .border(1.dp, palette.divider, WeChatCardShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.wechat_spaces_add),
                color = palette.textSecondary,
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
private fun AddSpaceDialog(
    palette: WeChatUiPalette,
    name: String,
    url: String,
    onNameChange: (String) -> Unit,
    onUrlChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onAddUrl: () -> Unit,
    onPickHtml: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(WeChatCardShape)
                .background(palette.card)
                .padding(18.dp),
        ) {
            Text(
                text = stringResource(R.string.wechat_spaces_add),
                color = palette.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(12.dp))
            SpaceTextField(
                value = name,
                onValueChange = onNameChange,
                placeholder = stringResource(R.string.wechat_spaces_name_hint),
                palette = palette,
            )
            Spacer(Modifier.height(10.dp))
            SpaceTextField(
                value = url,
                onValueChange = onUrlChange,
                placeholder = stringResource(R.string.wechat_spaces_url_hint),
                palette = palette,
            )
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(text = stringResource(R.string.wechat_spaces_import_local), onClick = onPickHtml)
                Spacer(Modifier.weight(1f))
                TextButton(text = stringResource(R.string.wechat_spaces_cancel), onClick = onDismiss)
                TextButton(
                    text = stringResource(R.string.wechat_spaces_confirm),
                    onClick = onAddUrl,
                    enabled = url.isNotBlank(),
                )
            }
        }
    }
}

@Composable
private fun RenameSpaceDialog(
    palette: WeChatUiPalette,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember(initial) { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(WeChatCardShape)
                .background(palette.card)
                .padding(18.dp),
        ) {
            Text(
                text = stringResource(R.string.wechat_spaces_rename),
                color = palette.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(12.dp))
            SpaceTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = stringResource(R.string.wechat_spaces_name_hint),
                palette = palette,
            )
            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                TextButton(text = stringResource(R.string.wechat_spaces_cancel), onClick = onDismiss)
                TextButton(
                    text = stringResource(R.string.action_save),
                    onClick = { onConfirm(value) },
                    enabled = value.isNotBlank(),
                )
            }
        }
    }
}

@Composable
private fun SpaceTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: WeChatUiPalette,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.controlBackground)
            .border(1.dp, palette.controlBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(text = placeholder, color = palette.textFaint, fontSize = 14.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SpaceMenuAction(text: String, destructive: Boolean = false, onClick: () -> Unit) {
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

@Composable
private fun SpaceConfirmDialog(
    palette: WeChatUiPalette,
    title: String,
    body: String,
    confirmText: String,
    destructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(WeChatCardShape)
                .background(palette.card)
                .padding(18.dp),
        ) {
            Text(text = title, color = palette.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(text = body, color = palette.textSecondary, fontSize = 14.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                TextButton(text = stringResource(R.string.wechat_spaces_cancel), onClick = onDismiss)
                TextButton(text = confirmText, onClick = onConfirm)
            }
        }
    }
}
