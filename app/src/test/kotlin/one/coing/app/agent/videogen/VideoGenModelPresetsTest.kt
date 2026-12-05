package one.coing.app.agent.videogen

import one.coing.app.data.model.VideoGenAspectRatio
import one.coing.app.data.model.VideoGenBackend
import one.coing.app.data.model.VideoGenModelPresets
import one.coing.app.data.model.VideoGenResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoGenModelPresetsTest {
    @Test
    fun veoPresetClampsDurationAndResolution() {
        val veo = VideoGenModelPresets.resolveCapability(VideoGenBackend.GEMINI, "veo-3.1-generate-preview")
        assertEquals(8, veo.clampDuration(15))
        assertEquals(6, veo.clampDuration(5))
        assertEquals(VideoGenResolution.P720, veo.clampResolution(VideoGenResolution.P360))
        assertFalse(veo.supportsEdit)
        assertTrue(veo.supportsEndFrame)
    }

    @Test
    fun omniPresetSupportsEditAndLongDurations() {
        val omni = VideoGenModelPresets.resolveCapability(VideoGenBackend.GEMINI, "gemini-omni-1.2-flash")
        assertEquals(15, omni.clampDuration(15))
        assertTrue(omni.supportsEdit)
        assertTrue(omni.supportsExtend)
        assertEquals(7, omni.maxReferenceImages)
    }

    @Test
    fun unknownVeoModelFallsBackToVeoCapabilityShape() {
        val custom = VideoGenModelPresets.resolveCapability(VideoGenBackend.GEMINI, "veo-3.0-custom")
        assertEquals("veo-3.0-custom", custom.id)
        assertEquals(listOf(4, 6, 8), custom.supportedDurations)
    }

    @Test
    fun wireValuesRoundTrip() {
        assertEquals(VideoGenResolution.P4K, VideoGenResolution.fromWireValue("2160p"))
        assertEquals(VideoGenResolution.P720, VideoGenResolution.fromWireValue("bad"))
        assertEquals(VideoGenAspectRatio.PORTRAIT_9_16, VideoGenAspectRatio.fromWireValue("9:16"))
        assertEquals(VideoGenAspectRatio.LANDSCAPE_16_9, VideoGenAspectRatio.fromWireValue(null))
        assertEquals(VideoGenBackend.GEMINI, VideoGenBackend.fromWireValue("gflow_mcp"))
    }
}
