package one.coing.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppProcessPolicyTest {
    @Test
    fun `仅主进程初始化完整 Runtime 依赖`() {
        assertTrue(AppProcessPolicy.shouldInitializeFullRuntime("one.coing.app", "one.coing.app"))
        assertFalse(AppProcessPolicy.shouldInitializeFullRuntime("one.coing.app:voice", "one.coing.app"))
        assertFalse(AppProcessPolicy.shouldInitializeFullRuntime("one.coing.app:voice_session", "one.coing.app"))
    }
}
