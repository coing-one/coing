package one.coing.app.ui.wechat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeChatPopupMenuTest {
    @Test
    fun centersInsideVisibleAreaAboveIme() {
        // 窗口 1000x2000，IME 弹起底 inset=800、顶 inset=100，可视区为 y=100..1200。
        val offset = centeredWeChatMenuOffset(
            windowWidth = 1000,
            windowHeight = 2000,
            popupWidth = 200,
            popupHeight = 400,
            topInsetPx = 100,
            bottomInsetPx = 800,
        )
        assertEquals(400, offset.x)
        assertEquals(450, offset.y) // 100 + (1100 - 400) / 2
        assertTrue(offset.y + 400 <= 1200)
    }

    @Test
    fun clampsIntoVisibleAreaWhenPopupIsTallerThanVisibleArea() {
        val offset = centeredWeChatMenuOffset(
            windowWidth = 600,
            windowHeight = 1000,
            popupWidth = 600,
            popupHeight = 900,
            topInsetPx = 80,
            bottomInsetPx = 300,
        )
        assertEquals(0, offset.x)
        assertEquals(80, offset.y)
    }

    @Test
    fun centersWithoutInsetsInFullWindow() {
        val offset = centeredWeChatMenuOffset(
            windowWidth = 1080,
            windowHeight = 1920,
            popupWidth = 220,
            popupHeight = 300,
            topInsetPx = 0,
            bottomInsetPx = 0,
        )
        assertEquals(430, offset.x)
        assertEquals(810, offset.y)
    }

    @Test
    fun anchoredStartAlignsLeftEdgeBelowButton() {
        // 「会话」按钮 x=42..300、y=100..226（px），菜单 264dp≈792px 宽。
        val offset = anchoredWeChatMenuOffset(
            anchorLeft = 42, anchorTop = 100, anchorRight = 300, anchorBottom = 226,
            windowWidth = 1080, windowHeight = 2400,
            popupWidth = 792, popupHeight = 600,
            gapPx = 21, alignment = WeChatMenuAnchorAlignment.Start,
            horizontalMarginPx = 24, topInsetPx = 80, bottomInsetPx = 0,
        )
        assertEquals(42, offset.x)
        assertEquals(247, offset.y)
    }

    @Test
    fun anchoredEndAlignsRightEdgeBelowButton() {
        // 右上 + 按钮 x=912..1038，菜单右缘对齐按钮右缘。
        val offset = anchoredWeChatMenuOffset(
            anchorLeft = 912, anchorTop = 100, anchorRight = 1038, anchorBottom = 226,
            windowWidth = 1080, windowHeight = 2400,
            popupWidth = 792, popupHeight = 300,
            gapPx = 21, alignment = WeChatMenuAnchorAlignment.End,
            horizontalMarginPx = 24, topInsetPx = 80, bottomInsetPx = 0,
        )
        assertEquals(246, offset.x)
        assertEquals(247, offset.y)
    }

    @Test
    fun anchoredClampsHorizontallyIntoWindow() {
        val offset = anchoredWeChatMenuOffset(
            anchorLeft = 900, anchorTop = 100, anchorRight = 1020, anchorBottom = 226,
            windowWidth = 1080, windowHeight = 2400,
            popupWidth = 792, popupHeight = 300,
            gapPx = 21, alignment = WeChatMenuAnchorAlignment.Start,
            horizontalMarginPx = 24, topInsetPx = 0, bottomInsetPx = 0,
        )
        assertEquals(1080 - 792 - 24, offset.x)
    }

    @Test
    fun anchoredFlipsAboveWhenBelowDoesNotFit() {
        val offset = anchoredWeChatMenuOffset(
            anchorLeft = 42, anchorTop = 2000, anchorRight = 300, anchorBottom = 2126,
            windowWidth = 1080, windowHeight = 2400,
            popupWidth = 792, popupHeight = 600,
            gapPx = 21, alignment = WeChatMenuAnchorAlignment.Start,
            horizontalMarginPx = 24, topInsetPx = 80, bottomInsetPx = 0,
        )
        assertEquals(2000 - 21 - 600, offset.y)
    }

    @Test
    fun anchoredClampsVerticallyWhenNeitherSideFits() {
        val offset = anchoredWeChatMenuOffset(
            anchorLeft = 42, anchorTop = 500, anchorRight = 300, anchorBottom = 626,
            windowWidth = 1080, windowHeight = 1200,
            popupWidth = 792, popupHeight = 1000,
            gapPx = 21, alignment = WeChatMenuAnchorAlignment.Start,
            horizontalMarginPx = 24, topInsetPx = 80, bottomInsetPx = 100,
        )
        // 可视区 80..1100，菜单高 1000 只能钳在 80..100。
        assertTrue(offset.y in 80..100)
    }
}
