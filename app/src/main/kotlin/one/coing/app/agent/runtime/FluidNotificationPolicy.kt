package one.coing.app.agent.runtime

import android.content.Context

/**
 * 「流体云通知降级」开关的进程内快照。
 *
 * 开启后，运行进度通知与任务完成通知不再申请 Live Update / 流体云胶囊（`setShortCriticalText` /
 * `android.requestPromotedOngoing`），仅在通知栏按普通通知呈现，避免锁屏与状态栏被胶囊接管。
 */
internal object FluidNotificationPolicy {

    private const val PREFS_NAME = "eta_fluid_notification_policy"
    private const val KEY_DOWNGRADED = "fluid_downgraded"

    @Volatile
    private var downgraded = false

    @Volatile
    private var loaded = false

    fun isDowngraded(context: Context): Boolean {
        if (!loaded) refresh(context)
        return downgraded
    }

    fun allowsFluid(context: Context): Boolean = !isDowngraded(context)

    fun refresh(context: Context): Boolean {
        downgraded = runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_DOWNGRADED, false)
        }.getOrDefault(false)
        loaded = true
        return downgraded
    }

    fun set(context: Context, value: Boolean) {
        downgraded = value
        loaded = true
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_DOWNGRADED, value)
                .apply()
        }
    }
}
