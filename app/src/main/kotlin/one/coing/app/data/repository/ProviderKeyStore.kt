package one.coing.app.data.repository

import android.content.Context
import androidx.annotation.VisibleForTesting
import one.coing.app.agent.auth.EncryptedProviderCredentialStorage
import one.coing.app.agent.auth.ProviderCredential
import one.coing.app.agent.auth.ProviderCredentialStorage

/**
 * 语音 / 视频供应商 API Key 的加密存储入口。
 *
 * 复用现有 [ProviderCredentialStorage]（与 OAuth 登录凭据同一 AndroidKeyStore
 * AES-GCM 文件存储路径），但用独立的 authMode 标记，避免与 OAuth 账号凭据混用。
 * 明文 Key 不写数据库、不写日志、不进入备份与角色卡导出。
 */
internal object ProviderKeyStore {
    private const val AUTH_MODE = "api_key"
    private const val CLIENT_ID = "coing-voice-provider"

    @Volatile
    private var storage: ProviderCredentialStorage? = null

    fun init(context: Context) {
        if (storage == null) {
            synchronized(this) {
                if (storage == null) {
                    storage = EncryptedProviderCredentialStorage(context.applicationContext)
                }
            }
        }
    }

    @VisibleForTesting
    internal fun useStorageForTests(value: ProviderCredentialStorage?) {
        storage = value
    }

    fun read(providerId: String): String {
        if (providerId.isBlank()) return ""
        return runCatching {
            storage?.read(providerId)?.takeIf { it.authMode == AUTH_MODE }?.accessToken.orEmpty()
        }.getOrDefault("")
    }

    fun write(providerId: String, apiKey: String) {
        require(providerId.isNotBlank()) { "providerId must not be blank" }
        val target = checkNotNull(storage) {
            "ProviderKeyStore.init(context) must be called before saving a provider key"
        }
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            target.delete(providerId)
        } else {
            target.write(
                providerId,
                ProviderCredential(
                    authMode = AUTH_MODE,
                    clientId = CLIENT_ID,
                    accessToken = trimmed,
                ),
            )
        }
    }

    fun delete(providerId: String) {
        if (providerId.isBlank()) return
        runCatching { storage?.delete(providerId) }
    }
}
