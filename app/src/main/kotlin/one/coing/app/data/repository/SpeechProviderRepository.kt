package one.coing.app.data.repository

import android.content.Context
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.CancellationException
import one.coing.app.data.db.EtaDatabase
import one.coing.app.data.db.PresetSeedStateEntity
import one.coing.app.data.db.ProviderEntity
import one.coing.app.data.model.ProviderAuthModes
import one.coing.app.data.model.ProviderCategories
import one.coing.app.data.model.SpeechProviderSetting
import one.coing.app.data.model.SpeechProtocol
import one.coing.app.data.model.SpeechSettings
import one.coing.app.data.model.TtsProvider
import one.coing.app.data.model.VideoProviderSetting
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import one.coing.app.core.AndroidAgentLogger
import one.coing.app.agent.voice.character.CharacterVoiceProtocol

/**
 * 语音 / 视频供应商仓库：复用 model_providers 表（category 区分），
 * 密钥走 [ProviderKeyStore]（ProviderCredentialStorage 加密路径），
 * 预设播种以 preset_seed_state 为幂等/防复活依据。
 */
internal object SpeechProviderRepository {
    private const val SEED_PREFIX = "speech-preset:"
    private const val LEGACY_SEED_KEY = "legacy-speech-settings"

    const val FISH_ID = "builtin-speech-fish"
    const val MIMO_ID = "builtin-speech-mimo"
    const val BAILIAN_ID = "builtin-speech-bailian"
    const val LEGACY_MIGRATED_ID = "speech-legacy-migrated"

    private val mutationMutex = Mutex()

    @Volatile
    private lateinit var applicationContext: Context

    fun init(context: Context) {
        applicationContext = context.applicationContext
        ProviderKeyStore.init(context)
    }

    val PRESETS: List<SpeechProviderSetting> = listOf(
        SpeechProviderSetting(
            id = FISH_ID,
            name = "Fish Audio",
            protocol = SpeechProtocol.FISH,
            baseUrl = SpeechProviderSetting.FISH_DEFAULT_BASE_URL,
            model = SpeechProviderSetting.FISH_DEFAULT_MODEL,
            isEnabled = false,
            isBuiltIn = true,
            isSeeded = true,
            sortOrder = 0,
        ),
        SpeechProviderSetting(
            id = MIMO_ID,
            name = "小米 MiMo",
            protocol = SpeechProtocol.MIMO,
            baseUrl = SpeechProviderSetting.MIMO_DEFAULT_BASE_URL,
            model = SpeechProviderSetting.MIMO_DEFAULT_MODEL,
            isEnabled = false,
            isBuiltIn = true,
            isSeeded = true,
            sortOrder = 1,
        ),
        SpeechProviderSetting(
            id = BAILIAN_ID,
            name = "阿里百炼 Qwen",
            protocol = SpeechProtocol.BAILIAN,
            baseUrl = SpeechProviderSetting.BAILIAN_DEFAULT_BASE_URL,
            model = SpeechProviderSetting.BAILIAN_DEFAULT_MODEL,
            isEnabled = false,
            isBuiltIn = true,
            isSeeded = true,
            sortOrder = 2,
        ),
    )

    fun providersFlow(): Flow<List<SpeechProviderSetting>> =
        dao().categoryProvidersFlow(ProviderCategories.SPEECH).map { rows ->
            rows.map { it.toSpeechDomain() }
        }

    suspend fun providers(): List<SpeechProviderSetting> =
        dao().categoryProviders(ProviderCategories.SPEECH).map { it.toSpeechDomain() }

    suspend fun providerById(id: String): SpeechProviderSetting? =
        dao().categoryProviderById(id, ProviderCategories.SPEECH)?.toSpeechDomain()

    /** 预设播种：已播种过的 ID（含用户后来删除的）不再插入。 */
    suspend fun ensurePresets() = mutationMutex.withLock {
        val seeded = dao().seededPresetKeys().toSet()
        PRESETS.forEach { preset ->
            val seedKey = SEED_PREFIX + preset.id
            if (seedKey in seeded) return@forEach
            if (dao().categoryProviderById(preset.id, ProviderCategories.SPEECH) == null) {
                dao().upsertCategoryProvider(preset.toEntity())
            }
            dao().insertPresetSeedState(PresetSeedStateEntity(seedKey, System.currentTimeMillis()))
        }
    }

