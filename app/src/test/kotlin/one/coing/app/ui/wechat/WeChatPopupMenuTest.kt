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
}
