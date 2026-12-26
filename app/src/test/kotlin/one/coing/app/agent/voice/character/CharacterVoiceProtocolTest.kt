package one.coing.app.agent.voice.character

import java.util.Base64
import okhttp3.Request
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.runBlocking
import one.coing.app.agent.voice.audio.SpeechErrorCode
import one.coing.app.agent.voice.audio.SpeechFailure
import one.coing.app.agent.voice.audio.SpeechHttp
import one.coing.app.data.model.SpeechProviderSetting
import one.coing.app.data.model.SpeechProtocol

class CharacterVoiceProtocolTest {
    private val fish = SpeechProviderSetting(
        id = "fish",
        name = "Fish",
        protocol = SpeechProtocol.FISH,
        baseUrl = "https://api.fish.audio/",
        model = "s3-pro-free",
    )
    private val mimo = SpeechProviderSetting(
        id = "mimo",
        name = "MiMo",
        protocol = SpeechProtocol.MIMO,
        baseUrl = "https://api.xiaomimimo.com/v1",
        model = "mimo-v2.5-tts-voiceclone",
    )
    private val bailian = SpeechProviderSetting(
        id = "bailian",
        name = "百炼",
        protocol = SpeechProtocol.BAILIAN,
        baseUrl = "https://dashscope.aliyuncs.com",
        model = "qwen-audio-3.0-tts-flash",
    )
    private val openai = SpeechProviderSetting(
        id = "openai",
        name = "OpenAI",
        protocol = SpeechProtocol.OPENAI_COMPATIBLE,
        baseUrl = "https://api.openai.com/v1/",
        model = "gpt-4o-mini-tts",
    )

    @Test
    fun fishTtsRequestCarriesBearerModelHeaderAndReferenceId() {
        val request = CharacterVoiceProtocol.fishTtsRequest(fish, "fixture-key", "你好", "voice-123")
        assertEquals("https://api.fish.audio/v1/tts", request.url.toString())
        assertEquals("Bearer fixture-key", request.header("Authorization"))
        assertEquals("s3-pro-free", request.header("model"))
        val body = bodyJson(request)
        assertEquals("你好", body.getString("text"))
        assertEquals("voice-123", body.getString("reference_id"))
        assertEquals("mp3", body.getString("format"))
    }

    @Test
    fun fishCloneRequestIsMultipartWithTitleVoicesAndTranscript() {
        val request = CharacterVoiceProtocol.fishCloneRequest(
            provider = fish,
            apiKey = "fixture-key",
            sampleBytes = byteArrayOf(1, 2, 3),
            fileName = "sample.mp3",
            mimeType = "audio/mpeg",
            transcript = "这是样本原文",
            title = "小满音色",
        )
        assertEquals("https://api.fish.audio/model", request.url.toString())
        assertEquals("Bearer fixture-key", request.header("Authorization"))
        assertTrue(request.body!!.contentType().toString().startsWith("multipart/form-data"))
        val raw = Buffer().also { request.body!!.writeTo(it) }.readUtf8()
        assertTrue(raw.contains("name=\"title\""))
        assertTrue(raw.contains("小满音色"))
        assertTrue(raw.contains("name=\"transcript\""))
        assertTrue(raw.contains("name=\"voices\"; filename=\"sample.mp3\""))
        assertFalse(request.toString().contains("fixture-key"))
    }

    @Test
    fun mimoCloneRequestEmbedsSampleDataUrlAndFixedStyle() {
        val sample = "sample-bytes".toByteArray()
        val request = CharacterVoiceProtocol.synthesisRequest(
            provider = mimo,
            apiKey = "fixture-key",
            text = "你好，我是小满",
            voiceId = "",
            sampleBytes = sample,
            sampleMimeType = "audio/mpeg",
        )
        assertEquals("https://api.xiaomimimo.com/v1/chat/completions", request.url.toString())
        assertEquals("Bearer fixture-key", request.header("Authorization"))
        val body = bodyJson(request)
        assertEquals("mimo-v2.5-tts-voiceclone", body.getString("model"))
        assertTrue(body.getBoolean("stream"))
        val messages = body.getJSONArray("messages")
        assertEquals("user", messages.getJSONObject(0).getString("role"))
        assertEquals(CharacterVoiceProtocol.MIMO_STYLE, messages.getJSONObject(0).getString("content"))
        assertEquals("assistant", messages.getJSONObject(1).getString("role"))
        assertEquals("你好，我是小满", messages.getJSONObject(1).getString("content"))
        val expected = "data:audio/mpeg;base64," + Base64.getEncoder().encodeToString(sample)
        assertEquals(expected, body.getJSONObject("audio").getString("voice"))
        assertEquals("pcm16", body.getJSONObject("audio").getString("format"))
    }

