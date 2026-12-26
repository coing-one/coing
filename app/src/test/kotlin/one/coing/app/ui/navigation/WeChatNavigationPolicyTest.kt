package one.coing.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeChatNavigationPolicyTest {
    @Test
    fun backKeyPopsSecondarySwitchesToConversationsAtTabRootAndExitsAtConversationsRoot() {
        assertEquals(TabBackAction.PopWithinTab, resolveTabBack(AppTab.Conversations, 2))
        assertEquals(TabBackAction.SwitchToConversations, resolveTabBack(AppTab.Characters, 1))
        assertEquals(TabBackAction.SwitchToConversations, resolveTabBack(AppTab.Spaces, 1))
        assertEquals(TabBackAction.SwitchToConversations, resolveTabBack(AppTab.Me, 1))
        assertEquals(TabBackAction.ExitApp, resolveTabBack(AppTab.Conversations, 1))
    }

    @Test
    fun dockHiddenOnlyOnChatAndSpaceViewer() {
        assertFalse(shouldShowWeChatDock(AppRoute.Home))
        assertFalse(shouldShowWeChatDock(AppRoute.SpaceViewer("space-1")))
        assertFalse(shouldShowWeChatDock(null))
        assertTrue(shouldShowWeChatDock(AppRoute.Conversations))
        assertTrue(shouldShowWeChatDock(AppRoute.Characters))
        assertTrue(shouldShowWeChatDock(AppRoute.Spaces))
        assertTrue(shouldShowWeChatDock(AppRoute.Me))
        assertTrue(shouldShowWeChatDock(AppRoute.SettingsGroup("conversation")))
        assertTrue(shouldShowWeChatDock(AppRoute.CharacterDetail("expert-programming")))
    }

    @Test
    fun switchingTabsKeepsEachTabStackAndScrollStateIdentity() {
        val stacks = TabStackSet()
        stacks.switchTab(AppTab.Conversations)
        stacks.push(AppRoute.Home)
        stacks.switchTab(AppTab.Characters)
        stacks.push(AppRoute.CharacterDetail("expert-programming"))
        stacks.push(AppRoute.CharacterEditor("expert-programming"))
        stacks.switchTab(AppTab.Me)
        stacks.push(AppRoute.SettingsGroup("data"))

        stacks.switchTab(AppTab.Conversations)
        assertEquals(listOf(AppRoute.Conversations, AppRoute.Home), stacks.stack(AppTab.Conversations))
        stacks.switchTab(AppTab.Characters)
        assertEquals(
            listOf(
                AppRoute.Characters,
                AppRoute.CharacterDetail("expert-programming"),
                AppRoute.CharacterEditor("expert-programming"),
            ),
            stacks.stack(AppTab.Characters),
        )
        stacks.switchTab(AppTab.Me)
        assertEquals(listOf(AppRoute.Me, AppRoute.SettingsGroup("data")), stacks.stack(AppTab.Me))
        // 切栏后返回只弹出当前栏，不影响其他栏栈。
        assertEquals(TabBackAction.PopWithinTab, stacks.pop())
        assertEquals(listOf(AppRoute.Me), stacks.stack(AppTab.Me))
        assertEquals(3, stacks.stack(AppTab.Characters).size)
        assertEquals(2, stacks.stack(AppTab.Conversations).size)
    }

    @Test
    fun deepLinkPushDeduplicatesAndRevealsExistingRoute() {
        val stack = mutableListOf<AppRoute>(
            AppRoute.Me,
            AppRoute.SpeechSettings,
            AppRoute.SpeechRecognition,
        )
        assertFalse(pushRouteDeduped(stack, AppRoute.SpeechSettings))
        assertEquals(listOf(AppRoute.Me, AppRoute.SpeechSettings), stack)
        assertTrue(pushRouteDeduped(stack, AppRoute.McpServerHost))
        assertEquals(
            listOf(AppRoute.Me, AppRoute.SpeechSettings, AppRoute.McpServerHost),
            stack,
        )
        assertFalse(pushRouteDeduped(stack, AppRoute.McpServerHost))
        assertEquals(3, stack.size)
    }

    @Test
    fun reselectingCurrentTabPopsBackToRoot() {
        val stacks = TabStackSet()
        stacks.push(AppRoute.Home)
        stacks.popToRoot()
        assertEquals(listOf(AppRoute.Conversations), stacks.stack(AppTab.Conversations))

        stacks.switchTab(AppTab.Me)
        stacks.push(AppRoute.ScheduledTasks)
        stacks.push(AppRoute.ScheduledTaskDetail("task-1"))
        stacks.popToRoot()
        assertEquals(listOf(AppRoute.Me), stacks.stack(AppTab.Me))
    }
}
