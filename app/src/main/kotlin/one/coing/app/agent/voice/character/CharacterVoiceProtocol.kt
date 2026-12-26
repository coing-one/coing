package one.coing.app.agent.voice.character

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Base64
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import one.coing.app.R
import one.coing.app.agent.voice.audio.SpeechErrorCode
import one.coing.app.agent.voice.audio.SpeechFailure
import one.coing.app.agent.voice.audio.SpeechHttp
import one.coing.app.agent.voice.tts.MimoTtsDecoder
import one.coing.app.agent.voice.tts.mimoTtsRequest as buildMimoTtsRequest
import one.coing.app.agent.voice.audio.readSpeechEvents
import one.coing.app.core.AppStrings
import one.coing.app.data.model.MimoTtsConfig
import one.coing.app.data.model.SpeechProviderSetting
import one.coing.app.data.model.SpeechProtocol

/**
 * 角色语音四协议请求构造与执行。所有 URL / 请求头 / 请求体构造都在这里集中，
 * 单测用 mock 断言，不依赖真实 Key 或网络。
 */
internal data class FishVoiceItem(
    val id: String,
    val title: String,
    val state: String,
    val languages: List<String>,
) {
    val selectable: Boolean get() = state == "trained"
}

internal data class FishVoiceList(
    val items: List<FishVoiceItem>,
    val hasMore: Boolean,
)

internal object CharacterVoiceProtocol {
    const val MIMO_STYLE = "自然口语，像微信语音消息"
    const val FISH_MAX_CHARS = 500
    const val MIMO_MAX_CHARS = 400
    const val BAILIAN_MAX_CHARS = 600
    const val OPENAI_MAX_CHARS = 1000
    const val MAX_SEGMENTS = 6
    const val TEST_TEXT = "你好，这是一条连接测试。"

    fun segmentCharLimit(protocol: SpeechProtocol): Int = when (protocol) {
        SpeechProtocol.FISH -> FISH_MAX_CHARS
        SpeechProtocol.MIMO -> MIMO_MAX_CHARS
        SpeechProtocol.BAILIAN -> BAILIAN_MAX_CHARS
        SpeechProtocol.OPENAI_COMPATIBLE -> OPENAI_MAX_CHARS
    }

    fun supportsUploadClone(protocol: SpeechProtocol): Boolean =
        protocol == SpeechProtocol.FISH || protocol == SpeechProtocol.BAILIAN

    fun supportsSamplePerRequest(protocol: SpeechProtocol): Boolean =
        protocol == SpeechProtocol.MIMO

    fun supportsExistingVoiceId(protocol: SpeechProtocol): Boolean = true

    private fun trimBase(url: String): String = url.trim().trimEnd('/')

    /** Fish 基地址可能被用户填成 .../v1，先去掉重复的 /v1 再拼端点，避免 /v1/v1。 */
    private fun fishBase(url: String): String {
        var base = trimBase(url).ifEmpty { SpeechProviderSetting.FISH_DEFAULT_BASE_URL }
        while (base.endsWith("/v1")) base = base.removeSuffix("/v1").trimEnd('/')
        return base
    }

    /** 百炼基地址兼容旧千问设置里可能填写的完整端点，去掉已知 API 路径后再拼。 */
    fun bailianBaseUrl(url: String): String {
        var base = trimBase(url).ifEmpty { SpeechProviderSetting.BAILIAN_DEFAULT_BASE_URL }
        val suffixes = listOf(
            "/api/v1/services/aigc/multimodal-generation/generation",
            "/api/v1/services/audio/tts/customization",
            "/api/v1",
        )
        suffixes.forEach { suffix ->
            if (base.endsWith(suffix)) base = base.removeSuffix(suffix).trimEnd('/')
        }
        return base.ifEmpty { SpeechProviderSetting.BAILIAN_DEFAULT_BASE_URL }
    }

