package one.coing.app.agent.media

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.webkit.MimeTypeMap
import one.coing.app.agent.device.BoundedFileCopy
import one.coing.app.agent.device.BoundedRootCommandExecutor
import one.coing.app.agent.device.RootAccess
import one.coing.app.agent.model.provider.AgentModelClient
import one.coing.app.core.AndroidAgentLogger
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
internal class SendMediaToolExecutor(
    context: Context,
    private val root: BoundedRootCommandExecutor = BoundedRootCommandExecutor(AndroidAgentLogger),
    private val rootAvailable: () -> Boolean = { RootAccess.isGranted },
    private val externalStorageManager: () -> Boolean = { Environment.isExternalStorageManager() },
) {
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
            val input = runCatching {
                appContext.contentResolver.openInputStream(Uri.parse(rawPath))
            }.getOrNull() ?: return failure(
                "PERMISSION_DENIED",
                "无法打开内容 URI（可能未授权或已失效）：$rawPath",
            )
            input.use { stream -> target.outputStream().use { stream.copyTo(it) } }
        } else {
            val staged = stageSourceFile(sourceFile!!, target, targetDir)
            if (staged != null) return staged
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

    /**
     * 把源文件暂存进 App 私有目录。App uid 直接可读就直拷；读不了且 Root 可用时
     * 仿 read_image 用 Root 有界复制（体积受可用存储额度约束、超时 30 秒）；
     * 都不行才按 [classifySendMediaSource] 区分不存在与无权限，不再误报不存在。
     * 返回 null 表示暂存成功，否则是失败结果。
     */
    private fun stageSourceFile(
        sourceFile: File,
        target: File,
        targetDir: File,
    ): AgentModelClient.ToolResult? {
        if (sourceFile.isFile && sourceFile.canRead()) {
            val copied = runCatching { sourceFile.copyTo(target, overwrite = true) }
            if (copied.isSuccess) return null
            // 直拷中途失败（权限变化等）落到 Root 兜底/错误分类，不直接报失败。
            target.delete()
        }
        if (rootAvailable()) {
            val allowance = BoundedFileCopy.availableWriteAllowance(targetDir)
            if (allowance != null && allowance <= 0L) {
                return failure("INSUFFICIENT_STORAGE", "设备可用存储空间不足，无法暂存媒体文件")
            }
            val result = root.execute(
                rootCopyCommand(sourceFile.absolutePath, target.absolutePath, allowance),
                timeoutMillis = ROOT_COPY_TIMEOUT_MS,
                maxOutputBytes = 8 * 1024,
            )
            when {
                result.ok && target.isFile && target.length() > 0L -> return null
                result.exitCode == 21 -> {
                    target.delete()
                    return failure("FILE_NOT_FOUND", "文件不存在：${sourceFile.absolutePath}")
                }
                result.exitCode == 22 -> {
                    target.delete()
                    return failure(
                        "INSUFFICIENT_STORAGE",
                        "媒体文件超过可用存储额度，无法暂存：${sourceFile.absolutePath}",
                    )
                }
                else -> target.delete()
            }
        }
        return when (
            classifySendMediaSource(
                exists = sourceFile.exists(),
                isFile = sourceFile.isFile,
                canRead = sourceFile.canRead(),
                path = sourceFile.absolutePath,
                externalStorageManager = externalStorageManager(),
            )
        ) {
            SendMediaSourceAccess.Readable ->
                failure("SEND_MEDIA_FAILED", "读取源文件失败：${sourceFile.absolutePath}")
            SendMediaSourceAccess.NotFound ->
                failure("FILE_NOT_FOUND", "文件不存在：${sourceFile.absolutePath}")
            SendMediaSourceAccess.PermissionDenied -> failure(
                "PERMISSION_DENIED",
                "coing 无权读取此文件：${sourceFile.absolutePath}。" +
                    "当前所有文件访问权限（MANAGE_EXTERNAL_STORAGE）" +
                    if (externalStorageManager()) "已授予" else "未授予" +
                    "；请在系统设置中授予 coing 所有文件访问权限，" +
                    "或把文件放到 coing 可读目录（如 App 私有目录）后重试。" +
                    "注意：终端能读不代表 App 能读，两者身份不同。",
            )
            SendMediaSourceAccess.Unknown -> failure(
                "PERMISSION_DENIED",
                "无法确认文件是否存在或 coing 无权读取：${sourceFile.absolutePath}。" +
                    "当前所有文件访问权限（MANAGE_EXTERNAL_STORAGE）" +
                    if (externalStorageManager()) "已授予" else "未授予" +
                    "；若文件确实存在，多半是权限问题——请授予所有文件访问权限，" +
                    "或把文件放到 coing 可读目录后重试；若路径有误请核对路径。",
            )
        }
    }

    private fun rootCopyCommand(source: String, destination: String, maxCopyBytes: Long?): String =
        buildString {
            append("[ -f ").append(shellQuote(source)).append(" ] || exit 21; ")
            if (maxCopyBytes != null) {
                append("[ \"$(stat -c %s ").append(shellQuote(source)).append(")\" -le ")
                    .append(maxCopyBytes).append(" ] || exit 22; ")
            }
            append("cp ").append(shellQuote(source)).append(' ')
                .append(shellQuote(destination)).append(" || exit 23")
        }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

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
        const val ROOT_COPY_TIMEOUT_MS = 30_000L
    }
}

internal enum class SendMediaSourceAccess {
    Readable,
    NotFound,
    PermissionDenied,
    Unknown,
}

/**
 * send_media 源文件错误分类。scoped storage 下无权限时 exists()/isFile() 也可能
 * 返回 false，所以外部存储路径 + 未授予所有文件访问权限时不能断言「不存在」，
 * 归为 Unknown 并在消息里同时给出两种可能与权限状态。
 */
internal fun classifySendMediaSource(
    exists: Boolean,
    isFile: Boolean,
    canRead: Boolean,
    path: String,
    externalStorageManager: Boolean,
): SendMediaSourceAccess = when {
    isFile && canRead -> SendMediaSourceAccess.Readable
    exists && !canRead -> SendMediaSourceAccess.PermissionDenied
    !exists && isExternalStoragePath(path) && !externalStorageManager ->
        SendMediaSourceAccess.Unknown
    !exists -> SendMediaSourceAccess.NotFound
    else -> SendMediaSourceAccess.PermissionDenied
}

internal fun isExternalStoragePath(path: String): Boolean =
    path.startsWith("/storage/") || path.startsWith("/sdcard/") ||
        path == "/sdcard" || path.startsWith("/mnt/sdcard/")
