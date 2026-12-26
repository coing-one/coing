package one.coing.app.ui.components.chat

/**
 * 微信长按菜单定位结果：菜单左上角窗口坐标（px）与相对气泡的方位。
 */
internal data class WeChatMenuPlacement(
    val x: Int,
    val y: Int,
    val above: Boolean,
)

/**
 * 长按菜单纯定位逻辑：
 * 1. 默认贴气泡下方；
 * 2. 下方空间不足时翻到气泡上方；
 * 3. 上下都不足时选空间更大的一侧，再钳制进可视区；
 * 4. 水平按气泡左/右缘对齐后在安全边距内钳制；
 * 5. 菜单比可视区还大时贴可视区安全区左上角兜底（实际内容另行限宽换行/限高滚动）。
 *
 * 全部坐标为同一坐标系（px）。可视区由调用方结合 window insets / IME / 输入栏实测给出，
 * 这里不猜测任何屏幕或输入栏高度。
 */
internal fun placeWeChatActionMenu(
    anchorLeft: Int,
    anchorTop: Int,
    anchorRight: Int,
    anchorBottom: Int,
    menuWidth: Int,
    menuHeight: Int,
    visibleLeft: Int,
    visibleTop: Int,
    visibleRight: Int,
    visibleBottom: Int,
    gapPx: Int,
    marginPx: Int,
    alignEnd: Boolean,
): WeChatMenuPlacement {
    val visibleWidth = (visibleRight - visibleLeft).coerceAtLeast(0)
    val visibleHeight = (visibleBottom - visibleTop).coerceAtLeast(0)
    val margin = marginPx.coerceAtLeast(0)
    val horizontalMargin = if (visibleWidth > margin * 2) margin else 0
    val verticalMargin = if (visibleHeight > margin * 2) margin else 0
    val safeLeft = visibleLeft + horizontalMargin
    val safeRight = (visibleRight - horizontalMargin).coerceAtLeast(safeLeft)
    val safeTop = visibleTop + verticalMargin
    val safeBottom = (visibleBottom - verticalMargin).coerceAtLeast(safeTop)

    val gap = gapPx.coerceAtLeast(0)
    val menuW = menuWidth.coerceAtLeast(0)
    val menuH = menuHeight.coerceAtLeast(0)

    val preferredX = if (alignEnd) anchorRight - menuW else anchorLeft
    val maxX = (safeRight - menuW).coerceAtLeast(safeLeft)
    val x = preferredX.coerceIn(safeLeft, maxX)

    val belowY = anchorBottom + gap
    val aboveY = anchorTop - gap - menuH
    val fitsBelow = belowY + menuH <= safeBottom
    val fitsAbove = aboveY >= safeTop
    val rawY = when {
        fitsBelow -> belowY
        fitsAbove -> aboveY
        else -> {
            val spaceBelow = safeBottom - belowY
            val spaceAbove = anchorTop - gap - safeTop
            if (spaceAbove > spaceBelow) aboveY else belowY
        }
    }
    val minY = safeTop
    val maxY = (safeBottom - menuH).coerceAtLeast(minY)
    val y = rawY.coerceIn(minY, maxY)
    return WeChatMenuPlacement(
        x = x,
        y = y,
        above = y + menuH <= anchorTop,
    )
}
