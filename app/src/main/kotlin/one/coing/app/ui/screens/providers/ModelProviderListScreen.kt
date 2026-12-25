package one.coing.app.ui.screens.providers

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import kotlinx.coroutines.Job
import one.coing.app.EtaApp
import one.coing.app.R
import one.coing.app.data.model.ProviderSetting
import one.coing.app.data.model.ProviderCategories
import one.coing.app.data.model.ImageGenBackend
import one.coing.app.data.model.SpeechProtocol
import one.coing.app.data.model.SpeechProviderSetting
import one.coing.app.data.model.VideoProviderSetting
import one.coing.app.data.provider.BuiltinProviders
import one.coing.app.data.provider.effectiveProtocol
import one.coing.app.data.provider.hasModelProtocolOverrides
import one.coing.app.data.repository.ProviderRepository
import one.coing.app.data.repository.RuntimeConfigRepository
import one.coing.app.data.repository.SpeechProviderRepository
import one.coing.app.ui.components.DialogActions
import one.coing.app.ui.components.PreferenceGroupItem
import one.coing.app.ui.components.ScaffoldPage
import one.coing.app.ui.components.TopBarActionButton
import one.coing.app.ui.components.currentGlassOverlayBackdrop
import one.coing.app.ui.navigation.AppRoute
import one.coing.app.ui.navigation.NewProviderType
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.CollapseList
import top.yukonga.miuix.kmp.icon.symbol.ExpandList
import top.yukonga.miuix.kmp.icon.symbol.GlobalVpn
import top.yukonga.miuix.kmp.icon.symbol.ListView
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

// 顶部 category_tabs (0)、header_controls (1) 与 primary_title (2) 在排序期间始终常驻，保证首行索引稳定。
internal const val REORDER_FIRST_ITEM_INDEX = 3
private const val ReorderMotionMillis = 280
private val ReorderEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

private fun <T> reorderMotion() = tween<T>(ReorderMotionMillis, easing = ReorderEasing)

private fun reorderFade(delayMillis: Int = 0) =
    tween<Float>(ReorderMotionMillis / 2, delayMillis = delayMillis, easing = LinearEasing)

private fun providerRowKey(id: String): String = "provider:$id"

internal fun <T> moveListItem(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex == toIndex || fromIndex !in items.indices || toIndex !in items.indices) return items
    return items.toMutableList().apply {
        add(toIndex, removeAt(fromIndex))
    }
}

/**
 * 以视口绝对 Y 坐标判定换位，并要求 LazyColumn 已完成上一次交换的布局（index 与状态一致），
 * 避免高刷屏同帧连续触控基于旧 offset 重复交换导致回弹闪烁。
 */
private fun trySwapDraggedProvider(
    activeId: String,
    targetViewportY: Float,
    currentOrder: List<ProviderSetting>,
    listState: LazyListState,
    onReorder: (List<ProviderSetting>) -> Unit,
    onSwapped: () -> Unit,
): Boolean {
    val currentIndex = currentOrder.indexOfFirst { it.id == activeId }
    if (currentIndex == -1) return false
    val visible = listState.layoutInfo.visibleItemsInfo
    val currentInfo = visible.firstOrNull { it.key == providerRowKey(activeId) } ?: return false
    if (currentInfo.index != REORDER_FIRST_ITEM_INDEX + currentIndex) return false

    val offsetDelta = targetViewportY - currentInfo.offset
    val draggedCenter = targetViewportY + currentInfo.size / 2f
    val targetIndex = when {
        offsetDelta > 0f && currentIndex < currentOrder.lastIndex -> {
            val nextInfo = visible.firstOrNull { it.key == providerRowKey(currentOrder[currentIndex + 1].id) }
            if (nextInfo != null && draggedCenter > nextInfo.offset + nextInfo.size / 2f) currentIndex + 1 else null
        }
        offsetDelta < 0f && currentIndex > 0 -> {
            val prevInfo = visible.firstOrNull { it.key == providerRowKey(currentOrder[currentIndex - 1].id) }
            if (prevInfo != null && draggedCenter < prevInfo.offset + prevInfo.size / 2f) currentIndex - 1 else null
        }
        else -> null
    } ?: return false

    val anchorIndex = listState.firstVisibleItemIndex
    val anchorOffset = listState.firstVisibleItemScrollOffset
    onReorder(moveListItem(currentOrder, currentIndex, targetIndex))
    // 保持当前首可见项坐标锚定，防止交换顶部条目时列表跟随该 key 一起滚动。
    listState.requestScrollToItem(anchorIndex, anchorOffset)
    onSwapped()
    return true
}

