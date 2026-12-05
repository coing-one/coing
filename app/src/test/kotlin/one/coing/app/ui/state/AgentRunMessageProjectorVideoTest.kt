package one.coing.app.ui.state

import one.coing.app.agent.media.MediaMessagePayload
import one.coing.app.agent.runtime.ipc.AgentEvent
import one.coing.app.ui.model.AgentChatMessageUi
import one.coing.app.ui.model.MediaKind
import one.coing.app.ui.model.MediaMessageUi
import one.coing.app.ui.model.ToolActivityMessageUi
import one.coing.app.ui.model.ToolActivityStatusUi
import one.coing.app.ui.model.UserMessageUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentRunMessageProjectorVideoTest {
    private fun runVideoTool(success: Boolean): List<AgentChatMessageUi> {
        val projector = AgentRunMessageProjector(nowElapsedRealtime = { 1_000L })
        val runId = "run-video"
        var messages: List<AgentChatMessageUi> = listOf(
            UserMessageUi(id = "user-$runId", content = "生成一段海边日落视频"),
        )
        messages = projector.startTool(
            runId,
            AgentEvent.ToolStarted(
                round = 1,
                toolCallId = "call_video_1",
                name = "generate_video",
                argsPreview = "{}",
            ),
            messages,
        )
        val payload = MediaMessagePayload(
            kind = MediaMessagePayload.KIND_VIDEO,
            filePath = "/data/files/sent_media/abc.mp4",
            mimeType = "video/mp4",
            width = 1280,
            height = 720,
            byteSize = 12345L,
            coverPath = "/data/files/sent_media/abc.mp4.cover.jpg",
            durationMs = 8000L,
        )
        messages = projector.finishTool(
            runId,
            AgentEvent.ToolFinished(
                round = 1,
                toolCallId = "call_video_1",
                name = "generate_video",
                resultSummary = if (success) "ok=true" else "ok=false, code=VIDEO_GEN_ERROR",
                imageCount = 0,
                imageBytes = 0,
                success = success,
                command = if (success) payload.encode() else null,
            ),
            messages,
        )
        return messages
    }

    @Test
    fun generateVideoSuccessConvertsToolEntryIntoVideoMessageInPlace() {
        val messages = runVideoTool(success = true)
        assertEquals(2, messages.size)
        val media = messages[1] as MediaMessageUi
        assertEquals(MediaKind.Video, media.kind)
        assertEquals("/data/files/sent_media/abc.mp4", media.filePath)
        assertEquals("/data/files/sent_media/abc.mp4.cover.jpg", media.coverPath)
        assertEquals(8000L, media.durationMs)
        assertEquals(1280, media.width)
    }

    @Test
    fun generateVideoFailureKeepsToolCardAndShowsNoVideoMessage() {
        val messages = runVideoTool(success = false)
        assertEquals(2, messages.size)
        val tool = messages[1] as ToolActivityMessageUi
        assertEquals(ToolActivityStatusUi.Failed, tool.status)
        assertTrue(messages.none { it is MediaMessageUi })
    }
}
