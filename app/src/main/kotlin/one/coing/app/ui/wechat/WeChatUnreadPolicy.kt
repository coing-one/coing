package one.coing.app.ui.wechat

internal data class WeChatUnreadBadge(
    val showDot: Boolean,
    val count: Int,
)

/** 微信口径：静音会话只显示小红点，不显示未读计数胶囊。 */
internal fun weChatUnreadBadge(unreadCount: Int, isMuted: Boolean): WeChatUnreadBadge {
    val hasUnread = unreadCount > 0
    return WeChatUnreadBadge(
        showDot = hasUnread,
        count = if (hasUnread && !isMuted) unreadCount else 0,
    )
}