    /** OpenAI 兼容基地址统一为单一 /v1 结尾，用户填 .../v1 不会拼成 /v1/v1。 */
    private fun openAiBase(url: String): String {
        var base = trimBase(url).ifEmpty { SpeechProviderSetting.OPENAI_DEFAULT_BASE_URL }
        if (base.endsWith("/audio/speech")) base = base.removeSuffix("/audio/speech").trimEnd('/')
        while (base.endsWith("/v1/v1")) base = base.removeSuffix("/v1")
        if (!base.endsWith("/v1")) base += "/v1"
        return base
    }

    private fun mimoBase(url: String): String {
        var base = trimBase(url).ifEmpty { SpeechProviderSetting.MIMO_DEFAULT_BASE_URL }
        while (base.endsWith("/v1/v1")) base = base.removeSuffix("/v1")
        return base
    }

    fun fishTtsRequest(provider: SpeechProviderSetting, apiKey: String, text: String, voiceId: String): Request =
        SpeechHttp.jsonRequest(
            fishBase(provider.baseUrl) + "/v1/tts",
            apiKey,
            JSONObject()
                .put("text", text)
                .put("reference_id", voiceId.trim())
                .put("format", "mp3"),
        ).header("model", provider.model.trim().ifEmpty { SpeechProviderSetting.FISH_DEFAULT_MODEL }).build()

    fun fishCloneRequest(
        provider: SpeechProviderSetting,
        apiKey: String,
        sampleBytes: ByteArray,
        fileName: String,
        mimeType: String,
        transcript: String,
        title: String,
    ): Request {
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("title", title.take(80).ifBlank { "coing character voice" })
            .addFormDataPart("visibility", "private")
            .addFormDataPart("train_mode", "fast")
            .apply {
                if (transcript.isNotBlank()) addFormDataPart("transcript", transcript.trim())
            }
            .addFormDataPart(
                "voices",
                fileName,
                sampleBytes.toRequestBody(mimeType.toMediaType()),
            )
            .build()
        return Request.Builder()
            .url(fishBase(provider.baseUrl) + "/model")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .post(body)
            .build()
    }

    /** Fish 我的音色列表：GET {base}/model?self=true&page_size=100，Bearer 鉴权。 */
    fun fishVoiceListRequest(provider: SpeechProviderSetting, apiKey: String): Request =
        Request.Builder()
            .url(fishBase(provider.baseUrl) + "/model?self=true&page_size=100")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .get()
            .build()

    /** 解析 Fish 音色列表：只保留 type=tts；非 trained 保留展示但不可选。 */
    fun parseFishVoiceList(body: String): FishVoiceList {
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: throw SpeechFailure(
                SpeechErrorCode.PROTOCOL,
                AppStrings.get(R.string.character_voice_fish_list_invalid, "Fish 音色列表响应无法解析"),
            )
        val array = json.optJSONArray("items")
        val items = buildList {
            if (array != null) {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    if (item.optString("type") != "tts") continue
                    val id = item.optString("_id").ifBlank { item.optString("id") }
                    if (id.isBlank()) continue
                    val languages = item.optJSONArray("languages")?.let { langs ->
                        buildList {
                            for (j in 0 until langs.length()) {
                                langs.optString(j).takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                        }
                    }.orEmpty()
                    add(
                        FishVoiceItem(
                            id = id,
                            title = item.optString("title").ifBlank { id },
                            state = item.optString("state"),
                            languages = languages,
                        ),
                    )
                }
            }
        }
        return FishVoiceList(items = items, hasMore = json.optBoolean("has_more", false))
    }

    /** 非 2xx 映射为可展示失败：透传服务端原因（脱敏 key），带 HTTP 码。 */
    fun fishVoiceListFailure(code: Int, body: String, apiKey: String): SpeechFailure {
        val detail = redactKey(extractServerMessage(body), apiKey).let { if (it.isBlank()) it else "$it (HTTP $code)" }
        val prefix = AppStrings.get(R.string.character_voice_fish_list_failed, "获取 Fish 音色失败")
        return SpeechFailure(
            when (code) {
                401, 403 -> SpeechErrorCode.AUTHENTICATION
                429 -> SpeechErrorCode.RATE_LIMITED
                else -> SpeechErrorCode.SERVER
            },
            if (detail.isBlank()) {
                AppStrings.get(
                    R.string.character_voice_error_clone_http,
                    "%1\$s（HTTP %2\$d）",
                    prefix,
                    code,
                )
            } else {
                AppStrings.get(
                    R.string.character_voice_error_clone_http_detail,
                    "%1\$s：%2\$s",
                    prefix,
                    detail,
                )
            },
        )
    }

