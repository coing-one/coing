package one.coing.app.agent.voice.character

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceSampleValidatorTest {
    @Test
    fun acceptsSupportedFormatsWithinTenToSixtySeconds() {
        assertNull(VoiceSampleValidator.validate("voice.mp3", "audio/mpeg", 10_000L))
        assertNull(VoiceSampleValidator.validate("voice.wav", "audio/wav", 30_000L))
        assertNull(VoiceSampleValidator.validate("voice.m4a", "audio/mp4", 60_000L))
        assertNull(VoiceSampleValidator.validate("noext", "audio/mp3", 20_000L))
    }

    @Test
    fun rejectsUnsupportedFormatAndOutOfRangeDuration() {
        assertEquals(
            VoiceSampleError.FORMAT_UNSUPPORTED,
            VoiceSampleValidator.validate("voice.ogg", "audio/ogg", 30_000L),
        )
        assertEquals(
            VoiceSampleError.TOO_SHORT,
            VoiceSampleValidator.validate("voice.mp3", "audio/mpeg", 9_999L),
        )
        assertEquals(
            VoiceSampleError.TOO_LONG,
            VoiceSampleValidator.validate("voice.mp3", "audio/mpeg", 60_001L),
        )
        assertEquals(
            VoiceSampleError.DURATION_UNKNOWN,
            VoiceSampleValidator.validate("voice.mp3", "audio/mpeg", 0L),
        )
    }
}