    @Test
    fun bailianTtsRequestUsesDashScopeMultimodalEndpoint() {
        val request = CharacterVoiceProtocol.bailianTtsRequest(bailian, "fixture-key", "你好", "Cherry")
        assertEquals(
            "https://dashscope.aliyuncs.com/api/v1/services/aigc/multimodal-generation/generation",
            request.url.toString(),
        )
        assertEquals("Bearer fixture-key", request.header("Authorization"))
        val body = bodyJson(request)
        assertEquals("qwen-audio-3.0-tts-flash", body.getString("model"))
        assertEquals("你好", body.getJSONObject("input").getString("text"))
        assertEquals("Cherry", body.getJSONObject("input").getString("voice"))
        assertEquals("Auto", body.getJSONObject("input").getString("language_type"))
    }

    @Test
    fun bailianEnrollRequestSubmitsDataUrlAndOptionalTranscript() {
        val request = CharacterVoiceProtocol.bailianEnrollRequest(
            provider = bailian,
            apiKey = "fixture-key",
            sampleBytes = byteArrayOf(9, 8, 7),
            mimeType = "audio/wav",
            transcript = "原文",
            preferredName = "xiao-man!",
        )
        assertEquals(
            "https://dashscope.aliyuncs.com/api/v1/services/audio/tts/customization",
            request.url.toString(),
        )
        val body = bodyJson(request)
        assertEquals("qwen-voice-enrollment", body.getString("model"))
        val input = body.getJSONObject("input")
        assertEquals("create", input.getString("action"))
        assertEquals("qwen-audio-3.0-tts-flash", input.getString("target_model"))
        assertEquals("xiaoman", input.getString("preferred_name"))
        assertEquals("原文", input.getString("text"))
        assertTrue(input.getJSONObject("audio").getString("data").startsWith("data:audio/wav;base64,"))
    }

    @Test
    fun openAiCompatibleRequestUsesAudioSpeechEndpoint() {
        val request = CharacterVoiceProtocol.openAiCompatibleTtsRequest(openai, "fixture-key", "你好", "alloy")
        assertEquals("https://api.openai.com/v1/audio/speech", request.url.toString())
        val body = bodyJson(request)
        assertEquals("gpt-4o-mini-tts", body.getString("model"))
        assertEquals("你好", body.getString("input"))
        assertEquals("alloy", body.getString("voice"))
        assertEquals("mp3", body.getString("response_format"))
    }

    @Test
    fun protocolCapabilitiesMatchSources() {
        assertTrue(CharacterVoiceProtocol.supportsUploadClone(SpeechProtocol.FISH))
        assertTrue(CharacterVoiceProtocol.supportsUploadClone(SpeechProtocol.BAILIAN))
        assertFalse(CharacterVoiceProtocol.supportsUploadClone(SpeechProtocol.MIMO))
        assertTrue(CharacterVoiceProtocol.supportsSamplePerRequest(SpeechProtocol.MIMO))
        assertFalse(CharacterVoiceProtocol.supportsSamplePerRequest(SpeechProtocol.FISH))
        assertEquals(500, CharacterVoiceProtocol.segmentCharLimit(SpeechProtocol.FISH))
        assertEquals(400, CharacterVoiceProtocol.segmentCharLimit(SpeechProtocol.MIMO))
        assertEquals(6, CharacterVoiceProtocol.MAX_SEGMENTS)
    }

    @Test
    fun serverErrorMessageIsExtractedWithoutLeakingKey() {
        val body = """{"message":"Voice cloning quota 0/0 for this free account","key":"fixture-key"}"""
        val message = CharacterVoiceProtocol.extractServerMessage(body)
        assertEquals("Voice cloning quota 0/0 for this free account", message)
        assertFalse(message.contains("fixture-key"))
        assertEquals("plain error", CharacterVoiceProtocol.extractServerMessage("plain error"))
        assertEquals("", CharacterVoiceProtocol.extractServerMessage(""))
    }

