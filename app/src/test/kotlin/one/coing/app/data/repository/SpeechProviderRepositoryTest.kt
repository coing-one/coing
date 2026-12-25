package one.coing.app.data.repository

import android.content.Context
import one.coing.app.agent.auth.ProviderCredential
import one.coing.app.agent.auth.ProviderCredentialStorage
import one.coing.app.data.datastore.SettingsDataStore
import one.coing.app.data.db.EtaDatabase
import one.coing.app.data.db.ProviderEntity
import one.coing.app.data.model.ProviderCategories
import one.coing.app.data.model.SpeechProviderSetting
import one.coing.app.data.model.SpeechProtocol
import one.coing.app.data.model.SpeechSettings
import one.coing.app.data.model.TtsProvider
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SpeechProviderRepositoryTest {
    private lateinit var context: Context
    private val memoryStorage = MemoryStorage()

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        EtaDatabase.closeForTests()
        context.deleteDatabase("eta.db")
        SettingsDataStore.init(context)
        ProviderKeyStore.useStorageForTests(memoryStorage)
        ProviderRepository.init(context)
        SpeechProviderRepository.init(context)
    }

    @After
    fun tearDown() {
        ProviderKeyStore.useStorageForTests(null)
    }

    @Test
    fun presetSeedingIsIdempotentAndDefaultsDisabledWithoutKey() = runBlocking {
        SpeechProviderRepository.ensurePresets()
        SpeechProviderRepository.ensurePresets()

        val providers = SpeechProviderRepository.providers()
        assertEquals(3, providers.size)
        assertEquals(
            listOf(
                SpeechProviderRepository.FISH_ID,
                SpeechProviderRepository.MIMO_ID,
                SpeechProviderRepository.BAILIAN_ID,
            ),
            providers.map { it.id },
        )
        assertTrue(providers.all { it.isBuiltIn && it.isSeeded && !it.isEnabled && !it.hasApiKey })
        assertEquals("s3-pro-free", providers.first().model)
        assertEquals(SpeechProtocol.FISH, providers.first().protocol)
        assertEquals(SpeechProviderSetting.MIMO_DEFAULT_MODEL, providers[1].model)
        assertEquals(SpeechProviderSetting.BAILIAN_DEFAULT_MODEL, providers[2].model)
    }

    @Test
    fun deletedPresetIsNotResurrectedOnNextSeed() = runBlocking {
        SpeechProviderRepository.ensurePresets()
        assertTrue(SpeechProviderRepository.delete(SpeechProviderRepository.FISH_ID))
        SpeechProviderRepository.ensurePresets()

        val ids = SpeechProviderRepository.providers().map { it.id }
        assertFalse(SpeechProviderRepository.FISH_ID in ids)
        assertTrue(SpeechProviderRepository.MIMO_ID in ids)
        assertTrue(SpeechProviderRepository.BAILIAN_ID in ids)
    }

    @Test
    fun categoryQueriesSeparateTextAndSpeechProviders() = runBlocking {
        val dao = EtaDatabase.get(context).providerDao()
        dao.upsertProvider(
            ProviderEntity(
                id = "text-only",
                type = "openai_compatible",
                name = "文本",
                baseUrl = "https://example.invalid/v1",
                apiKey = "",
                isEnabled = true,
                isBuiltIn = false,
                sortOrder = 0,
                systemPrompt = null,
                customHeadersJson = "[]",
                customBodyJson = "[]",
                createdAt = 1,
                endpointMode = "chat_completions",
                hostedWebSearchEnabled = false,
                anthropicVersion = "",
            ),
        )
        SpeechProviderRepository.ensurePresets()

        assertEquals(listOf("text-only"), ProviderRepository.allProviders().map { it.id })
        assertEquals(3, SpeechProviderRepository.providersFlow().first().size)
        assertTrue(ProviderRepository.allProviders().none { it.id in SpeechProviderRepository.PRESETS.map { p -> p.id } })
        assertEquals(
            ProviderCategories.TEXT,
            dao.providerById("text-only")?.provider?.category,
        )
        assertEquals(
            ProviderCategories.SPEECH,
            dao.categoryProviderById(SpeechProviderRepository.FISH_ID, ProviderCategories.SPEECH)?.category,
        )
        assertNull(dao.providerById(SpeechProviderRepository.FISH_ID))
    }

    @Test
    fun customProviderKeyIsStoredInCredentialStorageAndDeletedWithProvider() = runBlocking {
        val created = SpeechProviderRepository.addCustom(
            SpeechProviderSetting(
                id = "",
                name = "自建 Fish",
                protocol = SpeechProtocol.FISH,
                baseUrl = "https://fish.example.invalid",
                model = "s3-pro-free",
            ),
            apiKey = "fixture-speech-key",
        )
        assertTrue(created.hasApiKey)
        assertEquals("fixture-speech-key", SpeechProviderRepository.apiKey(created.id))
        assertEquals("fixture-speech-key", memoryStorage.read(created.id)?.accessToken)

        val stored = requireNotNull(SpeechProviderRepository.providerById(created.id))
        assertTrue(stored.hasApiKey)
        assertFalse(stored.isBuiltIn)
        // 数据库 api_key 列保持为空，密钥只在加密凭据存储中。
        assertEquals(
            "",
            EtaDatabase.get(context).providerDao()
                .categoryProviderById(created.id, ProviderCategories.SPEECH)?.apiKey,
        )

        SpeechProviderRepository.update(stored.copy(name = "改名"), apiKey = "")
        assertEquals("", SpeechProviderRepository.apiKey(created.id))
        assertTrue(SpeechProviderRepository.delete(created.id))
        assertNull(memoryStorage.read(created.id))
        assertNull(SpeechProviderRepository.providerById(created.id))
    }

    @Test
    fun legacySpeechSettingsAreMappedOnceWithoutDeletingOriginalSettings() = runBlocking {
        val settings = SpeechSettings(
            tts = TtsProvider.MIMO,
            mimoTts = one.coing.app.data.model.MimoTtsConfig(
                baseUrl = "https://mimo.example.invalid/v1",
                voice = "茉莉",
                model = "mimo-v2.5-tts",
            ),
        )
        SpeechSettingsRepository.save(settings)

        SpeechProviderRepository.migrateLegacySpeechSettings(context)
        SpeechProviderRepository.migrateLegacySpeechSettings(context)

        val migrated = requireNotNull(SpeechProviderRepository.providerById(SpeechProviderRepository.LEGACY_MIGRATED_ID))
        assertEquals(SpeechProtocol.MIMO, migrated.protocol)
        assertEquals("https://mimo.example.invalid/v1", migrated.baseUrl)
        assertEquals("mimo-v2.5-tts", migrated.model)
        assertEquals("茉莉", migrated.voice)
        // 旧配置仍完整保留在 SpeechSettings 中，不丢数据。
        assertEquals(settings, SpeechSettingsRepository.settings())
        assertEquals(
            1,
            SpeechProviderRepository.providers().count { it.id == SpeechProviderRepository.LEGACY_MIGRATED_ID },
        )
    }

    @Test
    fun videoProvidersAreRegisteredSeparatelyAndDeletable() = runBlocking {
        val added = SpeechProviderRepository.addVideoProvider(
            one.coing.app.data.model.VideoProviderSetting(
                id = "",
                name = "视频站",
                baseUrl = "https://video.example.invalid",
                model = "v-model",
            ),
            apiKey = "fixture-video-key",
        )
        assertNotNull(SpeechProviderRepository.videoProviderById(added.id))
        assertTrue(SpeechProviderRepository.videoProvidersFlow().first().any { it.id == added.id && it.hasApiKey })
        assertTrue(SpeechProviderRepository.providers().none { it.id == added.id })
        assertTrue(SpeechProviderRepository.deleteVideoProvider(added.id))
        assertNull(SpeechProviderRepository.videoProviderById(added.id))
        assertNull(memoryStorage.read(added.id))
    }

    @Test
    fun providerKeyStoreWriteFailsWhenStorageNotInitialized() {
        ProviderKeyStore.useStorageForTests(null)
        var failed = false
        try {
            ProviderKeyStore.write("provider-without-storage", "fixture-key")
        } catch (_: IllegalStateException) {
            failed = true
        }
        assertTrue(failed)
    }

    private class MemoryStorage : ProviderCredentialStorage {
        private val credentials = ConcurrentHashMap<String, ProviderCredential>()
        override fun read(providerId: String): ProviderCredential? = credentials[providerId]
        override fun write(providerId: String, credential: ProviderCredential) {
            credentials[providerId] = credential
        }
        override fun delete(providerId: String) {
            credentials.remove(providerId)
        }
    }
}
