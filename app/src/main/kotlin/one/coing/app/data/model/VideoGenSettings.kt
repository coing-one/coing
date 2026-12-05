/*
 * Ported in part from BLACK-BIRTHDAY/Eta (https://github.com/BLACK-BIRTHDAY/Eta),
 * commit 77362f3597 "feat(media,mcp): add video generation support",
 * file data/model/VideoGenSettings.kt. Original work Copyright (C) the
 * BLACK-BIRTHDAY/Eta contributors and Mangi-11 (Eta upstream). Licensed under
 * the GNU General Public License v3.0; see LICENSE and
 * docs/THIRD_PARTY_NOTICES.md.
 * Adaptations for coing: package renamed to one.coing.app; the GFLOW MCP
 * backend is not ported (coing only ships the Google Gemini/Veo route), so
 * the GFLOW presets and MCP connection fields are dropped.
 */
package one.coing.app.data.model

import kotlinx.serialization.Serializable

@Serializable
internal enum class VideoGenBackend(
    val wireValue: String,
    val displayLabel: String,
) {
    GEMINI("gemini", "Google Gemini");

    companion object {
        fun fromWireValue(value: String?): VideoGenBackend =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: GEMINI
    }
}

@Serializable
internal enum class VideoGenAspectRatio(
    val wireValue: String,
    val displayLabel: String,
) {
    LANDSCAPE_16_9("16:9", "16:9 横屏"),
    PORTRAIT_9_16("9:16", "9:16 竖屏");

    companion object {
        fun fromWireValue(value: String?): VideoGenAspectRatio {
            val normalized = value?.trim()?.lowercase() ?: return LANDSCAPE_16_9
            return entries.firstOrNull { it.wireValue == normalized } ?: LANDSCAPE_16_9
        }
    }
}

@Serializable
internal enum class VideoGenResolution(
    val wireValue: String,
    val displayLabel: String,
) {
    P360("360p", "360p 标准"),
    P720("720p", "720p 高清"),
    P1080("1080p", "1080p 超清"),
    P4K("4k", "4K 极清");

    companion object {
        fun fromWireValue(value: String?): VideoGenResolution {
            val normalized = value?.trim()?.lowercase() ?: return P720
            return when (normalized) {
                "360p", "360" -> P360
                "720p", "720" -> P720
                "1080p", "1080" -> P1080
                "4k", "2160p", "2160" -> P4K
                else -> P720
            }
        }
    }
}

internal data class VideoGenModelPreset(
    val id: String,
    val label: String,
    val note: String,
    val supportedDurations: List<Int>,
    val defaultDurationSec: Int,
    val supportedResolutions: List<VideoGenResolution>,
    val maxReferenceImages: Int,
    val supportsEdit: Boolean,
    val supportsExtend: Boolean = true,
    val supportsChain: Boolean = true,
    val supportsEndFrame: Boolean = true,
    val supportsUpscale: Boolean = true,
    val supportsAssemble: Boolean = true,
    val nativeGenerateResolutions: List<VideoGenResolution> = supportedResolutions,
    val sendsNativeResolutionParam: Boolean = nativeGenerateResolutions.size > 1,
) {
    fun clampDuration(requested: Int): Int {
        if (supportedDurations.isEmpty()) return requested.coerceIn(3, 15)
        if (requested in supportedDurations) return requested
        return supportedDurations.minWithOrNull(
            compareBy<Int> { kotlin.math.abs(it - requested) }
                .thenBy { kotlin.math.abs(it - defaultDurationSec) },
        ) ?: defaultDurationSec
    }

    fun clampResolution(requested: VideoGenResolution): VideoGenResolution =
        if (requested in supportedResolutions) requested else supportedResolutions.first()

    fun nativeGenerateResolution(requested: VideoGenResolution): VideoGenResolution {
        val clamped = clampResolution(requested)
        return if (clamped in nativeGenerateResolutions) clamped else nativeGenerateResolutions.first()
    }

    fun requiresAutoUpscale(requested: VideoGenResolution): Boolean {
        val clamped = clampResolution(requested)
        return supportsUpscale && clamped !in nativeGenerateResolutions
    }

    val supportsResolutionParam: Boolean
        get() = supportedResolutions.size > 1
}

internal object VideoGenModelPresets {
    val GEMINI: List<VideoGenModelPreset> = listOf(
        VideoGenModelPreset(
            id = "gemini-omni-1.2-flash",
            label = "Gemini Omni 1.2 Flash",
            note = "Google Gemini 全能视频主力 · 3~15 秒、360p~4K、最多 7 张参考图、支持编辑与续写",
            supportedDurations = (3..15).toList(),
            defaultDurationSec = 5,
            supportedResolutions = listOf(
                VideoGenResolution.P720,
                VideoGenResolution.P1080,
                VideoGenResolution.P4K,
                VideoGenResolution.P360,
            ),
            maxReferenceImages = 7,
            supportsEdit = true,
            supportsExtend = true,
            supportsChain = false,
            supportsEndFrame = false,
            supportsUpscale = false,
            supportsAssemble = false,
        ),
        VideoGenModelPreset(
            id = "gemini-omni-1.1-flash",
            label = "Gemini Omni 1.1 Flash",
            note = "Google Gemini 全能视频 · 3~10 秒、360p~4K、最多 7 张参考图、支持编辑与续写",
            supportedDurations = (3..10).toList(),
            defaultDurationSec = 5,
            supportedResolutions = listOf(
                VideoGenResolution.P720,
                VideoGenResolution.P1080,
                VideoGenResolution.P4K,
                VideoGenResolution.P360,
            ),
            maxReferenceImages = 7,
            supportsEdit = true,
            supportsExtend = true,
            supportsChain = false,
            supportsEndFrame = false,
            supportsUpscale = false,
            supportsAssemble = false,
        ),
        VideoGenModelPreset(
            id = "veo-3.1-generate-preview",
            label = "Veo 3.1",
            note = "Google Veo 3.1 · 4/6/8 秒、720p/1080p/4K、支持首尾帧与最多 3 张参考图",
            supportedDurations = listOf(4, 6, 8),
            defaultDurationSec = 6,
            supportedResolutions = listOf(
                VideoGenResolution.P720,
                VideoGenResolution.P1080,
                VideoGenResolution.P4K,
            ),
            maxReferenceImages = 3,
            supportsEdit = false,
            supportsExtend = false,
            supportsChain = false,
            supportsEndFrame = true,
            supportsUpscale = false,
            supportsAssemble = false,
        ),
        VideoGenModelPreset(
            id = "veo-3.1-fast-generate-preview",
            label = "Veo 3.1 Fast",
            note = "Google Veo 3.1 极速版 · 4/6/8 秒、720p/1080p/4K、支持首尾帧与最多 3 张参考图",
            supportedDurations = listOf(4, 6, 8),
            defaultDurationSec = 6,
            supportedResolutions = listOf(
                VideoGenResolution.P720,
                VideoGenResolution.P1080,
                VideoGenResolution.P4K,
            ),
            maxReferenceImages = 3,
            supportsEdit = false,
            supportsExtend = false,
            supportsChain = false,
            supportsEndFrame = true,
            supportsUpscale = false,
            supportsAssemble = false,
        ),
    )

