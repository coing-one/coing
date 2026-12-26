package one.coing.app.ui.components.chat

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.PopupPositionProvider

/**
 * AgentChatBody 实测的聊天可视区（窗口坐标 px）：
 * 顶部避开状态栏/微信顶栏，底部避开输入栏/系统导航栏/IME，左右避开系统栏与刘海。
 * 菜单浮层读取该值做翻转与钳制，不在菜单内部写死屏幕或输入栏高度。
 */
internal class WeChatActionMenuVisibleArea {
    var bounds: IntRect? by mutableStateOf(null)
}

internal val LocalWeChatActionMenuVisibleArea = compositionLocalOf<WeChatActionMenuVisibleArea?> { null }

/** 相对锚点气泡做翻转 + 钳制的 Popup 定位器。 */
internal class WeChatActionMenuPositionProvider(
    private val visibleBounds: IntRect?,
    private val alignEnd: Boolean,
    private val gapPx: Int,
    private val marginPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val visible = visibleBounds ?: IntRect(
            left = 0,
            top = 0,
            right = windowSize.width,
            bottom = windowSize.height,
        )
        val placement = placeWeChatActionMenu(
            anchorLeft = anchorBounds.left,
            anchorTop = anchorBounds.top,
            anchorRight = anchorBounds.right,
            anchorBottom = anchorBounds.bottom,
            menuWidth = popupContentSize.width,
            menuHeight = popupContentSize.height,
            visibleLeft = visible.left,
            visibleTop = visible.top,
            visibleRight = visible.right,
            visibleBottom = visible.bottom,
            gapPx = gapPx,
            marginPx = marginPx,
            alignEnd = alignEnd,
        )
        return IntOffset(placement.x, placement.y)
    }
}