    suspend fun addCustom(provider: SpeechProviderSetting, apiKey: String): SpeechProviderSetting =
        mutationMutex.withLock {
            val existing = providers()
            val nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
            val created = provider.copy(
                id = provider.id.ifBlank { "speech-${UUID.randomUUID()}" },
                isBuiltIn = false,
                isSeeded = false,
                sortOrder = nextOrder,
                createdAt = System.currentTimeMillis(),
            )
            if (apiKey.isNotBlank()) ProviderKeyStore.write(created.id, apiKey)
            try {
                dao().upsertCategoryProvider(created.toEntity())
            } catch (failure: Throwable) {
                if (apiKey.isNotBlank()) ProviderKeyStore.delete(created.id)
                throw failure
            }
            created.copy(hasApiKey = apiKey.isNotBlank())
        }

    suspend fun update(provider: SpeechProviderSetting, apiKey: String? = null) = mutationMutex.withLock {
        val existing = requireNotNull(dao().categoryProviderById(provider.id, ProviderCategories.SPEECH)) {
            "语音供应商不存在"
        }
        val updated = provider.copy(
            isBuiltIn = existing.isBuiltIn,
            isSeeded = existing.isSeeded,
            createdAt = existing.createdAt,
            sortOrder = existing.sortOrder,
        )
        dao().upsertCategoryProvider(updated.toEntity())
        if (apiKey != null) ProviderKeyStore.write(updated.id, apiKey)
    }

    suspend fun setEnabled(id: String, enabled: Boolean) = mutationMutex.withLock {
        dao().updateCategoryProviderEnabled(id, ProviderCategories.SPEECH, enabled)
    }

    suspend fun delete(id: String): Boolean = mutationMutex.withLock {
        val removed = dao().deleteCategoryProvider(id, ProviderCategories.SPEECH) > 0
        if (removed) ProviderKeyStore.delete(id)
        removed
    }

    fun apiKey(id: String): String = ProviderKeyStore.read(id)

    suspend fun saveApiKey(id: String, key: String) = mutationMutex.withLock {
        ProviderKeyStore.write(id, key)
    }

