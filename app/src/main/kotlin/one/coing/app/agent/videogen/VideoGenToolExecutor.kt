/*
 * Adapted from BLACK-BIRTHDAY/Eta (https://github.com/BLACK-BIRTHDAY/Eta),
 * commit 77362f3597 "feat(media,mcp): add video generation support",
 * file agent/videogen/VideoGenToolExecutor.kt (Gemini generate / edit /
 * extend paths and reference-image resolution discipline).
 * Original work Copyright (C) the BLACK-BIRTHDAY/Eta contributors and
 * Mangi-11 (Eta upstream). Licensed under the GNU General Public License
 * v3.0; see LICENSE and docs/THIRD_PARTY_NOTICES.md.
 * Adaptations for coing:
 * - package renamed to one.coing.app; the GFLOW MCP backend and its
 *   upscale / assemble / chain actions are not ported (Gemini/Veo only);
 * - generated videos are committed into filesDir/sent_media/ and returned
 *   through ToolResult.command as a MediaMessagePayload, so the run
 *   projector converts the tool entry in place into a standalone video
 *   message (stage-5 channel) instead of upstream's activity card;
 * - one call delivers exactly one video message; source_video resolves
 *   "latest_generated_video" from the conversation's latest video media
 *   message (no separate generated-video store is kept).
 */
package one.coing.app.agent.videogen

import android.content.Context
import one.coing.app.agent.imagegen.GeneratedImageStore
import one.coing.app.agent.imagegen.ImageGenClient
import one.coing.app.agent.imagegen.ImageGenException
import one.coing.app.agent.imagegen.ImageGenInputImage
import one.coing.app.agent.media.MediaMessagePayload
import one.coing.app.agent.media.VideoMediaProbe
import one.coing.app.agent.model.provider.AgentModelClient
import one.coing.app.agent.runtime.AgentRunController
import one.coing.app.core.AndroidAgentLogger
import one.coing.app.core.safeLogType
import one.coing.app.data.db.EtaDatabase
import one.coing.app.data.model.VideoGenAspectRatio
import one.coing.app.data.model.VideoGenResolution
import one.coing.app.data.model.VideoGenRuntimeConfig
import one.coing.app.data.repository.ImageGenSettingsRepository
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/**
 * 执行 `generate_video` 工具调用（Google Gemini / Veo 路线）：
 * 1. 读取视频运行时配置并校验启用状态与凭据；
 * 2. 按当前会话可见历史解析参考图（与生图工具同一白名单纪律）；
 * 3. 调 [GeminiVideoClient] 生成/编辑/续写，下载到缓存临时文件；
 * 4. 原子提交进 `filesDir/sent_media/` 并抽封面帧，通过 `ToolResult.command`
 *    回传 [MediaMessagePayload] 落成独立视频消息；给模型的结果只有元信息，
 *    视频本体不进模型历史。失败或被中断时不落条、不留半成品文件。
 */
