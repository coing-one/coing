package one.coing.app.data.repository.backup

import android.content.Context
import androidx.room.withTransaction
import one.coing.app.R
import one.coing.app.core.AndroidAgentLogger
import one.coing.app.core.AppStrings
import one.coing.app.core.safeLogType
import one.coing.app.core.safeStackTrace
import one.coing.app.data.datastore.SettingsDataStore
import one.coing.app.data.db.ConversationContextCheckpointEntity
import one.coing.app.data.db.ConversationEntity
import one.coing.app.data.db.ConversationMessageEntity
import one.coing.app.data.db.ConversationStateEntity
import one.coing.app.data.db.EtaDatabase
import one.coing.app.data.db.PresetSeedStateEntity
import one.coing.app.data.db.ProjectEntity
import one.coing.app.data.db.ProviderEntity
import one.coing.app.data.db.ProviderModelEntity
import one.coing.app.data.db.ProviderWithModelsSeed
import one.coing.app.data.model.ProviderAuthModes
import one.coing.app.agent.media.MediaMessagePayload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import java.io.InputStream
import java.io.OutputStream
import one.coing.app.data.repository.AgentMemoryRepository
import one.coing.app.data.repository.CharacterMemoryRepository
import one.coing.app.ui.state.normalizedConversationLastReadAt
import one.coing.app.data.repository.CharacterRepository
import one.coing.app.data.repository.ProviderCredentialRepository
import one.coing.app.data.repository.ProviderRepository

/** coing 用户数据备份；旧备份没有角色字段时保留设备上的角色库。 */
@Serializable
internal data class EtaBackupDocument(
    val format: String = FORMAT,
    val schemaVersion: Int = SCHEMA_VERSION,
    val exportedAt: Long,
    val providers: List<EtaBackupProvider> = emptyList(),
    /** 语音 / 视频供应商登记（无密钥）；旧备份缺省为空。 */
    val categoryProviders: List<ProviderEntity> = emptyList(),
    /** 预设播种标记；旧备份缺省为空。恢复后已删除的预设不复活。 */
    val presetSeedKeys: List<String> = emptyList(),
    val catalogRevision: Int = 0,
    val selectedProviderId: String? = null,
    val selectedModelId: String? = null,
    val conversations: List<ConversationEntity> = emptyList(),
    val messages: List<ConversationMessageEntity> = emptyList(),
    val contextCheckpoints: List<ConversationContextCheckpointEntity> = emptyList(),
    val conversationState: ConversationStateEntity? = null,
    val memoryMd: String = "",
    val roleplay: CharacterBackupData? = null,
    val projects: List<ProjectEntity> = emptyList(),
) {
    companion object {
        const val FORMAT = "eta-backup"
        // 旧版会把未知原生 Provider 当作 OpenAI-compatible，必须通过备份版本阻止错误恢复。
        const val SCHEMA_VERSION = 4
    }
}

@Serializable
internal data class EtaBackupProvider(
    val provider: ProviderEntity,
    val models: List<ProviderModelEntity> = emptyList(),
)

internal data class EtaBackupSummary(
    val providerCount: Int,
    val modelCount: Int,
    val conversationCount: Int,
    val messageCount: Int,
    val memoryBytes: Int,
    val characterCount: Int = 0,
    val projectCount: Int = 0,
    val categoryProviderCount: Int = 0,
)

internal class EtaBackupException(message: String, cause: Throwable? = null) :
    IllegalArgumentException(message, cause)

internal object EtaBackupRepository {
    private const val EXPORT_PAGE_SIZE = 64

