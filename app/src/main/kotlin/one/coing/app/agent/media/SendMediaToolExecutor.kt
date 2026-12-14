package one.coing.app.agent.media

import android.content.ContentUris
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import one.coing.app.agent.device.BoundedFileCopy
import one.coing.app.agent.model.provider.AgentModelClient
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.UUID

/**
 * `send_media` 执行器：校验源媒体文件，把文件复制进 App 私有目录
 * `filesDir/sent_media/` 后再引用，保证源文件被移动或删除后消息仍可显示。
 *
 * 不依赖 Root，机制上自愈：App 专属外部目录下设媒体收件目录 `media_inbox`
 * （形如 Android/data/one.coing.app/files/media_inbox，App 无需任何权限可读，
 * 终端以 App 身份也能写）。读取顺序：① 源路径 App 可直接读 → 直接发；
 * ② 收件目录里有同名文件 → 发它；③ MediaStore 按相对路径+文件名查到
 * content URI → 打开发送；④ 都不行才报错，错误消息给出把文件复制到
 * 收件目录的确切目标路径与命令，模型用终端 cp 后对新路径重试即可，
 * 不随进程运行时长或权限状态变化而失效。
 *
 * 给模型的结果只有精简元信息；给 UI 的展示负载走 `ToolResult.command`
 * （[MediaMessagePayload]），媒体本体不进模型历史。
 * 图片与视频共用本工具：视频在落盘时由 [VideoMediaProbe] 生成封面帧与时长。
 */
