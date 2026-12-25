package one.coing.app.agent.voice.character

import android.content.Context
import one.coing.app.R
import one.coing.app.agent.voice.audio.SpeechErrorCode
import one.coing.app.agent.voice.audio.SpeechFailure
import one.coing.app.core.AppStrings
import one.coing.app.data.model.SpeechProviderSetting
import one.coing.app.data.model.SpeechProtocol

/**
 * 角色音色克隆：一次有界尝试，失败即停并原样透传服务端原因。
 * 不做自动重试，避免免费账号额度 0/0 时反复请求。
 */
internal object CharacterVoiceCloner {
    suspend fun clone(
        context: Context,
        provider: SpeechProviderSetting,
        apiKey: String,
        samplePath: String,
        transcript: String,
        characterName: String,
    ): String {
        if (!CharacterVoiceProtocol.supportsUploadClone(provider.protocol)) {
            throw SpeechFailure(
                SpeechErrorCode.CONFIGURATION,
                AppStrings.get(
                    R.string.character_voice_error_clone_unsupported,
                    "该供应商不支持上传样本建克隆，请改填已有音色 ID 或样本随请求",
                ),
            )
        }
        if (apiKey.isBlank()) {
            throw SpeechFailure(
                SpeechErrorCode.CONFIGURATION,
                AppStrings.get(
                    R.string.character_voice_error_api_key_missing,
                    "请先在模型提供商页填写该语音供应商的 API Key",
                ),
            )
        }
        val sample = VoiceSampleStore.read(context, samplePath)
        val bytes = sample.bytes ?: throw SpeechFailure(
            SpeechErrorCode.CONFIGURATION,
            if (sample.error == VoiceSampleError.TOO_LARGE) {
                AppStrings.get(
                    R.string.character_voice_error_sample_too_large,
                    "样本文件超过 10 MB 限制，请换一个文件",
                )
            } else {
                AppStrings.get(
                    R.string.character_voice_error_sample_missing,
                    "样本文件不存在，请重新选择音频",
                )
            },
        )
        val mime = VoiceSampleStore.mimeType(samplePath)
        val fileName = samplePath.substringAfterLast('/').ifBlank { "sample.mp3" }
        val request = when (provider.protocol) {
            SpeechProtocol.FISH -> CharacterVoiceProtocol.fishCloneRequest(
                provider = provider,
                apiKey = apiKey,
                sampleBytes = bytes,
                fileName = fileName,
                mimeType = mime,
                transcript = transcript,
                title = characterName,
            )
            SpeechProtocol.BAILIAN -> CharacterVoiceProtocol.bailianEnrollRequest(
                provider = provider,
                apiKey = apiKey,
                sampleBytes = bytes,
                mimeType = mime,
                transcript = transcript,
                preferredName = characterName,
            )
            else -> throw SpeechFailure(
                SpeechErrorCode.CONFIGURATION,
                AppStrings.get(
                    R.string.character_voice_error_clone_unsupported,
                    "该供应商不支持上传样本建克隆，请改填已有音色 ID 或样本随请求",
                ),
            )
        }
        return CharacterVoiceProtocol.executeClone(request, provider.protocol, apiKey)
    }
}
