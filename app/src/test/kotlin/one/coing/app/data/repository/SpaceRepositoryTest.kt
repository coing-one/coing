package one.coing.app.data.repository

import android.content.Context
import android.net.Uri
import java.io.File
import kotlinx.coroutines.runBlocking
import one.coing.app.data.db.EtaDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class SpaceRepositoryTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        EtaDatabase.closeForTests()
        context.deleteDatabase("eta.db")
        SpaceRepository.initialize(context)
    }

    @After
    fun tearDown() {
        EtaDatabase.closeForTests()
    }

    @Test
    fun urlSpaceCrudAndDeleteClearsDirectory() = runBlocking {
        val created = SpaceRepository.addUrl(context, "示例", "example.com/path")
        assertEquals("https://example.com/path", created.address)
        assertEquals(SpaceRepository.TYPE_URL, created.type)
        assertEquals(created.id, SpaceRepository.list().single().id)

        SpaceRepository.rename(context, created.id, "改名")
        SpaceRepository.setPinned(context, created.id, true)
        SpaceRepository.touch(context, created.id, 1234L)
        val updated = SpaceRepository.get(context, created.id)
        assertNotNull(updated)
        assertEquals("改名", updated!!.name)
        assertTrue(updated.isPinned)
        assertEquals(1234L, updated.lastUsedAt)

        val dir = SpaceRepository.spaceDir(context, created.id)
        File(dir, "marker.txt").apply { parentFile?.mkdirs(); writeText("x") }
        SpaceRepository.delete(context, created.id)
        assertNull(SpaceRepository.get(context, created.id))
        assertFalse(dir.exists())
        assertTrue(SpaceRepository.list().isEmpty())
    }

    @Test
    fun localHtmlImportKeepsRelativeResourcesAndClearCacheDeletesState() = runBlocking {
        val html = File(context.cacheDir, "index.html").apply { writeText("<html>hi</html>") }
        val asset = File(context.cacheDir, "app.js").apply { writeText("console.log(1)") }
        val created = SpaceRepository.addLocal(
            context,
            "本地",
            listOf(Uri.fromFile(html), Uri.fromFile(asset)),
        )
        assertEquals(SpaceRepository.TYPE_LOCAL, created.type)
        assertEquals("index.html", created.address)
        val entry = SpaceRepository.entryFile(context, created)
        assertNotNull(entry)
        assertTrue(entry!!.isFile)
        assertTrue(File(entry.parentFile, "app.js").isFile)

        val cache = SpaceRepository.cacheDir(context, created.id).apply { mkdirs() }
        File(cache, "cached.bin").writeText("x")
        val state = SpaceRepository.stateFile(context, created.id).apply { writeText("state") }
        SpaceRepository.clearLocalCacheFilesSync(context, created.id)
        assertFalse(cache.exists())
        assertFalse(state.exists())
        assertTrue(entry.isFile)

        SpaceRepository.delete(context, created.id)
        assertFalse(SpaceRepository.spaceDir(context, created.id).exists())
    }

    @Test
    fun invalidUrlsAreRejected() {
        assertNull(SpaceRepository.normalizeUrl(""))
        assertNull(SpaceRepository.normalizeUrl("javascript:alert(1)"))
        assertNull(SpaceRepository.normalizeUrl("ftp://example.com"))
        assertEquals("https://example.com", SpaceRepository.normalizeUrl("example.com"))
    }
}
