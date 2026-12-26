package one.coing.app.ui.wechat

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider

/**
 * 居中弹出菜单的窗口配置：必须在 Popup 外层（主窗口组合）读取窗口尺寸与 insets，
 * 再传给 Popup 内的菜单内容与 PopupPositionProvider。
 */
internal data class WeChatMenuPopupConfig(
    val maxHeight: Dp,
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
    val containerHeightPx = LocalWindowInfo.current.containerSize.height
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
    return remember(containerHeightPx, topPx, bottomPx, marginPx, density) {
        WeChatMenuPopupConfig(
            maxHeight = if (maxHeightPx == Int.MAX_VALUE) Dp.Infinity else with(density) { maxHeightPx.toDp() },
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
