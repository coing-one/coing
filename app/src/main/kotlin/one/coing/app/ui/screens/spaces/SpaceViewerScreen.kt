package one.coing.app.ui.screens.spaces

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import one.coing.app.R
import one.coing.app.data.db.SpaceEntity
import one.coing.app.data.repository.SpaceRepository
import one.coing.app.ui.wechat.WeChatCardShape
import one.coing.app.ui.wechat.WeChatUiPalette
import one.coing.app.ui.wechat.rememberWeChatMenuPopupConfig
import one.coing.app.ui.wechat.rememberWeChatUiPalette
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton

@Composable
internal fun SpaceViewerScreen(
    space: SpaceEntity?,
    loaded: Boolean = true,
    loadNotice: String? = null,
    onBack: () -> Unit,
    onDelete: (SpaceEntity) -> Unit,
) {
    val palette = rememberWeChatUiPalette()
    val context = LocalContext.current
    val permissionDeniedMessage = stringResource(R.string.wechat_spaces_permission_denied)
    val blockedUrlMessage = stringResource(R.string.wechat_spaces_blocked_url)
    val isolationDegradedMessage = stringResource(R.string.wechat_spaces_isolation_degraded)
    val linkCopiedMessage = stringResource(R.string.wechat_spaces_link_copied)
    val openBrowserFailedMessage = stringResource(R.string.wechat_spaces_open_browser_failed)
    val cacheClearedMessage = stringResource(R.string.wechat_spaces_cache_cleared)
    val cacheFailedMessage = stringResource(R.string.wechat_spaces_cache_failed)
    val cachePartialMessage = stringResource(R.string.wechat_spaces_cache_partial)
    if (space == null) {
        val message = when {
            !loadNotice.isNullOrBlank() -> stringResource(R.string.wechat_spaces_load_failed)
            loaded -> stringResource(R.string.wechat_spaces_not_found)
            else -> stringResource(R.string.wechat_spaces_loading)
        }
        Column(modifier = Modifier.fillMaxSize().background(palette.page)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.page)
                    .statusBarsPadding()
                    .height(54.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ViewerIconButton(
                    contentDescription = stringResource(R.string.action_back),
                    onClick = onBack,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = palette.textPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.wechat_tab_spaces),
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                )
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(message, color = palette.textSecondary, fontSize = 14.sp)
            }
        }
        return
    }
    val pageTitle = remember(space.id) { mutableStateOf(space.name) }
    val currentUrl = remember(space.id) { mutableStateOf<String?>(null) }
    var showMore by remember { mutableStateOf(false) }
    val pendingExternal = remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val permissionDeniedTick = remember { mutableIntStateOf(0) }
    val blockedTick = remember { mutableIntStateOf(0) }
    val isolationDegradedTick = remember { mutableIntStateOf(0) }
    val menuConfig = rememberWeChatMenuPopupConfig()

    LaunchedEffect(permissionDeniedTick.intValue) {
        if (permissionDeniedTick.intValue > 0) {
            Toast.makeText(
                context.applicationContext,
                permissionDeniedMessage,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    LaunchedEffect(blockedTick.intValue) {
        if (blockedTick.intValue > 0) {
            Toast.makeText(
                context.applicationContext,
                blockedUrlMessage,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    LaunchedEffect(isolationDegradedTick.intValue) {
        if (isolationDegradedTick.intValue > 0) {
            Toast.makeText(
                context.applicationContext,
                isolationDegradedMessage,
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    val callbacks = remember(space.id) {
        object : SpaceWebViewPool.Callbacks {
            override fun onExternalScheme(url: String) {
                pendingExternal.value = url
            }

            override fun onBlockedUrl(url: String) {
                blockedTick.intValue += 1
            }

            override fun onPermissionDenied() {
                permissionDeniedTick.intValue += 1
            }

            override fun onPageChanged(title: String?, url: String?) {
                if (!title.isNullOrBlank()) pageTitle.value = title
                if (!url.isNullOrBlank()) currentUrl.value = url
            }

            override fun onLoadError(message: String?) {
                // 页面级错误由 WebView 自身展示，这里不弹窗打断。
            }

            override fun onIsolationDegraded() {
                isolationDegradedTick.intValue += 1
            }
        }
    }
    val holder = remember(space.id) { SpaceWebViewPool.acquire(context, space, callbacks) }
    DisposableEffect(holder, callbacks) {
        holder.callbacks = callbacks
        onDispose { SpaceWebViewPool.detach(holder, context.applicationContext) }
    }
    val effectiveUrl = currentUrl.value ?: space.address

    Box(modifier = Modifier.fillMaxSize().background(palette.page)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.page)
                    .statusBarsPadding()
                    .height(54.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ViewerIconButton(
                    contentDescription = stringResource(R.string.action_back),
                    onClick = onBack,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = palette.textPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    text = pageTitle.value,
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                )
                ViewerIconButton(
                    contentDescription = stringResource(R.string.wechat_spaces_refresh),
                    onClick = { holder.webView.reload() },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.wechat_spaces_refresh),
                        tint = palette.textPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                ViewerIconButton(
                    contentDescription = stringResource(R.string.action_more),
                    onClick = { showMore = true },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.action_more),
                        tint = palette.textPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            AndroidView(
                factory = { hostContext ->
                    FrameLayout(hostContext).also { container ->
                        container.layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        SpaceWebViewPool.attach(holder, hostContext, container)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    if (showMore) {
        Popup(
            popupPositionProvider = menuConfig.positionProvider,
            onDismissRequest = { showMore = false },
            properties = PopupProperties(focusable = true),
        ) {
            SpaceMenuCard(palette, menuConfig.maxHeight) {
                // 本地空间的地址是相对文件名，不提供复制链接/在浏览器打开。
                if (space.type == SpaceRepository.TYPE_URL) {
                    MenuAction(stringResource(R.string.wechat_spaces_copy_link)) {
                        showMore = false
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText(space.name, effectiveUrl))
                        Toast.makeText(
                            context.applicationContext,
                            linkCopiedMessage,
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                    MenuAction(stringResource(R.string.wechat_spaces_open_in_browser)) {
                        showMore = false
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(effectiveUrl)))
                        }.onFailure {
                            Toast.makeText(
                                context.applicationContext,
                                openBrowserFailedMessage,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                }
                MenuAction(stringResource(R.string.wechat_spaces_clear_cache)) {
                    showMore = false
                    val poolResult = runCatching { SpaceWebViewPool.clearCache(context, space) }
                        .getOrElse { SpaceCacheClearResult.FAILED }
                    val localCleared = runCatching {
                        SpaceRepository.clearLocalCacheFilesSync(context, space.id)
                    }.isSuccess
                    val message = when {
                        poolResult == SpaceCacheClearResult.CLEARED && localCleared ->
                            cacheClearedMessage
                        poolResult == SpaceCacheClearResult.FAILED && !localCleared ->
                            cacheFailedMessage
                        else -> cachePartialMessage
                    }
                    Toast.makeText(
                        context.applicationContext,
                        message,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                MenuAction(stringResource(R.string.wechat_spaces_delete), destructive = true) {
                    showMore = false
                    showDeleteConfirm = true
                }
            }
        }
    }

    pendingExternal.value?.let { url ->
        ConfirmDialog(
            palette = palette,
            title = stringResource(R.string.wechat_spaces_external_scheme_title),
            body = stringResource(R.string.wechat_spaces_external_scheme_body, url.take(120)),
            confirmText = stringResource(R.string.wechat_spaces_open_external),
            onDismiss = { pendingExternal.value = null },
            onConfirm = {
                pendingExternal.value = null
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            },
        )
    }

    if (showDeleteConfirm) {
        ConfirmDialog(
            palette = palette,
            title = stringResource(R.string.wechat_spaces_delete_confirm_title),
            body = stringResource(R.string.wechat_spaces_delete_confirm_body, space.name),
            confirmText = stringResource(R.string.wechat_spaces_delete),
            destructive = true,
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                showDeleteConfirm = false
                onBack()
                onDelete(space)
            },
        )
    }
}

@Composable
private fun ViewerIconButton(
    contentDescription: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun SpaceMenuCard(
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
private fun MenuAction(text: String, destructive: Boolean = false, onClick: () -> Unit) {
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
private fun ConfirmDialog(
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
