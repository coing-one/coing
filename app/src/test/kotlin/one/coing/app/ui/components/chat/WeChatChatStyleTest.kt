package one.coing.app.ui.components.chat

import androidx.compose.ui.graphics.Color
import one.coing.app.data.model.AppearanceThemeMode
import one.coing.app.data.model.resolveDark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeChatChatStyleTest {
    @Test
    fun lightPaletteMatchesFakeWorldValues() {
        val palette = weChatPalette(dark = false)
        assertFalse(palette.dark)
        assertEquals(Color(0xFFF5F5F5), palette.chatBackground)
        assertEquals(Color(0xFF8CE97F), palette.selfBubble)
        assertEquals(Color.White, palette.otherBubble)
        assertEquals(Color(0xFFF6F6F6), palette.inputBarBackground)
        assertEquals(Color.White, palette.inputFieldBackground)
        assertEquals(Color(0xFF07C160), palette.sendGreen)
    }

    @Test
    fun darkPaletteUsesWeChatDarkValues() {
        val palette = weChatPalette(dark = true)
        assertTrue(palette.dark)
        assertEquals(Color(0xFF191919), palette.chatBackground)
        assertEquals(Color(0xFF2C2C2C), palette.otherBubble)
        assertEquals(Color(0xFF2E7D4F), palette.selfBubble)
        assertEquals(Color(0xFF1F1F1F), palette.inputBarBackground)
        assertEquals(Color(0xFF2C2C2C), palette.inputFieldBackground)
        assertEquals(Color(0xFF07C160), palette.sendGreen)
    }

    @Test
    fun themeModeResolutionFollowsSoftwareSettingOverSystem() {
        assertFalse(AppearanceThemeMode.LIGHT.resolveDark(systemDark = true))
        assertFalse(AppearanceThemeMode.LIGHT.resolveDark(systemDark = false))
        assertTrue(AppearanceThemeMode.DARK.resolveDark(systemDark = false))
        assertTrue(AppearanceThemeMode.DARK.resolveDark(systemDark = true))
        assertTrue(AppearanceThemeMode.SYSTEM.resolveDark(systemDark = true))
        assertFalse(AppearanceThemeMode.SYSTEM.resolveDark(systemDark = false))
    }

    @Test
    fun backgroundDirectoryNameSanitizesCharacterId() {
        assertEquals("abc-123_X", WeChatBackgroundStore.directoryName("abc-123_X"))
        assertEquals("etc", WeChatBackgroundStore.directoryName("../etc"))
        assertEquals("abc", WeChatBackgroundStore.directoryName("a/b c"))
        assertEquals("character", WeChatBackgroundStore.directoryName(""))
        assertEquals(128, WeChatBackgroundStore.directoryName("a".repeat(200)).length)
    }
}
