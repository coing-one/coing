package one.coing.app.ui.screens.spaces

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceWebViewPolicyTest {
    @Test
    fun prefsSavedAfterBundleMakesBundleStale() {
        assertTrue(shouldUseWebViewStateBundle(savedAtMillis = 0L, stateFileModifiedMillis = 10L))
        assertTrue(shouldUseWebViewStateBundle(savedAtMillis = 100L, stateFileModifiedMillis = 100L))
        assertTrue(shouldUseWebViewStateBundle(savedAtMillis = 100L, stateFileModifiedMillis = 120L))
        assertFalse(shouldUseWebViewStateBundle(savedAtMillis = 200L, stateFileModifiedMillis = 120L))
    }

    @Test
    fun cacheClearReportsPartialAndFailureHonestly() {
        assertEquals(SpaceCacheClearResult.CLEARED, spaceCacheClearResult(0, false, true))
        assertEquals(SpaceCacheClearResult.PARTIAL, spaceCacheClearResult(1, false, true))
        assertEquals(SpaceCacheClearResult.PARTIAL, spaceCacheClearResult(0, true, true))
        assertEquals(SpaceCacheClearResult.FAILED, spaceCacheClearResult(1, false, false))
    }

    @Test
    fun stalePendingScrollClearedOnlyWhenNavigationLeavesPendingPage() {
        // bundle 恢复页自身的 onPageStarted（同 URL）：保留 pending，正常恢复滚动。
        assertFalse(
            shouldClearPendingScrollOnPageStarted(
                pendingPageUrl = "https://example.com/page",
                startedUrl = "https://example.com/page",
            ),
        )
        // restoreState 未回调后页内导航到新页：清掉陈旧 pending，避免 onPageFinished 应用到新页。
        assertTrue(
            shouldClearPendingScrollOnPageStarted(
                pendingPageUrl = "https://example.com/page",
                startedUrl = "https://example.com/other",
            ),
        )
        // 无 bundle 归属 URL（prefs/loadUrl 路径与重定向）：任何 onPageStarted 都不清，不误伤正常恢复。
        assertFalse(
            shouldClearPendingScrollOnPageStarted(
                pendingPageUrl = null,
                startedUrl = "https://example.com/redirected",
            ),
        )
        assertFalse(shouldClearPendingScrollOnPageStarted(pendingPageUrl = "https://example.com/page", startedUrl = null))
    }
}