@Composable
internal fun ModelProviderListScreen(
    onNavigate: (AppRoute) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val providers by ProviderRepository.providersFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val speechProviders by SpeechProviderRepository.providersFlow()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val videoProviders by SpeechProviderRepository.videoProvidersFlow()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var category by rememberSaveable { mutableStateOf(ProviderCategories.TEXT) }
    val selectedProviderId by RuntimeConfigRepository.selectedProviderIdFlow().collectAsStateWithLifecycle(initialValue = null)
    var searchQuery by remember { mutableStateOf("") }
    var showDisabled by rememberSaveable { mutableStateOf(false) }
    var reordering by remember { mutableStateOf(false) }
    var animateReorderPlacements by remember { mutableStateOf(false) }
    var orderedProviders by remember { mutableStateOf<List<ProviderSetting>>(emptyList()) }
    var draggedId by remember { mutableStateOf<String?>(null) }
    var draggedTargetViewportY by remember { mutableFloatStateOf(0f) }
    var settlingId by remember { mutableStateOf<String?>(null) }
    val settleOffset = remember { Animatable(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val latestOrderedProviders by rememberUpdatedState(orderedProviders)
    var providerToDelete by remember { mutableStateOf<ProviderSetting?>(null) }
    var retainedProviderToDelete by remember { mutableStateOf<ProviderSetting?>(null) }
    if (providerToDelete != null) retainedProviderToDelete = providerToDelete
    var speechProviderToDelete by remember { mutableStateOf<SpeechProviderSetting?>(null) }
    var retainedSpeechProviderToDelete by remember { mutableStateOf<SpeechProviderSetting?>(null) }
    if (speechProviderToDelete != null) retainedSpeechProviderToDelete = speechProviderToDelete
    var videoProviderToDelete by remember { mutableStateOf<VideoProviderSetting?>(null) }
    var retainedVideoProviderToDelete by remember { mutableStateOf<VideoProviderSetting?>(null) }
    if (videoProviderToDelete != null) retainedVideoProviderToDelete = videoProviderToDelete

    val enabledProviders = remember(providers) { providers.filter(ProviderSetting::isEnabled) }
    val disabledProviders = remember(providers) { providers.filterNot(ProviderSetting::isEnabled) }
    val isSearching = searchQuery.isNotBlank()
    val disabledExpanded = showDisabled || enabledProviders.isEmpty()

    LaunchedEffect(Unit) {
        RuntimeConfigRepository.ensureDefaults(EtaApp.serviceInstance)
    }
    LaunchedEffect(reordering) {
        if (reordering) {
            withFrameNanos { }
            animateReorderPlacements = true
        } else {
            animateReorderPlacements = false
            settleJob?.cancel()
            settlingId = null
            settleOffset.snapTo(0f)
            draggedId = null
        }
    }
    LaunchedEffect(providers, reordering, draggedId) {
        if (!reordering || draggedId != null) return@LaunchedEffect
        val byId = providers.associateBy(ProviderSetting::id)
        val kept = orderedProviders.mapNotNull { byId[it.id] }
        if (kept.size <= 1) {
            reordering = false
        } else if (kept != orderedProviders) {
            orderedProviders = kept
        }
    }
    LaunchedEffect(draggedId) {
        val activeId = draggedId ?: return@LaunchedEffect
        val thresholdPx = with(density) { 64.dp.toPx() }
        val maxStepPx = with(density) { 14.dp.toPx() }
        while (draggedId == activeId) {
            val layoutInfo = listState.layoutInfo
            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == providerRowKey(activeId) }
            if (itemInfo != null) {
                val itemTop = draggedTargetViewportY
                val itemBottom = itemTop + itemInfo.size
                val topEdge = layoutInfo.viewportStartOffset + thresholdPx
                val bottomEdge = layoutInfo.viewportEndOffset - thresholdPx
                val delta = when {
                    itemBottom > bottomEdge && listState.canScrollForward ->
                        ((itemBottom - bottomEdge) / thresholdPx).coerceIn(0.2f, 1f) * maxStepPx
                    itemTop < topEdge && listState.canScrollBackward ->
                        -((topEdge - itemTop) / thresholdPx).coerceIn(0.2f, 1f) * maxStepPx
                    else -> 0f
                }
                if (delta != 0f && listState.scrollBy(delta) != 0f) {
                    trySwapDraggedProvider(
                        activeId = activeId,
                        targetViewportY = draggedTargetViewportY,
                        currentOrder = latestOrderedProviders,
                        listState = listState,
                        onReorder = { orderedProviders = it },
                        onSwapped = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
                    )
                }
            }
            withFrameNanos { }
        }
    }

    val persistOrder: (List<ProviderSetting>) -> Unit = { next ->
        val ids = next.map(ProviderSetting::id)
        scope.launch {
            ProviderRepository.reorderProviders(ids)
        }
    }
    val finishDrag: (String) -> Unit = { id ->
        if (draggedId == id) {
            val currentOffset = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.key == providerRowKey(id) }
                ?.offset
            val remaining = if (currentOffset != null) draggedTargetViewportY - currentOffset else 0f
            draggedId = null
            settlingId = id
            settleJob?.cancel()
            settleJob = scope.launch {
                settleOffset.snapTo(remaining)
                settleOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
                if (settlingId == id) settlingId = null
            }
            persistOrder(latestOrderedProviders)
        }
    }
    val enterReorder: () -> Unit = {
        val target = if (enabledProviders.size > 1 && !showDisabled) {
            enabledProviders
        } else {
            enabledProviders + disabledProviders
        }
        if (target.size > 1) {
            orderedProviders = target
            reordering = true
        }
    }
    val exitReorder: () -> Unit = {
        if (draggedId != null) {
            draggedId = null
            persistOrder(latestOrderedProviders)
        }
        reordering = false
    }
    val reorderBackState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = reorderBackState,
        isBackEnabled = reordering,
        onBackCompleted = exitReorder,
    )
    val stepMove: (Int, Int) -> Unit = { from, to ->
        val next = moveListItem(orderedProviders, from, to)
        if (next !== orderedProviders) {
            val anchorIndex = listState.firstVisibleItemIndex
            val anchorOffset = listState.firstVisibleItemScrollOffset
            orderedProviders = next
            listState.requestScrollToItem(anchorIndex, anchorOffset)
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            persistOrder(next)
        }
    }

    val displayNames = providers.associate { provider ->
        val nameRes = BuiltinProviders.defaultNameRes(provider.id, provider.name)
        provider.id to (if (nameRes != null) stringResource(nameRes) else provider.name)
    }
    val filteredProviders = remember(providers, searchQuery, displayNames) {
        val query = searchQuery.trim()
        providers.filter { provider ->
            val localizedName = displayNames[provider.id] ?: provider.name
            val protocol = provider.effectiveProtocol()
            query.isBlank() ||
                provider.name.contains(query, ignoreCase = true) ||
                localizedName.contains(query, ignoreCase = true) ||
                provider.baseUrl.contains(query, ignoreCase = true) ||
                protocol.displayName.contains(query, ignoreCase = true) ||
                protocol.listLabel.contains(query, ignoreCase = true) ||
                protocol.shortLabel.contains(query, ignoreCase = true)
        }
    }
    val showReorderButton = category == ProviderCategories.TEXT &&
        providers.size > 1 && (reordering || !isSearching)
    val primaryProviders = when {
        reordering -> orderedProviders
        isSearching -> filteredProviders
        else -> enabledProviders
    }
    val showDisabledSection = !reordering && !isSearching && disabledProviders.isNotEmpty()

    val activeDeleteTarget = providerToDelete ?: retainedProviderToDelete
    val activeDeleteName = activeDeleteTarget?.let { target ->
        displayNames[target.id] ?: target.name
    }.orEmpty()
    val onConfirmDelete: () -> Unit = {
        scope.launch {
            activeDeleteTarget?.let { provider ->
                ProviderRepository.deleteProvider(provider.id)
                RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
            }
            providerToDelete = null
        }
    }
    val onSelectProvider: (ProviderSetting) -> Unit = { provider ->
        scope.launch {
            RuntimeConfigRepository.setSelectedProviderId(provider.id)
            RuntimeConfigRepository.syncToRemotePreferences(EtaApp.serviceInstance)
        }
    }

    ScaffoldPage(
        title = stringResource(R.string.ui_model_provider_e8c7f5),
        onBack = {
            if (reordering) exitReorder() else onBack()
        },
        listState = listState,
        actions = {
            if (showReorderButton) {
                TopBarActionButton(
                    icon = if (reordering) MiuixIcons.Symbol.Ok else MiuixIcons.Symbol.Sort1,
                    contentDescription = stringResource(
                        if (reordering) R.string.provider_i18n_reorder_done else R.string.provider_i18n_reorder,
                    ),
                    onClick = { if (reordering) exitReorder() else enterReorder() },
                )
            }
        },
    ) {
        item(key = "category_tabs", contentType = "header") {
            val categories = listOf(
                ProviderCategories.TEXT to stringResource(R.string.provider_category_text),
                ProviderCategories.SPEECH to stringResource(R.string.provider_category_speech),
                ProviderCategories.IMAGE to stringResource(R.string.provider_category_image),
                ProviderCategories.VIDEO to stringResource(R.string.provider_category_video),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                categories.forEach { (value, label) ->
                    TextButton(
                        text = label,
                        modifier = Modifier.weight(1f),
                        colors = if (category == value) {
                            ButtonDefaults.textButtonColorsPrimary()
                        } else {
                            ButtonDefaults.textButtonColors()
                        },
                        onClick = {
                            category = value
                            reordering = false
                        },
                    )
                }
            }
        }
        if (category != ProviderCategories.TEXT) {
            when (category) {
                ProviderCategories.SPEECH -> {
                    item(key = "speech_settings_entry") {
                        ProviderSection(title = stringResource(R.string.provider_category_speech)) {
                            ArrowPreference(
                                title = stringResource(R.string.speech_settings_title),
                                summary = stringResource(R.string.provider_speech_settings_summary),
                                onClick = { onNavigate(AppRoute.SpeechSettings) },
                            )
                        }
                    }
                    item(key = "speech_presets_title") {
                        SmallTitle(stringResource(R.string.provider_speech_presets_title))
                    }
                    itemsIndexed(
                        items = speechProviders,
                        key = { _, provider -> providerRowKey(provider.id) },
                    ) { _, provider ->
                        SpeechProviderRow(
                            provider = provider,
                            onOpen = { onNavigate(AppRoute.SpeechProviderEdit(provider.id)) },
                            onToggle = { enabled ->
                                scope.launch { SpeechProviderRepository.setEnabled(provider.id, enabled) }
                            },
                            onDelete = { speechProviderToDelete = provider },
                        )
                    }
                    item(key = "speech_add_custom") {
                        ProviderSection(title = stringResource(R.string.provider_speech_presets_title)) {
                            ArrowPreference(
                                title = stringResource(R.string.voice_provider_add_speech),
                                summary = stringResource(R.string.voice_provider_add_speech_summary),
                                onClick = { onNavigate(AppRoute.SpeechProviderEdit()) },
                            )
                        }
                    }
                    item(key = "speech_note") {
                        Text(
                            text = stringResource(R.string.provider_speech_presets_note),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp),
                        )
                    }
                }
                ProviderCategories.IMAGE -> {
                    item(key = "image_note") {
                        SmallTitle(stringResource(R.string.provider_category_image))
                    }
                    itemsIndexed(
                        items = ImageGenBackend.entries.toList(),
                        key = { _, backend -> "image-backend-${backend.wireValue}" },
                    ) { _, backend ->
                        ProviderSection(title = stringResource(R.string.provider_image_existing_title)) {
                            ArrowPreference(
                                title = imageBackendLabel(backend),
                                summary = stringResource(R.string.provider_image_backend_summary),
                                onClick = { onNavigate(AppRoute.ImageGenSettings) },
                            )
                        }
                    }
                    item(key = "image_settings_entry") {
                        ArrowPreference(
                            title = stringResource(R.string.imagegen_settings_title),
                            summary = stringResource(R.string.provider_image_settings_summary),
                            onClick = { onNavigate(AppRoute.ImageGenSettings) },
                        )
                    }
                }
                ProviderCategories.VIDEO -> {
                    item(key = "video_note") {
                        SmallTitle(stringResource(R.string.provider_category_video))
                        Text(
                            text = stringResource(R.string.voice_provider_video_not_connected),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp),
                        )
                    }
                    itemsIndexed(
                        items = videoProviders,
                        key = { _, provider -> providerRowKey(provider.id) },
                    ) { _, provider ->
                        VideoProviderRow(
                            provider = provider,
                            onOpen = { onNavigate(AppRoute.VideoProviderEdit(provider.id)) },
                            onDelete = { videoProviderToDelete = provider },
                        )
                    }
                    item(key = "video_add_custom") {
                        ArrowPreference(
                            title = stringResource(R.string.voice_provider_add_video),
                            summary = stringResource(R.string.voice_provider_add_video_summary),
                            onClick = { onNavigate(AppRoute.VideoProviderEdit()) },
                        )
                    }
                }
            }
            return@ScaffoldPage
        }
        item(key = "header_controls", contentType = "header") {
            AnimatedVisibility(
                visible = !reordering,
                enter = expandVertically(reorderMotion(), expandFrom = Alignment.Top) +
                    fadeIn(reorderFade(delayMillis = ReorderMotionMillis / 3)),
                exit = shrinkVertically(reorderMotion(), shrinkTowards = Alignment.Top) +
                    fadeOut(reorderFade()),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    InputField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        onSearch = {},
                        expanded = false,
                        onExpandedChange = {},
                        label = stringResource(R.string.ui_search_provider_74e049),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(top = 8.dp, bottom = 4.dp),
                    )
                    ProviderSection(title = stringResource(R.string.ui_add_new_provider_74df54)) {
                        ArrowPreference(
                            title = stringResource(R.string.provider_i18n_add_custom),
                            summary = stringResource(R.string.provider_i18n_add_custom_summary),
                            startAction = {
                                Box(
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .size(24.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                        tint = MiuixTheme.colorScheme.primary,
                                    )
                                }
                            },
                            onClick = { onNavigate(AppRoute.ModelProviderNew(NewProviderType.Custom)) },
                        )
                        ArrowPreference(
                            title = stringResource(R.string.catalog_i18n_title),
                            summary = stringResource(R.string.catalog_i18n_entry_summary),
                            startAction = {
                                Box(
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .size(24.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.GlobalVpn),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                        tint = MiuixTheme.colorScheme.primary,
                                    )
                                }
                            },
                            onClick = { onNavigate(AppRoute.CommunityCatalog) },
                        )
                    }
                }
            }
        }

        if (!reordering && (isSearching || providers.isEmpty()) && filteredProviders.isEmpty()) {
            item(key = "list_empty", contentType = "empty") {
                ProviderSection(
                    title = pluralStringResource(R.plurals.provider_configured_count, 0, 0),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (providers.isEmpty()) {
                                stringResource(R.string.provider_empty)
                            } else {
                                stringResource(R.string.provider_no_matches)
                            },
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
            return@ScaffoldPage
        }

        if (reordering || primaryProviders.isNotEmpty()) {
            item(key = "primary_title", contentType = "section_title") {
                val titleText = when {
                    reordering -> stringResource(R.string.provider_i18n_reorder_hint)
                    isSearching -> pluralStringResource(
                        R.plurals.provider_configured_count,
                        primaryProviders.size,
                        primaryProviders.size,
                    )
                    else -> stringResource(R.string.provider_i18n_enabled_count, primaryProviders.size)
                }
                AnimatedContent(
                    targetState = titleText,
                    transitionSpec = { fadeIn(reorderFade(delayMillis = 40)) togetherWith fadeOut(reorderFade()) },
                    label = "provider_primary_title",
                ) { text ->
                    SmallTitle(text = text)
                }
            }
            itemsIndexed(
                items = primaryProviders,
                key = { _, provider -> providerRowKey(provider.id) },
                contentType = { _, _ -> "provider" },
            ) { index, provider ->
                val rowKey = providerRowKey(provider.id)
                val isDragged = reordering && draggedId == provider.id
                val isSettling = reordering && settlingId == provider.id
                val dragScale by animateFloatAsState(
                    targetValue = if (isDragged) 1.02f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "provider_drag_scale",
                )
                val placementSpec = if (reordering && animateReorderPlacements && !isDragged && !isSettling) {
                    spring<IntOffset>(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    )
                } else {
                    null
                }
                Box(
                    modifier = Modifier
                        .zIndex(if (isDragged || isSettling) 1f else 0f)
                        .animateItem(
                            fadeInSpec = null,
                            fadeOutSpec = null,
                            placementSpec = placementSpec,
                        )
                        .graphicsLayer {
                            // 在绘制阶段按当前布局偏移反推位移，交换帧与自动滚动期间始终贴合手指。
                            when {
                                isDragged -> {
                                    val currentOffset = listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.key == rowKey }
                                        ?.offset
                                    if (currentOffset != null) {
                                        translationY = draggedTargetViewportY - currentOffset
                                    }
                                }
                                isSettling -> translationY = settleOffset.value
                            }
                            scaleX = dragScale
                            scaleY = dragScale
                        },
                ) {
                    PreferenceGroupItem(
                        isFirst = index == 0,
                        isLast = index == primaryProviders.lastIndex,
                    ) {
                        ProviderRow(
                            provider = provider,
                            displayName = displayNames[provider.id] ?: provider.name,
                            isSelected = provider.id == selectedProviderId,
                            reordering = reordering,
                            canMoveUp = index > 0,
                            canMoveDown = index < primaryProviders.lastIndex,
                            onOpen = { onNavigate(AppRoute.ModelProviderDetail(provider.id)) },
                            onDelete = if (!provider.isBuiltIn) ({ providerToDelete = provider }) else null,
                            onSelect = { onSelectProvider(provider) },
                            onMoveUp = { stepMove(index, index - 1) },
                            onMoveDown = { stepMove(index, index + 1) },
                            dragHandleModifier = Modifier.pointerInput(provider.id) {
                                detectDragGestures(
                                    onDragStart = {
                                        val startOffset = listState.layoutInfo.visibleItemsInfo
                                            .firstOrNull { it.key == rowKey }
                                            ?.offset
                                            ?: return@detectDragGestures
                                        settleJob?.cancel()
                                        settlingId = null
                                        draggedId = provider.id
                                        draggedTargetViewportY = startOffset.toFloat()
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDrag = { change, dragAmount ->
                                        if (draggedId != provider.id) return@detectDragGestures
                                        change.consume()
                                        draggedTargetViewportY += dragAmount.y
                                        trySwapDraggedProvider(
                                            activeId = provider.id,
                                            targetViewportY = draggedTargetViewportY,
                                            currentOrder = latestOrderedProviders,
                                            listState = listState,
                                            onReorder = { orderedProviders = it },
                                            onSwapped = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            },
                                        )
                                    },
                                    onDragEnd = { finishDrag(provider.id) },
                                    onDragCancel = { finishDrag(provider.id) },
                                )
                            },
                        )
                    }
                }
            }
        }

        if (disabledProviders.isNotEmpty() && !isSearching) {
            item(key = "disabled_title", contentType = "section_title") {
                AnimatedVisibility(
                    visible = showDisabledSection,
                    enter = expandVertically(reorderMotion(), expandFrom = Alignment.Top) + fadeIn(reorderFade()),
                    exit = shrinkVertically(reorderMotion(), shrinkTowards = Alignment.Top) + fadeOut(reorderFade()),
                ) {
                    CollapsibleSectionHeader(
                        text = stringResource(R.string.provider_i18n_disabled_count, disabledProviders.size),
                        collapsible = enabledProviders.isNotEmpty(),
                        expanded = disabledExpanded,
                        onToggle = { showDisabled = !showDisabled },
                        modifier = Modifier.padding(top = if (enabledProviders.isNotEmpty()) 10.dp else 0.dp),
                    )
                }
            }
            if (showDisabledSection && disabledExpanded) {
                itemsIndexed(
                    items = disabledProviders,
                    key = { _, provider -> providerRowKey(provider.id) },
                    contentType = { _, _ -> "provider" },
                ) { index, provider ->
                    Box(
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(durationMillis = 160),
                            fadeOutSpec = tween(durationMillis = 120),
                            placementSpec = null,
                        ),
                    ) {
                        PreferenceGroupItem(
                            isFirst = index == 0,
                            isLast = index == disabledProviders.lastIndex,
                        ) {
                            ProviderRow(
                                provider = provider,
                                displayName = displayNames[provider.id] ?: provider.name,
                                isSelected = provider.id == selectedProviderId,
                                reordering = false,
                                canMoveUp = false,
                                canMoveDown = false,
                                onOpen = { onNavigate(AppRoute.ModelProviderDetail(provider.id)) },
                                onDelete = if (!provider.isBuiltIn) ({ providerToDelete = provider }) else null,
                                onSelect = { onSelectProvider(provider) },
                                onMoveUp = {},
                                onMoveDown = {},
                                dragHandleModifier = Modifier,
                            )
                        }
                    }
                }
            }
        }
    }

    GlassDialog(
        show = providerToDelete != null,
        backdrop = currentGlassOverlayBackdrop(),
        title = stringResource(R.string.ui_remove_provider_9f848f),
        summary = stringResource(R.string.provider_delete_summary, activeDeleteName),
        onDismissRequest = { providerToDelete = null },
        onDismissFinished = { if (providerToDelete == null) retainedProviderToDelete = null },
    ) {
        DialogActions(
            confirmText = stringResource(R.string.ui_delete_3755f5),
            destructive = true,
            onCancel = { providerToDelete = null },
            onConfirm = onConfirmDelete,
        )
    }
    val activeSpeechDelete = speechProviderToDelete ?: retainedSpeechProviderToDelete
    GlassDialog(
        show = speechProviderToDelete != null,
        backdrop = currentGlassOverlayBackdrop(),
        title = stringResource(R.string.ui_remove_provider_9f848f),
        summary = stringResource(R.string.provider_delete_summary, activeSpeechDelete?.name.orEmpty()),
        onDismissRequest = { speechProviderToDelete = null },
        onDismissFinished = {
            if (speechProviderToDelete == null) retainedSpeechProviderToDelete = null
        },
    ) {
        DialogActions(
            confirmText = stringResource(R.string.ui_delete_3755f5),
            destructive = true,
            onCancel = { speechProviderToDelete = null },
            onConfirm = {
                activeSpeechDelete?.let { provider ->
                    scope.launch { SpeechProviderRepository.delete(provider.id) }
                }
                speechProviderToDelete = null
            },
        )
    }
    val activeVideoDelete = videoProviderToDelete ?: retainedVideoProviderToDelete
    GlassDialog(
        show = videoProviderToDelete != null,
        backdrop = currentGlassOverlayBackdrop(),
        title = stringResource(R.string.ui_remove_provider_9f848f),
        summary = stringResource(R.string.provider_delete_summary, activeVideoDelete?.name.orEmpty()),
        onDismissRequest = { videoProviderToDelete = null },
        onDismissFinished = {
            if (videoProviderToDelete == null) retainedVideoProviderToDelete = null
        },
    ) {
        DialogActions(
            confirmText = stringResource(R.string.ui_delete_3755f5),
            destructive = true,
            onCancel = { videoProviderToDelete = null },
            onConfirm = {
                activeVideoDelete?.let { provider ->
                    scope.launch { SpeechProviderRepository.deleteVideoProvider(provider.id) }
                }
                videoProviderToDelete = null
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpeechProviderRow(
    provider: SpeechProviderSetting,
    onOpen: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val protocolLabel = when (provider.protocol) {
        SpeechProtocol.FISH -> stringResource(R.string.voice_protocol_fish)
        SpeechProtocol.MIMO -> stringResource(R.string.voice_protocol_mimo)
        SpeechProtocol.BAILIAN -> stringResource(R.string.voice_protocol_bailian)
        SpeechProtocol.OPENAI_COMPATIBLE -> stringResource(R.string.voice_protocol_openai)
    }
    BasicComponent(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = onDelete),
        endActions = {
            Switch(
                checked = provider.isEnabled,
                onCheckedChange = onToggle,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        },
    ) {
        Text(
            text = provider.name,
            fontSize = MiuixTheme.textStyles.headline1.fontSize,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = provider.baseUrl,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
        Text(
            text = listOf(
                protocolLabel,
                provider.model,
                provider.displayApiKeySummary,
                stringResource(R.string.ui_disabled_0fe5a9).takeIf { !provider.isEnabled },
            ).filterNotNull().filter { it.isNotBlank() }.joinToString(" · "),
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoProviderRow(
    provider: VideoProviderSetting,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    BasicComponent(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = onDelete),
    ) {
        Text(
            text = provider.name,
            fontSize = MiuixTheme.textStyles.headline1.fontSize,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = listOf(provider.baseUrl, provider.model, provider.displayApiKeySummary)
                .filter { it.isNotBlank() }.joinToString(" · "),
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun imageBackendLabel(backend: ImageGenBackend): String = when (backend) {
    ImageGenBackend.GEMINI -> "Gemini"
    ImageGenBackend.OPENAI_COMPATIBLE -> stringResource(R.string.provider_category_image_backend_openai_compatible)
    ImageGenBackend.XAI -> "xAI"
    ImageGenBackend.DOUBAO -> stringResource(R.string.provider_category_image_backend_doubao)
    ImageGenBackend.QWEN -> stringResource(R.string.provider_category_image_backend_qwen)
    ImageGenBackend.SILICONFLOW -> stringResource(R.string.provider_category_image_backend_siliconflow)
}

@Composable
private fun CollapsibleSectionHeader(
    text: String,
    collapsible: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 0f else -90f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "disabled_providers_chevron",
    )
    val labelColor = MiuixTheme.colorScheme.onBackgroundVariant
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (collapsible) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onToggle,
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 28.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.subtitle,
            color = labelColor,
        )
        if (collapsible) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.ExpandList),
                contentDescription = stringResource(
                    if (expanded) R.string.ui_misc_collapse_description else R.string.ui_misc_expand_description,
                ),
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer { rotationZ = chevronRotation },
                tint = labelColor.copy(alpha = 0.85f),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProviderRow(
    provider: ProviderSetting,
    displayName: String,
    isSelected: Boolean,
    reordering: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onOpen: () -> Unit,
    onDelete: (() -> Unit)?,
    onSelect: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    dragHandleModifier: Modifier,
) {
    val opacity = if (provider.isEnabled) 1f else 0.6f
    val protocolLabel = provider.effectiveProtocol().listLabel
    val fullSubtitle = listOfNotNull(
        protocolLabel,
        stringResource(R.string.provider_i18n_multi_protocol).takeIf { provider.hasModelProtocolOverrides() },
        pluralStringResource(R.plurals.provider_models_count, provider.models.size, provider.models.size),
        stringResource(R.string.ui_built_in_09ceea).takeIf { provider.isBuiltIn },
        stringResource(R.string.ui_disabled_0fe5a9).takeIf { !provider.isEnabled },
    ).joinToString(" · ")
    val dragDescription = stringResource(R.string.provider_i18n_drag_handle)

    BasicComponent(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (reordering) {
                    Modifier
                } else {
                    Modifier.combinedClickable(onClick = onOpen, onLongClick = onDelete)
                },
            )
            .graphicsLayer { alpha = opacity },
        startAction = { ProviderIcon(provider) },
        endActions = {
            AnimatedContent(
                targetState = reordering,
                transitionSpec = {
                    (fadeIn(reorderFade(delayMillis = 60)) + scaleIn(initialScale = 0.92f, animationSpec = reorderMotion()))
                        .togetherWith(fadeOut(reorderFade()))
                },
                label = "provider_row_end_actions",
            ) { isReorder ->
                if (isReorder) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.CollapseList),
                                contentDescription = stringResource(R.string.provider_i18n_move_up),
                                modifier = Modifier.size(20.dp),
                                tint = if (canMoveUp) {
                                    MiuixTheme.colorScheme.onSurfaceVariantActions
                                } else {
                                    MiuixTheme.colorScheme.disabledOnSecondaryVariant
                                },
                            )
                        }
                        IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.ExpandList),
                                contentDescription = stringResource(R.string.provider_i18n_move_down),
                                modifier = Modifier.size(20.dp),
                                tint = if (canMoveDown) {
                                    MiuixTheme.colorScheme.onSurfaceVariantActions
                                } else {
                                    MiuixTheme.colorScheme.disabledOnSecondaryVariant
                                },
                            )
                        }
                        Box(
                            modifier = dragHandleModifier
                                .size(40.dp)
                                .semantics { contentDescription = dragDescription },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.ListView),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            )
                        }
                    }
                } else {
                    Checkbox(
                        state = ToggleableState(isSelected),
                        onClick = if (provider.isEnabled) onSelect else null,
                        enabled = provider.isEnabled,
                    )
                }
            }
        },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = displayName,
                fontSize = MiuixTheme.textStyles.headline1.fontSize,
                fontWeight = FontWeight.Medium,
                color = if (!reordering && isSelected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            AnimatedVisibility(
                visible = !reordering && isSelected,
                enter = expandHorizontally(reorderMotion()) + fadeIn(reorderFade(delayMillis = 40)),
                exit = shrinkHorizontally(reorderMotion()) + fadeOut(reorderFade()),
            ) {
                Row {
                    Spacer(modifier = Modifier.width(6.dp))
                    TagChip(text = stringResource(R.string.ui_current_25e74d), tone = TagChipTone.Emphasized)
                }
            }
        }
        AnimatedVisibility(
            visible = !reordering,
            enter = expandVertically(reorderMotion(), expandFrom = Alignment.Top) + fadeIn(reorderFade(delayMillis = 40)),
            exit = shrinkVertically(reorderMotion(), shrinkTowards = Alignment.Top) + fadeOut(reorderFade()),
        ) {
            Text(
                text = provider.baseUrl,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Text(
            text = if (reordering) protocolLabel else fullSubtitle,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = if (reordering) 2.dp else 4.dp),
        )
    }
}