    suspend fun export(context: Context, output: OutputStream): EtaBackupSummary = withContext(Dispatchers.IO) {
        var phase = "prepare_export"
        try {
            val appContext = context.applicationContext
            CharacterRepository.initialize(appContext)
            val database = EtaDatabase.get(appContext)
            val settings = SettingsDataStore.settings()
            val catalogRevision = SettingsDataStore.officialModelCatalogRevision()
            EtaBackupJsonStreams.export(appContext, output, onPhase = { phase = it }) { writer ->
                database.withTransaction {
                    val dao = database.conversationDao()
                    val providers = database.providerDao().providers().map {
                        EtaBackupProvider(it.provider.withoutOAuthSecrets(), it.models)
                    }
                    val categoryProviders = database.providerDao().allCategoryProviders().map {
                        it.copy(apiKey = "")
                    }
                    val presetSeedKeys = database.providerDao().seededPresetKeys().sorted()
                    val memory = AgentMemoryRepository.snapshot().content
                    val projects = database.projectDao().projects()
                    writer.value("format", String.serializer(), EtaBackupDocument.FORMAT)
                    writer.value("schemaVersion", Int.serializer(), EtaBackupDocument.SCHEMA_VERSION)
                    writer.value("exportedAt", Long.serializer(), System.currentTimeMillis())
                    writer.value("providers", ListSerializer(EtaBackupProvider.serializer()), providers)
                    writer.value(
                        "categoryProviders",
                        ListSerializer(ProviderEntity.serializer()),
                        categoryProviders,
                    )
                    writer.value(
                        "presetSeedKeys",
                        ListSerializer(String.serializer()),
                        presetSeedKeys,
                    )
                    writer.value("catalogRevision", Int.serializer(), catalogRevision)
                    writer.value("selectedProviderId", String.serializer().nullable, settings.selectedProviderId)
                    writer.value("selectedModelId", String.serializer().nullable, settings.selectedModelId)
                    writer.value("conversationState", ConversationStateEntity.serializer().nullable, dao.state())
                    writer.value("memoryMd", String.serializer(), memory)
                    writer.value("projects", ListSerializer(ProjectEntity.serializer()), projects)
                    val boundAvatars = linkedMapOf<String, String?>()
                    var conversationCount = 0
                    var messageCount = 0
                    phase = "export_conversations"
                    writer.beginArray(EtaBackupJsonStreams.CONVERSATIONS)
                    exportRows({ dao.conversationEntityRowsPage(EXPORT_PAGE_SIZE, it) }) { raw ->
                        val row = CharacterBackupTransfer.sanitizeConversation(dao.restoreConversation(raw))
                        writer.record(ConversationEntity.serializer(), row)
                        CharacterBackupTransfer.avatarReference(row)?.let { (id, avatar) ->
                            if (id !in boundAvatars) boundAvatars[id] = avatar
                        }
                        conversationCount++
                    }
                    writer.endArray()
                    phase = "export_messages"
                    writer.beginArray(EtaBackupJsonStreams.MESSAGES)
                    exportRows({ dao.allMessageRowsPage(EXPORT_PAGE_SIZE, it) }) { raw ->
                        val row = dao.restoreMessage(raw)
                        // 语音条带本机文件路径，备份不导该条（恢复后不出现坏条）。
                        if (!isAudioMessage(row.content)) {
                            writer.record(ConversationMessageEntity.serializer(), row)
                            messageCount++
                        }
                    }
                    writer.endArray()
                    phase = "export_checkpoints"
                    writer.beginArray(EtaBackupJsonStreams.CHECKPOINTS)
                    exportRows({ dao.contextCheckpointRowsPage(EXPORT_PAGE_SIZE, it) }) { raw ->
                        writer.record(ConversationContextCheckpointEntity.serializer(), dao.restoreCheckpoint(raw))
                    }
                    writer.endArray()
                    phase = "export_roleplay"
                    val roleplay = CharacterBackupTransfer.snapshot(appContext, boundAvatars)
                    writer.value("roleplay", CharacterBackupData.serializer().nullable, roleplay)
                    EtaBackupSummary(providers.size, providers.sumOf { it.models.size }, conversationCount,
                        messageCount, memory.toByteArray(Charsets.UTF_8).size, roleplay.characters.size,
                        projects.size, categoryProviders.size)
                }
            }
        } catch (failure: Throwable) {
            logFailure("export", phase, failure)
            throw failure
        }
    }