    @Test
    fun pcm16ToWavAddsValidHeader() {
        val pcm = byteArrayOf(1, 2, 3, 4)
        val wav = CharacterVoiceProtocol.pcm16ToWav(pcm, 24_000)
        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", wav.copyOfRange(0, 4).toString(Charsets.US_ASCII))
        assertEquals("WAVE", wav.copyOfRange(8, 12).toString(Charsets.US_ASCII))
        assertArrayEquals(pcm, wav.copyOfRange(44, wav.size))
        assertNotNull(CharacterVoiceProtocol.testRequest(fish, "fixture-key", "voice"))
    }

    @Test
    fun requestDescriptionsNeverContainApiKey() {
        val requests = listOf(
            CharacterVoiceProtocol.fishTtsRequest(fish, "fixture-key", "你好", "v1"),
            CharacterVoiceProtocol.mimoTtsRequest(mimo, "fixture-key", "你好", "mimo_default"),
            CharacterVoiceProtocol.bailianTtsRequest(bailian, "fixture-key", "你好", "Cherry"),
            CharacterVoiceProtocol.openAiCompatibleTtsRequest(openai, "fixture-key", "你好", "alloy"),
        )
        requests.forEach { request ->
            assertFalse(request.toString().contains("fixture-key"))
        }
    }

    @Test
    fun mimoModelFollowsVoiceSource() {
        val existing = bodyJson(
            CharacterVoiceProtocol.synthesisRequest(
                provider = mimo,
                apiKey = "fixture-key",
                text = "你好",
                voiceId = "voice-1",
                sampleBytes = null,
                sampleMimeType = "",
            ),
        )
        assertEquals("mimo-v2.5-tts", existing.getString("model"))
        assertEquals("voice-1", existing.getJSONObject("audio").getString("voice"))

        val custom = mimo.copy(model = "custom-tts")
        val customBody = bodyJson(
            CharacterVoiceProtocol.synthesisRequest(custom, "fixture-key", "你好", "voice-1", null, ""),
        )
        assertEquals("custom-tts", customBody.getString("model"))

        val clone = bodyJson(
            CharacterVoiceProtocol.synthesisRequest(
                provider = mimo.copy(model = "mimo-v2.5-tts"),
                apiKey = "fixture-key",
                text = "你好",
                voiceId = "",
                sampleBytes = byteArrayOf(1, 2),
                sampleMimeType = "audio/mpeg",
            ),
        )
        assertEquals("mimo-v2.5-tts-voiceclone", clone.getString("model"))
    }

    @Test
    fun testConnectionUsesProtocolDefaultsAndBlocksFishWithoutVoice() {
        assertNotNull(CharacterVoiceProtocol.testConnectionBlockedReason(fish))
        assertNull(CharacterVoiceProtocol.testConnectionBlockedReason(fish.copy(voice = "voice-123")))

        val mimoTest = CharacterVoiceProtocol.testProvider(mimo)
        assertEquals("mimo-v2.5-tts", mimoTest.model)
        val mimoBody = bodyJson(CharacterVoiceProtocol.testRequest(mimo, "fixture-key", ""))
        assertEquals("mimo-v2.5-tts", mimoBody.getString("model"))
        assertEquals("mimo_default", mimoBody.getJSONObject("audio").getString("voice"))

        val bailianBody = bodyJson(CharacterVoiceProtocol.testRequest(bailian, "fixture-key", ""))
        assertEquals("Cherry", bailianBody.getJSONObject("input").getString("voice"))
        val openaiBody = bodyJson(CharacterVoiceProtocol.testRequest(openai, "fixture-key", ""))
        assertEquals("alloy", openaiBody.getString("voice"))
    }

    @Test
    fun testConnectionPreservesCustomNonCloneMimoModel() {
        val custom = mimo.copy(model = "mimo-v2.5-tts-custom")
        assertEquals("mimo-v2.5-tts-custom", CharacterVoiceProtocol.testProvider(custom).model)
        val clone = mimo.copy(model = "mimo-v2.5-tts-voiceclone")
        assertEquals(
            SpeechProviderSetting.MIMO_NON_CLONE_MODEL,
            CharacterVoiceProtocol.testProvider(clone).model,
        )
    }