    /** 拉取我的 Fish 音色。一次有界尝试，不自动重试；key 不进日志。 */
    suspend fun fetchFishVoices(provider: SpeechProviderSetting, apiKey: String): FishVoiceList {
        if (apiKey.isBlank()) {
            throw SpeechFailure(
                SpeechErrorCode.CONFIGURATION,
                AppStrings.get(
                    R.string.character_voice_error_api_key_missing,
                    "请先在模型提供商页填写该语音供应商的 API Key",
                ),
            )
        }
        return withContext(Dispatchers.IO) {
            val response = try {
                SpeechHttp.client.newCall(fishVoiceListRequest(provider, apiKey)).execute()
            } catch (error: IOException) {
                throw SpeechFailure(
                    SpeechErrorCode.NETWORK,
                    AppStrings.get(R.string.character_voice_error_network, "无法连接语音服务，请检查网络"),
                )
            }
            response.use {
                val bodyText = runCatching { response.body.string() }.getOrDefault("")
                if (!response.isSuccessful) {
                    throw fishVoiceListFailure(response.code, bodyText, apiKey)
                }
                parseFishVoiceList(bodyText)
            }
        }
    }

    fun mimoTtsRequest(
        provider: SpeechProviderSetting,
        apiKey: String,
        text: String,
        voiceValue: String,
        style: String = MIMO_STYLE,
    ): Request = buildMimoTtsRequest(
        MimoTtsConfig(
            baseUrl = mimoBase(provider.baseUrl),
            voice = voiceValue,
            style = style,
            model = SpeechProviderSetting.mimoModelForSource(
                configuredModel = provider.model,
                samplePerRequest = voiceValue.startsWith("data:"),
            ),
        ),
        apiKey,
        text,
    )

    fun bailianTtsRequest(provider: SpeechProviderSetting, apiKey: String, text: String, voiceId: String): Request {
        val endpoint = bailianBaseUrl(provider.baseUrl)
        return SpeechHttp.jsonRequest(
            endpoint + "/api/v1/services/aigc/multimodal-generation/generation",
            apiKey,
            JSONObject()
                .put("model", provider.model.trim().ifEmpty { SpeechProviderSetting.BAILIAN_DEFAULT_MODEL })
                .put(
                    "input",
                    JSONObject()
                        .put("text", text)
                        .put("voice", voiceId.trim())
                        .put("language_type", "Auto"),
                ),
        ).build()
    }

    /**
     * 百炼声音复刻：按官方现行文档，Qwen-Omni/Realtime 目标模型支持 Data URL
     * （base64）提交音频；LiveTranslate 只接受公网 URL。这里提交 Data URL，
     * 若目标模型不支持会原样透传服务端错误，UI 引导改用已有 voice_id。
     */
    fun bailianEnrollRequest(
        provider: SpeechProviderSetting,
        apiKey: String,
        sampleBytes: ByteArray,
        mimeType: String,
        transcript: String,
        preferredName: String,
    ): Request {
        val endpoint = bailianBaseUrl(provider.baseUrl)
        val safeName = preferredName.filter {
            it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_'
        }
            .take(16)
            .ifBlank { "coingvoice" }
        val dataUrl = "data:$mimeType;base64," + Base64.getEncoder().encodeToString(sampleBytes)
        val input = JSONObject()
            .put("action", "create")
            .put("target_model", provider.model.trim().ifEmpty { SpeechProviderSetting.BAILIAN_DEFAULT_MODEL })
            .put("preferred_name", safeName)
            .put("audio", JSONObject().put("data", dataUrl))
        if (transcript.isNotBlank()) input.put("text", transcript.trim())
        return SpeechHttp.jsonRequest(
            endpoint + "/api/v1/services/audio/tts/customization",
            apiKey,
            JSONObject()
                .put("model", "qwen-voice-enrollment")
                .put("input", input),
        ).build()
    }

