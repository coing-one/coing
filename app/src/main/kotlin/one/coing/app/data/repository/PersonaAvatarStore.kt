package one.coing.app.data.repository

import android.content.Context
import android.net.Uri
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 「我的人设」自定义头像的本机存储：图片复制进 App 私有目录
 * filesDir/persona_avatar/，重启后还在；不进角色卡与绑定快照的权威值，
 * 聊天页每次按当前文件实时解析，旧会话也能显示当前人设头像。
 * 文件被删或损坏时返回 null，调用方回退名字字标，不崩。
 * 每次设置用新文件名，避免图片解码缓存命中旧图；[version] 供 UI 订阅刷新。
 */
internal object PersonaAvatarStore {
    private const val ROOT_DIR = "persona_avatar"

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    private fun directory(context: Context): File = File(context.filesDir, ROOT_DIR)

    /** 当前头像绝对路径；没设过或文件失效时返回 null。 */
    fun pathIfExists(context: Context): String? {
        val file = directory(context).listFiles()
            ?.filter { it.isFile && it.length() > 0L }
            ?.maxByOrNull { it.lastModified() }
            ?: return null
        return file.absolutePath
    }

    /** 把系统图片选择器选中的图复制进私有目录；失败返回 false，旧头像保留。 */
    fun copyFromUri(context: Context, uri: Uri): Boolean {
        val dir = directory(context)
        if (!dir.isDirectory && !dir.mkdirs()) return false
        val target = File(dir, "avatar-${System.currentTimeMillis()}.img")
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return false
            target.length() > 0L
        }.getOrDefault(false)
        if (!copied) {
            target.delete()
            return false
        }
        dir.listFiles()?.forEach { if (it != target) it.delete() }
        _version.value += 1
        return true
    }

    /** 保存裁剪页生成的正方形头像图片；失败返回 false，旧头像保留。 */
    fun saveBytes(context: Context, bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        val dir = directory(context)
        if (!dir.isDirectory && !dir.mkdirs()) return false
        val target = File(dir, "avatar-${System.currentTimeMillis()}.img")
        val saved = runCatching {
            target.outputStream().use { it.write(bytes) }
            target.length() > 0L
        }.getOrDefault(false)
        if (!saved) {
            target.delete()
            return false
        }
        dir.listFiles()?.forEach { if (it != target) it.delete() }
        _version.value += 1
        return true
    }

    /** 清除自定义头像，恢复名字字标。 */
    fun clear(context: Context) {
        directory(context).listFiles()?.forEach { it.delete() }
        _version.value += 1
    }
}
