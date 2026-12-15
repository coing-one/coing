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
    fun lightPaletteMatchesRealWeChatValues() {
        val palette = weChatPalette(dark = false)
        assertFalse(palette.dark)
        assertEquals(Color(0xFFEDEDED), palette.chatBackground)
        assertEquals(Color(0xFF95EC69), palette.selfBubble)
        assertEquals(Color.White, palette.otherBubble)
        assertEquals(Color(0xFFF7F7F7), palette.inputBarBackground)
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
    fun bubbleWidthsFollowFakeWorldPercentages() {
        // 列表内容宽 360dp：行最大 85%，气泡最大为行宽 85%，不再有 316dp 固定上限。
        assertEquals(306f, weChatRowMaxWidthDp(360f), 0.01f)
        assertEquals(260.1f, weChatBubbleMaxWidthDp(360f), 0.01f)
        assertEquals(12f, WeChatMetrics.ListPaddingDp, 0f)
        assertEquals(12f, WeChatMetrics.MessageSpacingDp, 0f)
        assertEquals(40f, WeChatMetrics.AvatarSizeDp, 0f)
        assertEquals(11f, WeChatMetrics.AvatarBubbleGapDp, 0f)
        assertEquals(12f, WeChatMetrics.BubblePaddingHorizontalDp, 0f)
        assertEquals(10f, WeChatMetrics.BubblePaddingVerticalDp, 0f)
        assertEquals(6f, WeChatMetrics.BubbleCornerDp, 0f)
        assertEquals(40f, WeChatMetrics.InputFieldMinHeightDp, 0f)
        assertEquals(28f, WeChatMetrics.InputIconDp, 0f)
        assertEquals(16f, WeChatMetrics.BubbleTextSp, 0f)
    }

    @Test
    fun inputBarGeometryMatchesWeChatReference() {
        // 真微信截图像素量取（屏宽约 412dp）：左右边距 11、三图标槽位 28、
        // 间距 11/11/14，输入框宽 270；栏高 = 内容行 40 + 上下各 8 = 56。
        assertEquals(11f, WeChatMetrics.InputBarHorizontalPaddingDp, 0f)
        assertEquals(8f, WeChatMetrics.InputBarVerticalPaddingDp, 0f)
        assertEquals(11f, WeChatMetrics.InputBarGapDp, 0f)
        assertEquals(14f, WeChatMetrics.InputBarTrailingGapDp, 0f)
        assertEquals(6f, WeChatMetrics.InputFieldCornerDp, 0f)
        assertEquals(270f, weChatInputFieldWidthDp(412f), 0.01f)
        // 图标圆只占视口 26.667/32，渲染 33.6dp 时视觉直径恰为 28dp。
        assertEquals(28f, WeChatMetrics.InputIconRenderDp * 26.6667f / 32f, 0.01f)
        assertEquals(32f, WeChatMetrics.InputSendButtonHeightDp, 0f)
    }

    @Test
    fun bubbleTailGeometryMatchesWeChatReference() {
        // 真微信量取：尖端突出 5dp、边缘跨度 11dp、尖端距气泡顶 21dp。
        val friend = weChatBubbleTailPoints(isSelf = false)
        assertEquals(-5f, friend[0].first, 0.01f)
        assertEquals(21f, friend[0].second, 0.01f)
        // 底边埋入气泡 2dp，斜线在气泡边缘（x=0）处的跨度恰为 11dp。
        assertEquals(2f, friend[1].first, 0.01f)
        val edgeTop = friend[0].second +
            (friend[1].second - friend[0].second) * (5f / 7f)
        val edgeBottom = friend[0].second +
            (friend[2].second - friend[0].second) * (5f / 7f)
        assertEquals(11f, edgeBottom - edgeTop, 0.01f)
        assertEquals(21f, (edgeTop + edgeBottom) / 2f, 0.01f)
        // self 侧镜像：x 取反、y 不变。
        val self = weChatBubbleTailPoints(isSelf = true)
        friend.zip(self).forEach { (f, s) ->
            assertEquals(-f.first, s.first, 0.01f)
            assertEquals(f.second, s.second, 0.01f)
        }
        // 头像间距 11 - 突出 5 = 尖端距头像约 6dp，与参考图一致。
        assertEquals(6f, WeChatMetrics.AvatarBubbleGapDp - WeChatMetrics.BubbleTailProtrusionDp, 0.01f)
        // 单行气泡高 = 上下内边距 10 + 行高 22 = 42dp。
        assertEquals(
            42f,
            WeChatMetrics.BubblePaddingVerticalDp * 2 + WeChatMetrics.BubbleLineHeightSp,
            0.01f,
        )
    }

    @Test
    fun actionRowVisibleOnlyWithinThreeSeconds() {
        assertFalse(weChatActionsVisible(revealedAtMillis = null, nowMillis = 1_000))
        assertTrue(weChatActionsVisible(revealedAtMillis = 1_000, nowMillis = 1_000))
        assertTrue(weChatActionsVisible(revealedAtMillis = 1_000, nowMillis = 3_999))
        assertFalse(weChatActionsVisible(revealedAtMillis = 1_000, nowMillis = 4_000))
        assertFalse(weChatActionsVisible(revealedAtMillis = 1_000, nowMillis = 9_000))
    }

    @Test
    fun topBarTitleShowsCharacterNameOnly() {
        assertEquals("小满", weChatTopBarTitle("小满", "问候与闲聊邀约"))
        assertEquals("小满", weChatTopBarTitle("小满", null))
        assertEquals("", weChatTopBarTitle(null, "问候与闲聊邀约"))
        assertEquals("", weChatTopBarTitle("", "问候与闲聊邀约"))
    }

    @Test
    fun backgroundDirectoryNameSanitizesCharacterId() {
        assertEquals("abc-123_X", WeChatBackgroundStore.directoryName("abc-123_X"))
        assertEquals("etc", WeChatBackgroundStore.directoryName("../etc"))
        assertEquals("abc", WeChatBackgroundStore.directoryName("a/b c"))
        assertEquals("character", WeChatBackgroundStore.directoryName(""))
        assertEquals(128, WeChatBackgroundStore.directoryName("a".repeat(200)).length)
    }

    @Test
    fun timestampShowsFirstAndAfterThirtyMinutesOnly() {
        val zone = java.time.ZoneId.of("Asia/Shanghai")
        val base = java.time.LocalDateTime.of(2026, 8, 18, 17, 12)
            .atZone(zone).toInstant().toEpochMilli()
        val minute = 60_000L
        val labels = weChatTimestampLabels(
            messages = listOf(
                "a" to base,
                "b" to base + 29 * minute,
                "c" to base + 30 * minute,
                "d" to base + 59 * minute,
                "e" to base + 60 * minute,
            ),
            conversationCreatedAtMillis = 0L,
            nowMillis = base + 10 * 24 * 60 * minute,
            zoneId = zone,
        )
        assertEquals(setOf("a", "c", "e"), labels.keys)
        assertEquals("8月18日 17:12", labels["a"])
        assertEquals("8月18日 17:42", labels["c"])
    }

    @Test
    fun timestampUnknownTimeNotFabricatedAndFirstFallsBackToConversationCreated() {
        val zone = java.time.ZoneId.of("Asia/Shanghai")
        val created = java.time.LocalDateTime.of(2026, 8, 18, 9, 0)
            .atZone(zone).toInstant().toEpochMilli()
        val labels = weChatTimestampLabels(
            messages = listOf("old1" to 0L, "old2" to 0L),
            conversationCreatedAtMillis = created,
            nowMillis = created,
            zoneId = zone,
        )
        assertEquals(mapOf("old1" to "09:00"), labels)

        val noFallback = weChatTimestampLabels(
            messages = listOf("old1" to 0L),
            conversationCreatedAtMillis = 0L,
            nowMillis = created,
            zoneId = zone,
        )
        assertTrue(noFallback.isEmpty())
    }

    @Test
    fun timestampFormatsFollowWeChatRules() {
        val zone = java.time.ZoneId.of("Asia/Shanghai")
        fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) =
            java.time.LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()
        val now = at(2026, 8, 18, 20, 0) // 星期二
        assertEquals("17:12", formatWeChatTimestamp(at(2026, 8, 18, 17, 12), now, zone))
        assertEquals("昨天 17:12", formatWeChatTimestamp(at(2026, 8, 17, 17, 12), now, zone))
        assertEquals("星期日 17:12", formatWeChatTimestamp(at(2026, 8, 16, 17, 12), now, zone))
        assertEquals("8月10日 17:12", formatWeChatTimestamp(at(2026, 8, 10, 17, 12), now, zone))
        assertEquals(
            "2025年8月18日 17:12",
            formatWeChatTimestamp(at(2025, 8, 18, 17, 12), now, zone),
        )
    }
}
