package one.coing.app.agent.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun sourceDecisionOrderIsDirectThenInboxThenMediaStore() {
        assertEquals(
            SendMediaSourceDecision.Direct,
            decideSendMediaSource(sourceReadable = true, inboxReadable = true),
        )
        assertEquals(
            SendMediaSourceDecision.Inbox,
            decideSendMediaSource(sourceReadable = false, inboxReadable = true),
        )
        assertEquals(
            SendMediaSourceDecision.MediaStoreOrError,
            decideSendMediaSource(sourceReadable = false, inboxReadable = false),
        )
    }

    @Test
    fun inboxFileRejectsPathTraversal() {
        val dir = java.io.File("/tmp/media_inbox")
        assertEquals(
            "/tmp/media_inbox/a.jpg",
            mediaInboxFileFor(dir, "a.jpg")?.path,
        )
        assertNull(mediaInboxFileFor(dir, "../a.jpg"))
        assertNull(mediaInboxFileFor(dir, "sub/a.jpg"))
        assertNull(mediaInboxFileFor(dir, ""))
        assertNull(mediaInboxFileFor(dir, ".."))
    }

    @Test
    fun mediaStoreRelativePathFromExternalPaths() {
        assertEquals(
            "Pictures/review_batch/",
            mediaStoreRelativePath("/storage/emulated/0/Pictures/review_batch/a.jpg"),
        )
        assertEquals("DCIM/", mediaStoreRelativePath("/sdcard/DCIM/a.mp4"))
        assertEquals("", mediaStoreRelativePath("/storage/emulated/0/a.jpg"))
        assertNull(mediaStoreRelativePath("/data/user/0/one.coing.app/files/a.jpg"))
    }

    @Test
    fun errorMessageContainsSelfHealInboxPathAndPermissionState() {
        val message = sendMediaSourceErrorMessage(
            access = SendMediaSourceAccess.PermissionDenied,
            sourcePath = "/storage/emulated/0/Pictures/a.jpg",
            inboxTargetPath = "/storage/emulated/0/Android/data/one.coing.app/files/media_inbox/a.jpg",
            externalStorageManager = false,
        )
        assertTrue(message.contains("未授予"))
        assertTrue(
            message.contains(
                "cp '/storage/emulated/0/Pictures/a.jpg' " +
                    "'/storage/emulated/0/Android/data/one.coing.app/files/media_inbox/a.jpg'",
            ),
        )
        assertTrue(message.contains("重试 send_media"))
    }
}
