package one.coing.app.agent.media

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import java.io.File
import java.io.FileOutputStream

/**
 * 视频元信息探测 + 封面帧生成：供 `send_media` 执行器与用户侧视频附件共用。
 * 封面帧在落盘时生成并存为同目录 `<视频名>.cover.jpg`，UI 直接解码展示，
 * 不在滚动列表里反复抽帧。
 */
internal object VideoMediaProbe {
    data class VideoInfo(
        val width: Int,
        val height: Int,
        val durationMs: Long,
        val coverPath: String,
    )

    fun probe(videoFile: File): VideoInfo? {
        if (!videoFile.isFile) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            var width = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH,
            )?.toIntOrNull() ?: 0
            var height = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT,
            )?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION,
            )?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) {
                val swap = width
                width = height
                height = swap
            }
            val durationMs = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION,
            )?.toLongOrNull() ?: 0L
            val coverPath = extractCover(retriever, videoFile) ?: ""
            VideoInfo(width = width, height = height, durationMs = durationMs, coverPath = coverPath)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractCover(retriever: MediaMetadataRetriever, videoFile: File): String? {
        val frame: Bitmap? = runCatching {
            retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }.getOrNull()
        if (frame == null) return null
        val coverFile = File(videoFile.parentFile, videoFile.name + ".cover.jpg")
        return try {
            FileOutputStream(coverFile).use { out ->
                frame.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            coverFile.absolutePath
        } catch (_: Exception) {
            null
        } finally {
            frame.recycle()
        }
    }
}
