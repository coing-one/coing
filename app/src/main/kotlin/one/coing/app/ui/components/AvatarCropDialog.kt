package one.coing.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import one.coing.app.R
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 裁剪输出边长上限，避免原图过大占存储与解码内存。 */
internal const val AvatarCropMaxOutputPx = 1024

/** 裁剪页解码降采样上限：预览与裁剪都够用，不把几千万像素原图整张载入。 */
internal const val AvatarCropMaxDecodePx = 2048

/** 图片刚好覆盖正方形裁剪框的最小缩放（显示像素 / 图片像素）。 */
internal fun avatarCropCoverScale(imageWidth: Int, imageHeight: Int, framePx: Float): Float {
    if (imageWidth <= 0 || imageHeight <= 0 || framePx <= 0f) return 1f
    return max(framePx / imageWidth, framePx / imageHeight)
}

/**
 * 把图片左上角相对裁剪框原点的偏移钳制到「图片始终覆盖裁剪框」范围：
 * 偏移 ∈ [框边长-缩放后边长, 0]，不露白边。
 */
internal fun avatarCropClampOffset(
    offsetX: Float,
    offsetY: Float,
    imageWidth: Int,
    imageHeight: Int,
    framePx: Float,
    scale: Float,
): Pair<Float, Float> {
    val scaledWidth = imageWidth * scale
    val scaledHeight = imageHeight * scale
    return offsetX.coerceIn(min(0f, framePx - scaledWidth), 0f) to
        offsetY.coerceIn(min(0f, framePx - scaledHeight), 0f)
}

/** 裁剪框映射回图片像素的正方形源矩形（left, top, size），钳制在图片内。 */
internal fun avatarCropSourceRect(
    imageWidth: Int,
    imageHeight: Int,
    framePx: Float,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
): Triple<Int, Int, Int> {
    val sizePx = (framePx / scale).roundToInt()
        .coerceIn(1, min(imageWidth, imageHeight))
    val left = (-offsetX / scale).roundToInt().coerceIn(0, imageWidth - sizePx)
    val top = (-offsetY / scale).roundToInt().coerceIn(0, imageHeight - sizePx)
    return Triple(left, top, sizePx)
}

/** 输出边长：源裁剪边长与上限取小，不放大。 */
internal fun avatarCropOutputSize(sourceSizePx: Int): Int =
    sourceSizePx.coerceIn(1, AvatarCropMaxOutputPx)

/**
 * 头像裁剪页：1:1 正方形裁剪框，双指缩放 + 拖动平移，图片始终覆盖裁剪框。
 * 确认后回调裁剪好的正方形 PNG 字节（边长 ≤1024），取消不改动原头像。
 * 角色头像与人设头像共用，选图后统一先进这里，不直接保存原图。
 */
@Composable
internal fun AvatarCropDialog(
    uri: Uri,
    onCancel: () -> Unit,
    onConfirm: (ByteArray) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(uri) { mutableStateOf(false) }
    var confirming by remember(uri) { mutableStateOf(false) }
    val cropState = remember(uri) { AvatarCropState() }

    LaunchedEffect(uri) {
        val loaded = withContext(Dispatchers.IO) { decodeAvatarCropBitmap(context, uri) }
        if (loaded == null) loadFailed = true else bitmap = loaded
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = onCancel,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.avatar_crop_title),
                    style = MiuixTheme.textStyles.body1,
                    color = Color.White,
                )
                Spacer(modifier = Modifier.weight(1f))
                TextButton(
                    text = stringResource(R.string.action_confirm),
                    enabled = bitmap != null && !confirming,
                    onClick = {
                        val source = bitmap ?: return@TextButton
                        confirming = true
                        scope.launch {
                            val bytes = withContext(Dispatchers.IO) {
                                cropAvatarToPng(source, cropState)
                            }
                            confirming = false
                            if (bytes != null) onConfirm(bytes) else loadFailed = true
                        }
                    },
                )
            }

            val source = bitmap
            if (source == null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(
                            if (loadFailed) R.string.avatar_crop_failed else R.string.avatar_crop_loading,
                        ),
                        style = MiuixTheme.textStyles.body2,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                }
            } else {
                AvatarCropSurface(
                    bitmap = source,
                    state = cropState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }

            Text(
                text = stringResource(R.string.avatar_crop_hint),
                style = MiuixTheme.textStyles.footnote1,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 16.dp),
            )
        }
    }
}

/** 裁剪变换状态：缩放与图片左上角相对裁剪框原点的偏移（显示像素）。 */
internal class AvatarCropState {
    var scale by mutableFloatStateOf(1f)
    var offsetX by mutableFloatStateOf(0f)
    var offsetY by mutableFloatStateOf(0f)
    var framePx by mutableFloatStateOf(0f)
    var initializedFor: Bitmap? = null
}

