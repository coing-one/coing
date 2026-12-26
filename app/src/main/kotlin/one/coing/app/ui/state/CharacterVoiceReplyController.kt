package one.coing.app.ui.state

import android.content.Context
import android.media.MediaMetadataRetriever
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import one.coing.app.R
import one.coing.app.agent.roleplay.CharacterVoiceConfig
import one.coing.app.agent.roleplay.RoleplayBinding
import one.coing.app.agent.roleplay.characterVoiceInSnapshot
import one.coing.app.agent.voice.audio.SpeechFailure
import one.coing.app.agent.voice.character.CharacterVoiceProtocol
import one.coing.app.agent.voice.character.CharacterVoiceText
import one.coing.app.agent.voice.character.VoiceSampleError
import one.coing.app.agent.voice.character.VoiceSampleStore
import one.coing.app.core.AppStrings
import one.coing.app.data.model.SpeechProtocol
import one.coing.app.data.model.VoiceSource
import one.coing.app.data.repository.CharacterRepository
import one.coing.app.data.repository.SpeechProviderRepository
import one.coing.app.ui.model.AgentChatHomeUiState
import one.coing.app.ui.model.AgentMessageUi
import one.coing.app.ui.model.MediaKind
import one.coing.app.ui.model.MediaMessageUi

/** 语音条「重试 / 重新合成」从 Composable 回到 AgentAppState 的轻量桥。 */
internal object CharacterVoiceBridge {
    @Volatile
    var retryHandler: ((audioMessageId: String) -> Unit)? = null

    fun requestRetry(audioMessageId: String) {
        retryHandler?.invoke(audioMessageId)
    }

    /** 隐藏文字的语音条 ID 集合（长按菜单切换；仅本机显示态，不落库）。 */
    val hiddenTextIds = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())

    fun toggleTextHidden(audioMessageId: String) {
        hiddenTextIds.value = if (audioMessageId in hiddenTextIds.value) {
            hiddenTextIds.value - audioMessageId
        } else {
            hiddenTextIds.value + audioMessageId
        }
    }
}

/**
 * 角色回复定稿后异步合成语音条（v1 整条回复完成后合成，不逐句流式）。
 * 失败只落失败语音条，不影响文字回复；按 assistantMessageId 幂等替换，不重复落条。
 */
