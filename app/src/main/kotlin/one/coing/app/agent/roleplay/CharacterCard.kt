package one.coing.app.agent.roleplay

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

@Serializable
internal data class RoleplayBinding(
    val characterId: String,
    val cardSnapshotJson: String,
    val characterName: String,
    val avatarPath: String? = null,
    val userName: String = "用户",
    val userDescription: String = "",
    /** 我的人设自定义头像本机路径；旧绑定无此字段，默认 null 向后兼容。 */
    val userAvatarPath: String? = null,
)

@Serializable
internal data class UserPersona(val name: String = "用户", val description: String = "")

internal enum class CharacterCardFormat { PNG, JSON }

internal data class CharacterProfile(
    val id: String,
    val card: CharacterCard,
    val avatarPath: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

internal data class CharacterDepthPrompt(val prompt: String, val depth: Int, val role: String)

/**
 * 角色语音绑定，存在角色卡 extensions.coing_character_voice。
 * 仅本机字段（providerId / samplePath / transcript / status / error）导出时剥离，
 * 导出只保留 enabled、providerType、voiceSource、voiceId；密钥从不写入角色卡。
 */
internal data class CharacterVoiceConfig(
    val enabled: Boolean = false,
    val providerId: String = "",
    /** 供应商协议类型（fish/mimo/bailian/openai_compatible），跨机导入时据此匹配。 */
    val providerType: String = "",
    val voiceSource: String = "existing",
    val voiceId: String = "",
    /** 本机样本文件路径，仅本机使用，导出剥离。 */
    val samplePath: String = "",
    val transcript: String = "",
    /** unconfigured / cloning / ready / failed */
    val status: String = "unconfigured",
    val error: String = "",
) {
    val isUsable: Boolean
        get() = enabled && providerType.isNotBlank() &&
            (voiceId.isNotBlank() || samplePath.isNotBlank())
}

/** 原始树保留未实现的字段，界面编辑仅覆盖所属字段。 */
internal data class CharacterCard(val raw: JsonObject) {
    val data: JsonObject get() = raw["data"] as? JsonObject ?: raw
    val name get() = data.text("name")
    val description get() = data.text("description")
    val personality get() = data.text("personality")
    val scenario get() = data.text("scenario")
    val firstMessage get() = data.text("first_mes")
    val alternateGreetings get() = data.strings("alternate_greetings")
    val exampleMessages get() = data.text("mes_example")
    val systemPrompt get() = data.text("system_prompt")
    val postHistoryInstructions get() = data.text("post_history_instructions")
    val creatorNotes get() = data.text("creator_notes").ifEmpty { data.text("creatorcomment") }
    val tags get() = data.strings("tags")
    val creator get() = data.text("creator")
    val version get() = data.text("character_version")
    val nickname get() = data.text("nickname").ifBlank { name }
    val characterBook get() = data["character_book"] as? JsonObject
    val extensions get() = data["extensions"] as? JsonObject ?: JsonObject(emptyMap())
    /** 收藏与原版一致记在 extensions.fav；旧卡可能只有顶层 fav，读取时一并兼容。 */
    val favorite: Boolean
        get() = (extensions["fav"] as? JsonPrimitive)?.booleanOrNull
            ?: (raw["fav"] as? JsonPrimitive)?.booleanOrNull
            ?: false

    /**
     * 微信界面模式开关，按角色独立、默认关，记在 extensions.coing_wechat_ui，
     * 随角色卡导出带走；背景图是本机文件、不进角色卡，导出后自动回退默认背景。
     */
    val wechatUiEnabled: Boolean
        get() = (extensions[WECHAT_UI_EXTENSION_KEY] as? JsonPrimitive)?.booleanOrNull ?: false

    val characterVoice: CharacterVoiceConfig
        get() {
            val obj = extensions[CHARACTER_VOICE_EXTENSION_KEY] as? JsonObject
                ?: return CharacterVoiceConfig()
            return CharacterVoiceConfig(
                enabled = (obj["enabled"] as? JsonPrimitive)?.booleanOrNull ?: false,
                providerId = obj.text("providerId"),
                providerType = obj.text("providerType"),
                voiceSource = obj.text("voiceSource").ifBlank { "existing" },
                voiceId = obj.text("voiceId"),
                samplePath = obj.text("samplePath"),
                transcript = obj.text("transcript"),
                status = obj.text("status").ifBlank { "unconfigured" },
                error = obj.text("error"),
            )
        }

    fun withCharacterVoice(config: CharacterVoiceConfig): CharacterCard {
        val voice = JsonObject(
            mapOf(
                "enabled" to JsonPrimitive(config.enabled),
                "providerId" to JsonPrimitive(config.providerId),
                "providerType" to JsonPrimitive(config.providerType),
                "voiceSource" to JsonPrimitive(config.voiceSource),
                "voiceId" to JsonPrimitive(config.voiceId),
                "samplePath" to JsonPrimitive(config.samplePath),
                "transcript" to JsonPrimitive(config.transcript),
                "status" to JsonPrimitive(config.status),
                "error" to JsonPrimitive(config.error),
            ),
        )
        val updatedExtensions = JsonObject(
            extensions.toMutableMap().apply { put(CHARACTER_VOICE_EXTENSION_KEY, voice) },
        )
        val updatedData = JsonObject(data.toMutableMap().apply { put("extensions", updatedExtensions) })
        return CharacterCard(JsonObject(raw.toMutableMap().apply {
            if (raw["data"] is JsonObject) put("data", updatedData) else put("extensions", updatedExtensions)
        }))
    }

    fun withWeChatUi(enabled: Boolean): CharacterCard {
        val updatedExtensions = JsonObject(
            extensions.toMutableMap().apply { put(WECHAT_UI_EXTENSION_KEY, JsonPrimitive(enabled)) },
        )
        val updatedData = JsonObject(data.toMutableMap().apply { put("extensions", updatedExtensions) })
        return CharacterCard(JsonObject(raw.toMutableMap().apply {
            if (raw["data"] is JsonObject) put("data", updatedData) else put("extensions", updatedExtensions)
        }))
    }

    fun withFavorite(favorite: Boolean): CharacterCard {
        val updatedExtensions = JsonObject(extensions.toMutableMap().apply { put("fav", JsonPrimitive(favorite)) })
        val updatedData = JsonObject(data.toMutableMap().apply { put("extensions", updatedExtensions) })
        return CharacterCard(JsonObject(raw.toMutableMap().apply {
            if (raw["data"] is JsonObject) put("data", updatedData) else put("extensions", updatedExtensions)
            if (containsKey("fav")) put("fav", JsonPrimitive(favorite))
        }))
    }

    fun worldbookDraft(): CharacterBookDraft = CharacterWorldbookDraftCodec.read(this)
    fun withWorldbook(draft: CharacterBookDraft): CharacterCard = CharacterWorldbookDraftCodec.write(this, draft)
    val depthPrompt: CharacterDepthPrompt?
        get() {
            val value = extensions["depth_prompt"] as? JsonObject ?: return null
            val prompt = value.text("prompt").takeIf(String::isNotBlank) ?: return null
            val depth = if (value["depth"] == null) 4 else (value["depth"] as? JsonPrimitive)?.intOrNull ?: return null
            val role = value.text("role").ifEmpty { "system" }
            if (depth < 0 || role !in setOf("system", "user", "assistant")) return null
            return CharacterDepthPrompt(prompt, depth, role)
        }

    fun withEdits(
        name: String = this.name,
        description: String = this.description,
        personality: String = this.personality,
        scenario: String = this.scenario,
        firstMessage: String = this.firstMessage,
        alternateGreetings: List<String> = this.alternateGreetings,
        exampleMessages: String = this.exampleMessages,
        systemPrompt: String = this.systemPrompt,
        postHistoryInstructions: String = this.postHistoryInstructions,
        creatorNotes: String = this.creatorNotes,
        tags: List<String> = this.tags,
        creator: String = this.creator,
        version: String = this.version,
    ): CharacterCard {
        val updated = data.toMutableMap().apply {
            if (name != this@CharacterCard.name) put("name", JsonPrimitive(name))
            if (description != this@CharacterCard.description) put("description", JsonPrimitive(description))
            if (personality != this@CharacterCard.personality) put("personality", JsonPrimitive(personality))
            if (scenario != this@CharacterCard.scenario) put("scenario", JsonPrimitive(scenario))
            if (firstMessage != this@CharacterCard.firstMessage) put("first_mes", JsonPrimitive(firstMessage))
            if (alternateGreetings != this@CharacterCard.alternateGreetings) put("alternate_greetings", JsonArray(alternateGreetings.map(::JsonPrimitive)))
            if (exampleMessages != this@CharacterCard.exampleMessages) put("mes_example", JsonPrimitive(exampleMessages))
            if (systemPrompt != this@CharacterCard.systemPrompt) put("system_prompt", JsonPrimitive(systemPrompt))
            if (postHistoryInstructions != this@CharacterCard.postHistoryInstructions) put("post_history_instructions", JsonPrimitive(postHistoryInstructions))
            if (creatorNotes != this@CharacterCard.creatorNotes) put("creator_notes", JsonPrimitive(creatorNotes))
            if (tags != this@CharacterCard.tags) put("tags", JsonArray(tags.map(::JsonPrimitive)))
            if (creator != this@CharacterCard.creator) put("creator", JsonPrimitive(creator))
            if (version != this@CharacterCard.version) put("character_version", JsonPrimitive(version))
        }
        return CharacterCard(JsonObject(raw.toMutableMap().apply {
            put("data", JsonObject(updated))
            updated.forEach { (key, value) -> if (containsKey(key) && data[key] != value) put(key, value) }
            if (containsKey("creatorcomment") && creatorNotes != this@CharacterCard.creatorNotes) {
                put("creatorcomment", JsonPrimitive(creatorNotes))
            }
        }))
    }
}

internal const val WECHAT_UI_EXTENSION_KEY = "coing_wechat_ui"
internal const val CHARACTER_VOICE_EXTENSION_KEY = "coing_character_voice"

/** 会话绑定快照里的角色语音配置；旧卡无字段或损坏时返回默认未配置，不崩。 */
internal fun RoleplayBinding.characterVoiceInSnapshot(): CharacterVoiceConfig =
    runCatching { CharacterCardCodec.decodeJson(cardSnapshotJson).characterVoice }
        .getOrDefault(CharacterVoiceConfig())

/** 会话绑定快照里的微信界面开关；快照损坏或旧会话无此字段时按关处理，不崩。 */
internal fun RoleplayBinding.wechatUiEnabledInSnapshot(): Boolean =
    runCatching { CharacterCardCodec.decodeJson(cardSnapshotJson).wechatUiEnabled }.getOrDefault(false)

internal fun JsonObject.text(key: String): String = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
internal fun JsonObject.strings(key: String): List<String> =
    (get(key) as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
