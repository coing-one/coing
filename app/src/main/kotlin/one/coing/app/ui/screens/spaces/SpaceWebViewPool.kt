package one.coing.app.ui.screens.spaces

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Parcel
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.File
import one.coing.app.data.db.SpaceEntity
import one.coing.app.data.repository.SpaceRepository

/**
 * 空间 WebView 保活池：最多保留最近打开的 3 个实例，LRU 淘汰时保存
 * WebView.saveState 到 filesDir/spaces/<id>/webview_state.bin 并记录 URL/滚动位置，
 * 进程重建后 restoreState 恢复；本地 HTML 只允许访问自身空间目录。
 */
@SuppressLint("StaticFieldLeak")
internal object SpaceWebViewPool {
    private const val MAX_ALIVE = 3
    private const val PREFS = "space_webview_state"
    private const val TAG = "SpaceWebViewPool"

    interface Callbacks {
        fun onExternalScheme(url: String)
        fun onBlockedUrl(url: String)
        fun onPermissionDenied()
        fun onPageChanged(title: String?, url: String?)
        fun onLoadError(message: String?)
        /** 设备支持多 Profile 但本空间 setProfile 失败：隔离降级为默认 Profile。 */
        fun onIsolationDegraded() {}
    }

    internal class Holder(
        val spaceId: String,
        val webView: WebView,
        val contextWrapper: MutableContextWrapper,
        var container: ViewGroup? = null,
        var lastUsedAt: Long = 0L,
        var lastUrl: String? = null,
        var lastScrollY: Int = 0,
        var callbacks: Callbacks? = null,
        /** 清缓存后置位：此后 detach/淘汰/加载完成都不得把旧 URL、滚动或 webview_state.bin 写回。 */
        var stateCleared: Boolean = false,
        /** reloadEntryClean 后置位：新入口页加载完成时清一次历史，确保清缓存后不留旧页面后退栈。 */
        var clearHistoryOnLoad: Boolean = false,
        /** 当前 WebView 是否已成功绑定到空间独立 Profile。 */
        var profileIsolated: Boolean = false,
        /** WebView.destroy() 之后置位，detach 等后续路径不得再触碰 WebView。 */
        var destroyed: Boolean = false,
        /** 主文档加载代次与本次加载的 onPageStarted 代次，用于丢弃旧页迟到 onPageFinished。 */
        var loadGeneration: Long = 0L,
        var pageStartedGeneration: Long = 0L,
        /** 恢复/加载后待 onPageFinished 再应用的滚动位置（页面布局完成前 scrollY 会被钳制）。 */
        var pendingScrollY: Int? = null,
        /** bundle 恢复的滚动归属页面 URL；onPageStarted 已导航到其它 URL 时据此丢弃陈旧 pendingScrollY。 */
        var pendingScrollPageUrl: String? = null,
    )

    private val holders = object : LinkedHashMap<String, Holder>(MAX_ALIVE, 0.75f, true) {}

