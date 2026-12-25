package one.coing.app.data.repository.backup

import android.content.Context
import one.coing.app.R
import one.coing.app.agent.roleplay.CharacterCardCodec
import one.coing.app.agent.roleplay.CharacterCardPng
import one.coing.app.agent.roleplay.RoleplayBinding
import one.coing.app.agent.roleplay.RoleplayMessageState
import one.coing.app.agent.voice.character.VoiceSampleStore
import one.coing.app.core.AppStrings
import one.coing.app.data.db.CharacterEntity
import one.coing.app.data.db.ConversationEntity
import one.coing.app.data.db.EtaDatabase
import one.coing.app.data.db.ProviderEntity
import one.coing.app.data.db.UserPersonaEntity
import one.coing.app.data.model.ProviderCategories
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Base64
import java.io.File
import java.io.IOException
import one.coing.app.data.repository.CharacterMemoryRepository
import one.coing.app.data.repository.CharacterRepository

@Serializable
internal data class CharacterBackupData(
    val characters: List<CharacterEntity> = emptyList(),
    val persona: UserPersonaEntity? = null,
    val assets: List<CharacterBackupAsset> = emptyList(),
    /** 同机恢复用的原始语音绑定线索：只记录供应商 ID 与样本文件名，不含样本内容或密钥。 */
    val voiceBindings: Map<String, CharacterBackupVoiceBinding> = emptyMap(),
)

@Serializable
internal data class CharacterBackupAsset(
    val characterId: String,
    val avatarBase64: String? = null,
    val memoryMd: String = "",
)

@Serializable
internal data class CharacterBackupVoiceBinding(
    val providerId: String = "",
    val sampleFileName: String = "",
)

/** 备份内只传文件内容，恢复时重新生成当前设备的私有路径。 */
internal object CharacterBackupTransfer {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun snapshot(context: Context, boundAvatars: Map<String, String?>): CharacterBackupData {
        CharacterRepository.initialize(context)
        val dao = EtaDatabase.get(context).characterDao()
        val characters = dao.characters()
        // 脱敏失败 fail-closed：跳过该卡，绝不把未脱敏原文写进备份。
        val sanitizedCharacters = characters.mapNotNull { entity ->
            runCatching {
                entity.copy(
                    cardJson = CharacterCardCodec.encodeJson(
                        CharacterCardCodec.sanitizedForExport(CharacterCardCodec.decodeJson(entity.cardJson)),
                    ),
                )
            }.getOrNull()
        }
        val ids = sanitizedCharacters.map { it.id }.toSet() + boundAvatars.keys
        val originalCharacters = characters.associateBy { it.id }
        val voiceBindings = sanitizedCharacters.mapNotNull { entity ->
            val original = originalCharacters[entity.id] ?: return@mapNotNull null
            val voice = runCatching {
                CharacterCardCodec.decodeJson(original.cardJson).characterVoice
            }.getOrNull() ?: return@mapNotNull null
            val sampleName = voice.samplePath.takeIf { it.isNotBlank() }?.let { File(it).name }.orEmpty()
            if (voice.providerId.isBlank() && sampleName.isBlank()) {
                null
            } else {
                entity.id to CharacterBackupVoiceBinding(
                    providerId = voice.providerId,
                    sampleFileName = sampleName,
                )
            }
        }.toMap()
        return CharacterBackupData(
            // 角色卡仍剥离本机样本路径 / 原文 / providerId（只保留类型与 voiceId）；
            // 原始 providerId 与样本文件名另存 voiceBindings 供同机恢复精确匹配。
            characters = sanitizedCharacters,
            persona = dao.persona(),
            assets = ids.map { id ->
                val avatar = sanitizedCharacters.firstOrNull { it.id == id }?.avatarPath
                    ?: boundAvatars[id]
                CharacterBackupAsset(
                    characterId = id,
                    avatarBase64 = CharacterRepository.avatarBytes(avatar)?.let { Base64.getEncoder().encodeToString(it) },
                    memoryMd = CharacterMemoryRepository.snapshot(context, id).content,
                )
            },
            voiceBindings = voiceBindings,
        )
    }

    fun avatarReference(row: ConversationEntity): Pair<String, String?>? =
        binding(row)?.let { it.characterId to it.avatarPath }