    fun openAiCompatibleTtsRequest(
        provider: SpeechProviderSetting,
        apiKey: String,
        text: String,
        voiceId: String,
    ): Request = SpeechHttp.jsonRequest(
        openAiBase(provider.baseUrl) + "/audio/speech",
        apiKey,
        JSONObject()
            .put("model", provider.model.trim().ifEmpty { SpeechProviderSetting.OPENAI_DEFAULT_MODEL })
            .put("input", text)
            .put("voice", voiceId.trim())
            .put("response_format", "mp3"),
    ).build()

    fun sampleDataUrl(sampleBytes: ByteArray, mimeType: String): String =
        "data:$mimeType;base64," + Base64.getEncoder().encodeToString(sampleBytes)

    /** 返回可直接展示的短句测试请求，UI 按钮旁会注明可能计费。 */
    fun testRequest(provider: SpeechProviderSetting, apiKey: String, voiceId: String): Request =
        synthesisRequest(
            provider = testProvider(provider),
            apiKey = apiKey,
            text = TEST_TEXT,
            voiceId = voiceId.ifBlank { SpeechProviderSetting.defaultTestVoice(provider.protocol) },
            sampleBytes = null,
            sampleMimeType = "",
        )

    /** 测试连接前把克隆模型切到非 clone 模型，避免用克隆模型配预置音色必败。 */
    fun testProvider(provider: SpeechProviderSetting): SpeechProviderSetting = when (provider.protocol) {
        SpeechProtocol.MIMO -> provider.copy(
            model = SpeechProviderSetting.mimoModelForSource(provider.model, samplePerRequest = false),
        )
        else -> provider
    }

    /** 测不了就返回明确原因（三语），UI 不发注定失败的请求。 */
    fun testConnectionBlockedReason(provider: SpeechProviderSetting): String? =
        if (provider.protocol == SpeechProtocol.FISH && provider.voice.isBlank()) {
            AppStrings.get(
                R.string.voice_provider_test_fish_voice_required,
                "请先填写 Fish 的默认音色 / reference ID 再测试连接",
            )
        } else {
            null
        }

    fun synthesisRequest(
        provider: SpeechProviderSetting,
        apiKey: String,
        text: String,
        voiceId: String,
        sampleBytes: ByteArray?,
        sampleMimeType: String,
        style: String = MIMO_STYLE,
    ): Request = when (provider.protocol) {
        SpeechProtocol.FISH -> fishTtsRequest(provider, apiKey, text, voiceId)
        SpeechProtocol.MIMO -> {
            val voiceValue = if (sampleBytes != null) sampleDataUrl(sampleBytes, sampleMimeType) else voiceId
            mimoTtsRequest(provider, apiKey, text, voiceValue, style)
        }
        SpeechProtocol.BAILIAN -> bailianTtsRequest(provider, apiKey, text, voiceId)
        SpeechProtocol.OPENAI_COMPATIBLE -> openAiCompatibleTtsRequest(provider, apiKey, text, voiceId)
    }

    /** 合成并返回可播放音频字节（mp3/wav/pcm16 视协议而定）。一次有界尝试，不自动重试。 */
    suspend fun synthesize(
        provider: SpeechProviderSetting,
        apiKey: String,
        text: String,
        voiceId: String,
        sampleBytes: ByteArray? = null,
        sampleMimeType: String = "",
        style: String = MIMO_STYLE,
    ): ByteArray {
        if (apiKey.isBlank()) {
            throw SpeechFailure(
                SpeechErrorCode.CONFIGURATION,
                AppStrings.get(
                    R.string.character_voice_error_api_key_missing,
                    "请先在模型提供商页填写该语音供应商的 API Key",
                ),
            )
        }
        val request = synthesisRequest(provider, apiKey, text, voiceId, sampleBytes, sampleMimeType, style)
        return withTransientRetry {
            when (provider.protocol) {
            SpeechProtocol.MIMO -> synthesizeMimoBytes(request)
            SpeechProtocol.BAILIAN -> synthesizeBailian(request)
            SpeechProtocol.FISH, SpeechProtocol.OPENAI_COMPATIBLE -> SpeechHttp.read(request) { response ->
                val bytes = response.body.bytes()
                if (bytes.isEmpty()) {
                    throw SpeechFailure(
                        SpeechErrorCode.PROTOCOL,
                        AppStrings.get(R.string.character_voice_error_no_audio, "语音服务未返回音频数据"),
                    )
                }
                bytes
            }
            }
        }
    }