    fun isMultiProfileSupported(): Boolean =
        runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }.getOrDefault(false)

    fun profileName(spaceId: String): String =
        "space_" + spaceId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(80)

    private fun profileFor(spaceId: String) =
        if (!isMultiProfileSupported()) {
            null
        } else {
            runCatching { ProfileStore.getInstance().getOrCreateProfile(profileName(spaceId)) }.getOrNull()
        }

    /**
     * 仅设备不支持 MULTI_PROFILE 时回落默认实例；支持但空间 Profile 获取失败时返回 null，
     * 由调用方跳过该操作并记日志，禁止回落默认 Profile 清理/读写（跨空间串话）。
     */
    private fun storageFor(spaceId: String): WebStorage? {
        if (!isMultiProfileSupported()) return WebStorage.getInstance()
        val profile = profileFor(spaceId)
        if (profile == null) {
            Log.w(TAG, "space profile unavailable, skip WebStorage operation for $spaceId")
            return null
        }
        return runCatching { profile.webStorage }.getOrNull().also { storage ->
            if (storage == null) Log.w(TAG, "profile.webStorage unavailable for $spaceId")
        }
    }

    private fun cookieManagerFor(spaceId: String): CookieManager? {
        if (!isMultiProfileSupported()) return CookieManager.getInstance()
        val profile = profileFor(spaceId)
        if (profile == null) {
            Log.w(TAG, "space profile unavailable, skip cookie operation for $spaceId")
            return null
        }
        return runCatching { profile.cookieManager }.getOrNull().also { manager ->
            if (manager == null) Log.w(TAG, "profile.cookieManager unavailable for $spaceId")
        }
    }

    fun acquire(context: Context, space: SpaceEntity, callbacks: Callbacks): Holder {
        holders[space.id]?.let { existing ->
            existing.callbacks = callbacks
            existing.lastUsedAt = System.currentTimeMillis()
            if (existing.stateCleared) {
                // 清缓存置位后未走重载路径的 holder：重新获取时复位标记并干净 reload 入口。
                reloadEntryClean(existing, context.applicationContext, space)
            }
            return existing
        }
        while (holders.size >= MAX_ALIVE) {
            val eldest = holders.entries.firstOrNull() ?: break
            saveAndDestroy(context, eldest.value)
            holders.remove(eldest.key)
        }
        val wrapper = MutableContextWrapper(context.applicationContext)
        val webView = WebView(wrapper)
        webView.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        val holder = Holder(
            spaceId = space.id,
            webView = webView,
            contextWrapper = wrapper,
            lastUsedAt = System.currentTimeMillis(),
            callbacks = callbacks,
        )
        configure(holder, context.applicationContext, space)
        holders[space.id] = holder
        restoreOrLoad(holder, context, space)
        return holder
    }

    fun attach(holder: Holder, hostContext: Context, container: ViewGroup) {
        if (holder.webView.parent === container) return
        (holder.webView.parent as? ViewGroup)?.removeView(holder.webView)
        holder.contextWrapper.baseContext = hostContext
        container.addView(holder.webView)
        holder.container = container
    }

    fun detach(holder: Holder, appContext: Context) {
        if (!holder.destroyed) {
            if (!holder.stateCleared) {
                holder.lastScrollY = holder.webView.scrollY
                holder.lastUrl = holder.webView.url ?: holder.lastUrl
                persistUrlAndScroll(appContext, holder)
            }
            cookieManagerFor(holder.spaceId)?.let { cookies -> runCatching { cookies.flush() } }
            (holder.webView.parent as? ViewGroup)?.removeView(holder.webView)
            holder.container = null
            holder.contextWrapper.baseContext = appContext.applicationContext
        }
        // 闭包只通过 holder 间接引用应用 Context；解绑时清掉回调，避免持有已销毁查看器的状态。
        holder.callbacks = null
    }

    fun evict(context: Context, spaceId: String) {
        val holder = holders.remove(spaceId) ?: return
        saveAndDestroy(context, holder)
    }

    /** 删除空间时连同 WebView 状态缓存、prefs 残留键与独立 Profile 一并清理。 */
    fun deleteSpace(context: Context, spaceId: String) {
        evict(context, spaceId)
        val appContext = context.applicationContext
        runCatching { SpaceRepository.stateFile(appContext, spaceId).delete() }
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(scrollKey(spaceId))
            .remove(urlKey(spaceId))
            .remove(savedAtKey(spaceId))
            .apply()
        deleteProfile(spaceId)
    }

    fun clearCache(context: Context, space: SpaceEntity): SpaceCacheClearResult {
        val appContext = context.applicationContext
        val existing = holders[space.id]
        val multiProfile = isMultiProfileSupported()
        var failures = 0
        var clearedAny = false
        var degraded = false
        if (existing != null) {
            // 清缓存期间置位，阻止旧页面随后的 detach/淘汰/加载回调把清前状态写回。
            existing.stateCleared = true
            existing.lastUrl = null
            existing.lastScrollY = 0
            existing.pendingScrollY = null
            existing.pendingScrollPageUrl = null
            runCatching { existing.webView.stopLoading() }
                .onSuccess { clearedAny = true }
                .onFailure { failures += 1 }
            if (existing.profileIsolated || !multiProfile) {
                runCatching {
                    existing.webView.clearCache(true)
                    existing.webView.clearFormData()
                }
                    .onSuccess { clearedAny = true }
                    .onFailure { failures += 1 }
            } else {
                // setProfile 失败时 WebView 落在默认 Profile，不能清共享默认缓存（会清到其他空间）。
                Log.w(TAG, "space ${space.id} profile not isolated, skip shared HTTP cache clear")
                degraded = true
            }
        }
        if (multiProfile) {
            val profile = profileFor(space.id)
            if (profile == null) {
                Log.w(TAG, "space profile unavailable, skip profile clear for ${space.id}")
                failures += 1
            } else {
                if (existing == null) {
                    runCatching {
                        // HTTP 缓存只在该空间自己的 Profile/WebView 上清；Profile 取不到时不建默认 Profile 临时 WebView。
                        val temp = WebView(appContext)
                        try {
                            if (applyProfile(temp, space.id)) {
                                temp.clearCache(true)
                                temp.clearFormData()
                                clearedAny = true
                            } else {
                                failures += 1
                            }
                        } finally {
                            temp.destroy()
                        }
                    }.onFailure { failures += 1 }
                }
                if (existing == null || existing.profileIsolated) {
                    val storage = runCatching { profile.webStorage }.getOrNull()
                    if (storage != null) {
                        runCatching { storage.deleteAllData() }
                            .onSuccess { clearedAny = true }
                            .onFailure { failures += 1 }
                    } else {
                        Log.w(TAG, "profile.webStorage unavailable for ${space.id}")
                        failures += 1
                    }
                    val cookies = runCatching { profile.cookieManager }.getOrNull()
                    if (cookies != null) {
                        runCatching {
                            cookies.removeAllCookies(null)
                            cookies.flush()
                        }.onSuccess { clearedAny = true }.onFailure { failures += 1 }
                    } else {
                        Log.w(TAG, "profile.cookieManager unavailable for ${space.id}")
                        failures += 1
                    }
                } else {
                    degraded = true
                }
            }
        } else {
            // 多 Profile 不可用：所有空间共享默认 Profile，只能按本空间入口 origin/cookie 定点清理，
            // 不调用 deleteAllData/removeAllCookies，避免清到其他空间；无活动实例时 HTTP 缓存无法按空间清。
            degraded = true
            if (existing == null) {
                Log.w(TAG, "MULTI_PROFILE unavailable and no active WebView; skip HTTP cache clear for ${space.id}")
            }
            val storage = storageFor(space.id)
            val cookies = cookieManagerFor(space.id)
            val origin = when (space.type) {
                SpaceRepository.TYPE_URL -> runCatching {
                    val uri = Uri.parse(space.address)
                    "${uri.scheme}://${uri.authority}"
                }.getOrNull()
                else -> null
            }
            if (!origin.isNullOrBlank()) {
                if (storage != null) {
                    runCatching { storage.deleteOrigin(origin) }
                        .onSuccess { clearedAny = true }
                        .onFailure { failures += 1 }
                }
                if (cookies != null) {
                    runCatching { clearCookiesForUrl(cookies, space.address) }
                        .onSuccess { clearedAny = true }
                        .onFailure { failures += 1 }
                }
            }
            runCatching {
                val file = SpaceRepository.entryFile(appContext, space)
                if (file != null && storage != null) {
                    storage.deleteOrigin(Uri.fromFile(file).toString())
                    clearedAny = true
                }
            }.onFailure { failures += 1 }
            cookies?.let { manager ->
                runCatching { manager.flush() }
                    .onSuccess { clearedAny = true }
                    .onFailure { failures += 1 }
            }
        }
        runCatching { SpaceRepository.stateFile(appContext, space.id).delete() }
            .onSuccess { clearedAny = true }
            .onFailure { failures += 1 }
        runCatching {
            appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(scrollKey(space.id))
                .remove(urlKey(space.id))
                .remove(savedAtKey(space.id))
                .apply()
            clearedAny = true
        }.onFailure { failures += 1 }
        // 清后立刻在同一 WebView 上干净重载入口并复位 stateCleared：重开不再看到清前页面，
        // 之后的保活与 URL/滚动/webview_state.bin 落盘恢复正常。
        existing?.let { holder ->
            runCatching { reloadEntryClean(holder, appContext, space) }
                .onSuccess { clearedAny = true }
                .onFailure { failures += 1 }
        }
        return spaceCacheClearResult(failures = failures, degraded = degraded, clearedAny = clearedAny)
    }

    /** 删除空间时清理该空间独立 Profile（设备支持 MULTI_PROFILE 时）。 */
    fun deleteProfile(spaceId: String) {
        if (!isMultiProfileSupported()) return
        runCatching { ProfileStore.getInstance().deleteProfile(profileName(spaceId)) }
            .onFailure { Log.w(TAG, "space profile delete failed for $spaceId") }
    }

    private fun configure(holder: Holder, context: Context, space: SpaceEntity) {
        val webView = holder.webView
        runCatching { WebView.setWebContentsDebuggingEnabled(false) }
        holder.profileIsolated = applyProfile(webView, space.id)
        if (!holder.profileIsolated && isMultiProfileSupported()) {
            Log.w(TAG, "space profile apply failed, isolation degraded for ${space.id}")
            webView.post { holder.callbacks?.onIsolationDegraded() }
        }
        webView.setBackgroundColor(android.graphics.Color.WHITE)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = space.type == SpaceRepository.TYPE_LOCAL
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = true
            setGeolocationEnabled(false)
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
        }
        runCatching {
            val cookies = cookieManagerFor(space.id)
            cookies?.setAcceptCookie(true)
            cookies?.setAcceptThirdPartyCookies(webView, false)
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                shouldOverride(holder, context, space, request.url?.toString())

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                shouldOverride(holder, context, space, url)

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (holder.destroyed) return
                if (shouldClearPendingScrollOnPageStarted(holder.pendingScrollPageUrl, url)) {
                    // bundle 恢复页未完成/未回调时已导航到新页：陈旧滚动不得应用到新页。
                    holder.pendingScrollY = null
                    holder.pendingScrollPageUrl = null
                }
                holder.pageStartedGeneration = holder.loadGeneration
                holder.lastUrl = url
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (holder.destroyed) return
                if (holder.pageStartedGeneration != holder.loadGeneration) {
                    // 清缓存/重载前旧页面的迟到完成回调（按加载代次判定，不比较 URL，入口重定向也不误伤）。
                    return
                }
                holder.lastUrl = url ?: holder.lastUrl
                holder.pendingScrollY?.let { target ->
                    holder.pendingScrollY = null
                    holder.pendingScrollPageUrl = null
                    runCatching { view.scrollTo(0, target) }
                }
                holder.lastScrollY = runCatching { view.scrollY }.getOrDefault(holder.lastScrollY)
                holder.callbacks?.onPageChanged(view.title, url)
                if (holder.clearHistoryOnLoad) {
                    holder.clearHistoryOnLoad = false
                    runCatching { view.clearHistory() }
                }
                if (!holder.stateCleared) {
                    persistUrlAndScroll(context.applicationContext, holder)
                }
                cookieManagerFor(holder.spaceId)?.let { cookies ->
                    runCatching { cookies.flush() }
                }
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: android.webkit.WebResourceError,
            ) {
                if (request.isForMainFrame) {
                    holder.callbacks?.onLoadError(error.description?.toString())
                }
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                request.deny()
                holder.callbacks?.onPermissionDenied()
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String,
                callback: GeolocationPermissions.Callback,
            ) {
                callback.invoke(origin, false, false)
                holder.callbacks?.onPermissionDenied()
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                holder.callbacks?.onPageChanged(title, view.url)
            }
        }
        // JS 桥 v1 不开放：不调用 addJavascriptInterface。
    }

    private fun shouldOverride(
        holder: Holder,
        context: Context,
        space: SpaceEntity,
        url: String?,
    ): Boolean {
        val raw = url?.trim().orEmpty()
        if (raw.isBlank()) return false
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return true
        val scheme = uri.scheme?.lowercase().orEmpty()
        // javascript: 不放行；外部 scheme 与危险本地地址走同一拒绝/确认路径。
        if (scheme == "javascript") {
            holder.callbacks?.onBlockedUrl(raw)
            return true
        }
        if (scheme in setOf("http", "https", "about", "data", "blob")) return false
        if (scheme == "file") {
            if (space.type == SpaceRepository.TYPE_LOCAL && isInsideSpaceDir(context, space, uri)) {
                return false
            }
            holder.callbacks?.onBlockedUrl(raw)
            return true
        }
        holder.callbacks?.onExternalScheme(raw)
        return true
    }

    private fun isInsideSpaceDir(context: Context, space: SpaceEntity, uri: Uri): Boolean {
        val path = uri.path ?: return false
        val dir = SpaceRepository.spaceDir(context.applicationContext, space.id).canonicalFile
        val target = runCatching { File(path).canonicalFile }.getOrNull() ?: return false
        return target.path.startsWith(dir.path + File.separator)
    }

    private fun applyProfile(webView: WebView, spaceId: String): Boolean {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return false
        return runCatching {
            val name = profileName(spaceId)
            ProfileStore.getInstance().getOrCreateProfile(name)
            WebViewCompat.setProfile(webView, name)
            true
        }.getOrDefault(false)
    }

    private fun entryUrl(appContext: Context, space: SpaceEntity): String? = when (space.type) {
        SpaceRepository.TYPE_LOCAL -> SpaceRepository.entryFile(appContext, space)
            ?.let { Uri.fromFile(it).toString() }
        else -> space.address.takeIf { it.isNotBlank() }
    }

    private fun loadUrlTracked(holder: Holder, url: String) {
        holder.loadGeneration += 1L
        holder.pendingScrollY = null
        holder.pendingScrollPageUrl = null
        runCatching { holder.webView.loadUrl(url) }
    }

    /** 清缓存后在同一 WebView 上停止旧页面、清历史并重载入口，再复位 stateCleared 恢复落盘。 */
    private fun reloadEntryClean(holder: Holder, appContext: Context, space: SpaceEntity) {
        if (holder.destroyed) return
        val target = entryUrl(appContext, space)
        holder.lastUrl = target
        holder.lastScrollY = 0
        runCatching { holder.webView.stopLoading() }
        runCatching { holder.webView.clearHistory() }
        holder.clearHistoryOnLoad = true
        loadUrlTracked(holder, target ?: "about:blank")
        holder.stateCleared = false
    }

    private fun restoreOrLoad(holder: Holder, context: Context, space: SpaceEntity) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val savedScroll = prefs.getInt(scrollKey(space.id), 0)
        val savedUrl = prefs.getString(urlKey(space.id), null)
        val savedAt = prefs.getLong(savedAtKey(space.id), 0L)
        val stateFile = SpaceRepository.stateFile(appContext, space.id)
        val bundle = readWebViewState(appContext, space.id)
        // 只有 state.bin 不早于 prefs 的保存时刻才采用 bundle；detach 只写 prefs，
        // 若 prefs 更新说明状态包已过期，必须改用 prefs 里的最新 URL/滚动并应用滚动。
        val bundleIsCurrent = bundle != null && shouldUseWebViewStateBundle(savedAt, stateFile.lastModified())
        if (bundle != null && !bundleIsCurrent) {
            runCatching { stateFile.delete() }
        }
        val restored = if (bundleIsCurrent) {
            bundle?.let { runCatching { holder.webView.restoreState(it) }.getOrNull() }
        } else {
            null
        }
        if (restored == null || holder.webView.url == null) {
            val target = when (space.type) {
                SpaceRepository.TYPE_LOCAL -> SpaceRepository.entryFile(appContext, space)
                    ?.let { Uri.fromFile(it).toString() }
                else -> savedUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                    ?: space.address
            }
            if (!target.isNullOrBlank()) {
                loadUrlTracked(holder, target)
                holder.pendingScrollY = savedScroll.takeIf { it > 0 }
            }
        } else {
            // restoreState 后页面尚未完成布局，立即 scrollTo 会被高度 0 钳制；交给 onPageFinished 统一应用。
            holder.pendingScrollY = savedScroll.takeIf { it > 0 }
            // 仅 bundle 恢复记录归属 URL，供 onPageStarted 判断是否已导航到新页；prefs/loadUrl 路径不设，重定向不受影响。
            holder.pendingScrollPageUrl = holder.pendingScrollY?.let { holder.webView.url }
        }
        holder.lastScrollY = savedScroll
    }

    private fun saveAndDestroy(context: Context, holder: Holder) {
        val appContext = context.applicationContext
        if (holder.destroyed) return
        if (!holder.stateCleared) {
            runCatching {
                holder.lastScrollY = holder.webView.scrollY
                holder.lastUrl = holder.webView.url ?: holder.lastUrl
                persistUrlAndScroll(appContext, holder)
                val bundle = Bundle()
                holder.webView.saveState(bundle)
                writeWebViewState(appContext, holder.spaceId, bundle)
            }
        }
        runCatching { (holder.webView.parent as? ViewGroup)?.removeView(holder.webView) }
        cookieManagerFor(holder.spaceId)?.let { cookies -> runCatching { cookies.flush() } }
        holder.webView.destroy()
        holder.destroyed = true
        holder.callbacks = null
    }

    private fun persistUrlAndScroll(context: Context, holder: Holder) {
        if (holder.stateCleared || holder.destroyed) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(urlKey(holder.spaceId), holder.lastUrl)
            .putInt(scrollKey(holder.spaceId), holder.lastScrollY)
            .putLong(savedAtKey(holder.spaceId), System.currentTimeMillis())
            .apply()
    }

    private fun writeWebViewState(context: Context, spaceId: String, bundle: Bundle) {
        val file = SpaceRepository.stateFile(context, spaceId)
        file.parentFile?.let { if (!it.isDirectory) it.mkdirs() }
        val parcel = Parcel.obtain()
        try {
            parcel.writeBundle(bundle)
            file.writeBytes(parcel.marshall())
        } finally {
            parcel.recycle()
        }
    }

    private fun readWebViewState(context: Context, spaceId: String): Bundle? {
        val file = SpaceRepository.stateFile(context, spaceId)
        if (!file.isFile || file.length() == 0L) return null
        return runCatching {
            val bytes = file.readBytes()
            val parcel = Parcel.obtain()
            try {
                parcel.unmarshall(bytes, 0, bytes.size)
                parcel.setDataPosition(0)
                @Suppress("DEPRECATION")
                parcel.readBundle(javaClass.classLoader)
            } finally {
                parcel.recycle()
            }
        }.getOrNull()
    }

    private fun clearCookiesForUrl(manager: CookieManager, url: String) {
        val cookie = manager.getCookie(url).orEmpty()
        if (cookie.isBlank()) return
        cookie.split(';').forEach { pair ->
            val name = pair.substringBefore('=').trim()
            if (name.isNotEmpty()) {
                manager.setCookie(url, "$name=; Max-Age=0; Path=/")
            }
        }
        manager.flush()
    }

    private fun scrollKey(spaceId: String) = "scroll_$spaceId"
    private fun urlKey(spaceId: String) = "url_$spaceId"
    private fun savedAtKey(spaceId: String) = "saved_at_$spaceId"
}
