package one.coing.app.ui.navigation

/** 返回键在四栏结构下的统一决策。 */
internal enum class TabBackAction {
    PopWithinTab,
    SwitchToConversations,
    ExitApp,
}

internal fun resolveTabBack(tab: AppTab, stackSize: Int): TabBackAction = when {
    stackSize > 1 -> TabBackAction.PopWithinTab
    tab != AppTab.Conversations -> TabBackAction.SwitchToConversations
    else -> TabBackAction.ExitApp
}

/** 聊天页与空间打开页隐藏 dock；其余栏根页与二级页保留。 */
internal fun shouldShowWeChatDock(route: AppRoute?): Boolean =
    route != null && route != AppRoute.Home && route !is AppRoute.SpaceViewer

/**
 * 深链/快捷入口统一去重入栈：目标已在栈中（含非栈顶）时回退到该处，不再重复入栈，
 * 避免导航库重复 key 崩溃。返回 true 表示新增了栈项。
 */
internal fun pushRouteDeduped(stack: MutableList<AppRoute>, route: AppRoute): Boolean {
    val existingIndex = stack.indexOf(route)
    if (existingIndex >= 0) {
        while (stack.lastIndex > existingIndex) stack.removeLastOrNull()
        return false
    }
    stack.add(route)
    return true
}

/** 重复点按当前栏回到该栏根页；非根页全部弹出，根页保留。 */
internal fun popRouteToRoot(stack: MutableList<AppRoute>) {
    while (stack.size > 1) stack.removeLastOrNull()
}

/**
 * 纯内存四栏栈模型：用于验证切栏不丢其他栏的栈内容与返回语义。
 * 生产侧由四个 rememberNavBackStack 承载，规则与此保持一致。
 */
internal class TabStackSet(
    initial: Map<AppTab, List<AppRoute>> = emptyMap(),
) {
    private val stacks: MutableMap<AppTab, MutableList<AppRoute>> = AppTab.entries.associateWith { tab ->
        (initial[tab]?.takeIf { it.isNotEmpty() } ?: listOf(tab.rootRoute)).toMutableList()
    }.toMutableMap()
    var currentTab: AppTab = AppTab.Conversations
        private set

    fun stack(tab: AppTab): List<AppRoute> = stacks.getValue(tab).toList()

    fun currentRoute(): AppRoute? = stacks.getValue(currentTab).lastOrNull()

    fun switchTab(tab: AppTab) {
        currentTab = tab
    }

    fun push(route: AppRoute, tab: AppTab = currentTab) {
        val stack = stacks.getValue(tab)
        if (route !in stack) stack.add(route)
    }

    fun popToRoot(tab: AppTab = currentTab) {
        popRouteToRoot(stacks.getValue(tab))
    }

    fun pop(tab: AppTab = currentTab): TabBackAction {
        val stack = stacks.getValue(tab)
        return when (resolveTabBack(tab, stack.size)) {
            TabBackAction.PopWithinTab -> {
                stack.removeLastOrNull()
                TabBackAction.PopWithinTab
            }
            TabBackAction.SwitchToConversations -> {
                currentTab = AppTab.Conversations
                TabBackAction.SwitchToConversations
            }
            TabBackAction.ExitApp -> TabBackAction.ExitApp
        }
    }
}