@Composable
private fun AvatarCropSurface(
    bitmap: Bitmap,
    state: AvatarCropState,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    BoxWithConstraints(modifier = modifier) {
        val frameDp = (maxWidth - 32.dp).coerceAtMost(maxHeight - 32.dp).coerceAtLeast(200.dp)
        val framePx = with(density) { frameDp.toPx() }
        val areaWidthPx = with(density) { maxWidth.toPx() }
        val areaHeightPx = with(density) { maxHeight.toPx() }
        val frameLeft = (areaWidthPx - framePx) / 2f
        val frameTop = (areaHeightPx - framePx) / 2f

        if (state.initializedFor !== bitmap || state.framePx != framePx) {
            val cover = avatarCropCoverScale(bitmap.width, bitmap.height, framePx)
            if (state.initializedFor !== bitmap) {
                state.scale = cover
                state.offsetX = (framePx - bitmap.width * cover) / 2f
                state.offsetY = (framePx - bitmap.height * cover) / 2f
                state.initializedFor = bitmap
            } else {
                // 框尺寸变化（旋转等）：缩放不低于新的覆盖下限，偏移重新钳制。
                state.scale = state.scale.coerceAtLeast(cover)
                val clamped = avatarCropClampOffset(
                    state.offsetX, state.offsetY, bitmap.width, bitmap.height, framePx, state.scale,
                )
                state.offsetX = clamped.first
                state.offsetY = clamped.second
            }
            state.framePx = framePx
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(bitmap, framePx) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val cover = avatarCropCoverScale(bitmap.width, bitmap.height, framePx)
                        val oldScale = state.scale
                        val newScale = (oldScale * zoom).coerceIn(cover, cover * 5f)
                        val appliedZoom = if (oldScale > 0f) newScale / oldScale else 1f
                        // 以双指中心为锚缩放，再叠加平移，最后钳制不露白边。
                        val anchorX = centroid.x - frameLeft
                        val anchorY = centroid.y - frameTop
                        val nextX = anchorX - (anchorX - state.offsetX) * appliedZoom + pan.x
                        val nextY = anchorY - (anchorY - state.offsetY) * appliedZoom + pan.y
                        val clamped = avatarCropClampOffset(
                            nextX, nextY, bitmap.width, bitmap.height, framePx, newScale,
                        )
                        state.scale = newScale
                        state.offsetX = clamped.first
                        state.offsetY = clamped.second
                    }
                },
        ) {
            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset(
                    (frameLeft + state.offsetX).roundToInt(),
                    (frameTop + state.offsetY).roundToInt(),
                ),
                dstSize = IntSize(
                    (bitmap.width * state.scale).roundToInt().coerceAtLeast(1),
                    (bitmap.height * state.scale).roundToInt().coerceAtLeast(1),
                ),
            )
            // 裁剪框外压暗，框内保持原亮度。
            val dimPath = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(androidx.compose.ui.geometry.Rect(Offset.Zero, size))
                addRect(
                    androidx.compose.ui.geometry.Rect(
                        Offset(frameLeft, frameTop),
                        Size(framePx, framePx),
                    ),
                )
            }
            drawPath(dimPath, Color.Black.copy(alpha = 0.55f))
            drawRect(
                color = Color.White,
                topLeft = Offset(frameLeft, frameTop),
                size = Size(framePx, framePx),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

/** 按当前裁剪状态生成正方形 PNG；失败返回 null。 */
private fun cropAvatarToPng(source: Bitmap, state: AvatarCropState): ByteArray? = runCatching {
    val (left, top, sizePx) = avatarCropSourceRect(
        imageWidth = source.width,
        imageHeight = source.height,
        framePx = state.framePx,
        scale = state.scale,
        offsetX = state.offsetX,
        offsetY = state.offsetY,
    )
    val cropped = Bitmap.createBitmap(source, left, top, sizePx, sizePx)
    val outputSize = avatarCropOutputSize(sizePx)
    val output = if (outputSize == sizePx) {
        cropped
    } else {
        Bitmap.createScaledBitmap(cropped, outputSize, outputSize, true)
    }
    ByteArrayOutputStream().use { stream ->
        check(output.compress(Bitmap.CompressFormat.PNG, 100, stream))
        stream.toByteArray()
    }
}.getOrNull()

/**
 * 降采样解码选图并按 EXIF 方向摆正：先读边界算采样率（长边 ≤2048），
 * 再读 EXIF 旋转/翻转，避免大图整张载入 OOM、裁剪结果方向错误。
 */
private fun decodeAvatarCropBitmap(context: Context, uri: Uri): Bitmap? = runCatching {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= AvatarCropMaxDecodePx) {
        sample *= 2
    }
    val decoded = resolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(
            input,
            null,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
    } ?: return null
    val orientation = resolver.openInputStream(uri)?.use { input ->
        runCatching {
            ExifInterface(input).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    } ?: ExifInterface.ORIENTATION_NORMAL
    applyExifOrientation(decoded, orientation)
}.getOrNull()

private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        else -> return bitmap
    }
    return runCatching {
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }.getOrDefault(bitmap)
}