    /**
     * 旧 SpeechSettings 配置映射：把旧的 MiMo / 千问 / OpenAI 兼容播报配置映射成
     * 自定义语音供应商（只执行一次，旧设置本身不删除，仍可从语音设置页访问）。
     * Gemini / MiniMax / 豆包 / DeepSeek 协议不在这四个新协议内，旧配置保留在
     * SpeechSettings 中不丢，不强行映射成错误协议。
     */
    suspend fun migrateLegacySpeechSettings(context: Context) = mutationMutex.withLock {
        val seeded = dao().seededPresetKeys().toSet()
        if (LEGACY_SEED_KEY in seeded) return@withLock
        val settings = try {
            SpeechSettingsRepository.settings()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AndroidAgentLogger.warn("legacy_speech_settings_read_failed type=${failure.javaClass.simpleName}")
            return@withLock
        }
        if (settings.tts == TtsProvider.NONE) {
            markLegacySpeechMigrated()
            return@withLock
        }
        val mapping = when (settings.tts) {
            TtsProvider.MIMO -> LegacyMapping(
                protocol = SpeechProtocol.MIMO,
                baseUrl = settings.mimoTts.baseUrl,
                model = settings.mimoTts.model.ifBlank { SpeechProviderSetting.MIMO_DEFAULT_MODEL },
                voice = settings.mimoTts.voice,
                keyField = LegacyKeyField.MIMO_TTS,
            )
            TtsProvider.QWEN -> LegacyMapping(
                protocol = SpeechProtocol.BAILIAN,
                baseUrl = CharacterVoiceProtocol.bailianBaseUrl(settings.qwenTts.endpoint()),
                model = settings.qwenTts.model.ifBlank { SpeechProviderSetting.BAILIAN_DEFAULT_MODEL },
                voice = settings.qwenVoice,
                keyField = LegacyKeyField.QWEN_TTS,
            )
            TtsProvider.OPENAI_COMPATIBLE -> LegacyMapping(
                protocol = SpeechProtocol.OPENAI_COMPATIBLE,
                baseUrl = settings.openaiTts.baseUrl,
                model = settings.openaiTts.model.ifBlank { SpeechProviderSetting.OPENAI_DEFAULT_MODEL },
                voice = settings.openaiTts.voice,
                keyField = LegacyKeyField.OPENAI_TTS,
            )
            // 协议不在四选一映射范围内：已确认无可映射配置，写标记避免每次启动重复检查。
            else -> null
        }
        if (mapping == null) {
            markLegacySpeechMigrated()
            return@withLock
        }
        val credentials = try {
            SpeechSettingsRepository.credentials(context)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            // 读取失败保持可重试，不写一次性标记。
            AndroidAgentLogger.warn("legacy_speech_credentials_read_failed type=${failure.javaClass.simpleName}")
            return@withLock
        }
        val key = when (mapping.keyField) {
            LegacyKeyField.MIMO_TTS -> credentials.mimoTts
            LegacyKeyField.QWEN_TTS -> credentials.qwenTts
            LegacyKeyField.OPENAI_TTS -> credentials.openaiTts
        }
        val migrated = SpeechProviderSetting(
            id = LEGACY_MIGRATED_ID,
            name = "旧语音设置（已迁移）",
            protocol = mapping.protocol,
            baseUrl = mapping.baseUrl,
            model = mapping.model,
            voice = mapping.voice,
            isEnabled = key.isNotBlank(),
            isBuiltIn = false,
            isSeeded = true,
            sortOrder = 99,
            createdAt = System.currentTimeMillis(),
            hasApiKey = key.isNotBlank(),
        )
        try {
            if (dao().categoryProviderById(LEGACY_MIGRATED_ID, ProviderCategories.SPEECH) == null) {
                dao().upsertCategoryProvider(migrated.toEntity())
            }
            if (key.isNotBlank()) ProviderKeyStore.write(LEGACY_MIGRATED_ID, key)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AndroidAgentLogger.warn("legacy_speech_settings_migrate_failed type=${failure.javaClass.simpleName}")
            return@withLock
        }
        markLegacySpeechMigrated()
    }

    private suspend fun markLegacySpeechMigrated() {
        dao().insertPresetSeedState(PresetSeedStateEntity(LEGACY_SEED_KEY, System.currentTimeMillis()))
    }

    private enum class LegacyKeyField { MIMO_TTS, QWEN_TTS, OPENAI_TTS }

    private data class LegacyMapping(
        val protocol: SpeechProtocol,
        val baseUrl: String,
        val model: String,
        val voice: String,
        val keyField: LegacyKeyField,
    )

    // ── 视频供应商（只登记，生成后续版本接入） ─────────────────────────────

    fun videoProvidersFlow(): Flow<List<VideoProviderSetting>> =
        dao().categoryProvidersFlow(ProviderCategories.VIDEO).map { rows ->
            rows.map { it.toVideoDomain() }
        }

    suspend fun videoProviders(): List<VideoProviderSetting> =
        dao().categoryProviders(ProviderCategories.VIDEO).map { it.toVideoDomain() }

    suspend fun videoProviderById(id: String): VideoProviderSetting? =
        dao().categoryProviderById(id, ProviderCategories.VIDEO)?.toVideoDomain()

    suspend fun addVideoProvider(provider: VideoProviderSetting, apiKey: String): VideoProviderSetting =
        mutationMutex.withLock {
            val nextOrder = (videoProviders().maxOfOrNull { it.sortOrder } ?: -1) + 1
            val created = provider.copy(
                id = provider.id.ifBlank { "video-${UUID.randomUUID()}" },
                isBuiltIn = false,
                isSeeded = false,
                sortOrder = nextOrder,
                createdAt = System.currentTimeMillis(),
            )
            if (apiKey.isNotBlank()) ProviderKeyStore.write(created.id, apiKey)
            try {
                dao().upsertCategoryProvider(created.toEntity())
            } catch (failure: Throwable) {
                if (apiKey.isNotBlank()) ProviderKeyStore.delete(created.id)
                throw failure
            }
            created.copy(hasApiKey = apiKey.isNotBlank())
        }

