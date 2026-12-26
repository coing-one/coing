package one.coing.app.data.repository

import one.coing.app.agent.roleplay.CharacterCardCodec
import one.coing.app.agent.roleplay.ExpertPresets
import one.coing.app.agent.roleplay.CharacterVoiceConfig
import one.coing.app.agent.roleplay.UserPersona
import one.coing.app.data.db.ConversationEntity
import one.coing.app.data.db.EtaDatabase
import java.io.ByteArrayInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CharacterRepositoryTest {
    private val context = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        EtaDatabase.closeForTests()
        context.deleteDatabase("eta.db")
        context.getSharedPreferences("eta_roleplay", 0).edit().clear().commit()
        CharacterRepository.initialize(context)
    }

    @Test
    fun largeCardsPersonaAndConversationBindingsUseChunkedStorage() = runBlocking {
        val description = "山与海😀".repeat(30_000)
        val profile = CharacterRepository.create(CharacterCardCodec.create("角色").withEdits(description = description))
        CharacterRepository.savePersona(UserPersona("旅人", description))
        assertEquals(description, CharacterRepository.get(profile.id)?.card?.description)
        assertEquals(description, CharacterRepository.binding(profile.id).userDescription)
        val dao = EtaDatabase.get(context).conversationDao()
        val row = ConversationEntity("session", "角色会话", false, roleplayJson = description,
            revisionsJson = description, createdAt = 1, updatedAt = 2)
        dao.insertConversations(listOf(row))
        assertEquals(description, dao.roleplayJson(row.id))
        assertEquals(description, dao.conversationEntities().single().revisionsJson)
        EtaDatabase.get(context).openHelper.readableDatabase.query(
            "SELECT card_json FROM roleplay_characters WHERE id = ?", arrayOf(profile.id),
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.getString(0).startsWith("@eta:chunks:v1:"))
        }
        val copy = CharacterRepository.duplicate(profile.id)
        assertEquals(description, copy.card.description)
        CharacterRepository.delete(profile.id)
        assertEquals(null, CharacterRepository.get(profile.id))
        assertEquals(listOf(copy.id), CharacterRepository.list().map { it.id })
        // 删除角色后已有会话及其角色快照仍然保留。
        assertEquals(description, dao.roleplayJson(row.id))
    }

    @Test
    fun defaultCharacterSeedsOnlyIntoEmptyLibraryAndNeverResurrects() = runBlocking {
        CharacterRepository.ensureDefaultCharacter()
        assertEquals(listOf("小满"), CharacterRepository.list().map { it.card.name })
        CharacterRepository.ensureDefaultCharacter()
        assertEquals(1, CharacterRepository.list().size)
        CharacterRepository.delete(CharacterRepository.list().single().id)
        CharacterRepository.ensureDefaultCharacter()
        assertEquals(emptyList<String>(), CharacterRepository.list().map { it.id })
        // 用户主动恢复时不受播种标记限制。
        CharacterRepository.createDefaultCharacter()
        assertEquals(listOf("小满"), CharacterRepository.list().map { it.card.name })
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun expertPresetsSeedOnceAndDeletedExpertsNeverResurrect() = runBlocking {
        CharacterRepository.ensureExpertPresets()
        val experts = CharacterRepository.list().filter { ExpertPresets.isExpertId(it.id) }
        assertEquals(12, experts.size)
        assertTrue(experts.all { it.card.systemPrompt.isNotBlank() && it.card.tags.contains("专家") })

        CharacterRepository.ensureExpertPresets()
        assertEquals(12, CharacterRepository.list().count { ExpertPresets.isExpertId(it.id) })

        val victim = experts.first()
        CharacterRepository.delete(victim.id)
        assertEquals(null, CharacterRepository.get(victim.id))
        CharacterRepository.ensureExpertPresets()
        assertEquals(null, CharacterRepository.get(victim.id))
        assertEquals(11, CharacterRepository.list().count { ExpertPresets.isExpertId(it.id) })
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun invalidAvatarDoesNotPartiallySaveEditedCard() = runBlocking {
        val profile = CharacterRepository.create(CharacterCardCodec.create("原角色"))
        var failed = false
        try {
            CharacterRepository.save(profile.copy(card = profile.card.withEdits(name = "修改后")), "不是图片".toByteArray())
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
        assertEquals("原角色", CharacterRepository.get(profile.id)?.card?.name)
    }

    @Test
    fun importStripsLocalVoiceFieldsFromExternalCard() = runBlocking {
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
                error = "旧错误",
            ),
        )
        val json = CharacterCardCodec.encodeJson(card).toByteArray(Charsets.UTF_8)
        val imported = CharacterRepository.import(ByteArrayInputStream(json))
        val voice = requireNotNull(CharacterRepository.get(imported.id)).card.characterVoice
        assertEquals("fish", voice.providerType)
        assertEquals("voice-123", voice.voiceId)
        assertEquals("", voice.providerId)
        assertEquals("", voice.samplePath)
        assertEquals("", voice.transcript)
        assertEquals("unconfigured", voice.status)
        assertEquals("", voice.error)
    }

    @Test
    fun duplicateStripsSharedSamplePathAndTranscriptButKeepsReadyVoice() = runBlocking {
        val original = CharacterRepository.create(
            CharacterCardCodec.create("小满").withCharacterVoice(
                CharacterVoiceConfig(
                    enabled = true,
                    providerId = "builtin-speech-fish",
                    providerType = "fish",
                    voiceSource = "upload_clone",
                    voiceId = "voice-123",
                    samplePath = "/data/user/0/one.coing.app/files/character_voice_samples/c1/sample.mp3",
                    transcript = "样本原文",
                    status = "ready",
                    error = "旧错误",
                ),
            ),
        )
        val copy = CharacterRepository.duplicate(original.id)
        val voice = copy.card.characterVoice
        assertEquals("", voice.samplePath)
        assertEquals("", voice.transcript)
        // voiceId 保留可直接合成，副本状态与状态行一致显示 ready。
        assertEquals("ready", voice.status)
        assertEquals("", voice.error)
        assertEquals("voice-123", voice.voiceId)
    }
}
