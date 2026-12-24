package one.coing.app.agent.runtime

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import one.coing.app.R
import one.coing.app.core.AndroidAgentLogger
import one.coing.app.core.safeLogType
import one.coing.app.ui.MainActivity

/**
 * 任务结束通知：覆盖所有后台完成的对话。
 *
 * - 按 conversationId / runId 分配独立通知 ID，多任务并发互不覆盖；
 * - 点击通知直接跳转到对应会话；
 * - Android 16+ 且未开启流体云降级时，附加 `setShortCriticalText` 以支持流体云/实时胶囊提示。
 */
internal object TaskCompletionNotifier {

    private const val CHANNEL = "eta_task_completion"
    private const val NOTIFICATION_ID_BASE = 22000
    private const val NOTIFICATION_ID_SPAN = 4096

    fun show(
        context: Context,
        ok: Boolean,
        detail: String,
        stopped: Boolean = false,
        conversationId: String = "",
        runId: String = "",
    ) {
        if (MainActivity.isInForeground) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    "任务完成通知",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "后台对话任务完成、停止或失败时提醒结果"
                    enableVibration(true)
                    setShowBadge(true)
                },
            )
            val title = when {
                stopped -> "任务已停止"
                ok -> "任务已完成"
                else -> "任务执行失败"
            }
            val summary = detail.lineSequence()
                .firstOrNull { it.isNotBlank() }
                ?.trim()
                ?.take(120)
                ?.ifBlank { title }
                ?: title
            val contentIntent = openIntent(context, conversationId)
            val builder = Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(summary)
                .setStyle(Notification.BigTextStyle().bigText(summary))
                .setShowWhen(true)
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .setCategory(Notification.CATEGORY_REMINDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && FluidNotificationPolicy.allowsFluid(context)) {
                builder.setShortCriticalText(
                    when {
                        stopped -> "已停止"
                        ok -> "已完成"
                        else -> "已失败"
                    },
                )
            }
            val key = conversationId.ifBlank { runId }
            val notificationId = NOTIFICATION_ID_BASE + ((key.hashCode() and Int.MAX_VALUE) % NOTIFICATION_ID_SPAN)
            manager.notify(notificationId, builder.build())
        }.onFailure { throwable ->
            AndroidAgentLogger.warn("Task completion notification failed: type=${throwable.safeLogType()}")
        }
    }

    private fun openIntent(context: Context, conversationId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (conversationId.isNotBlank()) {
            intent.action = MainActivity.ACTION_OPEN_CONVERSATION_ID
            intent.putExtra(MainActivity.EXTRA_CONVERSATION_ID, conversationId)
        }
        return PendingIntent.getActivity(
            context,
            conversationId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
