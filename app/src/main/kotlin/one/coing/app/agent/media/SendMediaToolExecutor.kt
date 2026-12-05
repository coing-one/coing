package one.coing.app.agent.media

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.MimeTypeMap
import one.coing.app.agent.model.provider.AgentModelClient
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * `send_media` 执行器：校验源媒体文件，把文件复制进 App 私有目录
 * `filesDir/sent_media/` 后再引用，保证源文件被移动或删除后消息仍可显示。
 *
 * 给模型的结果只有精简元信息；给 UI 的展示负载走 `ToolResult.command`
 * （[MediaMessagePayload]），媒体本体不进模型历史。
 * 图片与视频共用本工具：视频在落盘时由 [VideoMediaProbe] 生成封面帧与时长。
 */
internal class SendMediaToolExecutor(context: Context) {
    private val appContext = context.applicationContext

    fun execute(call: AgentModelClient.ToolCall): AgentModelClient.ToolResult {
        val args = runCatching { JSONObject(call.argumentsJson) }.getOrElse {
            return failure("INVALID_ARGUMENTS", "send_media 工具参数不是合法的 JSON")
        }
        val rawPath = args.optString("path").trim()
        if (rawPath.isEmpty()) {
            return failure("INVALID_ARGUMENTS", "send_media 缺少必填参数 path")
        }
        return runCatching { send(rawPath) }.getOrElse { error ->
            failure("SEND_MEDIA_FAILED", error.message ?: "发送媒体消息失败")
        }
    }

    private fun send(rawPath: String): AgentModelClient.ToolResult {
        val isContentUri = rawPath.startsWith("content://", ignoreCase = true)
        val sourceFile = if (isContentUri) null else File(rawPath.removePrefix("file://"))
        if (sourceFile != null && !sourceFile.isFile) {
            return failure("FILE_NOT_FOUND", "文件不存在：$rawPath")
        }
        val mimeType = resolveMimeType(rawPath, sourceFile, isContentUri)
        val isImage = mimeType?.startsWith("image/", ignoreCase = true) == true
        val isVideo = mimeType?.startsWith("video/", ignoreCase = true) == true
        if (!isImage && !isVideo) {
            return failure(
                "UNSUPPORTED_TYPE",
                "send_media 仅支持图片或视频文件，收到类型：${mimeType ?: "未知"}",
            )
        }
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            ?: sourceFile?.extension?.takeIf { it.isNotBlank() }
            ?: if (isVideo) "mp4" else "img"
        val targetDir = File(appContext.filesDir, SENT_MEDIA_DIR).apply { mkdirs() }
        val target = File(targetDir, "${UUID.randomUUID()}.$extension")
        if (isContentUri) {
            val input = appContext.contentResolver.openInputStream(Uri.parse(rawPath))
                ?: return failure("FILE_NOT_FOUND", "无法打开内容 URI：$rawPath")
            input.use { stream -> target.outputStream().use { stream.copyTo(it) } }
        } else {
            sourceFile!!.copyTo(target, overwrite = true)
        }
        val payload = if (isVideo) {
            val info = VideoMediaProbe.probe(target)
                ?: return failure("INVALID_VIDEO", "无法读取视频信息：$rawPath")
            MediaMessagePayload(
                kind = MediaMessagePayload.KIND_VIDEO,
                filePath = target.absolutePath,
                mimeType = mimeType!!,
                width = info.width,
                height = info.height,
                byteSize = target.length(),
                coverPath = info.coverPath,
                durationMs = info.durationMs,
            )
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            runCatching { BitmapFactory.decodeFile(target.absolutePath, bounds) }
            MediaMessagePayload(
                kind = MediaMessagePayload.KIND_IMAGE,
                filePath = target.absolutePath,
                mimeType = mimeType!!,
                width = bounds.outWidth.coerceAtLeast(0),
                height = bounds.outHeight.coerceAtLeast(0),
                byteSize = target.length(),
            )
        }
        val content = JSONObject()
            .put("ok", true)
            .put("kind", payload.kind)
            .put("width", payload.width)
            .put("height", payload.height)
            .put(
                "note",
                if (isVideo) {
                    "视频已作为一条独立的视频消息发送到当前对话并展示给用户（仅供展示，你无法查看视频内容），无需在回复中再次描述或附链接。"
                } else {
                    "图片已作为一条独立的图片消息发送到当前对话并展示给用户，无需在回复中再次描述或附链接。"
                },
            )
            .toString()
        return AgentModelClient.ToolResult(content = content, command = payload.encode())
    }

    private fun resolveMimeType(rawPath: String, sourceFile: File?, isContentUri: Boolean): String? {
        if (isContentUri) {
            return runCatching { appContext.contentResolver.getType(Uri.parse(rawPath)) }.getOrNull()
        }
        val byExtension = sourceFile?.extension
            ?.takeIf { it.isNotBlank() }
            ?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.lowercase()) }
        return byExtension ?: java.net.URLConnection.guessContentTypeFromName(rawPath)
    }

    private fun failure(code: String, message: String): AgentModelClient.ToolResult =
        AgentModelClient.ToolResult(
            JSONObject()
                .put("ok", false)
                .put("code", code)
                .put("message", message)
                .toString(),
        )

    private companion object {
        const val SENT_MEDIA_DIR = "sent_media"
    }
}
