package one.coing.app.ui.components.chat

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.File
import one.coing.app.data.model.resolveDark
import one.coing.app.data.repository.CharacterRepository
import one.coing.app.ui.app.LocalAppearanceSettings

/**
 * 微信界面模式的样式层。浅色数值参照 LiangNiang/fake-world（GPL-3.0，与本项目同协议，
 * 出处见 docs/THIRD_PARTY_NOTICES.md）：聊天背景 #F5F5F5、自己气泡 #8CE97F、对方气泡白色、
 * 输入栏 #F6F6F6、发送绿 #07C160、头像 40dp 圆角 4dp、气泡圆角 4dp 内边距 10dp。
 * fake-world 无暗黑版，暗黑色值按微信暗黑模式自定：背景 #191919、对方气泡 #2C2C2C、
 * 自己气泡深绿 #2E7D4F（白字可读）、输入栏 #1F1F1F、输入框 #2C2C2C。
 *
 * 呈现规则（先定后写）：只有用户消息与角色正文进微信气泡；Markdown/代码块仍在气泡内
 * 按原渲染器排版，长内容气泡可撑到消息区可用宽；思考、工具卡、媒体、交互卡保持原卡片
 * 样式落在微信背景上，不硬塞进气泡，避免代码与卡片被气泡宽度压坏。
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
        chatBackground = Color(0xFFF5F5F5),
        selfBubble = Color(0xFF8CE97F),
        otherBubble = Color.White,
        text = Color(0xFF191919),
        secondaryText = Color(0xFF8A8A8A),
        inputBarBackground = Color(0xFFF6F6F6),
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
    val palette: WeChatPalette,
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
 * 气泡小尾巴：fake-world 用旋转方块 + clip-path，Compose 里用 45° 旋转的方块近似，
 * 一半藏进气泡边缘、露出的尖角指向头像。调用方把它叠在气泡靠头像一侧的边缘上。
 */
@Composable
internal fun WeChatBubbleTail(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .offset(y = 14.dp)
            .size(8.dp)
            .rotate(45f)
            .background(color, RoundedCornerShape(1.dp)),
    )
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