    suspend fun updateVideoProvider(provider: VideoProviderSetting, apiKey: String? = null) =
        mutationMutex.withLock {
            val existing = requireNotNull(dao().categoryProviderById(provider.id, ProviderCategories.VIDEO)) {
                "视频供应商不存在"
            }
            val updated = provider.copy(
                isBuiltIn = existing.isBuiltIn,
                isSeeded = existing.isSeeded,
                createdAt = existing.createdAt,
                sortOrder = existing.sortOrder,
            )
            dao().upsertCategoryProvider(updated.toEntity())
            if (apiKey != null) ProviderKeyStore.write(updated.id, apiKey)
        }

    suspend fun deleteVideoProvider(id: String): Boolean = mutationMutex.withLock {
        val removed = dao().deleteCategoryProvider(id, ProviderCategories.VIDEO) > 0
        if (removed) ProviderKeyStore.delete(id)
        removed
    }

    @VisibleForTesting
    internal fun resetForTests(context: Context) {
        applicationContext = context.applicationContext
    }

    private fun dao() = EtaDatabase.get(applicationContext).providerDao()

    private fun SpeechProviderSetting.toEntity(): ProviderEntity = ProviderEntity(
        id = id,
        type = protocol.wireValue,
        name = name,
        baseUrl = baseUrl,
        apiKey = "",
        isEnabled = isEnabled,
        isBuiltIn = isBuiltIn,
        sortOrder = sortOrder,
        systemPrompt = null,
        customHeadersJson = "[]",
        customBodyJson = "[]",
        createdAt = createdAt,
        endpointMode = "",
        hostedWebSearchEnabled = false,
        anthropicVersion = "",
        authMode = ProviderAuthModes.API_KEY,
        vertexProject = "",
        vertexLocation = "",
        category = ProviderCategories.SPEECH,
        defaultModel = model,
        defaultVoice = voice,
        isSeeded = isSeeded,
    )

    private fun ProviderEntity.toSpeechDomain(): SpeechProviderSetting = SpeechProviderSetting(
        id = id,
        name = name,
        protocol = SpeechProtocol.fromWireValue(type),
        baseUrl = baseUrl,
        model = defaultModel,
        voice = defaultVoice,
        isEnabled = isEnabled,
        isBuiltIn = isBuiltIn,
        isSeeded = isSeeded,
        sortOrder = sortOrder,
        createdAt = createdAt,
        hasApiKey = ProviderKeyStore.read(id).isNotBlank(),
    )

    private fun VideoProviderSetting.toEntity(): ProviderEntity = ProviderEntity(
        id = id,
        type = "video_custom",
        name = name,
        baseUrl = baseUrl,
        apiKey = "",
        isEnabled = isEnabled,
        isBuiltIn = isBuiltIn,
        sortOrder = sortOrder,
        systemPrompt = null,
        customHeadersJson = "[]",
        customBodyJson = "[]",
        createdAt = createdAt,
        endpointMode = "",
        hostedWebSearchEnabled = false,
        anthropicVersion = "",
        authMode = ProviderAuthModes.API_KEY,
        vertexProject = "",
        vertexLocation = "",
        category = ProviderCategories.VIDEO,
        defaultModel = model,
        defaultVoice = "",
        isSeeded = isSeeded,
    )

    private fun ProviderEntity.toVideoDomain(): VideoProviderSetting = VideoProviderSetting(
        id = id,
        name = name,
        baseUrl = baseUrl,
        model = defaultModel,
        isEnabled = isEnabled,
        isBuiltIn = isBuiltIn,
        isSeeded = isSeeded,
        sortOrder = sortOrder,
        createdAt = createdAt,
        hasApiKey = ProviderKeyStore.read(id).isNotBlank(),
    )
}
