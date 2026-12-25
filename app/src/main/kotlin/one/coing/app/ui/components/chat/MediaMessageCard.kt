package one.coing.app.ui.components.chat

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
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
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val wechat = LocalWeChatChat.current?.takeUnless { assistantOverlay }
    val horizontalPad = when {
        wechat != null -> 0.dp
        assistantOverlay -> 14.dp
        else -> 20.dp
    }
    val maxCardWidth = when {
        wechat != null -> 1000.dp
        assistantOverlay -> 260.dp
        else -> 300.dp
    }
    val surfaceBg = wechat?.palette?.otherBubble ?: MiuixTheme.colorScheme.surfaceContainerHigh
    val borderColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = if (wechat != null) 0.dp else 6.dp),
    ) {
        when (message.kind) {
            MediaKind.Image -> MediaImageBubble(
                message = message,
                maxCardWidth = maxCardWidth,
                surfaceBg = surfaceBg,
                borderColor = borderColor,
                onDelete = onDelete,
            )

            MediaKind.Video -> VideoMediaBubble(
                message = message,
                maxCardWidth = maxCardWidth,
                surfaceBg = surfaceBg,
                borderColor = borderColor,
                onDelete = onDelete,
            )

            // 语音条由 ChatMessageItem 路由到 CharacterVoiceBubble，不会落到这里。
            MediaKind.Audio -> Unit
        }
    }
}

@Composable
private fun MediaImageBubble(
    message: MediaMessageUi,
    maxCardWidth: androidx.compose.ui.unit.Dp,
    surfaceBg: androidx.compose.ui.graphics.Color,
    borderColor: androidx.compose.ui.graphics.Color,
    onDelete: (() -> Unit)? = null,
) {
    val wechat = LocalWeChatChat.current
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
            .then(
                if (wechat != null) {
                    Modifier.clip(RoundedCornerShape(WeChatMetrics.BubbleCornerDp.dp)).background(surfaceBg)
                } else {
                    Modifier.squircleSurface(color = surfaceBg, cornerRadius = 18.dp)
                        .squircleBorder(0.75.dp, borderColor, 18.dp)
                },
            )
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
        if (wechat == null && onDelete != null) {
            MediaDeleteButton(
                onDelete = onDelete,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
            )
        }
    }
}

/**
 * 视频气泡：封面帧 + 时长角标，点击后在原位创建 ExoPlayer 内嵌播放（Media3 PlayerView 自带控制条）。
 * 播放器随条目销毁释放；视频只做展示播放，不进模型输入。
 */
@Composable
private fun VideoMediaBubble(
    message: MediaMessageUi,
    maxCardWidth: androidx.compose.ui.unit.Dp,
    surfaceBg: androidx.compose.ui.graphics.Color,
    borderColor: androidx.compose.ui.graphics.Color,
    onDelete: (() -> Unit)? = null,
) {
    val wechat = LocalWeChatChat.current
    val context = LocalContext.current
    var player by remember(message.id) { mutableStateOf<ExoPlayer?>(null) }
    DisposableEffect(message.id) {
        onDispose {
            player?.release()
            player = null
        }
    }
    val coverBitmap = rememberChatImageBitmap(source = message.coverPath, maxDimensionPx = 1200)
    val fileMissing = remember(message.filePath) {
        !File(message.filePath.removePrefix("file://")).isFile
    }
    val aspectRatio = remember(message.width, message.height) {
        if (message.width > 0 && message.height > 0) {
            (message.width.toFloat() / message.height.toFloat()).coerceIn(0.5f, 2f)
        } else {
            16f / 9f
        }
    }

    Box(
        modifier = Modifier
            .widthIn(max = maxCardWidth)
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .then(
                if (wechat != null) {
                    Modifier.clip(RoundedCornerShape(WeChatMetrics.BubbleCornerDp.dp)).background(surfaceBg)
                } else {
                    Modifier.squircleSurface(color = surfaceBg, cornerRadius = 18.dp)
                        .squircleBorder(0.75.dp, borderColor, 18.dp)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        val activePlayer = player
        when {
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

            activePlayer != null -> AndroidView(
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        this.player = activePlayer
                        useController = true
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            else -> {
                if (coverBitmap != null) {
                    Image(
                        bitmap = coverBitmap,
                        contentDescription = stringResource(R.string.media_message_video_placeholder),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(enabled = !fileMissing) {
                            player = ExoPlayer.Builder(context).build().apply {
                                setMediaItem(
                                    MediaItem.fromUri(
                                        Uri.fromFile(File(message.filePath.removePrefix("file://"))),
                                    ),
                                )
                                prepare()
                                playWhenReady = true
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayCircleOutline,
                        contentDescription = stringResource(R.string.media_message_video_placeholder),
                        tint = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier
                            .size(52.dp)
                            .background(
                                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f),
                                androidx.compose.foundation.shape.CircleShape,
                            )
                            .padding(6.dp),
                    )
                }
                if (message.durationMs > 0L) {
                    Text(
                        text = formatMediaDuration(message.durationMs),
                        fontSize = 11.sp,
                        color = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .background(
                                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f),
                                androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        if (wechat == null && onDelete != null) {
            MediaDeleteButton(
                onDelete = onDelete,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
            )
        }
    }
}

/** 媒体气泡删除入口（非微信模式显示，避免改动微信 UI）。 */
@Composable
private fun MediaDeleteButton(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f))
            .clickable(onClick = onDelete),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Delete,
            contentDescription = stringResource(R.string.ui_delete_3755f5),
            tint = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.75f),
            modifier = Modifier.size(16.dp),
        )
    }
}

private fun formatMediaDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
