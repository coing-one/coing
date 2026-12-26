package one.coing.app.ui.screens.spaces

internal enum class SpaceCacheClearResult { CLEARED, PARTIAL, FAILED }

/** state.bin 只有在不早于 prefs 最近一次保存时刻时才可优先恢复；否则以 prefs 的 URL/滚动为准。 */
internal fun shouldUseWebViewStateBundle(savedAtMillis: Long, stateFileModifiedMillis: Long): Boolean =
    savedAtMillis == 0L || stateFileModifiedMillis >= savedAtMillis

/**
 * bundle 恢复的滚动只属于恢复出的原页面：若 onPageStarted 已是另一个 URL（旧页未回调即发生页内导航），
 * 清掉陈旧 pendingScrollY，避免在 onPageFinished 应用到新页。prefs/loadUrl 路径不记录归属 URL，永不误伤重定向。
 */
internal fun shouldClearPendingScrollOnPageStarted(
    pendingPageUrl: String?,
    startedUrl: String?,
): Boolean = pendingPageUrl != null && startedUrl != null && startedUrl != pendingPageUrl

internal fun spaceCacheClearResult(
    failures: Int,
    degraded: Boolean,
    clearedAny: Boolean,
): SpaceCacheClearResult = when {
    failures == 0 && !degraded -> SpaceCacheClearResult.CLEARED
    clearedAny -> SpaceCacheClearResult.PARTIAL
    else -> SpaceCacheClearResult.FAILED
}
