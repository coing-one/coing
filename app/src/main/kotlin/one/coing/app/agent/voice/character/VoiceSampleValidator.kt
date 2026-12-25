package one.coing.app.agent.voice.character

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.Locale
import java.util.UUID

internal enum class VoiceSampleError {
    FORMAT_UNSUPPORTED,
    DURATION_UNKNOWN,
    TOO_SHORT,
    TOO_LONG,
    TOO_LARGE,
    SAVE_FAILED,
}

internal object VoiceSampleValidator {
    const val MIN_DURATION_MS = 10_000L
    const val MAX_DURATION_MS = 60_000L
    val ALLOWED_EXTENSIONS = setOf("mp3", "wav", "m4a")
    val ALLOWED_MIME_TYPES = setOf(
        "audio/mpeg", "audio/mp3", "audio/wav", "audio/x-wav", "audio/wave",
        "audio/mp4", "audio/m4a", "audio/x-m4a",
    )

    fun extensionOf(fileName: String?, mimeType: String?): String? {
        val ext = fileName.orEmpty().substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext in ALLOWED_EXTENSIONS) return ext
        return when (mimeType.orEmpty().lowercase(Locale.ROOT)) {
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
            "audio/mp4", "audio/m4a", "audio/x-m4a" -> "m4a"
            else -> null
        }
    }

    fun validate(fileName: String?, mimeType: String?, durationMs: Long): VoiceSampleError? {
        if (extensionOf(fileName, mimeType) == null) return VoiceSampleError.FORMAT_UNSUPPORTED
        if (durationMs <= 0L) return VoiceSampleError.DURATION_UNKNOWN
        if (durationMs < MIN_DURATION_MS) return VoiceSampleError.TOO_SHORT
        if (durationMs > MAX_DURATION_MS) return VoiceSampleError.TOO_LONG
        return null
    }
}

internal data class VoiceSampleImport(
    val path: String = "",
    val durationMs: Long = 0L,
    val error: VoiceSampleError? = null,
)

internal data class VoiceSampleRead(
    val bytes: ByteArray? = null,
    val error: VoiceSampleError? = null,
) {
    val missing: Boolean get() = bytes == null && error == null
}

/** 样本只存 App 私有目录 filesDir/character_voice_samples/<角色>/，不进角色卡导出。 */
internal object VoiceSampleStore {
    private const val ROOT_DIR = "character_voice_samples"
    const val MAX_SAMPLE_BYTES = 10L * 1024L * 1024L

    fun directoryName(characterId: String): String =
        characterId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(128).ifBlank { "character" }

    private fun directory(context: Context, characterId: String): File =
        File(File(context.filesDir, ROOT_DIR), directoryName(characterId))

    private fun rootDirectory(context: Context): File = File(context.filesDir, ROOT_DIR)

    private fun isWithinRoot(context: Context, file: File): Boolean {
        val root = runCatching { rootDirectory(context).canonicalFile }.getOrNull() ?: return false
        val target = runCatching { file.canonicalFile }.getOrNull() ?: return false
        return target.path.startsWith(root.path + File.separator)
    }

    fun readMetadata(context: Context, uri: Uri): Pair<String, String?> {
        var name = ""
        var mime: String? = context.contentResolver.getType(uri)
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) name = cursor.getString(0).orEmpty()
            }
        }
        if (mime.isNullOrBlank()) {
            mime = android.webkit.MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase(Locale.ROOT))
        }
        return name to mime
    }

    fun durationMs(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun import(context: Context, characterId: String, uri: Uri): VoiceSampleImport {
        val (name, mime) = readMetadata(context, uri)
        val duration = durationMs(context, uri)
        val error = VoiceSampleValidator.validate(name, mime, duration)
        if (error != null) return VoiceSampleImport(durationMs = duration, error = error)
        val ext = VoiceSampleValidator.extensionOf(name, mime) ?: "mp3"
        val dir = directory(context, characterId)
        if (!dir.isDirectory && !dir.mkdirs()) {
            return VoiceSampleImport(durationMs = duration, error = VoiceSampleError.SAVE_FAILED)
        }
        val target = File(dir, "${UUID.randomUUID()}.$ext")
        var tooLarge = false
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_SAMPLE_BYTES) {
                            tooLarge = true
                            break
                        }
                        output.write(buffer, 0, count)
                    }
                }
                !tooLarge
            } ?: return VoiceSampleImport(durationMs = duration, error = VoiceSampleError.SAVE_FAILED)
            target.length() > 0L
        }.getOrDefault(false)
        if (!copied) {
            target.delete()
            return VoiceSampleImport(
                durationMs = duration,
                error = if (tooLarge) VoiceSampleError.TOO_LARGE else VoiceSampleError.SAVE_FAILED,
            )
        }
        return VoiceSampleImport(path = target.absolutePath, durationMs = duration)
    }

    fun read(context: Context, path: String): VoiceSampleRead {
        if (path.isBlank()) return VoiceSampleRead()
        val file = File(path)
        if (!isWithinRoot(context, file)) return VoiceSampleRead()
        if (!file.isFile || !file.canRead()) return VoiceSampleRead()
        if (file.length() > MAX_SAMPLE_BYTES) return VoiceSampleRead(error = VoiceSampleError.TOO_LARGE)
        var tooLarge = false
        val bytes = try {
            file.inputStream().use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_SAMPLE_BYTES) {
                        tooLarge = true
                        break
                    }
                    output.write(buffer, 0, count)
                }
                if (tooLarge) null else output.toByteArray()
            }
        } catch (_: Exception) {
            null
        }
        return when {
            tooLarge -> VoiceSampleRead(error = VoiceSampleError.TOO_LARGE)
            bytes == null -> VoiceSampleRead()
            else -> VoiceSampleRead(bytes = bytes)
        }
    }

    fun mimeType(path: String): String =
        CharacterVoiceProtocol.mimeTypeFor(path.substringAfterLast('/'))

    fun delete(context: Context, path: String) {
        if (path.isBlank()) return
        val file = File(path)
        if (!isWithinRoot(context, file)) return
        runCatching { file.delete() }
    }

    fun deleteAllForCharacter(context: Context, characterId: String) {
        runCatching { directory(context, characterId).listFiles()?.forEach { it.delete() } }
    }

    /** 同机备份恢复只认备份里记录的原文件名精确匹配；找不到就不绑，绝不猜测孤儿样本。 */
    fun existingSamplePath(context: Context, characterId: String, expectedFileName: String): String {
        val name = expectedFileName.trim()
        if (name.isEmpty() || name == "." || name == ".." || name.contains('/') || name.contains('\\')) return ""
        val dir = directory(context, characterId)
        if (!dir.isDirectory) return ""
        return runCatching {
            val dirCanonical = dir.canonicalFile
            val file = File(dir, name).canonicalFile
            if (file.parentFile != dirCanonical || !file.isFile || file.length() !in 1L..MAX_SAMPLE_BYTES) {
                ""
            } else {
                file.absolutePath
            }
        }.getOrDefault("")
    }
}
