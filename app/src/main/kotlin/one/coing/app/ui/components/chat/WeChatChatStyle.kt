package one.coing.app.ui.components.chat

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import one.coing.app.data.model.resolveDark
import one.coing.app.data.repository.CharacterRepository
import one.coing.app.ui.app.LocalAppearanceSettings

/**
 * 微信界面模式的样式层。图标路径参照 LiangNiang/fake-world（GPL-3.0，与本项目同协议，
 * 出处见 docs/THIRD_PARTY_NOTICES.md）；浅色数值与尺寸按真微信截图逐项量取（屏宽 412dp
 * 折算）：聊天背景 #EDEDED、自己气泡 #95EC69、对方气泡白色、输入栏 #F7F7F7、
 * 发送绿 #07C160、头像 40dp 圆角 6dp、气泡圆角 8dp、顶栏与输入栏无分隔线。
 * fake-world 无暗黑版，暗黑色值按微信暗黑模式自定：背景 #191919、对方气泡 #2C2C2C、
 * 自己气泡深绿 #2E7D4F（白字可读）、输入栏 #1F1F1F、输入框 #2C2C2C。
 *
 * 呈现规则：开启微信界面的会话全界面微信化——顶栏只显示角色名、气泡尺寸与
 * fake-world 一致、操作行长按才显示 3 秒、思考/工具等非微信行隐藏、输入栏
 * 隐藏深度思考等辅助入口（收进加号面板）、长按空白区设置聊天背景。
 */
@Immutable
internal data class WeChatPalette(
    val dark: Boolean,
    val chatBackground: Color,
    val selfBubble: Color,
    val otherBubble: Color,
    val text: Color,
    val secondaryText: Color,
    val inputBarBackground: Color,
    val inputFieldBackground: Color,
    val divider: Color,
    val sendGreen: Color,
    val iconTint: Color,
)

internal fun weChatPalette(dark: Boolean): WeChatPalette = if (dark) {
    WeChatPalette(
        dark = true,
        chatBackground = Color(0xFF191919),
        selfBubble = Color(0xFF2E7D4F),
        otherBubble = Color(0xFF2C2C2C),
        text = Color(0xFFEDEDED),
        secondaryText = Color(0xFF9A9A9A),
        inputBarBackground = Color(0xFF1F1F1F),
        inputFieldBackground = Color(0xFF2C2C2C),
        divider = Color(0xFF2E2E2E),
        sendGreen = Color(0xFF07C160),
        iconTint = Color(0xFFD8D8D8),
    )
} else {
    WeChatPalette(
        dark = false,
        chatBackground = Color(0xFFEDEDED),
        selfBubble = Color(0xFF95EC69),
        otherBubble = Color.White,
        text = Color(0xFF191919),
        secondaryText = Color(0xFF9B9B9B),
        inputBarBackground = Color(0xFFF7F7F7),
        inputFieldBackground = Color.White,
        divider = Color(0xFFDCDCDC),
        sendGreen = Color(0xFF07C160),
        iconTint = Color(0xFF191919),
    )
}

/** 当前会话的微信模式身份；开关关着或普通对话时为 null，界面与原来完全一致。 */
@Immutable
internal data class WeChatChatUi(
    val characterId: String,
    val characterName: String,
    val avatarPath: String?,
    val userName: String,
    val userAvatarPath: String? = null,
    val palette: WeChatPalette,
    /** 长按角色头像进角色卡编辑；长按我的头像进我的人设编辑。 */
    val onLongPressCharacterAvatar: () -> Unit = {},
    val onLongPressUserAvatar: () -> Unit = {},
)

internal val LocalWeChatChat = staticCompositionLocalOf<WeChatChatUi?> { null }