    /** 备份里的会话角色快照同步剥离本机语音样本路径，避免导出文件带出 samplePath。 */
    fun sanitizeConversation(row: ConversationEntity): ConversationEntity {
        if (row.roleplayJson.isBlank()) return row
        return runCatching {
            val binding = json.decodeFromString<RoleplayBinding>(row.roleplayJson)
            val sanitizedCard = CharacterCardCodec.sanitizedForExport(
                CharacterCardCodec.decodeJson(binding.cardSnapshotJson),
            )
            val sanitizedBinding = binding.copy(
                cardSnapshotJson = CharacterCardCodec.encodeJson(sanitizedCard),
            )
            row.copy(roleplayJson = json.encodeToString(sanitizedBinding))
        }.getOrElse {
            // 脱敏失败 fail-closed：宁可丢弃角色快照，也不让原文本机路径进备份。
            row.copy(roleplayJson = "")
        }
    }

    /** 备份恢复先把角色卡里的本机语音字段剥离，避免恶意备份带任意 samplePath/providerId。 */
    fun sanitizeCharacterForImport(entity: CharacterEntity): CharacterEntity =
        entity.copy(
            cardJson = CharacterCardCodec.encodeJson(
                CharacterCardCodec.sanitizedForExport(CharacterCardCodec.decodeJson(entity.cardJson)),
            ),
        )

    /**
     * 同机恢复尽量不断绑定：备份脱敏后只剩 providerType/voiceSource/voiceId，
     * 这里按协议匹配本机已恢复的语音供应商，并检查角色样本目录是否仍有文件。
     */
    fun resolveLocalBinding(
        context: Context,
        entity: CharacterEntity,
        providers: List<ProviderEntity>,
        originalProviderId: String = "",
        originalSampleFileName: String = "",
    ): CharacterEntity {
        val card = CharacterCardCodec.decodeJson(entity.cardJson)
        val config = card.characterVoice
        if (config.providerType.isBlank()) return entity
        val exact = originalProviderId.takeIf { it.isNotBlank() }?.let { id ->
            providers.firstOrNull { it.category == ProviderCategories.SPEECH && it.id == id }
        }
        val typeCandidates = providers.filter {
            it.category == ProviderCategories.SPEECH && it.type == config.providerType
        }
        // 先按备份记录的原始 providerId 精确匹配；找不到时只有该协议唯一候选才绑，多个候选宁可不绑。
        val matched = exact ?: typeCandidates.singleOrNull()
        val localSample = if (
            config.voiceSource == "upload_clone" || config.voiceSource == "sample_per_request"
        ) {
            VoiceSampleStore.existingSamplePath(context, entity.id, originalSampleFileName)
        } else {
            ""
        }
        val providerBound = matched != null
        val usable = providerBound && (
            config.voiceId.isNotBlank() ||
                (config.voiceSource != "existing" && localSample.isNotBlank())
            )
        val restored = config.copy(
            providerId = matched?.id.orEmpty(),
            samplePath = localSample,
            status = if (usable) "ready" else "unconfigured",
            error = "",
        )
        return entity.copy(cardJson = CharacterCardCodec.encodeJson(card.withCharacterVoice(restored)))
    }

    fun validate(data: CharacterBackupData, bindingIds: Set<String>) {
        val ids = data.characters.map { it.id }
        require(ids.size == ids.toSet().size && ids.all(::validId)) {
            AppStrings.get(R.string.character_backup_invalid_id, "备份中的角色 ID 重复或无效")
        }
        data.characters.forEach { character ->
            val card = CharacterCardCodec.decodeJson(character.cardJson)
            CharacterCardCodec.sanitizedForExport(card)
            require(card.name.length <= 512) {
                AppStrings.get(R.string.character_backup_name_too_long, "备份中的角色名称过长")
            }
        }
        data.voiceBindings.forEach { (characterId, binding) ->
            require(characterId in ids) {
                AppStrings.get(R.string.backup_err_invalid_records_or_characters, "备份中的记录或角色数据无效")
            }
            require(binding.providerId.length <= 128) {
                AppStrings.get(R.string.backup_err_invalid_records_or_characters, "备份中的记录或角色数据无效")
            }
            val sampleName = binding.sampleFileName
            require(
                sampleName.isEmpty() ||
                    (sampleName.length <= 128 && sampleName != "." && sampleName != ".." &&
                        sampleName.none { it == '/' || it == '\\' }),
            ) {
                AppStrings.get(R.string.backup_err_invalid_records_or_characters, "备份中的记录或角色数据无效")
            }
        }
        val assets = data.assets.map { it.characterId }
        require(assets.size == assets.toSet().size && assets.all { it in ids || it in bindingIds }) {
            AppStrings.get(R.string.character_backup_invalid_assets, "备份中的角色资源无效")
        }
        data.assets.forEach { asset ->
            require(asset.memoryMd.toByteArray(Charsets.UTF_8).size <= 1024 * 1024) {
                AppStrings.get(R.string.character_backup_memory_too_large, "角色记忆超过 1 MiB 限制")
            }
            asset.avatarBase64?.let {
                val bytes = Base64.getDecoder().decode(it)
                require(bytes.size <= CharacterRepository.MAX_FILE_BYTES && CharacterCardPng.isPng(bytes)) {
                    AppStrings.get(R.string.character_backup_invalid_avatar, "备份中的角色图片无效")
                }
                CharacterCardPng.validate(bytes)
            }
        }
        data.persona?.let {
            require(it.id == "main" && it.name.isNotBlank() && it.name.length <= 256) {
                AppStrings.get(R.string.character_backup_invalid_persona, "备份中的用户人设无效")
            }
            require(it.description.toByteArray(Charsets.UTF_8).size <= 1024 * 1024) {
                AppStrings.get(R.string.character_repo_persona_too_large, "用户设定超过 1 MiB 限制")
            }
        }
    }

