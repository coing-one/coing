package one.coing.app.ui.screens.characters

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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Search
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
import one.coing.app.agent.roleplay.CharacterProfile
import one.coing.app.agent.roleplay.ExpertPreset
import one.coing.app.agent.roleplay.ExpertPresets
import one.coing.app.ui.app.LocalHorizontalCutoutSides
import one.coing.app.ui.components.CharacterAvatar
import one.coing.app.ui.state.CharacterLibraryStore
import one.coing.app.ui.wechat.WeChatCardShape
import one.coing.app.ui.wechat.WeChatControlShape
import one.coing.app.ui.wechat.WeChatUiPalette
import one.coing.app.ui.wechat.weChatDockContentInset
import one.coing.app.ui.wechat.rememberWeChatUiPalette
import one.coing.app.ui.wechat.rememberWeChatMenuPopupConfig
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CharactersTabScreen(
    store: CharacterLibraryStore,
    onOpenDetail: (String) -> Unit,
    onCreate: () -> Unit,
    onStartConversation: (String) -> Unit,
) {
    val palette = rememberWeChatUiPalette()
    var query by rememberSaveable { mutableStateOf("") }
    var expertMenuTarget by remember { mutableStateOf<CharacterProfile?>(null) }
    var expertDeleteTarget by remember { mutableStateOf<CharacterProfile?>(null) }
    val dockInset = weChatDockContentInset()
    val menuConfig = rememberWeChatMenuPopupConfig()
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            store.importCard(uri) { importedId -> onOpenDetail(importedId) }
        }
    }
    LaunchedEffect(Unit) { store.loadLibrary() }
    val term = query.trim()
    val mine = remember(store.characters, term) {
        store.filteredCharacters
            .filterNot { ExpertPresets.isExpertId(it.id) }
            .filter { profile ->
                term.isEmpty() ||
                    profile.card.name.contains(term, ignoreCase = true) ||
                    profile.card.tags.any { tag -> tag.contains(term, ignoreCase = true) }
            }
    }
    val experts = remember(store.characters, term) {
        ExpertPresets.all.mapNotNull { preset ->
            store.characters.firstOrNull { it.id == preset.id }?.let { profile -> preset to profile }
        }.filter { (preset, profile) ->
            term.isEmpty() ||
                preset.name.contains(term, ignoreCase = true) ||
                preset.summary.contains(term, ignoreCase = true) ||
                preset.category.contains(term, ignoreCase = true) ||
                profile.card.name.contains(term, ignoreCase = true)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(palette.page)) {
        val layoutDirection = LocalLayoutDirection.current
        val cutout = WindowInsets.displayCutout
            .union(WindowInsets.navigationBars)
            .only(LocalHorizontalCutoutSides.current)
            .asPaddingValues()
        val startPadding = cutout.calculateStartPadding(layoutDirection)
        val endPadding = cutout.calculateEndPadding(layoutDirection)
        val columns = when {
            maxWidth >= 840.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }
        // chunked 计算放在 LazyColumn DSL 之外，避免在 LazyListScope 中调用 remember。
        val mineRows = remember(mine, columns, term) {
            val showAdd = term.isBlank()
            val all: List<CharacterProfile?> = mine + if (showAdd) listOf(null) else emptyList()
            all.chunked(columns)
        }
        val expertRows = remember(experts, columns) { experts.chunked(columns) }
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(
                start = startPadding + 14.dp,
                end = endPadding + 14.dp,
                top = 10.dp,
                bottom = dockInset + 18.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.wechat_tab_characters),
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
                            .clickable(onClick = onCreate),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = stringResource(R.string.character_action_create),
                            tint = palette.textPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
            item(key = "search") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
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
                        Spacer(Modifier.size(8.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.wechat_characters_search_hint),
                                    color = palette.textFaint,
                                    fontSize = 14.sp,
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
            }
            item(key = "mine_title") {
                SectionTitle(stringResource(R.string.wechat_characters_mine), palette)
            }
            if (mine.isEmpty()) {
                item(key = "mine_empty") {
                    Text(
                        text = stringResource(
                            if (term.isNotBlank()) R.string.wechat_characters_no_results
                            else R.string.wechat_characters_mine_empty,
                        ),
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
                    )
                }
            } else {
                items(mineRows, key = { row -> "mine_" + row.joinToString("|") { it?.id ?: "add" } }) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEach { profile ->
                            if (profile == null) {
                                CharacterAddTile(
                                    enabled = !store.busy,
                                    onCreate = onCreate,
                                    onImport = {
                                        importer.launch(
                                            arrayOf("image/png", "application/json", "text/plain", "application/octet-stream"),
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                CharacterPortraitCard(
                                    profile = profile,
                                    onClick = { if (!store.busy) onOpenDetail(profile.id) },
                                    onToggleFavorite = { store.toggleFavorite(profile.id) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            item(key = "experts_title") {
                SectionTitle(stringResource(R.string.wechat_characters_experts), palette)
            }
            if (experts.isEmpty()) {
                item(key = "experts_empty") {
                    Text(
                        text = stringResource(R.string.wechat_characters_no_results),
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                    )
                }
            } else {
                items(expertRows, key = { row -> "expert_" + row.joinToString("|") { it.first.id } }) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEach { (preset, profile) ->
                            ExpertGridCard(
                                preset = preset,
                                profile = profile,
                                palette = palette,
                                onClick = {
                                    if (!store.isBusy) onStartConversation(profile.id)
                                },
                                onCopy = {
                                    if (!store.isBusy) {
                                        store.duplicate(profile.id) { newId ->
                                            onOpenDetail(newId)
                                        }
                                    }
                                },
                                onLongClick = {
                                    if (!store.isBusy) expertMenuTarget = profile
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }

    expertMenuTarget?.let { target ->
        Popup(
            popupPositionProvider = menuConfig.positionProvider,
            onDismissRequest = { expertMenuTarget = null },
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
                CharacterMenuItem(stringResource(R.string.wechat_expert_copy), palette) {
                    expertMenuTarget = null
                    store.duplicate(target.id) { newId -> onOpenDetail(newId) }
                }
                CharacterMenuItem(
                    text = stringResource(R.string.action_delete),
                    palette = palette,
                    destructive = true,
                ) {
                    expertMenuTarget = null
                    expertDeleteTarget = target
                }
            }
        }
    }

    expertDeleteTarget?.let { target ->
        Dialog(onDismissRequest = { expertDeleteTarget = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(WeChatCardShape)
                    .background(palette.card)
                    .padding(18.dp),
            ) {
                Text(
                    text = stringResource(R.string.wechat_expert_delete_title),
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.wechat_expert_delete_body, target.card.name),
                    color = palette.textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
                Spacer(Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        text = stringResource(R.string.action_cancel),
                        onClick = { expertDeleteTarget = null },
                    )
                    TextButton(
                        text = stringResource(R.string.action_delete),
                        onClick = {
                            expertDeleteTarget = null
                            store.delete(target.id) {}
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CharacterMenuItem(
    text: String,
    palette: WeChatUiPalette,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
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
private fun SectionTitle(text: String, palette: WeChatUiPalette) {
    Text(
        text = text,
        color = palette.textSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(top = 4.dp, start = 2.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExpertGridCard(
    preset: ExpertPreset,
    profile: CharacterProfile,
    palette: WeChatUiPalette,
    onClick: () -> Unit,
    onCopy: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(20.dp))
            .background(palette.card)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(preset.color)),
                contentAlignment = Alignment.Center,
            ) {
                CharacterAvatar(
                    name = profile.card.name,
                    avatarPath = profile.avatarPath,
                    size = 46.dp,
                    shape = RoundedCornerShape(14.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = preset.name,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = preset.summary,
                color = palette.textSecondary,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = preset.category,
                color = palette.accent,
                fontSize = 10.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.12f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(30.dp)
                .clip(CircleShape)
                .background(palette.controlBackground.copy(alpha = 0.86f))
                .clickable(onClick = onCopy),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.ContentCopy,
                contentDescription = stringResource(R.string.wechat_expert_copy),
                tint = palette.textSecondary,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}
