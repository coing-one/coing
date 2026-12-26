package one.coing.app.ui.state

import one.coing.app.ui.model.AgentChatMessageUi
import one.coing.app.ui.model.AgentMessageUi
import one.coing.app.ui.model.MediaKind
import one.coing.app.ui.model.MediaMessageUi

/**
 * 语音条按固定 ID（voice-<助手消息ID>）幂等落条：已存在则原位替换，
 * 不存在则插在对应文字回复之后；目标文字消息缺失时不落条（调用方负责删文件）。
 */
internal fun upsertVoiceAudioMessage(
    messages: List<AgentChatMessageUi>,
    audio: MediaMessageUi,
): List<AgentChatMessageUi> {
    val existingIndex = messages.indexOfFirst { it.id == audio.id }
    if (existingIndex >= 0) {
        return messages.mapIndexed { index, item -> if (index == existingIndex) audio else item }
    }
    val anchorId = audio.assistantMessageId.ifBlank {
        audio.id.removePrefix("voice-")
    }
    val anchorIndex = messages.indexOfFirst { it.id == anchorId && it is AgentMessageUi }
    if (anchorIndex < 0) return messages
    val result = messages.toMutableList()
    result.add(anchorIndex + 1, audio)
    return result
}

/** 重新合成失败时保留已有可用语音条（旧文件也保留），失败条只用于首次合成失败。 */
internal fun voiceFailureKeepsExisting(
    existing: MediaMessageUi?,
    incoming: MediaMessageUi,
): Boolean = incoming.status == "failed" &&
    existing != null &&
    existing.id == incoming.id &&
    existing.status == "ready" &&
    existing.filePath.isNotBlank()

internal fun removeVoiceAudioFor(
    messages: List<AgentChatMessageUi>,
    assistantMessageId: String,
): List<AgentChatMessageUi> = messages.filterNot { message ->
    message is MediaMessageUi && message.kind == MediaKind.Audio &&
        (message.assistantMessageId == assistantMessageId || message.id == "voice-$assistantMessageId")
}

/** 删除单条助手文字消息时同步移除其语音条；随后由 orphanVoiceAudioFiles 清理文件。 */
internal fun cleanVoiceMessagesAfterDelete(
    afterDelete: List<AgentChatMessageUi>,
    deletedMessageId: String,
): List<AgentChatMessageUi> = removeVoiceAudioFor(afterDelete, deletedMessageId)

internal fun voiceAudioFilesIn(messages: List<AgentChatMessageUi>): List<String> =
    messages.filterIsInstance<MediaMessageUi>()
        .filter { it.kind == MediaKind.Audio && it.filePath.isNotBlank() }
        .map { it.filePath }

internal fun orphanVoiceAudioFiles(
    before: List<AgentChatMessageUi>,
    after: List<AgentChatMessageUi>,
): List<String> {
    val kept = voiceAudioFilesIn(after).toSet()
    return voiceAudioFilesIn(before).filterNot { it in kept }
}

/**
 * 显示顺序：语音条在上、对应文字回复紧下方（真微信语音+转文字形态）。
 * 持久化顺序不变（文字后落语音条），仅渲染层把语音条移到锚点文字之前，
 * 历史重开顺序一致；锚点缺失的语音条保持原位。
 */
internal fun orderVoiceBeforeText(
    messages: List<AgentChatMessageUi>,
): List<AgentChatMessageUi> {
    val voiceByAnchor = messages.filterIsInstance<MediaMessageUi>()
        .filter { it.kind == MediaKind.Audio }
        .associateBy { it.assistantMessageId.ifBlank { it.id.removePrefix("voice-") } }
    if (voiceByAnchor.isEmpty()) return messages
    val voiceIds = voiceByAnchor.values.mapTo(HashSet()) { it.id }
    val result = mutableListOf<AgentChatMessageUi>()
    for (message in messages) {
        if (message.id in voiceIds) {
            val anchorId = (message as MediaMessageUi).assistantMessageId
                .ifBlank { message.id.removePrefix("voice-") }
            if (messages.any { it.id == anchorId && it is AgentMessageUi }) continue
            result += message
            continue
        }
        if (message is AgentMessageUi) {
            voiceByAnchor[message.id]?.let { result += it }
        }
        result += message
    }
    return result
}
