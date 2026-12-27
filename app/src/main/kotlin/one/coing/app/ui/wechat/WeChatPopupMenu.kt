package one.coing.app.ui.wechat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import top.yukonga.miuix.kmp.basic.Text

/**
 * 居中弹出菜单的窗口配置：必须在 Popup 外层（主窗口组合）读取窗口尺寸与 insets，
 * 再传给 Popup 内的菜单内容与 PopupPositionProvider。
 */
internal data class WeChatMenuPopupConfig(
    val maxHeight: Dp,
    val maxWidth: Dp,
    val positionProvider: PopupPositionProvider,
)

/**
 * 在主窗口组合中计算居中菜单最大高度与可视区居中定位器：
 * 高度 = 主窗口实际高度减系统栏/刘海/IME 与上下各 12dp 边距；
 * 定位 = 在扣掉系统栏/刘海/IME 后的可视区垂直居中（键盘弹起时也不会被盖住底部）。
 */
@Composable
internal fun rememberWeChatMenuPopupConfig(): WeChatMenuPopupConfig {
    val density = LocalDensity.current
    val containerSize = LocalWindowInfo.current.containerSize
    val containerHeightPx = containerSize.height
    val containerWidthPx = containerSize.width
    val insets = WindowInsets.systemBars
        .union(WindowInsets.displayCutout)
        .union(WindowInsets.ime)
    val topPx = insets.getTop(density)
    val bottomPx = insets.getBottom(density)
    val marginPx = with(density) { WeChatMenuPopupVerticalMargin.roundToPx() }
    val maxHeightPx = if (containerHeightPx <= 0) {
        Int.MAX_VALUE
    } else {
        (containerHeightPx - topPx - bottomPx - marginPx * 2).coerceAtLeast(0)
    }
    val maxWidthPx = if (containerWidthPx <= 0) {
        Int.MAX_VALUE
    } else {
        (containerWidthPx - marginPx * 2).coerceAtLeast(0)
    }
    return remember(containerHeightPx, containerWidthPx, topPx, bottomPx, marginPx, density) {
        WeChatMenuPopupConfig(
            maxHeight = if (maxHeightPx == Int.MAX_VALUE) Dp.Infinity else with(density) { maxHeightPx.toDp() },
            maxWidth = if (maxWidthPx == Int.MAX_VALUE) Dp.Infinity else with(density) { maxWidthPx.toDp() },
            positionProvider = WeChatCenteredMenuPositionProvider(
                topInsetPx = topPx,
                bottomInsetPx = bottomPx,
            ),
        )
    }
}

internal class WeChatCenteredMenuPositionProvider(
    private val topInsetPx: Int,
    private val bottomInsetPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = centeredWeChatMenuOffset(
        windowWidth = windowSize.width,
        windowHeight = windowSize.height,
        popupWidth = popupContentSize.width,
        popupHeight = popupContentSize.height,
        topInsetPx = topInsetPx,
        bottomInsetPx = bottomInsetPx,
    )
}

/**
 * 纯定位逻辑：把菜单在扣掉上下 insets 的可视区里居中，并钳制在可视区内。
 * 窗口尺寸无效时退化为按可见区左上角放置。
 */
internal fun centeredWeChatMenuOffset(
    windowWidth: Int,
    windowHeight: Int,
    popupWidth: Int,
    popupHeight: Int,
    topInsetPx: Int,
    bottomInsetPx: Int,
): IntOffset {
    val safeWindowHeight = windowHeight.coerceAtLeast(0)
    val visibleTop = topInsetPx.coerceIn(0, safeWindowHeight)
    val visibleBottom = (safeWindowHeight - bottomInsetPx.coerceAtLeast(0))
        .coerceAtLeast(visibleTop)
        .coerceAtMost(safeWindowHeight)
    val availableHeight = (visibleBottom - visibleTop).coerceAtLeast(0)
    val maxX = (windowWidth - popupWidth).coerceAtLeast(0)
    val x = ((windowWidth - popupWidth) / 2).coerceIn(0, maxX)
    val centeredY = visibleTop + (availableHeight - popupHeight) / 2
    val maxY = (visibleBottom - popupHeight).coerceAtLeast(visibleTop)
    val y = centeredY.coerceIn(visibleTop, maxY)
    return IntOffset(x, y)
}

private val WeChatMenuPopupVerticalMargin = 12.dp

/**
 * 磨砂浮层菜单容器：与底部 dock 同一套令牌（底色 alpha 0.82、描边、顶部高光），
 * 宽度 264dp 并按窗口钳制，不溢出屏幕。Popup 是独立窗口，采样不到底下内容做
 * 真模糊，靠同令牌底色 + 高光保持同一质感语言。
 */
@Composable
internal fun WeChatFrostedMenuColumn(
    palette: WeChatUiPalette,
    maxHeight: Dp,
    maxWidth: Dp,
    content: @Composable () -> Unit,
) {
    val menuWidth = minOf(WeChatFrostedMenuWidthDp.dp, maxWidth)
    Column(
        modifier = Modifier
            .width(menuWidth)
            .heightIn(max = maxHeight)
            .clip(WeChatFrostedMenuShape)
            .background(palette.dockBackground)
            .border(1.dp, palette.dockBorder, WeChatFrostedMenuShape)
            .drawWithContent {
                drawContent()
                val stroke = 1.dp.toPx()
                drawLine(
                    color = palette.dockHighlight,
                    start = Offset(22.dp.toPx(), stroke / 2f),
                    end = Offset(size.width - 22.dp.toPx(), stroke / 2f),
                    strokeWidth = stroke,
                )
            }
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
    ) {
        content()
    }
}

/** 磨砂菜单条目：高度与字号与列表页协调（16.5sp、上下 16dp）。 */
@Composable
internal fun WeChatFrostedMenuItem(
    text: String,
    palette: WeChatUiPalette,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(
            text = text,
            color = if (destructive) palette.unreadDot else palette.textPrimary,
            fontSize = 16.5.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
