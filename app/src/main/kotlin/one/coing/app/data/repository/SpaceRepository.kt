package one.coing.app.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import one.coing.app.data.db.EtaDatabase
import one.coing.app.data.db.SpaceEntity

/**
 * 空间（网页小程序）仓库：Room 元数据 + filesDir/spaces/<id>/ 本地文件。
 * 删除空间同时删除数据库行、空间目录与 WebView 状态缓存。
 */
internal object SpaceRepository {
    const val TYPE_URL = "url"
    const val TYPE_LOCAL = "local"
    private const val ROOT_DIR = "spaces"
    private const val CACHE_DIR = "cache"
    private const val STATE_FILE = "webview_state.bin"

    private val IconPalette = listOf(
        0xFFF58FA8.toInt(),
        0xFF7FA7F5.toInt(),
        0xFF6CC9B4.toInt(),
        0xFFF5B36C.toInt(),
        0xFFA48BEB.toInt(),
        0xFF8CC97A.toInt(),
    )

    fun colorForName(name: String): Int =
        IconPalette[Math.floorMod(name.trim().hashCode(), IconPalette.size)]

    fun spaceDir(context: Context, id: String): File =
        File(File(context.filesDir, ROOT_DIR), safeId(id))

    fun stateFile(context: Context, id: String): File = File(spaceDir(context, id), STATE_FILE)

    fun cacheDir(context: Context, id: String): File = File(spaceDir(context, id), CACHE_DIR)

    fun normalizeUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        // 无 "://" 的写法先判 scheme：javascript:/data:/file: 等一律拒绝，
        // 不能盲目补 https:// 后把 scheme 当主机名放行；host:port（冒号后为数字）与带点主机名除外。
        val schemePrefix = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):(.*)$").matchEntire(trimmed)
        if (!trimmed.contains("://") && schemePrefix != null) {
            val (prefix, rest) = schemePrefix.destructured
            val looksLikeHostPort = rest.firstOrNull()?.isDigit() == true || prefix.contains('.')
            if (!looksLikeHostPort && prefix.lowercase() != "http" && prefix.lowercase() != "https") {
                return null
            }
        }
        val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        val parsed = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return null
        if (parsed.host.isNullOrBlank()) return null
        return withScheme
    }

    fun entryFile(context: Context, space: SpaceEntity): File? {
        if (space.type != TYPE_LOCAL) return null
        val dir = spaceDir(context, space.id).canonicalFile
        val file = File(dir, space.address).canonicalFile
        if (!file.path.startsWith(dir.path + File.separator)) return null
        return file.takeIf { it.isFile }
    }

    suspend fun list(): List<SpaceEntity> = withContext(Dispatchers.IO) {
        EtaDatabase.get(appContext()).spaceDao().spaces()
    }

    suspend fun get(context: Context, id: String): SpaceEntity? = withContext(Dispatchers.IO) {
        EtaDatabase.get(context.applicationContext).spaceDao().space(id)
    }

    suspend fun addUrl(context: Context, name: String, rawUrl: String): SpaceEntity =
        withContext(Dispatchers.IO) {
            val url = normalizeUrl(rawUrl) ?: error("INVALID_URL")
            val now = System.currentTimeMillis()
            val cleanName = name.trim().ifBlank { Uri.parse(url).host.orEmpty().ifBlank { url } }
            val entity = SpaceEntity(
                id = "space-${UUID.randomUUID()}",
                name = cleanName,
                type = TYPE_URL,
                address = url,
                icon = cleanName.trim().take(1),
                iconColor = colorForName(cleanName),
                lastUsedAt = now,
                createdAt = now,
            )
            EtaDatabase.get(context.applicationContext).spaceDao().upsert(entity)
            entity
        }

    suspend fun addLocal(context: Context, name: String, uris: List<Uri>): SpaceEntity =
        withContext(Dispatchers.IO) {
            require(uris.isNotEmpty()) { "NO_FILES" }
            val appContext = context.applicationContext
            val id = "space-${UUID.randomUUID()}"
            val dir = spaceDir(appContext, id)
            check(dir.isDirectory || dir.mkdirs()) { "SPACE_DIR_FAILED" }
            val copied = mutableListOf<File>()
            try {
                uris.forEachIndexed { index, uri ->
                    val displayName = queryDisplayName(appContext, uri)
                        ?: "file_${index + 1}.html"
                    val safeName = sanitizeFileName(displayName)
                    val target = File(dir, safeName)
                    val input = runCatching { appContext.contentResolver.openInputStream(uri) }.getOrNull()
                        ?: uri.path?.let { path -> File(path).takeIf { it.isFile }?.inputStream() }
                        ?: error("SPACE_IMPORT_INPUT_UNAVAILABLE")
                    input.use { source ->
                        target.outputStream().use { sink -> source.copyTo(sink) }
                    }
                    copied += target
                }
                val entry = copied.firstOrNull { it.extension.lowercase() in setOf("html", "htm") }
                    ?: error("NO_HTML_FILE")
                val cleanName = name.trim().ifBlank { entry.nameWithoutExtension }
                val now = System.currentTimeMillis()
                val entity = SpaceEntity(
                    id = id,
                    name = cleanName,
                    type = TYPE_LOCAL,
                    address = entry.name,
                    icon = cleanName.trim().take(1),
                    iconColor = colorForName(cleanName),
                    lastUsedAt = now,
                    createdAt = now,
                )
                EtaDatabase.get(appContext).spaceDao().upsert(entity)
                entity
            } catch (failure: Throwable) {
                dir.deleteRecursively()
                throw failure
            }
        }

    suspend fun rename(context: Context, id: String, name: String) = withContext(Dispatchers.IO) {
        val clean = name.trim()
        if (clean.isNotBlank()) {
            EtaDatabase.get(context.applicationContext).spaceDao().rename(id, clean)
        }
    }

    suspend fun setPinned(context: Context, id: String, pinned: Boolean) = withContext(Dispatchers.IO) {
        EtaDatabase.get(context.applicationContext).spaceDao().setPinned(id, pinned)
    }

    suspend fun touch(context: Context, id: String, at: Long = System.currentTimeMillis()) =
        withContext(Dispatchers.IO) {
            EtaDatabase.get(context.applicationContext).spaceDao().touch(id, at)
        }

    suspend fun delete(context: Context, id: String) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        EtaDatabase.get(appContext).spaceDao().delete(id)
        spaceDir(appContext, id).deleteRecursively()
    }

    suspend fun clearLocalCacheFiles(context: Context, id: String) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        cacheDir(appContext, id).deleteRecursively()
        stateFile(appContext, id).delete()
    }

    fun clearLocalCacheFilesSync(context: Context, id: String) {
        val appContext = context.applicationContext
        cacheDir(appContext, id).deleteRecursively()
        stateFile(appContext, id).delete()
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    }

    private fun sanitizeFileName(name: String): String =
        name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._\\-\\u4e00-\\u9fa5]"), "_")
            .take(120)
            .ifBlank { "index.html" }

    private fun safeId(id: String): String =
        id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(128).ifBlank { "space" }

    private fun appContext(): Context = checkNotNull(initializedContext) { "SpaceRepository not initialized" }

    @Volatile
    private var initializedContext: Context? = null

    fun initialize(context: Context) {
        initializedContext = context.applicationContext
    }
}