    /** 瞬时失败（400/429/5xx）自动有界重试一次：短延迟、同请求同模型，不切付费模型。 */
    internal fun shouldRetryTransient(failure: SpeechFailure): Boolean {
        val status = failure.httpStatus ?: return false
        return status == 400 || status == 429 || status in 500..599
    }

    internal suspend fun <T> withTransientRetry(
        delayMs: Long = 800L,
        block: suspend () -> T,
    ): T {
        return try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: SpeechFailure) {
            if (!shouldRetryTransient(failure)) throw failure
            delay(delayMs)
            block()
        }
    }

    private suspend fun synthesizeMimoBytes(request: Request): ByteArray {
        val out = ByteArrayOutputStream()
        val decoder = MimoTtsDecoder(out::write)
        SpeechHttp.read(request) { response ->
            readSpeechEvents(response) { _, data -> decoder.event(data) }
            decoder.end()
        }
        val pcm = out.toByteArray()
        if (pcm.isEmpty()) {
            throw SpeechFailure(
                SpeechErrorCode.PROTOCOL,
                AppStrings.get(R.string.character_voice_error_mimo_no_audio, "MiMo 未返回语音数据"),
            )
        }
        return pcm16ToWav(pcm, sampleRate = 24_000)
    }

    private suspend fun synthesizeBailian(request: Request): ByteArray {
        val json = SpeechHttp.json(request)
        if (json.optString("code").isNotBlank() || json.optInt("status_code", 200) != 200) {
            throw SpeechFailure(
                SpeechErrorCode.SERVER,
                AppStrings.get(
                    R.string.character_voice_error_bailian_failed,
                    "百炼语音合成失败：%1\$s",
                    json.optString("message").take(200),
                ),
            )
        }
        val output = json.optJSONObject("output") ?: throw SpeechFailure(
            SpeechErrorCode.PROTOCOL,
            AppStrings.get(R.string.character_voice_error_bailian_no_audio, "百炼未返回语音数据"),
        )
        val audio = output.optJSONObject("audio")
        val data = audio?.optString("data").orEmpty()
        if (data.isNotBlank()) {
            return runCatching { Base64.getDecoder().decode(data) }.getOrElse {
                throw SpeechFailure(
                    SpeechErrorCode.PROTOCOL,
                    AppStrings.get(R.string.character_voice_error_bailian_audio_invalid, "百炼音频编码无效"),
                )
            }
        }
        val url = audio?.optString("url").orEmpty()
        if (url.startsWith("https://") || url.startsWith("http://")) {
            val download = Request.Builder().url(url).get().build()
            return SpeechHttp.read(download) { response -> response.body.bytes() }
        }
        throw SpeechFailure(
            SpeechErrorCode.PROTOCOL,
            AppStrings.get(R.string.character_voice_error_bailian_no_audio, "百炼未返回语音数据"),
        )
    }

    /** 克隆一次有界请求；非 2xx 原样透传服务端错误文本（最多 300 字，不含凭据）。 */
    suspend fun executeClone(
        request: Request,
        protocol: SpeechProtocol,
        apiKey: String = "",
    ): String = withContext(Dispatchers.IO) {
        val response = try {
            SpeechHttp.client.newCall(request).execute()
        } catch (error: IOException) {
            throw SpeechFailure(
                SpeechErrorCode.NETWORK,
                AppStrings.get(R.string.character_voice_error_network, "无法连接语音服务，请检查网络"),
            )
        }
        response.use {
            val bodyText = runCatching { response.body.string() }.getOrDefault("")
            if (!response.isSuccessful) {
                val detail = redactKey(extractServerMessage(bodyText), apiKey)
                val prefix = when (protocol) {
                    SpeechProtocol.FISH -> AppStrings.get(
                        R.string.character_voice_error_fish_clone_rejected, "Fish 建克隆被拒",
                    )
                    SpeechProtocol.BAILIAN -> AppStrings.get(
                        R.string.character_voice_error_bailian_enroll_rejected, "百炼建音色被拒",
                    )
                    else -> AppStrings.get(R.string.character_voice_error_clone_failed, "建克隆失败")
                }
                throw SpeechFailure(
                    when (response.code) {
                        401, 403 -> SpeechErrorCode.AUTHENTICATION
                        429 -> SpeechErrorCode.RATE_LIMITED
                        else -> SpeechErrorCode.SERVER
                    },
                    if (detail.isBlank()) {
                        AppStrings.get(
                            R.string.character_voice_error_clone_http,
                            "%1\$s（HTTP %2\$d）",
                            prefix,
                            response.code,
                        )
                    } else {
                        AppStrings.get(
                            R.string.character_voice_error_clone_http_detail,
                            "%1\$s：%2\$s",
                            prefix,
                            detail,
                        )
                    },
                )
            }
            val parsed = runCatching { JSONObject(bodyText) }.getOrNull()
            when (protocol) {
                SpeechProtocol.FISH -> parsed?.optString("id").orEmpty().ifBlank {
                    parsed?.optString("_id").orEmpty()
                }
                SpeechProtocol.BAILIAN -> parsed?.optJSONObject("output")?.optString("voice").orEmpty()
                else -> ""
            }.ifBlank {
                throw SpeechFailure(
                    SpeechErrorCode.PROTOCOL,
                    AppStrings.get(R.string.character_voice_error_clone_no_voice_id, "建克隆响应缺少音色 ID"),
                )
            }
        }
    }

    fun redactKey(text: String, apiKey: String): String {
        if (apiKey.isBlank()) return text
        val candidates = listOf(apiKey, apiKey.trim())
            .filter { it.isNotBlank() }
            .distinct()
            .sortedByDescending { it.length }
        return candidates.fold(text) { acc, candidate -> acc.replace(candidate, "***") }
    }

    internal fun extractServerMessage(body: String): String {
        if (body.isBlank()) return ""
        val parsed = runCatching { JSONObject(body) }.getOrNull()
        val message = parsed?.optString("message").orEmpty().ifBlank {
            parsed?.optString("msg").orEmpty()
        }.ifBlank {
            parsed?.optJSONObject("error")?.optString("message").orEmpty()
        }
        return (message.ifBlank { body }).replace(Regex("\\s+"), " ").take(300)
    }

    /** MiMo 流式返回裸 PCM16LE，落盘为 WAV 便于系统播放器与时长读取。 */
    internal fun pcm16ToWav(pcm: ByteArray, sampleRate: Int, channels: Int = 1): ByteArray {
        val byteRate = sampleRate * channels * 2
        val out = ByteArrayOutputStream(pcm.size + 44)
        fun le32(value: Int) {
            out.write(value and 0xFF)
            out.write((value shr 8) and 0xFF)
            out.write((value shr 16) and 0xFF)
            out.write((value shr 24) and 0xFF)
        }
        fun le16(value: Int) {
            out.write(value and 0xFF)
            out.write((value shr 8) and 0xFF)
        }
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        le32(36 + pcm.size)
        out.write("WAVE".toByteArray(Charsets.US_ASCII))
        out.write("fmt ".toByteArray(Charsets.US_ASCII))
        le32(16)
        le16(1)
        le16(channels)
        le32(sampleRate)
        le32(byteRate)
        le16(channels * 2)
        le16(16)
        out.write("data".toByteArray(Charsets.US_ASCII))
        le32(pcm.size)
        out.write(pcm)
        return out.toByteArray()
    }

    fun mimeTypeFor(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "wav" -> "audio/wav"
        "m4a" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        else -> "audio/mpeg"
    }
}