/** 按软件模式设置（非只看系统）解析微信色板：LIGHT/DARK 固定，SYSTEM 跟随系统。 */
@Composable
internal fun rememberWeChatPalette(): WeChatPalette {
    val appearance = LocalAppearanceSettings.current
    val systemDark = isSystemInDarkTheme()
    return remember(appearance.themeMode, systemDark) {
        weChatPalette(appearance.themeMode.resolveDark(systemDark))
    }
}

/**
 * 微信开关的实时解析：先用会话绑定快照里的值首帧渲染，再按 characterId 查角色库当前值，
 * 并订阅角色更新。这样开关打开后，已有该角色的旧会话也生效，不只新建会话；
 * 角色已被删除或读取失败时保留快照值，不崩、不闪回。
 */
@Composable
internal fun rememberWeChatUiEnabled(characterId: String?, snapshotEnabled: Boolean): Boolean {
    val context = LocalContext.current
    var enabled by remember(characterId, snapshotEnabled) { mutableStateOf(snapshotEnabled) }
    LaunchedEffect(characterId) {
        if (characterId.isNullOrBlank()) return@LaunchedEffect
        CharacterRepository.initialize(context)
        runCatching { CharacterRepository.get(characterId) }
            .getOrNull()
            ?.let { enabled = it.card.wechatUiEnabled }
        CharacterRepository.characterUpdates().collect { profile ->
            if (profile.id == characterId) enabled = profile.card.wechatUiEnabled
        }
    }
    return enabled
}

/**
 * 气泡尾巴几何（真微信截图像素量取，图宽 921px≈412dp）：
 * 尖三角楔形，尖端突出气泡边缘约 5dp，在气泡边缘处的纵向跨度约 11dp，
 * 尖端距气泡顶约 21dp（对齐 40dp 头像中心/首行文字中心）。
 *
 * fake-world 原几何复算：28×28 方块、top 6、left -1、rotate-45、
 * clip-path polygon(0% 50%, 50% 100%, 0% 100%)，合成后三角形顶点相对
 * 气泡左上角为 (3.1,10.1) (3.1,29.9) (-6.8,20)，即突出 6.8dp、边缘
 * 跨度约 13.6dp，比真微信更深更长；旧实现把横向压进 10dp 画布，
 * 突出只剩约 1.9dp、跨度却留 19.8dp，成了浅而长的鼓包。
 * 现以真微信测量为准：底边埋入气泡内 2dp 防接缝，底边两端按边缘跨度
 * 11dp 的斜线延长到 (2,13.3)/(2,28.7)。
 *
 * 返回相对气泡上角（friend 左上 / self 右上）的三顶点：尖端、底边上、底边下。
 */
internal fun weChatBubbleTailPoints(isSelf: Boolean): List<Pair<Float, Float>> {
    val tip = -WeChatMetrics.BubbleTailProtrusionDp to WeChatMetrics.BubbleTailTipTopDp
    val halfSpan = WeChatMetrics.BubbleTailSpanDp / 2f
    val slope = halfSpan / WeChatMetrics.BubbleTailProtrusionDp
    val baseInset = WeChatMetrics.BubbleTailBaseInsetDp
    val baseTop = baseInset to (WeChatMetrics.BubbleTailTipTopDp - halfSpan - slope * baseInset)
    val baseBottom = baseInset to (WeChatMetrics.BubbleTailTipTopDp + halfSpan + slope * baseInset)
    val points = listOf(tip, baseTop, baseBottom)
    return if (isSelf) points.map { (x, y) -> -x to y } else points
}

/**
 * 气泡小尾巴：画布宽 = 突出 5 + 埋入 2 = 7dp、高 30dp，调用方把画布
 * 向外偏移 5dp 使尖端落在气泡边缘外 5dp。颜色与气泡同色，无描边。
 */
