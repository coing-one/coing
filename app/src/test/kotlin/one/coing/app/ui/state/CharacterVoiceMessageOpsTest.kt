package one.coing.app.ui.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import one.coing.app.agent.media.MediaMessagePayload
import one.coing.app.ui.model.AgentChatMessageUi
import one.coing.app.ui.model.AgentMessageUi
import one.coing.app.ui.model.MediaKind
import one.coing.app.ui.model.MediaMessageUi
import one.coing.app.ui.model.UserMessageUi

class CharacterVoiceMessageOpsTest {
    private val assistant = AgentMessageUi(id = "assistant-1", content = "你好")
    private val user = UserMessageUi(id = "user-1", content = "嗨")

    private fun audio(id: String = "voice-assistant-1", path: String = "/tmp/a.mp3", status: String = "ready") =
        MediaMessageUi(
            id = id,
            kind = MediaKind.Audio,
            filePath = path,
            assistantMessageId = "assistant-1",
            status = status,
        )

    @Test
    fun audioBarIsInsertedImmediatelyAfterAssistantReply() {
        val messages = listOf<AgentChatMessageUi>(user, assistant)
        val next = upsertVoiceAudioMessage(messages, audio())
        assertEquals(listOf("user-1", "assistant-1", "voice-assistant-1"), next.map { it.id })
    }

    @Test
    fun retryReplacesSameAudioBarIdempotentlyWithoutDuplicateRows() {
        val first = upsertVoiceAudioMessage(listOf(user, assistant), audio(path = "/tmp/failed.mp3"))
        val failed = first.map { if (it.id == "voice-assistant-1") audio(path = "", status = "failed") else it }
        val retried = upsertVoiceAudioMessage(failed, audio(path = "/tmp/new.mp3"))
        assertEquals(3, retried.size)
        assertEquals(1, retried.count { it.id == "voice-assistant-1" })
        val audioRow = retried.first { it.id == "voice-assistant-1" } as MediaMessageUi
        assertEquals("/tmp/new.mp3", audioRow.filePath)
        assertEquals("ready", audioRow.status)
    }

    @Test
    fun removingVoiceBarAndCollectingOrphanFilesForRegenerate() {
        val withAudio = upsertVoiceAudioMessage(listOf(user, assistant), audio())
        val removed = removeVoiceAudioFor(withAudio, "assistant-1")
        assertEquals(listOf("user-1", "assistant-1"), removed.map { it.id })
        assertEquals(listOf("/tmp/a.mp3"), orphanVoiceAudioFiles(withAudio, removed))
    }

    @Test
    fun voiceAudioPayloadNeverEntersModelHistory() {
        val audioPayload = MediaMessagePayload(
            kind = MediaMessagePayload.KIND_AUDIO,
            filePath = "/tmp/a.mp3",
            assistantMessageId = "assistant-1",
        )
        assertNull(mediaLegacyHistoryText(audioPayload))
        assertEquals("（已向用户发送一条图片消息）", mediaLegacyHistoryText(MediaMessagePayload(
            kind = MediaMessagePayload.KIND_IMAGE,
            filePath = "/tmp/a.png",
        )))
        assertTrue(audioPayload.kind == MediaMessagePayload.KIND_AUDIO)
    }

    @Test
    fun resynthesisFailureKeepsExistingReadyBar() {
        val ready = audio(path = "/tmp/old.mp3", status = "ready")
        val failed = audio(path = "", status = "failed")
        assertTrue(voiceFailureKeepsExisting(ready, failed))
        assertFalse(voiceFailureKeepsExisting(null, failed))
        assertFalse(voiceFailureKeepsExisting(ready, audio(path = "/tmp/new.mp3", status = "ready")))
        // 已有失败条时允许用新的失败原因覆盖。
        assertFalse(voiceFailureKeepsExisting(audio(path = "", status = "failed"), failed))
    }

    @Test
    fun deleteSingleMessageCleansVoiceBarAndCollectsOrphanFile() {
        val before = listOf<AgentChatMessageUi>(user, assistant, audio())
        val afterDelete = listOf<AgentChatMessageUi>(user)
        val cleaned = cleanVoiceMessagesAfterDelete(afterDelete, "assistant-1")
        assertEquals(listOf("user-1"), cleaned.map { it.id })
        assertEquals(listOf("/tmp/a.mp3"), orphanVoiceAudioFiles(before, cleaned))
    }

    @Test
    fun missingAnchorDoesNotAppendVoiceBarAtEnd() {
        val messages = listOf<AgentChatMessageUi>(user, assistant)
        val orphan = audio(id = "voice-missing", path = "/tmp/x.mp3").copy(assistantMessageId = "missing")
        val next = upsertVoiceAudioMessage(messages, orphan)
        assertEquals(listOf("user-1", "assistant-1"), next.map { it.id })
    }
}