    fun forBackend(backend: VideoGenBackend): List<VideoGenModelPreset> = when (backend) {
        VideoGenBackend.GEMINI -> GEMINI
    }

    fun resolveCapability(backend: VideoGenBackend, model: String): VideoGenModelPreset {
        val trimmed = model.trim()
        val normalized = trimmed.lowercase().removePrefix("models/")
        val presets = forBackend(backend)
        presets.firstOrNull { it.id.equals(normalized, ignoreCase = true) }?.let { return it }
        return when {
            normalized.contains("omni") -> {
                val base = if (normalized.contains("1.1")) GEMINI[1] else GEMINI[0]
                base.copy(
                    id = trimmed.ifEmpty { GeminiVideoConfig.DEFAULT_MODEL },
                    label = trimmed.ifEmpty { base.label },
                )
            }
            normalized.contains("veo") -> GEMINI[2].copy(
                id = trimmed,
                label = trimmed,
                note = "Google Gemini Veo 自定义模型",
            )
            else -> VideoGenModelPreset(
                id = trimmed.ifEmpty { GeminiVideoConfig.DEFAULT_MODEL },
                label = trimmed.ifEmpty { GeminiVideoConfig.DEFAULT_MODEL },
                note = "Google Gemini 自定义视频模型",
                supportedDurations = (3..15).toList(),
                defaultDurationSec = 5,
                supportedResolutions = listOf(
                    VideoGenResolution.P720,
                    VideoGenResolution.P1080,
                    VideoGenResolution.P4K,
                    VideoGenResolution.P360,
                ),
                maxReferenceImages = 7,
                supportsEdit = true,
                supportsExtend = true,
                supportsChain = false,
                supportsEndFrame = true,
                supportsUpscale = false,
                supportsAssemble = false,
            )
        }
    }
}

@Serializable
internal data class GeminiVideoConfig(
    /** 为空时自动匹配首个非 OAuth 且已填写 API Key 的 Gemini 服务商；显式设为 [ImageGenSettings.STANDALONE_LINK_ID] 表示独立配置。 */
    val linkedProviderId: String = "",
    val model: String = DEFAULT_MODEL,
    val baseUrl: String = "",
) {
    companion object {
        const val DEFAULT_MODEL = "gemini-omni-1.2-flash"
    }
}

@Serializable
internal data class VideoGenSettings(
    val enabled: Boolean = false,
    val backend: VideoGenBackend = VideoGenBackend.GEMINI,
    val defaultAspectRatio: VideoGenAspectRatio = VideoGenAspectRatio.LANDSCAPE_16_9,
    val defaultDurationSec: Int = 5,
    val defaultResolution: VideoGenResolution = VideoGenResolution.P720,
    val gemini: GeminiVideoConfig = GeminiVideoConfig(),
)

/** 解析后的只读视频生成运行时配置（Google Gemini/Veo 单后端）。 */
internal data class VideoGenRuntimeConfig(
    val enabled: Boolean,
    val backend: VideoGenBackend = VideoGenBackend.GEMINI,
    val model: String = GeminiVideoConfig.DEFAULT_MODEL,
    /** Gemini API 根地址（AI Studio 风格端点，与生图 Gemini 通道同源）。 */
    val endpointUrl: String = "",
    val apiKey: String = "",
    val customHeaders: List<CustomHeader> = emptyList(),
    val defaultAspectRatio: VideoGenAspectRatio = VideoGenAspectRatio.LANDSCAPE_16_9,
    val defaultDurationSec: Int = 5,
    val defaultResolution: VideoGenResolution = VideoGenResolution.P720,
    val linkedProviderId: String? = null,
    val linkedProviderName: String? = null,
) {
    val capability: VideoGenModelPreset
        get() = VideoGenModelPresets.resolveCapability(backend, model)

    val effectiveDefaultDurationSec: Int
        get() = capability.clampDuration(defaultDurationSec)

    val effectiveDefaultResolution: VideoGenResolution
        get() = capability.clampResolution(defaultResolution)

    val isReady: Boolean
        get() = enabled && endpointUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()

    override fun toString(): String =
        "VideoGenRuntimeConfig(enabled=$enabled, backend=${backend.wireValue}, model=$model, ready=$isReady)"
}