    @Test
    fun baseUrlsDoNotDuplicateV1OrApiPaths() {
        val fishV1 = fish.copy(baseUrl = "https://api.fish.audio/v1")
        assertEquals(
            "https://api.fish.audio/v1/tts",
            CharacterVoiceProtocol.fishTtsRequest(fishV1, "fixture-key", "你好", "v1").url.toString(),
        )
        val openAiV1 = openai.copy(baseUrl = "https://api.openai.com/v1")
        assertEquals(
            "https://api.openai.com/v1/audio/speech",
            CharacterVoiceProtocol.openAiCompatibleTtsRequest(openAiV1, "fixture-key", "你好", "alloy").url.toString(),
        )
        val openAiBare = openai.copy(baseUrl = "https://api.openai.com")
        assertEquals(
            "https://api.openai.com/v1/audio/speech",
            CharacterVoiceProtocol.openAiCompatibleTtsRequest(openAiBare, "fixture-key", "你好", "alloy").url.toString(),
        )
        val bailianFull = bailian.copy(
            baseUrl = "https://dashscope.aliyuncs.com/api/v1/services/aigc/multimodal-generation/generation",
        )
        assertEquals(
            "https://dashscope.aliyuncs.com/api/v1/services/aigc/multimodal-generation/generation",
            CharacterVoiceProtocol.bailianTtsRequest(bailianFull, "fixture-key", "你好", "Cherry").url.toString(),
        )
    }

    @Test
    fun bailianPreferredNameUsesAsciiSafeCharactersOnly() {
        val request = CharacterVoiceProtocol.bailianEnrollRequest(
            provider = bailian,
            apiKey = "fixture-key",
            sampleBytes = byteArrayOf(1),
            mimeType = "audio/wav",
            transcript = "",
            preferredName = "小满音色!",
        )
        assertEquals("coingvoice", bodyJson(request).getJSONObject("input").getString("preferred_name"))
        val mixed = CharacterVoiceProtocol.bailianEnrollRequest(
            provider = bailian,
            apiKey = "fixture-key",
            sampleBytes = byteArrayOf(1),
            mimeType = "audio/wav",
            transcript = "",
            preferredName = "小满Voice_01!",
        )
        assertEquals("Voice_01", bodyJson(mixed).getJSONObject("input").getString("preferred_name"))
    }

    @Test
    fun redactKeyMasksKeyAndIgnoresBlank() {
        assertEquals("err ***", CharacterVoiceProtocol.redactKey("err fixture-key", "fixture-key"))
        assertEquals("err", CharacterVoiceProtocol.redactKey("err", ""))
        // 粘贴带空格的 key：服务端回显 trim 后的值也要脱敏。
        assertEquals("err ***", CharacterVoiceProtocol.redactKey("err fixture-key", "  fixture-key  "))
        assertEquals("err ***", CharacterVoiceProtocol.redactKey("err   fixture-key  ", "  fixture-key  "))
    }

@Test
    fun fishVoiceListRequestUsesSelfModelEndpoint() {
        val request = CharacterVoiceProtocol.fishVoiceListRequest(fish, "fixture-key")
        assertEquals("https://api.fish.audio/model?self=true&page_size=100", request.url.toString())
        assertEquals("Bearer fixture-key", request.header("Authorization"))
        assertEquals("GET", request.method)
        // 自定义 baseUrl 带尾斜杠与 /v1 时不拼错
        val custom = fish.copy(baseUrl = "https://fish.example.com/v1/")
        assertEquals(
            "https://fish.example.com/model?self=true&page_size=100",
            CharacterVoiceProtocol.fishVoiceListRequest(custom, "fixture-key").url.toString(),
        )
        val blank = fish.copy(baseUrl = "")
        assertEquals(
            "https://api.fish.audio/model?self=true&page_size=100",
            CharacterVoiceProtocol.fishVoiceListRequest(blank, "fixture-key").url.toString(),
        )
    }

    @Test
    fun parseFishVoiceListFiltersNonTtsAndMarksSelectable() {
        val body = """
            {"total":3,"has_more":true,"items":[
              {"_id":"v1","title":"junjun","state":"trained","type":"tts","languages":["zh","en"]},
              {"_id":"v2","title":"training-one","state":"training","type":"tts","languages":[]},
              {"_id":"v3","title":"asr-one","state":"trained","type":"asr","languages":["zh"]}
            ]}
        """.trimIndent()
        val list = CharacterVoiceProtocol.parseFishVoiceList(body)
        assertTrue(list.hasMore)
        assertEquals(2, list.items.size)
        assertEquals("v1", list.items[0].id)
        assertEquals("junjun", list.items[0].title)
        assertEquals(listOf("zh", "en"), list.items[0].languages)
        assertTrue(list.items[0].selectable)
        assertFalse(list.items[1].selectable)
        assertEquals("training", list.items[1].state)
    }

