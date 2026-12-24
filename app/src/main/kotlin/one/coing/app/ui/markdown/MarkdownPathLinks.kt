package one.coing.app.ui.markdown

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * 聊天里可点击的本地文件路径。
 *
 * - 只识别以 `/` 开头的绝对路径且文件真实存在（目录不处理，避免误触）；
 * - APK / ZIP 优先使用 MT 管理器打开，未安装时回落到系统默认打开方式；
 * - 其它文件按 MIME 交由系统选择应用打开。
 */
internal object MarkdownPathLinks {

    private val mtPackages = listOf("bin.mt.plus.canary", "bin.mt.plus")

    fun resolve(raw: String): String? {
        val path = raw.trim()
        if (path.length < 3 || !path.startsWith("/")) return null
        if (path.any { it.isWhitespace() || it == '\n' }) return null
        val file = runCatching { File(path) }.getOrNull() ?: return null
        return path.takeIf { runCatching { file.isFile && file.exists() }.getOrDefault(false) }
    }

    fun open(context: Context, path: String): Boolean {
        val file = runCatching { File(path) }.getOrNull() ?: return false
        if (!file.isFile) return false
        val mime = mimeOf(file.extension.lowercase())
        if (file.extension.lowercase() in setOf("apk", "zip") && openWithMt(context, file, mime)) return true
        return openWithSystem(context, file, mime)
    }

    private fun openWithMt(context: Context, file: File, mime: String): Boolean {
        val installed = mtPackages.filter { pkg ->
            runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
        }
        if (installed.isEmpty()) return false
        val uri = contentUri(context, file) ?: return false
        for (pkg in installed) {
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .setPackage(pkg)
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
        }
        return false
    }

    private fun openWithSystem(context: Context, file: File, mime: String): Boolean {
        val uri = contentUri(context, file) ?: return false
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    private fun contentUri(context: Context, file: File): Uri? =
        runCatching {
            FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        }.getOrNull()

    private fun mimeOf(extension: String): String = when (extension) {
        "apk" -> "application/vnd.android.package-archive"
        "zip" -> "application/zip"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "bmp", "heic" -> "image/*"
        "pdf" -> "application/pdf"
        "txt", "log", "json", "xml", "csv", "ini", "conf",
        "md", "kt", "java", "py", "sh", "js", "ts", "css", "html", "yml", "yaml" -> "text/plain"
        "mp4", "mkv", "webm" -> "video/*"
        "mp3", "m4a", "wav", "ogg", "flac" -> "audio/*"
        else -> "*/*"
    }
}
