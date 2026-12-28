package one.coing.app.ui.wechat

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import one.coing.app.ui.app.LocalResolvedDarkMode

/** 微信式四栏 UI 的统一视觉令牌：深/浅双主题同结构换值，页面只读令牌不写死色值。 */
@Immutable
internal data class WeChatUiPalette(
    val dark: Boolean,
    val page: Color,
    val card: Color,
    val cardPressed: Color,
    val cardPinned: Color,
    val controlBackground: Color,
    val controlBorder: Color,
    val groupBar: Color,
    val chipSelected: Color,
    val chipText: Color,
    val chipCount: Color,
    val dockBackground: Color,
    val dockBorder: Color,
    val dockHighlight: Color,
    val dockInnerRing: Color,
    val dockSelected: Color,
    val dockSelectedHighlight: Color,
    val dockSelectedBorder: Color,
    val dockText: Color,
    /** 浮层菜单底色：Popup 独立窗口无真模糊，alpha 约 0.94 保证字清楚（dock 本体保持 0.82 磨砂）。 */
    val menuBackground: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textFaint: Color,
    val unreadDot: Color,
    val unreadPillBackground: Color,
    val unreadPillText: Color,
    val wechatGreen: Color,
    val divider: Color,
    val accent: Color,
)

private val DarkWeChatUiPalette = WeChatUiPalette(
    dark = true,
    page = Color(0xFF0A0A0B),
    card = Color(0xFF1A1B1D),
    cardPressed = Color(0xFF232426),
    cardPinned = Color(0xFF1F2022),
    controlBackground = Color(0xFF101011),
    controlBorder = Color(0xFF262628),
    groupBar = Color(0xFF161719),
    chipSelected = Color(0xFF2C2C2E),
    chipText = Color(0xFFD8D8DB),
    chipCount = Color(0xFF8E8E93),
    // 磨砂表面（dock 与浮层菜单共用）：alpha 0.82，底下只剩柔和色块看不清字。
    dockBackground = Color(0xD11E1E20),
    dockBorder = Color(0x0FFFFFFF),
    dockHighlight = Color(0x2EFFFFFF),
    dockInnerRing = Color(0x0AFFFFFF),
    dockSelected = Color(0xFF333335),
    dockSelectedHighlight = Color(0x38FFFFFF),
    dockSelectedBorder = Color(0x14FFFFFF),
    dockText = Color(0xFFE8E8EA),
    menuBackground = Color(0xF01E1E20),
    cardBorder = Color(0x0FFFFFFF),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFF8E8E93),
    textFaint = Color(0xFF636366),
    unreadDot = Color(0xFFFA5151),
    unreadPillBackground = Color(0xFF0D0D0E),
    unreadPillText = Color(0xFF57D977),
    wechatGreen = Color(0xFF07C160),
    divider = Color(0xFF2A2A2C),
    accent = Color(0xFF07C160),
)

private val LightWeChatUiPalette = WeChatUiPalette(
    dark = false,
    page = Color(0xFFF5F5F7),
    card = Color(0xFFFFFFFF),
    cardPressed = Color(0xFFEFEFF1),
    cardPinned = Color(0xFFF9F9FB),
    controlBackground = Color(0xFFFFFFFF),
    controlBorder = Color(0x0F000000),
    groupBar = Color(0xFFEBEBED),
    // 浅色选中胶囊用纯白浮在灰底条上（iOS 分段控件式），与灰底拉开层次。
    chipSelected = Color(0xFFFFFFFF),
    chipText = Color(0xFF3A3A3C),
    chipCount = Color(0xFF8E8E93),
    dockBackground = Color(0xD1FFFFFF),
    dockBorder = Color(0x0F000000),
    dockHighlight = Color(0x99FFFFFF),
    dockInnerRing = Color(0x0A000000),
    dockSelected = Color(0xFFE8E8EA),
    dockSelectedHighlight = Color(0xB3FFFFFF),
    dockSelectedBorder = Color(0x12000000),
    dockText = Color(0xFF1D1D1F),
    menuBackground = Color(0xF0FFFFFF),
    cardBorder = Color(0x0F000000),
    textPrimary = Color(0xFF1D1D1F),
    textSecondary = Color(0xFF6E6E73),
    textFaint = Color(0xFF8E8E93),
    unreadDot = Color(0xFFFA5151),
    unreadPillBackground = Color(0xFF0D0D0E),
    unreadPillText = Color(0xFF57D977),
    wechatGreen = Color(0xFF07C160),
    divider = Color(0xFFE5E5EA),
    accent = Color(0xFF07C160),
)

@Composable
internal fun rememberWeChatUiPalette(): WeChatUiPalette {
    val dark = LocalResolvedDarkMode.current
    return remember(dark) { if (dark) DarkWeChatUiPalette else LightWeChatUiPalette }
}

internal val WeChatCardShape = RoundedCornerShape(18.dp)
internal val WeChatControlShape = RoundedCornerShape(14.dp)
internal val WeChatChipShape = RoundedCornerShape(13.dp)
internal val WeChatAvatarShape = RoundedCornerShape(13.dp)
internal val WeChatDockShape = RoundedCornerShape(999.dp)
/** 设置页分组卡圆角：略大于列表卡，靠 zashboard 式白分组卡质感。 */
internal val WeChatSettingsCardShape = RoundedCornerShape(20.dp)
/** 磨砂浮层菜单圆角：与 dock 同一语言，略小于全圆胶囊。 */
internal val WeChatFrostedMenuShape = RoundedCornerShape(22.dp)

internal const val WeChatCardSpacingDp = 7
/** 一级页与二级页统一的左右边距：卡片不贴边、不太满。 */
internal const val WeChatPageHorizontalMarginDp = 14
/** 磨砂浮层菜单目标宽度（实际宽度再按窗口钳制）。 */
internal const val WeChatFrostedMenuWidthDp = 264
internal const val WeChatDockHeightDp = 64
internal const val WeChatDockHorizontalMarginDp = 14
internal const val WeChatDockBottomMarginDp = 14
/** 设置行统一内边距与最小行高：分割线左内缩与文字起点对齐。 */
internal const val WeChatSettingsRowHorizontalPaddingDp = 16
internal const val WeChatSettingsRowMinHeightDp = 56
internal const val WeChatSettingsGroupSpacingDp = 12