    @Test
    fun parseFishVoiceListEmptyAndInvalid() {
        val empty = CharacterVoiceProtocol.parseFishVoiceList("""{"total":0,"has_more":false,"items":[]}""")
        assertTrue(empty.items.isEmpty())
        assertFalse(empty.hasMore)
        val noItems = CharacterVoiceProtocol.parseFishVoiceList("""{"total":0}""")
        assertTrue(noItems.items.isEmpty())
        try {
            CharacterVoiceProtocol.parseFishVoiceList("not json")
            org.junit.Assert.fail("expected SpeechFailure")
        } catch (expected: Exception) {
            assertTrue(expected.message!!.isNotBlank())
        }
    }

    @Test
    fun fishVoiceListFailureCarriesReasonCodeAndRedactsKey() {
        val failure = CharacterVoiceProtocol.fishVoiceListFailure(
            401,
            """{"message":"invalid key fixture-key"}""",
            "fixture-key",
        )
        assertTrue(failure.userMessage.contains("401"))
        assertFalse(failure.userMessage.contains("fixture-key"))
        val blank = CharacterVoiceProtocol.fishVoiceListFailure(403, "", "fixture-key")
        assertTrue(blank.userMessage.contains("403"))
    }

@Test
    fun transientRetryOnceOn400ThenSuccess() = runBlocking {
        var attempts = 0
        val result = CharacterVoiceProtocol.withTransientRetry(delayMs = 0) {
            attempts++
            if (attempts == 1) {
                throw SpeechFailure(SpeechErrorCode.SERVER, "bad", httpStatus = 400)
            }
            "ok"
        }
        assertEquals("ok", result)
        assertEquals(2, attempts)
    }

    @Test
    fun transientRetryDoesNotRetryAuthOrSecondFailure() = runBlocking {
        var authAttempts = 0
        try {
            CharacterVoiceProtocol.withTransientRetry(delayMs = 0) {
                authAttempts++
                throw SpeechFailure(SpeechErrorCode.AUTHENTICATION, "no", httpStatus = 401)
            }
            org.junit.Assert.fail("expected failure")
        } catch (expected: SpeechFailure) {
            assertEquals(1, authAttempts)
        }
        var serverAttempts = 0
        try {
            CharacterVoiceProtocol.withTransientRetry(delayMs = 0) {
                serverAttempts++
                throw SpeechFailure(SpeechErrorCode.SERVER, "bad", httpStatus = 503)
            }
            org.junit.Assert.fail("expected failure")
        } catch (expected: SpeechFailure) {
            assertEquals(2, serverAttempts)
        }
        assertTrue(CharacterVoiceProtocol.shouldRetryTransient(
            SpeechFailure(SpeechErrorCode.RATE_LIMITED, "x", httpStatus = 429),
        ))
        assertFalse(CharacterVoiceProtocol.shouldRetryTransient(
            SpeechFailure(SpeechErrorCode.SERVER, "x", httpStatus = 404),
        ))
    }

    @Test
    fun speechHttpErrorDetailExtractsReasonAndRedactsKey() {
        val detail = SpeechHttp.extractErrorDetail(
            """{"message":"invalid reference fixture-key"}""",
            "Bearer fixture-key",
        )
        assertEquals("invalid reference ***", detail)
        assertEquals(
            "nested",
            SpeechHttp.extractErrorDetail("""{"error":{"message":"nested"}}""", null),
        )
        try {
            SpeechHttp.checkStatus(400, detail)
            org.junit.Assert.fail("expected failure")
        } catch (failure: SpeechFailure) {
            assertEquals(400, failure.httpStatus)
            assertTrue(failure.userMessage.contains("400"))
            assertTrue(failure.userMessage.contains("invalid reference"))
            assertFalse(failure.userMessage.contains("fixture-key"))
        }
    }

    private fun bodyJson(request: Request): JSONObject =
        JSONObject(Buffer().also { request.body!!.writeTo(it) }.readUtf8())
}