internal class SendMediaToolExecutor(
    context: Context,
    private val externalStorageManager: () -> Boolean = { Environment.isExternalStorageManager() },
) {
    private val appContext = context.applicationContext

    /** 媒体收件目录：外部专属目录优先（终端可见可写），不可用时回落内部私有目录。 */
    internal fun mediaInboxDir(): File {
        val base = appContext.getExternalFilesDir(null) ?: appContext.filesDir
        return File(base, MEDIA_INBOX_DIR).apply { mkdirs() }
    }

    fun execute(call: AgentModelClient.ToolCall): AgentModelClient.ToolResult {
        val args = runCatching { JSONObject(call.argumentsJson) }.getOrElse {
            return failure("INVALID_ARGUMENTS", "send_media 工具参数不是合法的 JSON")
        }
        val rawPath = args.optString("path").trim()
        if (rawPath.isEmpty()) {
            return failure("INVALID_ARGUMENTS", "send_media 缺少必填参数 path")
        }
        // 每次调用都确保收件目录存在，模型随时可往里复制文件后重试。
        runCatching { mediaInboxDir() }
        return runCatching { send(rawPath) }.getOrElse { error ->
            if (error is BoundedFileCopy.InsufficientStorageException) {
                failure("INSUFFICIENT_STORAGE", "设备可用存储空间不足，无法暂存媒体文件")
            } else {
                failure("SEND_MEDIA_FAILED", error.message ?: "发送媒体消息失败")
            }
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
        val staged = if (isContentUri) {
            stageContentUri(rawPath, target, targetDir)
        } else {
            stageSourceFile(sourceFile!!, target, targetDir, isVideo)
        }
        if (staged != null) {
            target.delete()
            return staged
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

    /** content URI 直开；打不开时给自愈路径（把文件本体复制进收件目录再发）。 */
    private fun stageContentUri(
        rawPath: String,
        target: File,
        targetDir: File,
    ): AgentModelClient.ToolResult? {
        val input = runCatching {
            appContext.contentResolver.openInputStream(Uri.parse(rawPath))
        }.getOrNull() ?: return failure(
            "PERMISSION_DENIED",
            "无法打开内容 URI（可能未授权或已失效）：$rawPath。" +
                selfHealHint(sourcePath = null, fileName = null),
        )
        input.use { stream -> copyBounded(stream, target, targetDir, declaredBytes = -1L) }
        return null
    }

    /**
     * 按读取顺序暂存源文件：直读 → 收件目录同名 → MediaStore → 自愈报错。
     * 返回 null 表示暂存成功，否则是失败结果。
     */
    private fun stageSourceFile(
        sourceFile: File,
        target: File,
        targetDir: File,
        isVideo: Boolean,
    ): AgentModelClient.ToolResult? {
        val inboxDir = mediaInboxDir()
        val inboxFile = mediaInboxFileFor(inboxDir, sourceFile.name)
        val decision = decideSendMediaSource(
            sourceReadable = sourceFile.isFile && sourceFile.canRead(),
            inboxReadable = inboxFile != null &&
                inboxFile.absolutePath != sourceFile.absolutePath &&
                inboxFile.isFile && inboxFile.canRead(),
        )
        when (decision) {
            SendMediaSourceDecision.Direct -> {
                val copied = runCatching {
                    sourceFile.inputStream().use { stream ->
                        copyBounded(stream, target, targetDir, sourceFile.length())
                    }
                }
                if (copied.isSuccess) return null
                target.delete()
                // 直读中途失败（权限刚变化等）继续走后面的兜底，不直接报失败。
            }
            SendMediaSourceDecision.Inbox -> {
                val copied = runCatching {
                    inboxFile!!.inputStream().use { stream ->
                        copyBounded(stream, target, targetDir, inboxFile.length())
                    }
                }
                if (copied.isSuccess) return null
                target.delete()
            }
            SendMediaSourceDecision.MediaStoreOrError -> Unit
        }
        // MediaStore 兜底：按相对路径+文件名精确匹配，查不到/打不开就走自愈报错，
        // 不误报成功。无媒体权限时系统只返回 App 自有媒体，查不到属正常。
        val mediaUri = runCatching { queryMediaStore(sourceFile, isVideo) }.getOrNull()
        if (mediaUri != null) {
            val opened = runCatching {
                appContext.contentResolver.openInputStream(mediaUri)
            }.getOrNull()
            if (opened != null) {
                val copied = runCatching {
                    opened.use { stream -> copyBounded(stream, target, targetDir, -1L) }
                }
                if (copied.isSuccess && target.length() > 0L) return null
                target.delete()
            }
        }
        return sourceError(sourceFile, inboxDir)
    }

    private fun copyBounded(input: InputStream, target: File, targetDir: File, declaredBytes: Long) {
        target.outputStream().use { output ->
            BoundedFileCopy.copyWithStorageReserve(
                input = input,
                output = output,
                targetDirectory = targetDir,
                declaredBytes = declaredBytes,
            )
        }
    }

    /**
     * MediaStore 精确查询：源路径在外部存储下时，以相对路径（父目录）+
     * 文件名匹配图片/视频集合。相对路径对不上就不返回，避免同名错发。
     */
    private fun queryMediaStore(sourceFile: File, isVideo: Boolean): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val relativePath = mediaStoreRelativePath(sourceFile.absolutePath) ?: return null
        val collection = if (isVideo) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND " +
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        val args = arrayOf(sourceFile.name, relativePath)
        appContext.contentResolver.query(collection, projection, selection, args, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                return ContentUris.withAppendedId(collection, id)
            }
        }
        return null
    }

    /** 区分不存在与无权限的自愈报错：写明权限状态与收件目录确切目标路径。 */
    private fun sourceError(sourceFile: File, inboxDir: File): AgentModelClient.ToolResult {
        val access = classifySendMediaSource(
            exists = sourceFile.exists(),
            isFile = sourceFile.isFile,
            canRead = sourceFile.canRead(),
            path = sourceFile.absolutePath,
            externalStorageManager = externalStorageManager(),
        )
        val code = when (access) {
            SendMediaSourceAccess.NotFound -> "FILE_NOT_FOUND"
            else -> "PERMISSION_DENIED"
        }
        return failure(
            code,
            sendMediaSourceErrorMessage(
                access = access,
                sourcePath = sourceFile.absolutePath,
                inboxTargetPath = File(inboxDir, sourceFile.name).absolutePath,
                externalStorageManager = externalStorageManager(),
            ),
        )
    }

    private fun selfHealHint(sourcePath: String?, fileName: String?): String {
        val inboxDir = mediaInboxDir()
        val targetPath = if (fileName.isNullOrBlank()) {
            inboxDir.absolutePath + "/"
        } else {
            File(inboxDir, fileName).absolutePath
        }
        return "自愈办法：把文件复制到 coing 媒体收件目录 $targetPath" +
            (if (sourcePath != null) "（终端执行 cp ${shellQuote(sourcePath)} ${shellQuote(targetPath)}）" else "") +
            "，然后对该新路径重试 send_media。收件目录 App 无需任何权限即可读。"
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
        const val MEDIA_INBOX_DIR = "media_inbox"
    }
}

internal enum class SendMediaSourceAccess {
    Readable,
    NotFound,
    PermissionDenied,
    Unknown,
}

internal enum class SendMediaSourceDecision {
    Direct,
    Inbox,
    MediaStoreOrError,
}

/** 读取顺序决策：源可直读优先，其次收件目录同名，最后 MediaStore/报错。 */
internal fun decideSendMediaSource(
    sourceReadable: Boolean,
    inboxReadable: Boolean,
): SendMediaSourceDecision = when {
    sourceReadable -> SendMediaSourceDecision.Direct
    inboxReadable -> SendMediaSourceDecision.Inbox
    else -> SendMediaSourceDecision.MediaStoreOrError
}

/** 收件目录里的同名文件；文件名为空或含路径分隔符时返回 null，防路径穿越。 */
internal fun mediaInboxFileFor(inboxDir: File, fileName: String): File? {
    val name = fileName.trim()
    if (name.isEmpty() || name.contains('/') || name.contains('\\') || name == "." || name == "..") {
        return null
    }
    return File(inboxDir, name)
}

/**
 * 外部存储绝对路径 → MediaStore 相对路径（父目录，带尾斜杠）。
 * 非外部存储路径返回 null，不做 MediaStore 查询。
 */
internal fun mediaStoreRelativePath(absolutePath: String): String? {
    val prefixes = listOf("/storage/emulated/0/", "/sdcard/", "/mnt/sdcard/")
    val prefix = prefixes.firstOrNull { absolutePath.startsWith(it) } ?: return null
    val rest = absolutePath.removePrefix(prefix)
    val parent = rest.substringBeforeLast('/', missingDelimiterValue = "")
    return if (parent.isEmpty()) "" else "$parent/"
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

/**
 * 可自愈的错误消息：写明当前所有文件访问权限状态，并给出模型下一步可直接
 * 执行的动作——终端 cp 到收件目录确切路径后对新路径重试。
 */
internal fun sendMediaSourceErrorMessage(
    access: SendMediaSourceAccess,
    sourcePath: String,
    inboxTargetPath: String,
    externalStorageManager: Boolean,
): String {
    val head = when (access) {
        SendMediaSourceAccess.NotFound -> "文件不存在：$sourcePath。"
        SendMediaSourceAccess.PermissionDenied ->
            "coing 无权读取此文件：$sourcePath（终端能读不代表 App 能读，两者身份不同）。"
        SendMediaSourceAccess.Unknown ->
            "无法确认文件是否存在或 coing 无权读取：$sourcePath。若文件确实存在，多半是权限问题；若路径有误请核对路径。"
        SendMediaSourceAccess.Readable -> "读取源文件失败：$sourcePath。"
    }
    val permissionState = "当前所有文件访问权限（MANAGE_EXTERNAL_STORAGE）" +
        if (externalStorageManager) "已授予。" else "未授予。"
    val heal = "自愈办法：用终端执行 cp ${shellQuote(sourcePath)} ${shellQuote(inboxTargetPath)} " +
        "把文件复制到 coing 媒体收件目录，然后对新路径 $inboxTargetPath 重试 send_media；" +
        "收件目录 App 无需任何权限即可读，不依赖 Root，也不会随时间失效。"
    return head + permissionState + heal
}

private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
