package one.coing.app.agent.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SendMediaSourceAccessTest {
    @Test
    fun readableFileIsReadable() {
        assertEquals(
            SendMediaSourceAccess.Readable,
            classifySendMediaSource(
                exists = true, isFile = true, canRead = true,
                path = "/storage/emulated/0/Pictures/a.jpg",
                externalStorageManager = false,
            ),
        )
    }

    @Test
    fun existingButUnreadableIsPermissionDenied() {
        assertEquals(
            SendMediaSourceAccess.PermissionDenied,
            classifySendMediaSource(
                exists = true, isFile = true, canRead = false,
                path = "/storage/emulated/0/Pictures/a.jpg",
                externalStorageManager = false,
            ),
        )
    }

    @Test
    fun missingExternalFileWithoutPermissionIsUnknownNotNotFound() {
        // scoped storage 下无权限时 exists 也可能为 false，不能误报不存在。
        assertEquals(
            SendMediaSourceAccess.Unknown,
            classifySendMediaSource(
                exists = false, isFile = false, canRead = false,
                path = "/storage/emulated/0/Pictures/a.jpg",
                externalStorageManager = false,
            ),
        )
    }

    @Test
    fun missingExternalFileWithPermissionIsNotFound() {
        assertEquals(
            SendMediaSourceAccess.NotFound,
            classifySendMediaSource(
                exists = false, isFile = false, canRead = false,
                path = "/storage/emulated/0/Pictures/a.jpg",
                externalStorageManager = true,
            ),
        )
    }

    @Test
    fun missingPrivateFileIsNotFound() {
        assertEquals(
            SendMediaSourceAccess.NotFound,
            classifySendMediaSource(
                exists = false, isFile = false, canRead = false,
                path = "/data/user/0/one.coing.app/files/a.jpg",
                externalStorageManager = false,
            ),
        )
    }

    @Test
    fun externalPathDetection() {
        assertTrue(isExternalStoragePath("/storage/emulated/0/DCIM/a.mp4"))
        assertTrue(isExternalStoragePath("/sdcard/Pictures/a.jpg"))
        assertFalse(isExternalStoragePath("/data/user/0/one.coing.app/files/a.jpg"))
    }
}