@Composable
internal fun WeChatBubbleTail(
    color: Color,
    isSelf: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier.size(
            width = (WeChatMetrics.BubbleTailProtrusionDp + WeChatMetrics.BubbleTailBaseInsetDp).dp,
            height = 30.dp,
        ),
    ) {
        val density = size.width / (WeChatMetrics.BubbleTailProtrusionDp + WeChatMetrics.BubbleTailBaseInsetDp)
        // 画布原点：friend 侧在尖端处，self 侧在底边处；把气泡相对坐标平移进来。
        val originX = if (isSelf) WeChatMetrics.BubbleTailBaseInsetDp else WeChatMetrics.BubbleTailProtrusionDp
        val points = weChatBubbleTailPoints(isSelf)
        val path = Path().apply {
            points.forEachIndexed { index, (x, y) ->
                val px = (x + originX) * density
                val py = y * density
                if (index == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
        drawPath(path = path, color = color)
    }
}

/**
 * 单独聊天背景的本机存储：按角色存进 App 私有目录 filesDir/wechat_backgrounds/<角色>/，
 * 该角色所有微信模式会话共用。只存文件、不写角色卡 extensions——导出角色卡不带本机
 * 绝对路径，换机导入后自然回退默认背景。每次设置用新文件名，避免图片解码缓存命中旧图。
 */
internal object WeChatBackgroundStore {
    private const val ROOT_DIR = "wechat_backgrounds"

    /** 角色 id 做目录名前的清洗：只留安全字符，空或全非法时回落固定名，防路径穿越。 */
    internal fun directoryName(characterId: String): String =
        characterId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
            .take(128)
            .ifBlank { "character" }

    private fun directory(context: Context, characterId: String): File =
        File(File(context.filesDir, ROOT_DIR), directoryName(characterId))

    /** 当前背景图绝对路径；没设过、文件已被删或损坏时返回 null，调用方回退默认背景。 */
    fun pathIfExists(context: Context, characterId: String): String? {
        val dir = directory(context, characterId)
        val file = dir.listFiles()
            ?.filter { it.isFile && it.length() > 0L }
            ?.maxByOrNull { it.lastModified() }
            ?: return null
        return file.absolutePath
    }

    /** 把系统图片选择器选中的图复制进私有目录；复制失败返回 false，旧背景保留不动。 */
    fun copyFromUri(context: Context, characterId: String, uri: Uri): Boolean {
        val dir = directory(context, characterId)
        if (!dir.isDirectory && !dir.mkdirs()) return false
        val target = File(dir, "bg-${System.currentTimeMillis()}.img")
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return false
            target.length() > 0L
        }.getOrDefault(false)
        if (!copied) {
            target.delete()
            return false
        }
        // 新图落盘后再清旧图，中途失败不丢原背景。
        dir.listFiles()?.forEach { if (it != target) it.delete() }
        return true
    }

    /** 恢复默认背景：删掉该角色的背景图文件。 */
    fun clear(context: Context, characterId: String) {
        directory(context, characterId).listFiles()?.forEach { it.delete() }
    }
}

/** fake-world 会话页尺寸（Tailwind 值换算 dp），微信模式全界面共用。 */
internal object WeChatMetrics {
    const val ListPaddingDp = 12f
    const val MessageSpacingDp = 12f
    const val RowMaxWidthFraction = 0.85f
    const val BubbleMaxWidthFraction = 0.85f
    const val AvatarSizeDp = 40f
    const val AvatarCornerDp = 6f
    const val AvatarBubbleGapDp = 11f
    const val BubbleCornerDp = 6f
    const val BubblePaddingHorizontalDp = 12f
    const val BubblePaddingVerticalDp = 10f
    const val BubbleTextSp = 16f
    /** 尾巴尖端突出气泡边缘（真微信量取约 5dp）；头像间距 11dp 时尖端距头像约 6dp。 */
    const val BubbleTailProtrusionDp = 5f
    /** 尾巴在气泡边缘处的纵向跨度（约 11dp）。 */
    const val BubbleTailSpanDp = 11f
    /** 尾巴尖端距气泡顶（约 21dp，对齐头像中心）。 */
    const val BubbleTailTipTopDp = 21f
    /** 尾巴底边埋入气泡内的深度，防接缝露白。 */
    const val BubbleTailBaseInsetDp = 2f
    const val BubbleLineHeightSp = 24f
    const val TimestampTextSp = 12f
    const val TopBarHorizontalPaddingDp = 16f
    const val TopBarVerticalPaddingDp = 10f
    const val TopBarIconDp = 20f
    const val TopBarTitleSp = 17f
    // 底部输入栏按真微信截图像素测量（图宽 921px、屏宽约 412dp）：
    // 栏高约 56dp（内容行 40 + 上下各 8），左右边距 11，语音/表情/加号
    // 视觉直径均 28 且与输入框同中心线；间距语音-框 11、框-表情 11、
    // 表情-加号 14。412dp 屏宽下输入框宽 = 412-142 = 270dp。
    const val InputBarHorizontalPaddingDp = 11f
    const val InputBarVerticalPaddingDp = 8f
    const val InputBarGapDp = 11f
    const val InputBarTrailingGapDp = 14f
    /** 图标布局占位（槽位宽 28、高与输入框一致 40 内居中），触控不撑布局。 */
    const val InputIconDp = 28f
    /**
     * 图标渲染尺寸：fake-world 带圈图标的圆只占视口 26.667/32 ≈ 83.3%，
     * 按 28dp 渲染视觉直径只有约 23.3dp；放大到 33.6dp 渲染（requiredSize
     * 溢出槽位居中绘制）后视觉直径恰为 28dp。语音/表情/加号/键盘共用。
     */
    const val InputIconRenderDp = 33.6f
    const val InputFieldCornerDp = 6f
    const val InputFieldMinHeightDp = 40f
    const val InputSendButtonHeightDp = 32f
    const val InputSendButtonHorizontalPaddingDp = 12f
    const val InputSendButtonCornerDp = 5f
    const val ActionRevealMillis = 3_000L
    const val TimestampGapMillis = 30L * 60L * 1_000L
}

/**
 * 微信气泡纯文本样式：16sp、行高 24sp、字距 0，Trim.Both + 去字体内边距
 * 使行顶距严格 24dp（与 Markdown WeChat 语气一致）。
 */
internal fun weChatBubbleTextStyle(color: Color): androidx.compose.ui.text.TextStyle =
    androidx.compose.ui.text.TextStyle(
        fontSize = WeChatMetrics.BubbleTextSp.sp,
        lineHeight = WeChatMetrics.BubbleLineHeightSp.sp,
        letterSpacing = 0.sp,
        color = color,
        lineHeightStyle = one.coing.app.ui.markdown.WeChatLineHeightStyle,
        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
    )

/** 行容器最大宽：列表内容宽的 85%。 */
internal fun weChatRowMaxWidthDp(contentWidthDp: Float): Float =
    contentWidthDp * WeChatMetrics.RowMaxWidthFraction

/**
 * 微信输入栏单行状态下输入框宽度：屏宽减去左右边距、三图标槽位与三段间距
 * （11+28+11+11+28+14+28+11 = 142dp）。412dp 屏宽下为 270dp，与真微信
 * 参考图量取值一致；窄屏/宽屏按同一间距规则由输入框吃剩余宽度。
 */
internal fun weChatInputFieldWidthDp(screenWidthDp: Float): Float =
    screenWidthDp -
        2 * WeChatMetrics.InputBarHorizontalPaddingDp -
        3 * WeChatMetrics.InputIconDp -
        2 * WeChatMetrics.InputBarGapDp -
        WeChatMetrics.InputBarTrailingGapDp

/** 气泡最大宽：行宽的 85%（fake-world 气泡 max-w-[85%]，相对行容器）。 */
internal fun weChatBubbleMaxWidthDp(contentWidthDp: Float): Float =
    weChatRowMaxWidthDp(contentWidthDp) * WeChatMetrics.BubbleMaxWidthFraction

/** 操作行是否仍在 3 秒显示窗内。 */
internal fun weChatActionsVisible(revealedAtMillis: Long?, nowMillis: Long): Boolean =
    revealedAtMillis != null && nowMillis - revealedAtMillis in 0 until WeChatMetrics.ActionRevealMillis

/**
 * 微信模式操作行显隐状态：长按气泡显示该条操作行，3 秒后自动收起；
 * 长按另一条切换。由聊天页持有并向下透传，避免每条消息各自计时串扰。
 */
internal class WeChatActionRevealState {
    var revealedMessageId by mutableStateOf<String?>(null)
        private set
    var revealSerial by mutableIntStateOf(0)
        private set
    /** 最近一次气泡长按时刻（elapsedRealtime），背景长按据此避让。 */
    var lastBubbleLongPressAtMillis: Long = 0L
        private set

    fun reveal(messageId: String, nowMillis: Long) {
        revealedMessageId = messageId
        lastBubbleLongPressAtMillis = nowMillis
        revealSerial += 1
    }

    fun hide() {
        revealedMessageId = null
    }

    /** 头像长按同样记录时刻，背景长按菜单据此避让不误弹。 */
    fun noteAvatarLongPress(nowMillis: Long) {
        lastBubbleLongPressAtMillis = nowMillis
    }
}

internal val LocalWeChatActionReveal = compositionLocalOf<WeChatActionRevealState?> { null }

private fun weChatIcon(name: String, viewport: Float, pathData: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = viewport.dp,
        defaultHeight = viewport.dp,
        viewportWidth = viewport,
        viewportHeight = viewport,
    ).apply {
        addPath(
            pathData = PathParser().parsePathString(pathData).toNodes(),
            fill = androidx.compose.ui.graphics.SolidColor(Color.Black),
            pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
        )
    }.build()

// 以下图标路径直接取自 fake-world 的 SVG 资源（GPL-3.0，见 THIRD_PARTY_NOTICES）。
internal val WeChatBackIcon: ImageVector by lazy {
    weChatIcon(
        "WeChatBack", 24f,
        "M8.84317 12L15.9142 19.0711L14.5 20.4853L6.72185 12.7071C6.33132 12.3166 6.33132 11.6834 6.72185 11.2929L14.5 3.51471L15.9142 4.92892L8.84317 12Z",
    )
}

internal val WeChatMoreIcon: ImageVector by lazy {
    weChatIcon(
        "WeChatMore", 24f,
        "M7 12C7 13.1044 6.1044 14 5 14C3.8956 14 3 13.1044 3 12C3 10.8952 3.8956 10 5 10C6.1044 10 7 10.8952 7 12ZM12 10C13.1044 10 14 10.8952 14 12C14 13.1044 13.1044 14 12 14C10.8956 14 10 13.1044 10 12C10 10.8952 10.8956 10 12 10ZM21 12C21 10.8952 20.1044 10 19 10C17.8956 10 17 10.8952 17 12C17 13.1044 17.8956 14 19 14C20.1044 14 21 13.1044 21 12Z",
    )
}

internal val WeChatVoiceIcon: ImageVector by lazy {
    weChatIcon(
        "WeChatVoice", 32f,
        "M16 29.3333C8.63616 29.3333 2.66663 23.3638 2.66663 16C2.66663 8.63619 8.63616 2.66666 16 2.66666C23.3638 2.66666 29.3333 8.63619 29.3333 16C29.3333 23.3638 23.3638 29.3333 16 29.3333ZM16 27.7333C22.4801 27.7333 27.7333 22.4801 27.7333 16C27.7333 9.51985 22.4801 4.26666 16 4.26666C9.51982 4.26666 4.26663 9.51985 4.26663 16C4.26663 22.4801 9.51982 27.7333 16 27.7333ZM19.0666 16C19.0666 18.4388 18.1015 20.7207 16.4111 22.4111L17.5424 23.5425C19.4727 21.6122 20.6666 18.9455 20.6666 16C20.6666 13.0545 19.4727 10.3878 17.5424 8.45752L16.4111 9.58889C18.1015 11.2793 19.0666 13.5612 19.0666 16ZM13.7712 19.7712C14.766 18.7764 15.3333 17.4352 15.3333 16C15.3333 14.5648 14.766 13.2235 13.7712 12.2288L14.9026 11.0974C16.1573 12.3521 16.9333 14.0854 16.9333 16C16.9333 17.9146 16.1573 19.6479 14.9026 20.9026L13.7712 19.7712ZM13.2 16C13.2 16.8836 12.8418 17.6836 12.2627 18.2627L9.99996 16L12.2627 13.7372C12.8418 14.3163 13.2 15.1163 13.2 16Z",
    )
}

internal val WeChatEmojiIcon: ImageVector by lazy {
    weChatIcon(
        "WeChatEmoji", 32f,
        "M2.66669 16C2.66669 23.3638 8.63622 29.3333 16 29.3333C23.3638 29.3333 29.3334 23.3638 29.3334 16C29.3334 8.63619 23.3638 2.66666 16 2.66666C8.63622 2.66666 2.66669 8.63619 2.66669 16ZM27.7334 16C27.7334 22.4801 22.4802 27.7333 16 27.7333C9.51988 27.7333 4.26669 22.4801 4.26669 16C4.26669 9.51985 9.51988 4.26669 16 4.26669C22.4802 4.26669 27.7334 9.51985 27.7334 16ZM24 16.6667C24 21.0849 20.4183 24.6667 16 24.6667C11.5817 24.6667 8.00002 21.0849 8.00002 16.6667H24ZM22.1984 18.2667C21.4879 21.027 18.9822 23.0667 16 23.0667C13.0179 23.0667 10.5121 21.027 9.80165 18.2667H22.1984ZM11.3334 14C12.4379 14 13.3334 13.1046 13.3334 12C13.3334 10.8954 12.4379 9.99999 11.3334 9.99999C10.2288 9.33335 9.33335 10.8954 9.33335 12C9.33335 13.1046 10.2288 14 11.3334 14ZM22.6667 12C22.6667 13.1046 21.7713 14 20.6667 14C19.5621 14 18.6667 13.1046 18.6667 12C18.6667 10.8954 19.5621 9.99999 20.6667 9.99999C21.7713 9.99999 22.6667 10.8954 22.6667 12Z",
    )
}

internal val WeChatPlusIcon: ImageVector by lazy {
    weChatIcon(
        "WeChatPlus", 32f,
        "M2.66669 16C2.66669 23.3638 8.63622 29.3333 16 29.3333C23.3638 29.3334 29.3334 23.3638 29.3334 16C29.3334 8.63619 23.3638 2.66666 16 2.66666C8.63622 2.66669 2.66669 8.63619 2.66669 16ZM27.7334 16C27.7334 22.4801 22.4802 27.7333 16 27.7333C9.51988 27.7333 4.26669 22.4801 4.26669 16C4.26669 9.51985 9.51988 4.26669 16 4.26669C22.4802 4.26669 27.7334 9.51985 27.7334 16ZM22.6667 15.2V16.8H16.8V22.6667H15.2V16.8H9.33335V15.2H15.2V9.33332H16.8V15.2H22.6667Z",
    )
}

internal val WeChatKeyboardIcon: ImageVector by lazy {
    weChatIcon(
        "WeChatKeyboard", 24f,
        "M12 22C6.47715 22 2 17.5228 2 12C2 6.47715 6.47715 2 12 2C17.5228 2 22 6.47715 22 12C22 17.5228 17.5228 22 12 22ZM12 20.8C16.8601 20.8 20.8 16.8601 20.8 12C20.8 7.13989 16.8601 3.2 12 3.2C7.13989 3.2 3.2 7.13989 3.2 12C3.2 16.8601 7.13989 20.8 12 20.8ZM8.5 8H6.5V10H8.5V8ZM9.5 8H11.5V10H9.5V8ZM14.5 8H12.5V10H14.5V8ZM15.5 8H17.5V10H15.5V8ZM8.5 11H6.5V13H8.5V11ZM9.5 11H11.5V13H9.5V11ZM15 17V15H9V17H15ZM12.5 11H14.5V13H12.5V11ZM17.5 11H15.5V13H17.5V11Z",
    )
}

/** 微信顶栏标题只显示联系人（角色）名字，不显示会话标题与模型名。 */
internal fun weChatTopBarTitle(characterName: String?, conversationTitle: String?): String =
    characterName?.takeIf { it.isNotBlank() } ?: ""

/**
 * 微信式时间戳：与上一条已显示消息间隔 ≥30 分钟才显示，会话第一条也显示。
 * 时间未知（≤0，旧数据未记录）不编造、不显示，也不更新间隔基准；
 * 首条时间未知但有会话创建时间时用它兜底。返回 messageId -> 时间戳文案。
 */
internal fun weChatTimestampLabels(
    messages: List<Pair<String, Long>>,
    conversationCreatedAtMillis: Long,
    nowMillis: Long,
    zoneId: java.time.ZoneId = java.time.ZoneId.systemDefault(),
): Map<String, String> {
    val labels = linkedMapOf<String, String>()
    var lastShownAtMillis: Long? = null
    messages.forEachIndexed { index, (id, createdAtMillis) ->
        val effective = when {
            createdAtMillis > 0L -> createdAtMillis
            index == 0 && conversationCreatedAtMillis > 0L -> conversationCreatedAtMillis
            else -> 0L
        }
        if (effective <= 0L) return@forEachIndexed
        val last = lastShownAtMillis
        if (last == null || effective - last >= WeChatMetrics.TimestampGapMillis) {
            labels[id] = formatWeChatTimestamp(effective, nowMillis, zoneId)
            lastShownAtMillis = effective
        }
    }
    return labels
}

/** 微信时间格式：今天 HH:mm、昨天、周内星期X、今年 M月d日、跨年 yyyy年M月d日。 */
internal fun formatWeChatTimestamp(
    millis: Long,
    nowMillis: Long,
    zoneId: java.time.ZoneId = java.time.ZoneId.systemDefault(),
): String {
    val time = java.time.Instant.ofEpochMilli(millis).atZone(zoneId)
    val now = java.time.Instant.ofEpochMilli(nowMillis).atZone(zoneId)
    val clock = "%02d:%02d".format(time.hour, time.minute)
    val dayDiff = java.time.temporal.ChronoUnit.DAYS.between(time.toLocalDate(), now.toLocalDate())
    return when {
        dayDiff == 0L -> clock
        dayDiff == 1L -> "昨天 $clock"
        dayDiff in 2L..6L -> {
            val weekday = when (time.dayOfWeek) {
                java.time.DayOfWeek.MONDAY -> "星期一"
                java.time.DayOfWeek.TUESDAY -> "星期二"
                java.time.DayOfWeek.WEDNESDAY -> "星期三"
                java.time.DayOfWeek.THURSDAY -> "星期四"
                java.time.DayOfWeek.FRIDAY -> "星期五"
                java.time.DayOfWeek.SATURDAY -> "星期六"
                java.time.DayOfWeek.SUNDAY -> "星期日"
            }
            "$weekday $clock"
        }
        time.year == now.year -> "${time.monthValue}月${time.dayOfMonth}日 $clock"
        else -> "${time.year}年${time.monthValue}月${time.dayOfMonth}日 $clock"
    }
}
