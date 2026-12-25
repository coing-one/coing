package one.coing.app.agent.voice.character

import android.content.Context
import java.io.File
import java.io.RandomAccessFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceSampleStoreTest {
    private lateinit var context: Context
    private lateinit var characterDir: File

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        File(context.filesDir, "character_voice_samples").deleteRecursively()
        characterDir = File(File(context.filesDir, "character_voice_samples"), "c1").apply { mkdirs() }
    }

    @Test
    fun readsAndDeletesOnlyInsideSampleRoot() {
        val inside = File(characterDir, "sample.mp3").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val outside = File(context.filesDir, "outside.mp3").apply { writeBytes(byteArrayOf(4)) }
        val traversal = File(characterDir, "../../outside.mp3")

        val read = VoiceSampleStore.read(context, inside.absolutePath)
        assertArrayEquals(byteArrayOf(1, 2, 3), read.bytes)
        assertNull(read.error)

        val deniedOutside = VoiceSampleStore.read(context, outside.absolutePath)
        assertNull(deniedOutside.bytes)
        assertTrue(deniedOutside.missing)
        val deniedTraversal = VoiceSampleStore.read(context, traversal.absolutePath)
        assertNull(deniedTraversal.bytes)

        VoiceSampleStore.delete(context, outside.absolutePath)
        assertTrue(outside.exists())
        VoiceSampleStore.delete(context, inside.absolutePath)
        assertFalse(inside.exists())
    }

    @Test
    fun oversizedSampleIsRejectedWithTooLargeError() {
        val big = File(characterDir, "big.mp3")
        RandomAccessFile(big, "rw").use { it.setLength(VoiceSampleStore.MAX_SAMPLE_BYTES + 1) }
        val result = VoiceSampleStore.read(context, big.absolutePath)
        assertNull(result.bytes)
        assertEquals(VoiceSampleError.TOO_LARGE, result.error)
    }

    @Test
    fun existingSamplePathRequiresExactRecordedFileName() {
        assertEquals("", VoiceSampleStore.existingSamplePath(context, "missing", "sample.wav"))
        val orphan = File(characterDir, "aaa-orphan.wav").apply { writeBytes(byteArrayOf(1)) }
        val sample = File(characterDir, "sample.wav").apply { writeBytes(byteArrayOf(1)) }
        assertEquals("", VoiceSampleStore.existingSamplePath(context, "c1", ""))
        assertEquals("", VoiceSampleStore.existingSamplePath(context, "c1", "missing.wav"))
        assertEquals("", VoiceSampleStore.existingSamplePath(context, "c1", "../outside.mp3"))
        assertEquals(sample.absolutePath, VoiceSampleStore.existingSamplePath(context, "c1", "sample.wav"))
        assertTrue(orphan.exists())
    }
}