    suspend fun import(
        context: Context,
        input: InputStream,
        onCommitted: () -> Unit = {},
        forgetCredentials: (String) -> Unit = ProviderCredentialRepository::forget,
    ): EtaBackupSummary = withContext(Dispatchers.IO) {
        var phase = "stage_import"
        try {
            val appContext = context.applicationContext
            EtaBackupJsonStreams.stage(appContext, input) { phase = it }.use { staged ->
                phase = "validate_import"
                val summary = EtaBackupValidation.validate(staged)
                val document = staged.header
                val database = EtaDatabase.get(appContext)
                val previousMemory = AgentMemoryRepository.snapshot().content
                val previousRoleMemories = document.roleplay?.assets.orEmpty().associate {
                    it.characterId to CharacterMemoryRepository.snapshot(appContext, it.characterId).content
                }
                phase = "restore_assets"
                val avatarPaths = document.roleplay?.let { CharacterBackupTransfer.restoreAssets(appContext, it) }.orEmpty()
                val cancellation = currentCoroutineContext()
                val oauthProviders = document.providers.map { it.provider }
                    .filter { ProviderAuthModes.isOAuth(it.authMode) }
                val credentialIds = document.providers.mapTo(linkedSetOf()) { it.provider.id }
                document.categoryProviders.mapTo(credentialIds) { it.id }
                val restoredCategoryProviders = document.categoryProviders.map {
                    it.copy(apiKey = "", authMode = ProviderAuthModes.API_KEY)
                }
                // 显式检查原任务取消，使 Room 提交到凭据清理之间不留下被取消打断的空隙。
                withContext(NonCancellable) {
                    var memoryWriteStarted = false
                    try {
                        database.withTransaction {
                            cancellation.ensureActive()
                            phase = "restore_providers"
                            credentialIds += database.providerDao().providers().map { it.provider.id }
                            database.providerDao().replaceAll(document.providers.map {
                                ProviderWithModelsSeed(it.provider.awaitingCredentialCleanup(), it.models)
                            })
                            if (restoredCategoryProviders.isNotEmpty()) {
                                credentialIds += database.providerDao().allCategoryProviders().map { it.id }
                                database.providerDao().replaceCategoryProviders(restoredCategoryProviders)
                            }
                            document.presetSeedKeys.forEach { key ->
                                database.providerDao().insertPresetSeedState(
                                    PresetSeedStateEntity(key, System.currentTimeMillis()),
                                )
                            }
                            val dao = database.conversationDao()
                            val projectDao = database.projectDao()
                            phase = "clear_conversations"
                            dao.deleteMessages()
                            dao.deleteContextCheckpoints()
                            dao.deleteConversations()
                            dao.deleteState()
                            projectDao.deleteAll()
                            if (document.projects.isNotEmpty()) {
                                phase = "restore_projects"
                                projectDao.insertAll(document.projects)
                            }
                            val validProjectIds = document.projects.mapTo(mutableSetOf()) { it.id }
                            phase = "restore_conversations"
                            staged.conversations { row ->
                                cancellation.ensureActive()
                                val normalized = if (row.projectId != null && row.projectId !in validProjectIds) {
                                    row.copy(projectId = null)
                                } else {
                                    row
                                }
                                val lastReadNormalized = normalized.copy(
                                    lastReadAt = normalizedConversationLastReadAt(normalized.lastReadAt, normalized.updatedAt),
                                )
                                val sanitizedRow = CharacterBackupTransfer.sanitizeConversation(lastReadNormalized)
                                dao.insertConversations(
                                    listOf(CharacterBackupTransfer.remapConversation(sanitizedRow, avatarPaths)),
                                )
                            }
                            phase = "restore_messages"
                            staged.messages {
                                cancellation.ensureActive()
                                if (!isAudioMessage(it.content)) {
                                    dao.insertMessages(listOf(it))
                                }
                            }
                            phase = "restore_checkpoints"
                            staged.checkpoints {
                                cancellation.ensureActive()
                                dao.insertContextCheckpoints(listOf(it))
                            }
                            document.conversationState?.let { dao.insertState(it) }
                            phase = "restore_roleplay"
                            document.roleplay?.let { roleplay ->
                                val bindingProviders = if (restoredCategoryProviders.isNotEmpty()) {
                                    restoredCategoryProviders
                                } else {
                                    database.providerDao().allCategoryProviders()
                                }
                                database.characterDao().replaceAll(
                                    roleplay.characters.map { character ->
                                        val sanitized = CharacterBackupTransfer.sanitizeCharacterForImport(character)
                                        val voiceBinding = roleplay.voiceBindings[character.id]
                                        CharacterBackupTransfer.resolveLocalBinding(
                                            context = appContext,
                                            entity = sanitized,
                                            providers = bindingProviders,
                                            originalProviderId = voiceBinding?.providerId.orEmpty(),
                                            originalSampleFileName = voiceBinding?.sampleFileName.orEmpty(),
                                        ).copy(avatarPath = avatarPaths[character.id])
                                    },
                                    roleplay.persona,
                                )
                            }
                            phase = "restore_memory"
                            cancellation.ensureActive()
                            memoryWriteStarted = true
                            AgentMemoryRepository.replaceAll(document.memoryMd)
                            document.roleplay?.let { CharacterBackupTransfer.restoreMemories(appContext, it) }
                            cancellation.ensureActive()
                        }
                    } catch (failure: Throwable) {
                        if (memoryWriteStarted) {
                            try { AgentMemoryRepository.replaceAll(previousMemory) } catch (restoreFailure: Throwable) {
                                failure.addSuppressed(restoreFailure)
                            }
                            previousRoleMemories.forEach { (id, content) ->
                                try { CharacterMemoryRepository.replaceAll(appContext, id, content) } catch (restoreFailure: Throwable) {
                                    failure.addSuppressed(restoreFailure)
                                }
                            }
                        }
                        CharacterBackupTransfer.discardAssets(avatarPaths, failure)
                        throw failure
                    }
                    onCommitted()
                    try {
                        phase = "clear_provider_credentials"
                        credentialIds.forEach(forgetCredentials)
                        phase = "activate_provider_connections"
                        database.withTransaction {
                            oauthProviders.forEach { provider ->
                                check(database.providerDao().activateRestoredOAuthProvider(
                                    provider.id, provider.authMode, provider.isEnabled,
                                ) == 1)
                            }
                        }
                    } catch (failure: Exception) {
                        throw IllegalStateException(
                            AppStrings.get(
                                R.string.backup_err_import_oauth_cleanup_incomplete,
                                "数据已导入，但订阅登录清理未完成。订阅连接保持停用，请重新选择登录方式并登录。",
                            ),
                            failure,
                        )
                    }
                    try {
                        phase = "restore_settings"
                        SettingsDataStore.setSelection(document.selectedProviderId, document.selectedModelId)
                        SettingsDataStore.setOfficialModelCatalogRevision(document.catalogRevision)
                        ProviderRepository.ensureBuiltInsMerged()
                        ProviderRepository.repairSelection()
                    } catch (failure: Exception) {
                        throw IllegalStateException(
                            AppStrings.get(
                                R.string.backup_err_import_default_model_incomplete,
                                "数据已导入，但默认模型设置未完全恢复，请重新选择服务商和模型。",
                            ),
                            failure,
                        )
                    }
                }
                summary
            }
        } catch (failure: Throwable) {
            logFailure("import", phase, failure)
            throw failure
        }
    }

