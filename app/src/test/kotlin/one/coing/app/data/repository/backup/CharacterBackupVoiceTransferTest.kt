package one.coing.app.data.repository.backup

import android.content.Context
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import one.coing.app.agent.roleplay.CharacterCardCodec
import one.coing.app.agent.roleplay.CharacterVoiceConfig
import one.coing.app.data.db.CharacterEntity
import one.coing.app.data.db.ProviderEntity
import one.coing.app.data.model.ProviderCategories

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CharacterBackupVoiceTransferTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        File(context.filesDir, "character_voice_samples").deleteRecursively()
    }

    @Test
    fun backupImportStripsLocalVoiceFieldsThenResolvesSameMachineBinding() {
        val card = CharacterCardCodec.create("小满").withCharacterVoice(
            CharacterVoiceConfig(
                enabled = true,
                providerId = "builtin-speech-fish",
                providerType = "fish",
                voiceSource = "upload_clone",
                voiceId = "voice-123",
                samplePath = "/data/user/0/one.coing.app/files/character_voice_samples/c1/sample.mp3",
                transcript = "样本原文",
                status = "ready",
                error = "old",
            ),
        )
        val entity = CharacterEntity(
            id = "c1",
            name = "小满",
            cardJson = CharacterCardCodec.encodeJson(card),
            createdAt = 1,
            updatedAt = 1,
        )
        val sanitized = CharacterBackupTransfer.sanitizeCharacterForImport(entity)
        assertFalse(sanitized.cardJson.contains("samplePath"))
        assertFalse(sanitized.cardJson.contains("builtin-speech-fish"))
        assertFalse(sanitized.cardJson.contains("样本原文"))

        val dir = File(File(context.filesDir, "character_voice_samples"), "c1").apply { mkdirs() }
        val sample = File(dir, "sample.mp3").apply { writeBytes(byteArrayOf(1, 2)) }
        val provider = speechProvider("builtin-speech-fish", "fish")
        val resolved = CharacterBackupTransfer.resolveLocalBinding(
            context = context,
            entity = sanitized,
            providers = listOf(provider),
            originalProviderId = "builtin-speech-fish",
            originalSampleFileName = "sample.mp3",
        )
        val voice = CharacterCardCodec.decodeJson(resolved.cardJson).characterVoice
        assertEquals("builtin-speech-fish", voice.providerId)
        assertEquals(sample.absolutePath, voice.samplePath)
        assertEquals("ready", voice.status)
        assertEquals("voice-123", voice.voiceId)
    }

    @Test
    fun restoreKeepsExactOriginalProviderAmongSameProtocolCandidates() {
        val card = CharacterCardCodec.create("小满").withCharacterVoice(
            CharacterVoiceConfig(
                enabled = true,
                providerType = "fish",
                voiceSource = "existing",
                voiceId = "voice-123",
            ),
        )
        val sanitized = CharacterBackupTransfer.sanitizeCharacterForImport(
            CharacterEntity(id = "c1", name = "小满", cardJson = CharacterCardCodec.encodeJson(card), createdAt = 1, updatedAt = 1),
        )
        val resolved = CharacterBackupTransfer.resolveLocalBinding(
            context = context,
            entity = sanitized,
            providers = listOf(speechProvider("fish-a", "fish"), speechProvider("fish-b", "fish")),
            originalProviderId = "fish-b",
            originalSampleFileName = "",
        )
        val voice = CharacterCardCodec.decodeJson(resolved.cardJson).characterVoice
        assertEquals("fish-b", voice.providerId)
        assertEquals("ready", voice.status)
    }

    @Test
    fun restoreLeavesUnboundWhenMultipleCandidatesAndOriginalProviderMissing() {
        val card = CharacterCardCodec.create("小满").withCharacterVoice(
            CharacterVoiceConfig(
                enabled = true,
                providerType = "fish",
                voiceSource = "existing",
                voiceId = "voice-123",
            ),
        )
        val sanitized = CharacterBackupTransfer.sanitizeCharacterForImport(
            CharacterEntity(id = "c1", name = "小满", cardJson = CharacterCardCodec.encodeJson(card), createdAt = 1, updatedAt = 1),
        )
        val resolved = CharacterBackupTransfer.resolveLocalBinding(
            context = context,
            entity = sanitized,
            providers = listOf(speechProvider("fish-a", "fish"), speechProvider("fish-b", "fish")),
            originalProviderId = "fish-removed",
            originalSampleFileName = "",
        )
        val voice = CharacterCardCodec.decodeJson(resolved.cardJson).characterVoice
        assertEquals("", voice.providerId)
        // providerId 为空且 voiceId 非空时不能报 ready，界面显示需重新配置。
        assertEquals("unconfigured", voice.status)
    }

    @Test
    fun restoreBindsSampleOnlyWhenRecordedFileNameMatchesExactly() {
        val card = CharacterCardCodec.create("小满").withCharacterVoice(
            CharacterVoiceConfig(
                enabled = true,
                providerType = "fish",
                voiceSource = "upload_clone",
                voiceId = "",
            ),
        )
        val sanitized = CharacterBackupTransfer.sanitizeCharacterForImport(
            CharacterEntity(id = "c1", name = "小满", cardJson = CharacterCardCodec.encodeJson(card), createdAt = 1, updatedAt = 1),
        )
        val dir = File(File(context.filesDir, "character_voice_samples"), "c1").apply { mkdirs() }
        val orphan = File(dir, "aaa-orphan.mp3").apply { writeBytes(byteArrayOf(1)) }
        val recorded = File(dir, "recorded.wav").apply { writeBytes(byteArrayOf(2)) }
        val providers = listOf(speechProvider("fish-a", "fish"))

        val exact = CharacterCardCodec.decodeJson(
            CharacterBackupTransfer.resolveLocalBinding(
                context = context,
                entity = sanitized,
                providers = providers,
                originalProviderId = "fish-a",
                originalSampleFileName = "recorded.wav",
            ).cardJson,
        ).characterVoice
        assertEquals(recorded.absolutePath, exact.samplePath)
        assertEquals("ready", exact.status)

        val missing = CharacterCardCodec.decodeJson(
            CharacterBackupTransfer.resolveLocalBinding(
                context = context,
                entity = sanitized,
                providers = providers,
                originalProviderId = "fish-a",
                originalSampleFileName = "deleted.wav",
            ).cardJson,
        ).characterVoice
        assertEquals("", missing.samplePath)
        assertEquals("unconfigured", missing.status)
        assertFalse(orphan.absolutePath == exact.samplePath)
    }

    private fun speechProvider(id: String, type: String) = ProviderEntity(
        id = id,
        type = type,
        name = id,
        baseUrl = "https://api.fish.audio",
        apiKey = "",
        isEnabled = true,
        isBuiltIn = false,
        sortOrder = 0,
        systemPrompt = null,
        customHeadersJson = "[]",
        customBodyJson = "[]",
        createdAt = 1,
        endpointMode = "",
        hostedWebSearchEnabled = false,
        anthropicVersion = "",
        category = ProviderCategories.SPEECH,
    )
}