    fun validateBindings(conversations: List<ConversationEntity>): List<RoleplayBinding> =
        conversations.mapNotNull { binding(it) }.onEach { binding ->
            require(validId(binding.characterId)) {
                AppStrings.get(R.string.character_backup_invalid_binding_id, "备份中的角色会话 ID 无效")
            }
            CharacterCardCodec.decodeJson(binding.cardSnapshotJson)
            require(binding.userName.length <= 256 && binding.userDescription.toByteArray(Charsets.UTF_8).size <= 1024 * 1024) {
                AppStrings.get(R.string.character_backup_binding_persona_too_large, "备份中的角色用户设定过大")
            }
        }

    fun validateRevisions(row: ConversationEntity, messageTypes: Map<String, String>) {
        if (row.revisionsJson.isBlank()) return
        val state = json.decodeFromString<RoleplayMessageState>(row.revisionsJson)
        state.links.forEach { (id, link) ->
            require(messageTypes[id] in setOf("user", "assistant") && link.transcriptMessageId.isNotBlank() && link.blockOrder >= 0) {
                AppStrings.get(R.string.character_backup_invalid_link, "备份中的正文关联缺少有效消息")
            }
        }
        state.revisions.forEach { (id, revision) ->
            require(id in state.links && revision.candidates.isNotEmpty() && revision.selected in revision.candidates.indices) {
                AppStrings.get(R.string.character_backup_invalid_revision, "备份中的正文候选或选中版本无效")
            }
        }
        state.pendingRewrites.forEach { (runId, target) ->
            require(runId.isNotBlank() && target in state.links && messageTypes[target] == "assistant") {
                AppStrings.get(R.string.character_backup_invalid_rewrite_target, "备份中的重新生成目标无效")
            }
        }
    }

    fun restoreAssets(context: Context, data: CharacterBackupData): Map<String, String> {
        CharacterRepository.initialize(context)
        val paths = mutableMapOf<String, String>()
        try {
            data.assets.forEach { asset ->
                asset.avatarBase64?.let { encoded ->
                    paths[asset.characterId] = CharacterRepository.writeAvatar(
                        asset.characterId, Base64.getDecoder().decode(encoded), uniqueName = true,
                    )
                }
            }
            return paths
        } catch (failure: Throwable) {
            discardAssets(paths, failure)
            throw failure
        }
    }

    fun discardAssets(paths: Map<String, String>, failure: Throwable) {
        paths.values.forEach { path ->
            val file = File(path)
            if (file.exists() && !file.delete()) failure.addSuppressed(IOException("Unable to remove staged character avatar"))
        }
    }

    fun restoreMemories(context: Context, data: CharacterBackupData) {
        data.assets.forEach { CharacterMemoryRepository.replaceAll(context, it.characterId, it.memoryMd) }
    }

    fun remapConversation(row: ConversationEntity, avatarPaths: Map<String, String>): ConversationEntity {
        val binding = binding(row) ?: return row
        return row.copy(roleplayJson = json.encodeToString(binding.copy(avatarPath = avatarPaths[binding.characterId])))
    }

    private fun binding(row: ConversationEntity): RoleplayBinding? = row.roleplayJson.takeIf(String::isNotBlank)?.let {
        json.decodeFromString<RoleplayBinding>(it)
    }

    private fun validId(id: String): Boolean = id.matches(Regex("[A-Za-z0-9_-]{1,128}"))
}
