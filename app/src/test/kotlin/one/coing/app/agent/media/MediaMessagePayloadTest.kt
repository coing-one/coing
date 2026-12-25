package one.coing.app.agent.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaMessagePayloadTest {
    @Test
    fun encodeDecodeRoundTrip() {
        val payload = MediaMessagePayload(
            kind = MediaMessagePayload.KIND_IMAGE,
            filePath = "/data/user/0/one.coing.app/files/sent_media/abc.png",
            mimeType = "image/png",
            width = 1080,
            height = 1920,
            byteSize = 123_456L,
        )
        val decoded = MediaMessagePayload.decode(payload.encode())
        assertEquals(payload, decoded)
    }

    @Test
    fun decodeRejectsGarbageAndBlankFilePath() {
        assertNull(MediaMessagePayload.decode(null))
        assertNull(MediaMessagePayload.decode(""))
        assertNull(MediaMessagePayload.decode("not json"))
        assertNull(MediaMessagePayload.decode("""{"kind":"image","filePath":""}"""))
    }

    @Test
    fun videoPayloadRoundTripKeepsCoverAndDuration() {
        val payload = MediaMessagePayload(
            kind = MediaMessagePayload.KIND_VIDEO,
            filePath = "/data/user/0/one.coing.app/files/sent_media/v.mp4",
            mimeType = "video/mp4",
            width = 1080,
            height = 1920,
            byteSize = 9_876_543L,
            coverPath = "/data/user/0/one.coing.app/files/sent_media/v.mp4.cover.jpg",
            durationMs = 65_000L,
        )
        assertEquals(payload, MediaMessagePayload.decode(payload.encode()))
    }

    @Test
    fun decodeLegacyPayloadWithoutVideoFieldsUsesDefaults() {
        val decoded = MediaMessagePayload.decode(
            """{"version":1,"kind":"image","filePath":"/tmp/a.png","mimeType":"image/png"}""",
        )
        assertEquals("", decoded?.coverPath)
        assertEquals(0L, decoded?.durationMs)
    }

    @Test
    fun decodeToleratesUnknownFields() {
        val decoded = MediaMessagePayload.decode(
            """{"version":1,"kind":"video","filePath":"/tmp/a.mp4","mimeType":"video/mp4","future":true}""",
        )
        assertEquals(MediaMessagePayload.KIND_VIDEO, decoded?.kind)
        assertEquals("/tmp/a.mp4", decoded?.filePath)
    }

    @Test
    fun audioPayloadRoundTripKeepsTranscriptProviderVoiceAndExcerpt() {
        val payload = MediaMessagePayload(
            kind = MediaMessagePayload.KIND_AUDIO,
            filePath = "/data/user/0/one.coing.app/files/character_voice/c1-m1.mp3",
            mimeType = "audio/mpeg",
            durationMs = 12_345L,
            assistantMessageId = "assistant-1",
            transcript = "你好，我是小满。",
            provider = "fish",
            voiceId = "voice-123",
            excerpt = true,
            status = "ready",
        )
        assertEquals(payload, MediaMessagePayload.decode(payload.encode()))
    }

    @Test
    fun failedAudioBarWithoutFileStillDecodes() {
        val payload = MediaMessagePayload(
            kind = MediaMessagePayload.KIND_AUDIO,
            filePath = "",
            assistantMessageId = "assistant-1",
            provider = "fish",
            status = "failed",
            error = "Fish 建克隆被拒：quota 0/0",
        )
        val decoded = MediaMessagePayload.decode(payload.encode())
        assertEquals(MediaMessagePayload.KIND_AUDIO, decoded?.kind)
        assertEquals("failed", decoded?.status)
        assertEquals("Fish 建克隆被拒：quota 0/0", decoded?.error)
    }
}