internal class CharacterVoiceReplyController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val stateFor: (String) -> AgentChatHomeUiState?,
    private val findAudioOwner: (String) -> Pair<String, AgentChatHomeUiState>?,
    private val upsert: (String, MediaMessageUi) -> Unit,
    private val onNotice: (String) -> Unit = {},
) {
    private val lock = Any()
    private val jobs = mutableMapOf<String, MutableList<Job>>()

    fun onAssistantReply(conversationId: String, assistantMessageId: String, force: Boolean = false) {
        val key = "$conversationId:$assistantMessageId"
        var created: Job? = null
        synchronized(lock) {
            val pending = jobs[key].orEmpty().filter { !it.isCompleted }
            // 同 key 非强制重触发直接复用在途任务，避免重复计费；强制重试取消旧任务并等其真正结束后再启动新任务。
            if (!force && pending.isNotEmpty()) return
            pending.forEach { it.cancel() }
            val predecessors = pending
            created = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    // 旧任务即使卡在不可取消 IO 也要等它结束，避免两路并发重复计费或竞写同一文件。
                    predecessors.forEach { it.join() }
                    synthesize(conversationId, assistantMessageId, force)
                } finally {
                    val current = currentCoroutineContext()[Job]
                    synchronized(lock) {
                        val list = jobs[key]
                        if (list != null && current != null) {
                            list.remove(current)
                            if (list.isEmpty()) jobs.remove(key)
                        }
                    }
                }
            }
            jobs.getOrPut(key) { mutableListOf() }.add(created!!)
            created?.start()
        }
    }

    fun cancelConversation(conversationId: String) {
        val prefix = "$conversationId:"
        synchronized(lock) {
            jobs.filterKeys { it.startsWith(prefix) }.values.forEach { list ->
                list.forEach { it.cancel() }
            }
        }
    }

    fun cancelMessage(conversationId: String, assistantMessageId: String) {
        synchronized(lock) {
            jobs["$conversationId:$assistantMessageId"]?.forEach { it.cancel() }
        }
    }

    fun retry(audioMessageId: String) {
        val (conversationId, state) = findAudioOwner(audioMessageId) ?: return
        val audio = state.messages.firstOrNull { it.id == audioMessageId } as? MediaMessageUi ?: return
        val assistantId = audio.assistantMessageId.ifBlank { audio.id.removePrefix("voice-") }
        onAssistantReply(conversationId, assistantId, force = true)
    }

    private suspend fun synthesize(conversationId: String, assistantMessageId: String, force: Boolean) {
        val state = stateFor(conversationId) ?: return
        val binding = state.roleplay ?: return
        val config = liveVoiceConfig(binding)
        if (!config.enabled) return
        val audioId = "voice-$assistantMessageId"
        val existing = state.messages.firstOrNull { it.id == audioId } as? MediaMessageUi
        if (existing != null && !force) return
        val target = state.messages.filterIsInstance<AgentMessageUi>()
            .firstOrNull { it.id == assistantMessageId } ?: return
        if (target.content.isBlank()) return

        val provider = if (config.providerId.isBlank()) {
            null
        } else {
            try {
                SpeechProviderRepository.providerById(config.providerId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
        if (provider == null) {
            upsertFailure(
                conversationId, assistantMessageId, config.providerType, config.voiceId,
                AppStrings.get(
                    R.string.character_voice_need_reconfigure,
                    "需重新配置：当前设备没有该语音供应商",
                ),
            )
            return
        }
        if (!provider.isEnabled) {
            upsertFailure(
                conversationId, assistantMessageId, provider.protocol.wireValue, config.voiceId,
                AppStrings.get(R.string.character_voice_provider_disabled, "供应商已停用"),
            )
            return
        }
        val apiKey = SpeechProviderRepository.apiKey(provider.id)
        if (apiKey.isBlank()) {
            upsertFailure(
                conversationId, assistantMessageId, provider.protocol.wireValue, config.voiceId,
                AppStrings.get(
                    R.string.character_voice_error_api_key_missing,
                    "请先在模型提供商页填写该语音供应商的 API Key",
                ),
            )
            return
        }
        val source = VoiceSource.fromWireValue(config.voiceSource)
        var sampleBytes: ByteArray? = null
        var sampleMime = ""
        // 只有样本随请求才在合成时读样本；upload_clone 成功拿到 voiceId 后直接按 voiceId 合成。
        if (source == VoiceSource.SAMPLE_PER_REQUEST) {
            val sample = withContext(Dispatchers.IO) { VoiceSampleStore.read(context, config.samplePath) }
            sampleBytes = sample.bytes
            if (sampleBytes == null) {
                val reason = if (sample.error == VoiceSampleError.TOO_LARGE) {
                    AppStrings.get(
                        R.string.character_voice_error_sample_too_large,
                        "样本文件超过 10 MB 限制，请换一个文件",
                    )
                } else {
                    AppStrings.get(
                        R.string.character_voice_error_sample_missing,
                        "样本文件不存在，请重新选择音频",
                    )
                }
                upsertFailure(conversationId, assistantMessageId, provider.protocol.wireValue, config.voiceId, reason)
                return
            }
            sampleMime = VoiceSampleStore.mimeType(config.samplePath)
        }
        val voiceId = config.voiceId.trim()
        if (provider.protocol == SpeechProtocol.MIMO) {
            if (source == VoiceSource.SAMPLE_PER_REQUEST) {
                if (sampleBytes == null) {
                    upsertFailure(
                        conversationId, assistantMessageId, provider.protocol.wireValue, voiceId,
                        AppStrings.get(
                            R.string.character_voice_error_mimo_sample_required,
                            "MiMo 样本随请求需要音频样本",
                        ),
                    )
                    return
                }
            } else if (voiceId.isBlank()) {
                upsertFailure(
                    conversationId, assistantMessageId, provider.protocol.wireValue, voiceId,
                    AppStrings.get(
                        R.string.character_voice_error_voice_id_missing,
                        "未绑定音色 ID，请先在角色页配置",
                    ),
                )
                return
            }
        } else if (voiceId.isBlank()) {
            upsertFailure(
                conversationId, assistantMessageId, provider.protocol.wireValue, voiceId,
                AppStrings.get(
                    R.string.character_voice_error_voice_id_missing,
                    "未绑定音色 ID，请先在角色页配置",
                ),
            )
            return
        }
        val sendSample = provider.protocol == SpeechProtocol.MIMO &&
            source == VoiceSource.SAMPLE_PER_REQUEST
        val segments = CharacterVoiceText.split(target.content, provider.protocol)
        if (segments.segments.isEmpty()) return

        // 合成中占位：语音气泡先占位在文字上方，防合成完成时跳位；
        // 已有可用语音条（重新合成）不覆盖占位，旧条保持可播。
        if (existing?.status != "ready") {
            upsert(
                conversationId,
                MediaMessageUi(
                    id = audioId,
                    kind = MediaKind.Audio,
                    filePath = "",
                    durationMs = (segments.spokenText.length * 180L).coerceAtLeast(1_000L),
                    transcript = segments.spokenText,
                    provider = provider.protocol.wireValue,
                    voiceId = voiceId,
                    assistantMessageId = assistantMessageId,
                    excerpt = segments.excerpt,
                    status = "synthesizing",
                    error = "",
                    createdAtMillis = System.currentTimeMillis(),
                ),
            )
        }

        val dir = File(context.filesDir, "character_voice").apply { mkdirs() }
        var stagedFile: File? = null
        var replacedFile: File? = null
        var backupFile: File? = null
        var replaced = false
        var committed = false
        fun anchorPresent(): Boolean {
            val latest = stateFor(conversationId) ?: return false
            return latest.messages.any { it.id == assistantMessageId && it is AgentMessageUi }
        }
        try {
            val parts = mutableListOf<ByteArray>()
            for (segment in segments.segments) {
                currentCoroutineContext().ensureActive()
                parts += CharacterVoiceProtocol.synthesize(
                    provider = provider,
                    apiKey = apiKey,
                    text = segment,
                    voiceId = if (sendSample) "" else voiceId,
                    sampleBytes = if (sendSample) sampleBytes else null,
                    sampleMimeType = if (sendSample) sampleMime else "",
                )
            }
            val concatenated = CharacterVoiceText.concatenateWithInfo(parts, provider.protocol)
            val audioBytes = concatenated.bytes
            if (audioBytes.isEmpty()) {
                throw IllegalStateException(
                    AppStrings.get(R.string.character_voice_error_no_audio, "语音服务未返回音频数据"),
                )
            }
            val extension = CharacterVoiceText.extensionFor(audioBytes)
            val targetFile = File(dir, "${safeName(conversationId)}-${safeName(assistantMessageId)}.$extension")
            replacedFile = targetFile
            if (!anchorPresent()) return
            val staged = File(dir, "${targetFile.name}.tmp-${UUID.randomUUID()}")
            stagedFile = staged
            withContext(Dispatchers.IO) { staged.writeBytes(audioBytes) }
            currentCoroutineContext().ensureActive()
            if (!anchorPresent()) {
                cleanupVoiceFiles(stagedFile, replacedFile, backupFile, replaced, committed = false)
                return
            }
            withContext(Dispatchers.IO) {
                if (targetFile.exists()) {
                    val backup = File(dir, "${targetFile.name}.bak-${UUID.randomUUID()}")
                    if (!targetFile.renameTo(backup)) throw IOException("Unable to stage voice replacement")
                    backupFile = backup
                    if (!staged.renameTo(targetFile)) {
                        backup.renameTo(targetFile)
                        backupFile = null
                        throw IOException("Unable to replace voice file")
                    }
                    replaced = true
                } else if (!staged.renameTo(targetFile)) {
                    throw IOException("Unable to move voice file")
                } else {
                    replaced = true
                }
            }
            stagedFile = null
            currentCoroutineContext().ensureActive()
            if (!anchorPresent()) {
                cleanupVoiceFiles(null, targetFile, backupFile, replaced, committed = false)
                return
            }
            // WAV 合并后时长可准确读取；多段 mp3 拼接时长读取不可靠，改用文本估算。
            val estimated = segments.spokenText.length * 180L
            val duration = if (extension == "wav" || segments.segments.size == 1) {
                audioDurationMs(targetFile.absolutePath).takeIf { it > 0L } ?: estimated.coerceAtLeast(1_000L)
            } else {
                estimated.coerceAtLeast(1_000L)
            }
            val audio = MediaMessageUi(
                id = audioId,
                kind = MediaKind.Audio,
                filePath = targetFile.absolutePath,
                mimeType = if (extension == "wav") "audio/wav" else "audio/mpeg",
                durationMs = duration,
                transcript = segments.spokenText,
                provider = provider.protocol.wireValue,
                voiceId = if (sendSample) "" else voiceId,
                assistantMessageId = assistantMessageId,
                excerpt = segments.excerpt || concatenated.fallbackFirstOnly,
                status = "ready",
                error = "",
                createdAtMillis = System.currentTimeMillis(),
            )
            upsert(conversationId, audio)
            committed = true
            backupFile?.let { runCatching { it.delete() } }
        } catch (cancelled: CancellationException) {
            cleanupVoiceFiles(stagedFile, replacedFile, backupFile, replaced, committed)
            throw cancelled
        } catch (error: Exception) {
            cleanupVoiceFiles(stagedFile, replacedFile, backupFile, replaced, committed)
            val reason = CharacterVoiceProtocol.redactKey(
                (error as? SpeechFailure)?.userMessage
                    ?: error.message
                    ?: AppStrings.get(R.string.character_voice_error_synthesis_failed, "语音合成失败"),
                apiKey,
            ).take(200)
            val failureBar = MediaMessageUi(
                id = audioId,
                kind = MediaKind.Audio,
                filePath = "",
                transcript = "",
                provider = provider.protocol.wireValue,
                voiceId = voiceId,
                assistantMessageId = assistantMessageId,
                status = "failed",
                error = reason,
                createdAtMillis = System.currentTimeMillis(),
            )
            val currentBar = stateFor(conversationId)?.messages?.firstOrNull { it.id == audioId } as? MediaMessageUi
            if (voiceFailureKeepsExisting(currentBar, failureBar)) {
                onNotice(
                    AppStrings.get(
                        R.string.character_voice_synthesis_kept_old,
                        "重新合成失败，已保留原语音：%1\$s",
                        reason,
                    ),
                )
            } else {
                upsert(conversationId, failureBar)
            }
        }
    }

    /**
     * 替换后未提交（取消/异常/锚点消失）时恢复旧文件或删除新文件，保证旧条与旧文件一致；
     * 只有 upsert 成功后才删除旧文件备份。
     */
    private fun cleanupVoiceFiles(
        staged: File?,
        target: File?,
        backup: File?,
        replaced: Boolean,
        committed: Boolean,
    ) {
        if (staged != null) runCatching { staged.delete() }
        if (committed) {
            backup?.let { runCatching { it.delete() } }
            return
        }
        if (replaced && target != null) runCatching { target.delete() }
        if (replaced && target != null && backup != null && backup.exists()) {
            if (!backup.renameTo(target)) {
                runCatching { backup.copyTo(target, overwrite = true) }
                runCatching { backup.delete() }
            }
        }
    }

    private fun upsertFailure(
        conversationId: String,
        assistantMessageId: String,
        providerType: String,
        voiceId: String,
        reason: String,
    ) {
        val failure = MediaMessageUi(
            id = "voice-$assistantMessageId",
            kind = MediaKind.Audio,
            filePath = "",
            transcript = "",
            provider = providerType,
            voiceId = voiceId,
            assistantMessageId = assistantMessageId,
            status = "failed",
            error = reason,
            createdAtMillis = System.currentTimeMillis(),
        )
        val currentBar = stateFor(conversationId)?.messages?.firstOrNull { it.id == failure.id } as? MediaMessageUi
        if (voiceFailureKeepsExisting(currentBar, failure)) {
            onNotice(
                AppStrings.get(
                    R.string.character_voice_synthesis_kept_old,
                    "重新合成失败，已保留原语音：%1\$s",
                    reason,
                ),
            )
            return
        }
        upsert(conversationId, failure)
    }

    private suspend fun liveVoiceConfig(binding: RoleplayBinding): CharacterVoiceConfig {
        val live = try {
            CharacterRepository.initialize(context)
            CharacterRepository.get(binding.characterId)?.card?.characterVoice
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        return live ?: binding.characterVoiceInSnapshot()
    }

    private fun audioDurationMs(path: String): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun safeName(value: String): String =
        value.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(64).ifBlank { "voice" }
}
