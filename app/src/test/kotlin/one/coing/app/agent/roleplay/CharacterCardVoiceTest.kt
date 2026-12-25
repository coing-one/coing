package one.coing.app.agent.roleplay

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import one.coing.app.data.db.ConversationEntity
import one.coing.app.data.repository.backup.CharacterBackupTransfer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CharacterCardVoiceTest {
    private val config = CharacterVoiceConfig(
        enabled = true,
        providerId = "builtin-speech-fish",
        providerType = "fish",
        voiceSource = "upload_clone",
        voiceId = "voice-123",
        samplePath = "/data/user/0/one.coing.app/files/character_voice_samples/c1/sample.mp3",
        transcript = "样本原文",
        status = "ready",
        error = "",
    )

    @Test
    fun voiceConfigDefaultsOffAndRoundTripsInExtensions() {
        val card = CharacterCardCodec.create("小满")
        assertFalse(card.characterVoice.enabled)
        assertEquals("", card.characterVoice.voiceId)

        val saved = card.withCharacterVoice(config)
        assertEquals(config, saved.characterVoice)
        assertTrue(saved.extensions[CHARACTER_VOICE_EXTENSION_KEY] != null)
    }

    @Test
    fun voiceConfigTogglePreservesOtherExtensionsAndLegacyCardOpens() {
        val card = CharacterCardCodec.decodeJson(
            """{"name":"小满","extensions":{"fav":true,"coing_wechat_ui":true}}""",
        )
        val saved = card.withCharacterVoice(config.copy(enabled = false))
        assertFalse(saved.characterVoice.enabled)
        assertTrue(saved.favorite)
        assertTrue(saved.wechatUiEnabled)

        val legacy = CharacterCardCodec.decodeJson("""{"name":"旧卡"}""")
        assertFalse(legacy.characterVoice.enabled)
        assertEquals("existing", legacy.characterVoice.voiceSource)
        assertEquals("unconfigured", legacy.characterVoice.status)
    }

    @Test
    fun corruptVoiceExtensionFallsBackWithoutCrash() {
        val card = CharacterCardCodec.decodeJson(
            """{"name":"小满","extensions":{"coing_character_voice":"broken"}}""",
        )
        assertFalse(card.characterVoice.enabled)
        assertEquals("", card.characterVoice.voiceId)
    }

    @Test
    fun exportStripsLocalSampleTranscriptAndProviderIdButKeepsProviderTypeAndVoiceId() {
        val card = CharacterCardCodec.create("小满").withCharacterVoice(config)
        val json = CharacterCardCodec.exportView(card, 2)
        assertTrue(json.contains("\"providerType\""))
        assertTrue(json.contains("\"fish\""))
        assertTrue(json.contains("\"voiceId\""))
        assertTrue(json.contains("\"voice-123\""))
        assertFalse(json.contains("samplePath"))
        assertFalse(json.contains("character_voice_samples"))
        assertFalse(json.contains("样本原文"))
        assertFalse(json.contains("builtin-speech-fish"))
        assertFalse(json.contains("providerId"))
        assertFalse(json.contains("status"))
        assertFalse(json.contains("error"))

        val pngCard = CharacterCardCodec.sanitizedForExport(card)
        assertEquals("voice-123", pngCard.characterVoice.voiceId)
        assertEquals("fish", pngCard.characterVoice.providerType)
        assertEquals("", pngCard.characterVoice.samplePath)
        assertEquals("", pngCard.characterVoice.providerId)
        assertEquals("", pngCard.characterVoice.transcript)
    }

    @Test
    fun snapshotReadsVoiceConfigAndCorruptSnapshotFallsBackDefault() {
        val card = CharacterCardCodec.create("小满").withCharacterVoice(config)
        val binding = RoleplayBinding(
            characterId = "c1",
            cardSnapshotJson = CharacterCardCodec.encodeJson(card),
            characterName = "小满",
            avatarPath = null,
            userName = "我",
            userDescription = "",
        )
        assertEquals("voice-123", binding.characterVoiceInSnapshot().voiceId)
        assertTrue(binding.characterVoiceInSnapshot().enabled)

        val corrupt = binding.copy(cardSnapshotJson = "not json")
        assertFalse(corrupt.characterVoiceInSnapshot().enabled)
        assertEquals("", corrupt.characterVoiceInSnapshot().voiceId)
    }

    @Test
    fun voiceConfigWithoutProviderShowsNeedReconfigureButStillOpens() {
        val imported = CharacterCardCodec.create("小满").withCharacterVoice(
            CharacterVoiceConfig(
                enabled = true,
                providerType = "fish",
                voiceSource = "existing",
                voiceId = "voice-123",
            ),
        )
        assertEquals("fish", imported.characterVoice.providerType)
        assertEquals("", imported.characterVoice.providerId)
        assertTrue(imported.characterVoice.isUsable)
    }

    @Test
    fun backupExportSanitizesRoleplaySnapshotSamplePath() {
        val card = CharacterCardCodec.create("小满").withCharacterVoice(config)
        val binding = RoleplayBinding(
            characterId = "c1",
            cardSnapshotJson = CharacterCardCodec.encodeJson(card),
            characterName = "小满",
            avatarPath = null,
            userName = "我",
            userDescription = "",
        )
        val row = ConversationEntity(
            id = "c1",
            title = "会话",
            thinkingEnabled = false,
            roleplayJson = Json.encodeToString(binding),
            createdAt = 1,
            updatedAt = 1,
        )
        val sanitized = CharacterBackupTransfer.sanitizeConversation(row)
        assertTrue(sanitized.roleplayJson.contains("voice-123"))
        assertTrue(sanitized.roleplayJson.contains("providerType"))
        assertFalse(sanitized.roleplayJson.contains("character_voice_samples"))
        assertFalse(sanitized.roleplayJson.contains("builtin-speech-fish"))
    }

    @Test
    fun exportSanitizesTopLevelExtensionsMirrorToo() {
        val voiceJson = """
            {"enabled":true,"providerId":"builtin-speech-fish","providerType":"fish",
             "voiceSource":"upload_clone","voiceId":"voice-123",
             "samplePath":"/data/user/0/one.coing.app/files/character_voice_samples/c1/sample.mp3",
             "transcript":"样本原文","status":"ready","error":"old"}
        """.trimIndent()
        val raw = """
            {"spec":"chara_card_v2","spec_version":"2.0","name":"小满",
             "extensions":{"coing_character_voice":$voiceJson},
             "data":{"name":"小满","extensions":{"coing_character_voice":$voiceJson}}}
        """.trimIndent()
        val card = CharacterCardCodec.decodeJson(raw)
        val exported = CharacterCardCodec.exportView(card, 2)
        assertTrue(exported.contains("voice-123"))
        assertFalse(exported.contains("samplePath"))
        assertFalse(exported.contains("character_voice_samples"))
        assertFalse(exported.contains("样本原文"))
        assertFalse(exported.contains("builtin-speech-fish"))
        assertFalse(exported.contains("providerId"))
        assertFalse(exported.contains("status"))
        assertFalse(exported.contains("error"))

        val sanitized = CharacterCardCodec.sanitizedForExport(card)
        val topLevel = (sanitized.raw["extensions"] as JsonObject)["coing_character_voice"] as JsonObject
        assertFalse(topLevel.containsKey("samplePath"))
        assertFalse(topLevel.containsKey("providerId"))
        assertFalse(topLevel.containsKey("transcript"))
        assertEquals("voice-123", (topLevel["voiceId"] as kotlinx.serialization.json.JsonPrimitive).content)
    }

    @Test
    fun exportDropsNonObjectVoiceExtension() {
        val raw = """
            {"spec":"chara_card_v2","spec_version":"2.0","name":"小满",
             "data":{"name":"小满","extensions":{"coing_character_voice":"broken","fav":true}}}
        """.trimIndent()
        val card = CharacterCardCodec.decodeJson(raw)
        val exported = CharacterCardCodec.exportView(card, 2)
        assertFalse(exported.contains("coing_character_voice"))
        assertTrue(exported.contains("fav"))
        val sanitizedExtensions = CharacterCardCodec.sanitizedForExport(card).data["extensions"] as JsonObject
        assertFalse(sanitizedExtensions.containsKey(CHARACTER_VOICE_EXTENSION_KEY))
        assertTrue(sanitizedExtensions.containsKey("fav"))
    }
}