    suspend fun inspect(context: Context, input: InputStream): EtaBackupSummary = withContext(Dispatchers.IO) {
        EtaBackupJsonStreams.stage(context.applicationContext, input).use { EtaBackupValidation.validate(it) }
    }

    private suspend fun <T> exportRows(load: suspend (Int) -> List<T>, write: suspend (T) -> Unit) {
        var offset = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val page = load(offset)
            for (row in page) {
                currentCoroutineContext().ensureActive()
                write(row)
            }
            if (page.size < EXPORT_PAGE_SIZE) return
            offset += page.size
        }
    }

    private fun ProviderEntity.withoutOAuthSecrets(): ProviderEntity =
        if (authMode == ProviderAuthModes.API_KEY) this else copy(apiKey = "")

    private fun isAudioMessage(content: String): Boolean =
        MediaMessagePayload.decode(content)?.kind == MediaMessagePayload.KIND_AUDIO

    private fun ProviderEntity.awaitingCredentialCleanup(): ProviderEntity =
        if (ProviderAuthModes.isOAuth(authMode)) {
            // 即使提交后进程中断，导入的相同 ID 也不能接上设备中尚未清除的旧授权。
            copy(authMode = ProviderAuthModes.API_KEY, apiKey = "", isEnabled = false)
        } else withoutOAuthSecrets()

    private fun logFailure(operation: String, phase: String, failure: Throwable) {
        if (failure is CancellationException) return
        AndroidAgentLogger.error("Agent backup failed: operation=$operation phase=$phase " +
            "type=${failure.safeLogType()}\n${failure.safeStackTrace()}")
    }
}