internal class VideoGenToolExecutor(
    context: Context,
    private val conversationId: String?,
    private val currentTurnUserImages: () -> List<AgentModelClient.ModelImage>,
    private val runController: AgentRunController,
) {
    private val appContext = context.applicationContext

    private data class ResolvedVideoSource(
        val localFile: File,
        val mimeType: String,
    )

    fun execute(call: AgentModelClient.ToolCall): AgentModelClient.ToolResult {
        runController.throwIfCancelled()
        val args = runCatching { JSONObject(call.argumentsJson) }.getOrElse {
            return failure("INVALID_ARGUMENTS", "视频生成工具参数不是合法的 JSON")
        }
        val action = args.optString("action").trim().lowercase().ifEmpty { "generate" }
        if (action !in SUPPORTED_ACTIONS) {
            return failure(
                "UNSUPPORTED_ACTION",
                "不支持的视频操作：$action（仅支持 generate/edit/extend；超分、拼接与多段串联不在本应用支持范围内）",
            )
        }

        val config = runBlocking { ImageGenSettingsRepository.resolveVideoGenRuntimeConfig(appContext) }
        if (!config.enabled) {
            return failure("VIDEO_GEN_DISABLED", "AI 视频生成功能尚未启用，请前往「设置 → AI 生图 → AI 视频」开启")
        }
        if (config.endpointUrl.isBlank()) {
            return failure("VIDEO_GEN_MISSING_ENDPOINT", "未配置 Google Gemini 视频接口地址，请前往「设置 → AI 生图 → AI 视频」检查或关联 Gemini 服务商")
        }
        if (config.apiKey.isBlank()) {
            return failure("VIDEO_GEN_MISSING_API_KEY", "未配置 Google Gemini 视频 API Key，请前往「设置 → AI 生图 → AI 视频」填写或关联 Gemini 服务商")
        }
        ImageGenSettingsRepository.validateEndpointUrl(config.endpointUrl)?.let { err ->
            return failure("VIDEO_GEN_INVALID_URL", err)
        }

        val effectiveModel = args.optString("model").trim().ifEmpty { config.model }
        val effectiveConfig = config.copy(model = effectiveModel)
        val prompt = args.optString("prompt").trim()
        val aspectArg = args.optString("aspect_ratio").trim()
        val effectiveAspect = if (aspectArg.isNotEmpty()) {
            VideoGenAspectRatio.fromWireValue(aspectArg)
        } else {
            effectiveConfig.defaultAspectRatio
        }
        val rawDuration = if (args.has("duration") && !args.isNull("duration")) {
            args.optInt("duration", 0).takeIf { it > 0 }
        } else {
            null
        }
        val resolutionArg = args.optString("resolution").trim()
        val effectiveResolution = if (resolutionArg.isNotEmpty()) {
            VideoGenResolution.fromWireValue(resolutionArg)
        } else {
            effectiveConfig.effectiveDefaultResolution
        }

        return try {
            when (action) {
                "generate" -> executeGenerate(args, effectiveConfig, prompt, effectiveAspect, rawDuration, effectiveResolution)
                else -> executeEditOrExtend(args, effectiveConfig, action, prompt, aspectArg, rawDuration, resolutionArg)
            }
        } catch (error: GeminiVideoException) {
            AndroidAgentLogger.warn("generate_video gemini failed: action=$action, code=${error.code}, http=${error.httpCode}")
            failure(error.code, error.message)
        } catch (error: ImageGenException) {
            failure(error.code, error.message)
        } catch (throwable: Exception) {
            runController.throwIfCancelled()
            AndroidAgentLogger.warn("generate_video unexpected error: action=$action, type=${throwable.safeLogType()}")
            failure("VIDEO_GEN_ERROR", "视频生成执行失败（${throwable.javaClass.simpleName}）")
        }
    }

    private fun executeGenerate(
        args: JSONObject,
        config: VideoGenRuntimeConfig,
        prompt: String,
        aspect: VideoGenAspectRatio,
        rawDuration: Int?,
        resolution: VideoGenResolution,
    ): AgentModelClient.ToolResult {
        if (prompt.isEmpty()) {
            return failure("EMPTY_PROMPT", "生成视频缺少 prompt 提示词参数")
        }
        val capability = config.capability
        val initialFrameRef = args.optString("initial_frame").trim()
        val endFrameRef = args.optString("end_frame").trim()
        val rawRefs = args.optJSONArray("reference_images")
        val requestedMode = args.optString("mode").trim().lowercase()
        val mode = when {
            requestedMode in setOf("t2v", "i2v", "r2v") -> requestedMode
            initialFrameRef.isNotEmpty() -> "i2v"
            rawRefs != null && rawRefs.length() > 0 -> "r2v"
            else -> "t2v"
        }
        if (mode == "i2v" && initialFrameRef.isEmpty()) {
            return failure("MISSING_INITIAL_FRAME", "i2v（图生视频）模式必须提供 initial_frame 首帧图片")
        }
        if (mode == "r2v" && (rawRefs == null || rawRefs.length() == 0)) {
            return failure("MISSING_REFERENCE_IMAGES", "r2v（参考图生视频）模式必须提供至少 1 张 reference_images")
        }
        if (endFrameRef.isNotEmpty() && !capability.supportsEndFrame) {
            throw GeminiVideoException(
                code = "END_FRAME_UNSUPPORTED",
                message = "当前模型（${config.model}）不支持尾帧（end_frame）参数，请省略尾帧或切换至 Veo 模型",
            )
        }

        val startFrame = initialFrameRef.takeIf { it.isNotEmpty() }?.let(::resolveSingleImageRef)
        val endFrame = endFrameRef.takeIf { it.isNotEmpty() }?.let(::resolveSingleImageRef)
        val refImages = resolveRefImages(rawRefs, capability.maxReferenceImages)

        val clampedDuration = capability.clampDuration(rawDuration ?: config.effectiveDefaultDurationSec)
        val clampedResolution = capability.clampResolution(resolution)
        val connection = GeminiVideoConnection(
            baseUrl = config.endpointUrl,
            apiKey = config.apiKey,
            customHeaders = config.customHeaders,
        )

        val downloaded = GeminiVideoClient.generateVideo(
            connection = connection,
            params = GeminiVideoGenerateParams(
                model = config.model,
                prompt = prompt,
                aspectRatio = aspect.wireValue,
                durationSeconds = clampedDuration,
                resolution = clampedResolution.wireValue,
                count = 1,
                startFrame = startFrame,
                endFrame = endFrame,
                referenceImages = refImages,
            ),
            tempFileFactory = { createTempVideoFile() },
            runController = runController,
        )
        return commitSuccess(
            action = "generate",
            config = config,
            downloaded = downloaded,
        )
    }

    private fun executeEditOrExtend(
        args: JSONObject,
        config: VideoGenRuntimeConfig,
        action: String,
        prompt: String,
        aspectArg: String,
        rawDuration: Int?,
        resolutionArg: String,
    ): AgentModelClient.ToolResult {
        if (prompt.isEmpty()) {
            val label = if (action == "edit") "编辑" else "续写"
            return failure("EMPTY_PROMPT", "${label}视频缺少 prompt 提示词参数")
        }
        val capability = config.capability
        if (action == "edit" && !capability.supportsEdit) {
            return failure(
                code = "VIDEO_EDIT_UNSUPPORTED",
                message = "当前模型（${config.model}）不支持视频编辑，请切换至 Gemini Omni 模型（如 gemini-omni-1.2-flash）",
            )
        }
        if (action == "extend" && !capability.supportsExtend) {
            return failure(
                code = "VIDEO_EXTEND_UNSUPPORTED",
                message = "当前模型（${config.model}）不支持视频续写，请切换至 Gemini Omni 模型（如 gemini-omni-1.2-flash）",
            )
        }
        val sourceRef = args.optString("source_video").trim().ifEmpty { "latest_generated_video" }
        val resolvedSource = resolveVideoSource(sourceRef)
        val refImages = resolveRefImages(args.optJSONArray("reference_images"), capability.maxReferenceImages)

        val explicitAspect = aspectArg.takeIf { it.isNotEmpty() }
            ?.let { VideoGenAspectRatio.fromWireValue(it).wireValue }
        val explicitResolution = resolutionArg.takeIf { it.isNotEmpty() }
            ?.let { capability.clampResolution(VideoGenResolution.fromWireValue(it)).wireValue }
        val effectiveDuration = rawDuration?.let { capability.clampDuration(it) }
            ?: if (action == "extend") config.effectiveDefaultDurationSec else null
        val effectiveAspect = explicitAspect
            ?: if (action == "extend") config.defaultAspectRatio.wireValue else null
        val effectiveResolution = explicitResolution
            ?: if (action == "extend") config.effectiveDefaultResolution.wireValue else null

        val connection = GeminiVideoConnection(
            baseUrl = config.endpointUrl,
            apiKey = config.apiKey,
            customHeaders = config.customHeaders,
        )
        val downloaded = GeminiVideoClient.editOrExtendVideo(
            connection = connection,
            params = GeminiVideoEditOrExtendParams(
                action = action,
                model = config.model,
                prompt = prompt,
                sourceLocalFile = resolvedSource.localFile,
                sourceMimeType = resolvedSource.mimeType,
                referenceImages = refImages,
                aspectRatio = effectiveAspect,
                durationSeconds = effectiveDuration,
                resolution = effectiveResolution,
            ),
            tempFileFactory = { createTempVideoFile() },
            runController = runController,
        )
        return commitSuccess(
            action = action,
            config = config,
            downloaded = downloaded,
        )
    }

    /**
     * 把下载好的视频原子提交进 sent_media 并抽封面帧；只取第一条落成视频消息，
     * 其余临时文件直接清理（单次调用只落一条，与消息通道一对一）。
     */
    private fun commitSuccess(
        action: String,
        config: VideoGenRuntimeConfig,
        downloaded: List<GeminiDownloadedVideo>,
    ): AgentModelClient.ToolResult {
        runController.throwIfCancelled()
        val first = downloaded.firstOrNull()
            ?: return failure("VIDEO_GEN_EMPTY_RESULT", "服务端未返回任何视频")
        try {
            val targetDir = File(appContext.filesDir, SENT_MEDIA_DIR).apply { mkdirs() }
            val extension = extensionForMime(first.mimeType)
            val target = File(targetDir, "${UUID.randomUUID()}.$extension")
            runController.throwIfCancelled()
            try {
                first.tempFile.copyTo(target, overwrite = true)
            } catch (error: Exception) {
                target.delete()
                throw error
            }
            val info = VideoMediaProbe.probe(target)
            if (info == null) {
                target.delete()
                return failure("INVALID_VIDEO", "生成的视频文件无法读取元信息，已丢弃")
            }
            val payload = MediaMessagePayload(
                kind = MediaMessagePayload.KIND_VIDEO,
                filePath = target.absolutePath,
                mimeType = first.mimeType.ifBlank { "video/mp4" },
                width = info.width,
                height = info.height,
                byteSize = target.length(),
                coverPath = info.coverPath,
                durationMs = info.durationMs,
            )
            val resultJson = JSONObject()
                .put("ok", true)
                .put("action", action)
                .put("model", config.model)
                .put("backend", config.backend.wireValue)
                .put("width", payload.width)
                .put("height", payload.height)
                .put("duration_ms", payload.durationMs)
                .put(
                    "note",
                    "视频已作为一条独立的视频消息发送到当前对话并展示给用户（仅供展示，你无法查看视频内容），无需在回复中再次描述或附链接；如需编辑或续写请传 source_video=\"latest_generated_video\"。",
                )
                .toString()
            return AgentModelClient.ToolResult(content = resultJson, command = payload.encode())
        } finally {
            downloaded.forEach { item -> runCatching { item.tempFile.delete() } }
        }
    }

    // ── 参考图解析（与 ImageGenToolExecutor 同一白名单纪律，自包含实现） ──────

    private fun resolveRefImages(
        array: JSONArray?,
        maxCount: Int,
    ): List<ImageGenInputImage> {
        if (array == null || array.length() == 0) return emptyList()
        val images = mutableListOf<ImageGenInputImage>()
        for (i in 0 until array.length()) {
            runController.throwIfCancelled()
            val raw = array.optString(i).trim()
            if (raw.isEmpty()) continue
            images += resolveImageToken(raw)
            if (images.size > maxCount) {
                throw ImageGenException("TOO_MANY_REFERENCE_IMAGES", "当前操作最多支持 $maxCount 张参考图，请减少参考图数量")
            }
        }
        return images
    }

    private fun resolveSingleImageRef(raw: String): ImageGenInputImage {
        val resolved = resolveImageToken(raw.trim())
        return resolved.firstOrNull()
            ?: throw ImageGenException("REFERENCE_IMAGE_NOT_FOUND", "未能解析到有效的参考图片：$raw")
    }

    private fun resolveImageToken(raw: String): List<ImageGenInputImage> {
        if (raw.startsWith("data:", ignoreCase = true)) {
            throw ImageGenException("UNSUPPORTED_REFERENCE_FORMAT", "参考图请传 latest_user_image、latest_generated_image、图片 ID 或有效本地路径，不要内联 data URL")
        }
        return when (raw.lowercase()) {
            "latest_user_image", "user_image", "latest_user_images" -> {
                val userImgs = loadLatestConversationUserImages()
                if (userImgs.isEmpty()) {
                    throw ImageGenException("REFERENCE_IMAGE_NOT_FOUND", "当前会话中未找到用户发送的图片，请先发送图片后再使用")
                }
                userImgs
            }
            "latest_generated_image", "previous_generated_image", "last_generated_image" -> {
                val record = loadLatestConversationGeneratedRecord()
                    ?: throw ImageGenException("REFERENCE_IMAGE_NOT_FOUND", "当前会话中未找到最近生成的图片，请先生成图片或指定图片 ID")
                listOf(decodeAllowedLocalImage(record.filePath))
            }
            else -> {
                val targetPath = if (raw.startsWith("img_")) {
                    GeneratedImageStore.findById(appContext, raw)?.filePath
                        ?: throw ImageGenException("REFERENCE_IMAGE_NOT_FOUND", "找不到指定的生成图片资产（$raw）")
                } else {
                    raw
                }
                listOf(decodeAllowedLocalImage(targetPath))
            }
        }
    }

    /** 优先取本轮用户主动附的图，否则定向查询当前会话 Room 中最近一条含图用户消息。 */
    private fun loadLatestConversationUserImages(): List<ImageGenInputImage> {
        val currentTurn = currentTurnUserImages()
        if (currentTurn.isNotEmpty()) {
            return currentTurn.mapNotNull { attachment ->
                val ref = attachment.reference.trim()
                val decoded = if (ref.startsWith("data:image/", ignoreCase = true)) {
                    GeneratedImageStore.decodeSourceBytes(ref)
                } else {
                    null
                }
                if (decoded != null) {
                    ImageGenClient.prepareReferenceImage(decoded.first, decoded.second)
                } else {
                    runCatching { decodeAllowedLocalImage(ref) }.getOrNull()
                }
            }
        }
        val convId = conversationId?.takeIf { it.isNotBlank() } ?: return emptyList()
        val latestUserWithImages = runBlocking {
            runCatching {
                EtaDatabase.get(appContext).conversationDao().latestUserMessageWithImages(convId)
            }.getOrNull()
        } ?: return emptyList()
        val arr = runCatching { JSONArray(latestUserWithImages.imagesJson) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<ImageGenInputImage>()
        for (i in 0 until arr.length()) {
            runController.throwIfCancelled()
            val ref = arr.optString(i).trim()
            if (ref.isEmpty()) continue
            if (ref.startsWith("data:image/", ignoreCase = true)) {
                val decoded = GeneratedImageStore.decodeSourceBytes(ref) ?: continue
                out += ImageGenClient.prepareReferenceImage(decoded.first, decoded.second)
            } else {
                runCatching { decodeAllowedLocalImage(ref) }.getOrNull()?.let { out += it }
            }
        }
        return out
    }

    /** 当前会话最近生成的受管图片资产（以 Room 可见历史为事实源 + 资产 ID 校验 canonical path）。 */
    private fun loadLatestConversationGeneratedRecord(): one.coing.app.agent.imagegen.GeneratedImageRecord? {
        val convId = conversationId?.takeIf { it.isNotBlank() } ?: return null
        val latestTool = runBlocking {
            runCatching {
                EtaDatabase.get(appContext).conversationDao()
                    .latestSuccessfulToolMessage(convId, "generate_image")
            }.getOrNull()
        } ?: return null
        val payload = one.coing.app.agent.imagegen.GeneratedImageActivityPayload.decode(latestTool.content)
            ?: return null
        for (item in payload.images.asReversed()) {
            val managed = GeneratedImageStore.findById(appContext, item.id)
            if (managed != null) return managed
        }
        return null
    }

    /** 每次读取均验证 canonical path：仅允许受管生成图目录或公共外部存储里的合法图片文件。 */
    private fun decodeAllowedLocalImage(path: String): ImageGenInputImage {
        val file = File(path.removePrefix("file://").trim())
        if (!file.isFile || !file.canRead()) {
            throw ImageGenException("REFERENCE_IMAGE_NOT_FOUND", "找不到指定的参考图片文件")
        }
        val canonical = runCatching { file.canonicalFile }.getOrNull()
            ?: throw ImageGenException("REFERENCE_IMAGE_NOT_FOUND", "参考图片路径无效")
        val managed = GeneratedImageStore.isManagedGeneratedFile(appContext, canonical)
        if (!managed && !isPublicSharedStoragePath(canonical.path)) {
            throw ImageGenException("REFERENCE_PATH_FORBIDDEN", "出于隐私保护，不允许将应用私有目录文件作为参考图上传")
        }
        if (canonical.length() <= 0L || canonical.length() > MAX_LOCAL_REF_BYTES) {
            throw ImageGenException("REFERENCE_IMAGE_TOO_LARGE", "参考图片体积超出限制（最大 20MB）")
        }
        val bytes = runCatching { canonical.readBytes() }.getOrNull()
            ?: throw ImageGenException("REFERENCE_IMAGE_UNREADABLE", "读取参考图片失败")
        return ImageGenClient.prepareReferenceImage(bytes, "image/png")
    }

    // ── 源视频解析（edit / extend） ──────────────────────────────────────────

    private fun resolveVideoSource(raw: String): ResolvedVideoSource {
        val ref = raw.trim()
        if (ref.equals("latest_generated_video", ignoreCase = true) || ref.isEmpty()) {
            val convId = conversationId?.takeIf { it.isNotBlank() }
                ?: throw ImageGenException("SOURCE_VIDEO_NOT_FOUND", "当前没有可用的会话视频记录")
            val contents = runBlocking {
                runCatching {
                    EtaDatabase.get(appContext).conversationDao().mediaMessageContentsDesc(convId)
                }.getOrDefault(emptyList())
            }
            for (content in contents) {
                val payload = MediaMessagePayload.decode(content) ?: continue
                if (payload.kind != MediaMessagePayload.KIND_VIDEO) continue
                val file = File(payload.filePath)
                if (file.isFile) {
                    return ResolvedVideoSource(file, payload.mimeType.ifBlank { "video/mp4" })
                }
            }
            throw ImageGenException("SOURCE_VIDEO_NOT_FOUND", "当前会话中未找到最近生成的视频，请先生成视频")
        }
        // 显式路径：只允许公共共享存储里的视频文件（与参考图同一隐私边界）。
        val file = File(ref.removePrefix("file://"))
        if (!file.isFile || !file.canRead()) {
            throw ImageGenException("SOURCE_VIDEO_NOT_FOUND", "找不到指定的源视频文件")
        }
        val canonical = runCatching { file.canonicalFile }.getOrNull()
            ?: throw ImageGenException("SOURCE_VIDEO_NOT_FOUND", "源视频路径无效")
        if (!isPublicSharedStoragePath(canonical.path)) {
            throw ImageGenException("SOURCE_PATH_FORBIDDEN", "出于隐私保护，源视频只接受 latest_generated_video 或公共存储路径")
        }
        if (canonical.length() > MAX_LOCAL_VIDEO_BYTES) {
            throw ImageGenException("SOURCE_VIDEO_TOO_LARGE", "源视频体积超出限制（最大 250MB）")
        }
        return ResolvedVideoSource(canonical, videoMimeForExtension(canonical.extension))
    }

    private fun videoMimeForExtension(ext: String): String = when (ext.lowercase()) {
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "mkv" -> "video/x-matroska"
        else -> "video/mp4"
    }

    private fun extensionForMime(mimeType: String): String = when (mimeType.lowercase()) {
        "video/webm" -> "webm"
        "video/quicktime" -> "mov"
        "video/x-matroska" -> "mkv"
        else -> "mp4"
    }

    private fun isPublicSharedStoragePath(canonicalPath: String): Boolean {
        val normalized = canonicalPath.trim()
        if (normalized.startsWith("/data/") || normalized.startsWith("/proc/") || normalized.startsWith("/sys/")) {
            return false
        }
        return normalized.startsWith("/storage/emulated/") ||
            normalized.startsWith("/sdcard/") ||
            normalized.startsWith("/mnt/sdcard/")
    }

    private fun createTempVideoFile(): File {
        val dir = File(appContext.cacheDir, TEMP_DIR_NAME).apply { mkdirs() }
        return File.createTempFile("videogen_", ".tmp", dir)
    }

    private fun failure(code: String, message: String): AgentModelClient.ToolResult =
        AgentModelClient.ToolResult(
            JSONObject()
                .put("ok", false)
                .put("code", code)
                .put("message", message)
                .toString(),
        )

    private companion object {
        val SUPPORTED_ACTIONS = setOf("generate", "edit", "extend")
        const val SENT_MEDIA_DIR = "sent_media"
        const val TEMP_DIR_NAME = "videogen_tmp"
        const val MAX_LOCAL_REF_BYTES = 20L * 1024L * 1024L
        const val MAX_LOCAL_VIDEO_BYTES = 250L * 1024L * 1024L
    }
}
