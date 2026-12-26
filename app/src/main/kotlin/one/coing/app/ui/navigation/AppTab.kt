package one.coing.app.ui.navigation

import androidx.annotation.StringRes
import one.coing.app.R

/** 底部四栏：会话 / 角色 / 空间 / 我。 */
internal enum class AppTab(
    val rootRoute: AppRoute,
    @StringRes val labelRes: Int,
) {
    Conversations(AppRoute.Conversations, R.string.wechat_tab_conversations),
    Characters(AppRoute.Characters, R.string.wechat_tab_characters),
    Spaces(AppRoute.Spaces, R.string.wechat_tab_spaces),
    Me(AppRoute.Me, R.string.wechat_tab_me),
    ;

    companion object {
        fun fromName(name: String?): AppTab = entries.firstOrNull { it.name == name } ?: Conversations
    }
}
