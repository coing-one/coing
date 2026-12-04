package one.coing.app.ui.components.chat

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import one.coing.app.R
import one.coing.app.ui.components.LocalChatImagePreviewer
import one.coing.app.ui.model.MediaKind
import one.coing.app.ui.model.MediaMessageUi
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File

/**
 * 独立媒体消息气泡：`send_media` 落条的图片直接展示在消息流中，点击全屏预览。
 * 文件缺失时显示占位提示而不是空白。视频类型在阶段 5 接入播放器前先显示占位卡。
 */
@Composable
internal fun MediaMessageCard(
    message: MediaMessageUi,
    assistantOverlay: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val horizontalPad = if (assistantOverlay) 14.dp else 20.dp
    val maxCardWidth = if (assistantOverlay) 260.dp else 300.dp
    val surfaceBg = MiuixTheme.colorScheme.surfaceContainerHigh
    val borderColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = 6.dp),
    ) {
        when (message.kind) {
            MediaKind.Image -> MediaImageBubble(
                message = message,
                maxCardWidth = maxCardWidth,
                surfaceBg = surfaceBg,
                borderColor = borderColor,
            )

            MediaKind.Video -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .widthIn(max = maxCardWidth)
                    .fillMaxWidth()
                    .squircleSurface(color = surfaceBg, cornerRadius = 18.dp)
                    .squircleBorder(0.75.dp, borderColor, 18.dp)
                    .padding(vertical = 28.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayCircleOutline,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(30.dp),
                )
                Text(
                    text = stringResource(R.string.media_message_video_placeholder),
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun MediaImageBubble(
    message: MediaMessageUi,
    maxCardWidth: androidx.compose.ui.unit.Dp,
    surfaceBg: androidx.compose.ui.graphics.Color,
    borderColor: androidx.compose.ui.graphics.Color,
) {
    val previewer = LocalChatImagePreviewer.current
    val bitmap = rememberChatImageBitmap(source = message.filePath, maxDimensionPx = 1600)
    val fileMissing = remember(message.filePath, bitmap) {
        bitmap == null && !File(message.filePath.removePrefix("file://")).isFile
    }
    val aspectRatio = remember(message.width, message.height, bitmap) {
        when {
            message.width > 0 && message.height > 0 ->
                (message.width.toFloat() / message.height.toFloat()).coerceIn(0.5f, 2f)
            bitmap != null && bitmap.height > 0 ->
                (bitmap.width.toFloat() / bitmap.height.toFloat()).coerceIn(0.5f, 2f)
            else -> 4f / 3f
        }
    }

    Box(
        modifier = Modifier
            .widthIn(max = maxCardWidth)
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .squircleSurface(color = surfaceBg, cornerRadius = 18.dp)
            .squircleBorder(0.75.dp, borderColor, 18.dp)
            .clickable(enabled = bitmap != null && previewer != null) {
                previewer?.open(images = listOf(message.filePath), groupKey = message.id)
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap,
                contentDescription = stringResource(R.string.media_message_image_desc),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            fileMissing -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.BrokenImage,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = stringResource(R.string.imagegen_card_image_missing),
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
