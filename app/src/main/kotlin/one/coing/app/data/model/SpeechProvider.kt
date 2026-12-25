package one.coing.app.data.model

import one.coing.app.R
import one.coing.app.core.AppStrings

/**
 * 角色语音供应商协议。四选一：Fish 协议、MiMo 协议、百炼（DashScope）协议、
 * OpenAI 兼容 `/audio/speech`。协议决定请求构造与可用的音色来源。
 */
internal enum class SpeechProtocol(val wireValue: String) {
    FISH("fish"),
    MIMO("mimo"),
    BAILIAN("bailian"),
    OPENAI_COMPATIBLE("openai_compatible");

    companion object {
        fun fromWireValue(value: String?): SpeechProtocol =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) }
                ?: OPENAI_COMPATIBLE
    }
}

/** 角色绑定音色的三种来源；样本随请求仅 MiMo 等支持无持久音色 ID 的协议可用。 */
internal enum class VoiceSource(val wireValue: String) {
    UPLOAD_CLONE("upload_clone"),
    EXISTING_VOICE_ID("existing"),
    SAMPLE_PER_REQUEST("sample_per_request");

    companion object {
        fun fromWireValue(value: String?): VoiceSource =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) }
                ?: EXISTING_VOICE_ID
    }
}

internal data class SpeechProviderSetting(
    val id: String,
    val name: String,
    val protocol: SpeechProtocol,
    val baseUrl: String,
    val model: String,
    val voice: String = "",
    val isEnabled: Boolean = false,
    val isBuiltIn: Boolean = false,
    val isSeeded: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = 0L,
    val hasApiKey: Boolean = false,
) {
    val displayApiKeySummary: String
        get() = if (hasApiKey) {
            AppStrings.get(R.string.voice_provider_key_filled, "已填写")
        } else {
            AppStrings.get(R.string.voice_provider_key_missing, "未填写")
        }

    companion object {
        const val FISH_DEFAULT_MODEL = "s3-pro-free"
        const val FISH_LEGACY_MODEL = "s2.1-pro-free"
        const val FISH_DEFAULT_BASE_URL = "https://api.fish.audio"
        const val MIMO_DEFAULT_MODEL = "mimo-v2.5-tts-voiceclone"
        const val MIMO_NON_CLONE_MODEL = "mimo-v2.5-tts"
        const val MIMO_DEFAULT_VOICE = "mimo_default"
        const val MIMO_DEFAULT_BASE_URL = "https://api.xiaomimimo.com/v1"
        const val BAILIAN_DEFAULT_MODEL = "qwen-audio-3.0-tts-flash"
        const val BAILIAN_DEFAULT_BASE_URL = "https://dashscope.aliyuncs.com"
        const val BAILIAN_DEFAULT_VOICE = "Cherry"
        const val OPENAI_DEFAULT_MODEL = "gpt-4o-mini-tts"
        const val OPENAI_DEFAULT_BASE_URL = "https://api.openai.com/v1"
        const val OPENAI_DEFAULT_VOICE = "alloy"

        fun modelsFor(protocol: SpeechProtocol): List<String> = when (protocol) {
            SpeechProtocol.FISH -> listOf(FISH_DEFAULT_MODEL, FISH_LEGACY_MODEL)
            SpeechProtocol.MIMO -> listOf(MIMO_DEFAULT_MODEL, "mimo-v2.5-tts")
            SpeechProtocol.BAILIAN -> listOf(BAILIAN_DEFAULT_MODEL)
            SpeechProtocol.OPENAI_COMPATIBLE -> listOf(OPENAI_DEFAULT_MODEL, "tts-1", "tts-1-hd")
        }

        fun defaultBaseUrl(protocol: SpeechProtocol): String = when (protocol) {
            SpeechProtocol.FISH -> FISH_DEFAULT_BASE_URL
            SpeechProtocol.MIMO -> MIMO_DEFAULT_BASE_URL
            SpeechProtocol.BAILIAN -> BAILIAN_DEFAULT_BASE_URL
            SpeechProtocol.OPENAI_COMPATIBLE -> OPENAI_DEFAULT_BASE_URL
        }

        fun defaultModel(protocol: SpeechProtocol): String = when (protocol) {
            SpeechProtocol.FISH -> FISH_DEFAULT_MODEL
            SpeechProtocol.MIMO -> MIMO_DEFAULT_MODEL
            SpeechProtocol.BAILIAN -> BAILIAN_DEFAULT_MODEL
            SpeechProtocol.OPENAI_COMPATIBLE -> OPENAI_DEFAULT_MODEL
        }

        /**
         * 测试连接使用的默认音色。Fish 需要用户提供公开 reference_id（没有通用免费默认值），
         * 返回空串时界面应明确提示先填写音色 ID 而不是发送必败请求。
         */
        fun defaultTestVoice(protocol: SpeechProtocol): String = when (protocol) {
            SpeechProtocol.FISH -> ""
            SpeechProtocol.MIMO -> MIMO_DEFAULT_VOICE
            SpeechProtocol.BAILIAN -> BAILIAN_DEFAULT_VOICE
            SpeechProtocol.OPENAI_COMPATIBLE -> OPENAI_DEFAULT_VOICE
        }

        /** 测试连接使用的模型：MiMo 克隆模型必须用非 clone 模型 + 预置音色测试。 */
        fun defaultTestModel(protocol: SpeechProtocol): String = when (protocol) {
            SpeechProtocol.MIMO -> MIMO_NON_CLONE_MODEL
            else -> defaultModel(protocol)
        }

        /**
         * MiMo 模型与音色来源联动：样本随请求必须用 voiceclone 模型；
         * 已有音色 ID 不能配 voiceclone 模型，配置了非 clone 模型则尊重配置。
         */
        fun mimoModelForSource(configuredModel: String, samplePerRequest: Boolean): String {
            val trimmed = configuredModel.trim()
            return if (samplePerRequest) {
                if (trimmed.contains("voiceclone", ignoreCase = true)) trimmed else MIMO_DEFAULT_MODEL
            } else {
                if (trimmed.isBlank() || trimmed.contains("voiceclone", ignoreCase = true)) {
                    MIMO_NON_CLONE_MODEL
                } else {
                    trimmed
                }
            }
        }
    }
}

/** 视频分类只做供应商登记；生成接入后续版本，界面明示未接入。 */
internal data class VideoProviderSetting(
    val id: String,
    val name: String,
    val baseUrl: String,
    val model: String = "",
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val isSeeded: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = 0L,
    val hasApiKey: Boolean = false,
) {
    val displayApiKeySummary: String
        get() = if (hasApiKey) {
            AppStrings.get(R.string.voice_provider_key_filled, "已填写")
        } else {
            AppStrings.get(R.string.voice_provider_key_missing, "未填写")
        }
}
