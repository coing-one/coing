package one.coing.app.ui.wechat

import one.coing.app.ui.state.conversationUnreadCountFor
import one.coing.app.ui.state.chatForegroundLastReadAt
import one.coing.app.ui.state.lastReadAtOnEnteringChat
import one.coing.app.ui.state.lastReadAtOnLeavingChat
import one.coing.app.ui.state.normalizedConversationLastReadAt
import one.coing.app.ui.state.unreadBaselineAfterLastReadAtNormalization
import one.coing.app.ui.state.unloadedBaselineAfterUnload
import one.coing.app.ui.state.unloadedUnreadCountAfterNewAssistantMessages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeChatUnreadPolicyTest {
    @Test
    fun selectedConversationStaysUnreadOnListAndClearsOnlyInForegroundChat() {
        val timestamps = listOf(50L, 150L, 160L, 0L)
        // 冷启动停在列表：选中会话的新回复仍计未读。
        assertEquals(
            2,
            conversationUnreadCountFor(
                conversationId = "c1",
                selectedConversationId = "c1",
                chatScreenForeground = false,
                isConversationLoaded = true,
                lastReadAt = 100L,
                loadedMessageTimestamps = timestamps,
                persistedUnreadCount = 0,
            ),
        )
        // 只有聊天页在前台且该会话为当前会话时才清零。
        assertEquals(
            0,
            conversationUnreadCountFor(
                conversationId = "c1",
                selectedConversationId = "c1",
                chatScreenForeground = true,
                isConversationLoaded = true,
                lastReadAt = 100L,
                loadedMessageTimestamps = timestamps,
                persistedUnreadCount = 0,
            ),
        )
        // 另一个会话即使用户在聊天页也不受影响。
        assertEquals(
            1,
            conversationUnreadCountFor(
                conversationId = "c2",
                selectedConversationId = "c1",
                chatScreenForeground = true,
                isConversationLoaded = true,
                lastReadAt = 100L,
                loadedMessageTimestamps = listOf(120L),
                persistedUnreadCount = 0,
            ),
        )
        // 未加载会话沿用库内计数。
        assertEquals(
            3,
            conversationUnreadCountFor(
                conversationId = "c3",
                selectedConversationId = "c1",
                chatScreenForeground = true,
                isConversationLoaded = false,
                lastReadAt = 100L,
                loadedMessageTimestamps = emptyList(),
                persistedUnreadCount = 3,
            ),
        )
    }

    @Test
    fun mutedConversationShowsDotOnlyWithoutCountPill() {
        val muted = weChatUnreadBadge(unreadCount = 5, isMuted = true)
        assertTrue(muted.showDot)
        assertEquals(0, muted.count)

        val normal = weChatUnreadBadge(unreadCount = 5, isMuted = false)
        assertTrue(normal.showDot)
        assertEquals(5, normal.count)

        val read = weChatUnreadBadge(unreadCount = 0, isMuted = false)
        assertFalse(read.showDot)
        assertEquals(0, read.count)
    }

    @Test
    fun unloadedConversationShowsUnreadAfterNewBackgroundReply() {
        // 卸载后写进已卸载会话的新回复：库内基线可能仍是 0，但残留/新到消息时间 > lastReadAt 仍计未读。
        assertEquals(
            1,
            conversationUnreadCountFor(
                conversationId = "c-unloaded",
                selectedConversationId = "other",
                chatScreenForeground = false,
                isConversationLoaded = false,
                lastReadAt = 100L,
                loadedMessageTimestamps = listOf(250L),
                persistedUnreadCount = 0,
            ),
        )
        // 卸载时落一次计数，之后新助手消息按 id 增量计入，流式占位同 id 更新不重复计数。
        val afterUnload = unloadedUnreadCountAfterNewAssistantMessages(
            previousUnreadCount = 1,
            previousAssistantIds = setOf("a2"),
            assistantMessages = listOf("a2" to 200L, "a3" to 300L),
            lastReadAt = 100L,
        )
        assertEquals(2, afterUnload)
        assertEquals(
            2,
            unloadedUnreadCountAfterNewAssistantMessages(
                previousUnreadCount = afterUnload,
                previousAssistantIds = setOf("a2", "a3"),
                assistantMessages = listOf("a2" to 200L, "a3" to 300L),
                lastReadAt = 100L,
            ),
        )
        // 时间不晚于 lastReadAt 的旧助手消息不计未读。
        assertEquals(
            0,
            unloadedUnreadCountAfterNewAssistantMessages(
                previousUnreadCount = 0,
                previousAssistantIds = emptySet(),
                assistantMessages = listOf("old" to 100L),
                lastReadAt = 100L,
            ),
        )
    }

    @Test
    fun streamingReplyFinishedAfterLeavingChatStaysUnread() {
        // 首字 200ms，离开时刻 1000ms：lastReadAt 只推进到 199，不越过仍在流式的消息创建时间。
        val leaveReadAt = lastReadAtOnLeavingChat(now = 1000L, pendingAssistantCreatedAtMillis = listOf(200L))
        assertEquals(199L, leaveReadAt)
        // 退出后写完（时间仍为首字 200）该条仍计未读。
        assertEquals(
            1,
            conversationUnreadCountFor(
                conversationId = "c-stream",
                selectedConversationId = "c-stream",
                chatScreenForeground = false,
                isConversationLoaded = true,
                lastReadAt = leaveReadAt,
                loadedMessageTimestamps = listOf(200L),
                persistedUnreadCount = 0,
            ),
        )
        // 已无流式回复时离开，lastReadAt 正常推进到 now。
        assertEquals(1000L, lastReadAtOnLeavingChat(now = 1000L, pendingAssistantCreatedAtMillis = emptyList()))
        // 聊天页停留期间到达的回复：及时把 lastReadAt 推进到消息时间（不回退），进程被杀后不复活未读。
        val chatReadAt = chatForegroundLastReadAt(currentLastReadAt = 100L, latestAssistantCreatedAtMillis = 200L)
        assertEquals(200L, chatReadAt)
        assertEquals(
            0,
            conversationUnreadCountFor(
                conversationId = "c-stream",
                selectedConversationId = "c-stream",
                chatScreenForeground = false,
                isConversationLoaded = true,
                lastReadAt = chatReadAt,
                loadedMessageTimestamps = listOf(200L),
                persistedUnreadCount = 0,
            ),
        )
        assertEquals(250L, chatForegroundLastReadAt(currentLastReadAt = 250L, latestAssistantCreatedAtMillis = 200L))
    }

    @Test
    fun legacyBackupLastReadAtNormalizesToUpdatedAt() {
        assertEquals(50L, normalizedConversationLastReadAt(lastReadAt = 0L, updatedAt = 50L))
        assertEquals(70L, normalizedConversationLastReadAt(lastReadAt = 70L, updatedAt = 50L))
    }

    @Test
    fun leavingChatWithStreamingFlagDoesNotRollBackReadMessages() {
        // 流式占位 1000ms 创建、后续已读到 1100ms；1200ms 离开时不回退到 999ms。
        val leaveReadAt = lastReadAtOnLeavingChat(
            now = 1200L,
            pendingAssistantCreatedAtMillis = listOf(1000L),
            currentLastReadAt = 1100L,
        )
        assertEquals(1100L, leaveReadAt)
        // 已读消息（1050ms）不因残留流式标记复活。
        assertEquals(
            0,
            conversationUnreadCountFor(
                conversationId = "c-rollback",
                selectedConversationId = "other",
                chatScreenForeground = false,
                isConversationLoaded = true,
                lastReadAt = leaveReadAt,
                loadedMessageTimestamps = listOf(1050L),
                persistedUnreadCount = 0,
            ),
        )
        // 尚无更晚已读时只让流式消息本身（1000ms）未读：lastReadAt 停在 999ms。
        assertEquals(
            999L,
            lastReadAtOnLeavingChat(
                now = 1200L,
                pendingAssistantCreatedAtMillis = listOf(1000L),
                currentLastReadAt = 500L,
            ),
        )
        // 进入聊天同样不越过流式首字、不早于已读下限。
        assertEquals(
            999L,
            lastReadAtOnEnteringChat(
                now = 1200L,
                currentLastReadAt = 500L,
                pendingAssistantCreatedAtMillis = listOf(1000L),
            ),
        )
        assertEquals(
            1100L,
            lastReadAtOnEnteringChat(
                now = 1200L,
                currentLastReadAt = 1100L,
                pendingAssistantCreatedAtMillis = listOf(1000L),
            ),
        )
        // 被已读地板遮挡的流式消息通过强制未读 id 单独计 1，其它已读消息不复活。
        assertEquals(
            1,
            conversationUnreadCountFor(
                conversationId = "c-forced",
                selectedConversationId = "other",
                chatScreenForeground = false,
                isConversationLoaded = true,
                lastReadAt = 1100L,
                loadedMessageTimestamps = listOf(1000L, 1050L),
                persistedUnreadCount = 0,
                loadedAssistantMessageIds = listOf("stream", "read-later"),
                forcedUnreadAssistantIds = setOf("stream"),
            ),
        )
    }

    @Test
    fun foregroundAdvanceClampsToNowAndStopsBeforeStreamingFirstToken() {
        // 未来时间戳（5000ms）不得把 lastReadAt 推到 now（1000ms）之后。
        assertEquals(
            1000L,
            chatForegroundLastReadAt(
                currentLastReadAt = 100L,
                latestAssistantCreatedAtMillis = 5000L,
                now = 1000L,
            ),
        )
        // 停留期间流式首字 200ms 不得当作已读落盘：只推进到 199ms。
        val streamingReadAt = chatForegroundLastReadAt(
            currentLastReadAt = 100L,
            latestAssistantCreatedAtMillis = 200L,
            now = 1000L,
            pendingAssistantCreatedAtMillis = listOf(200L),
        )
        assertEquals(199L, streamingReadAt)
        // 此时杀进程/切后台，回复写完（createdAt=200）仍计未读。
        assertEquals(
            1,
            conversationUnreadCountFor(
                conversationId = "c-stream-killed",
                selectedConversationId = "other",
                chatScreenForeground = false,
                isConversationLoaded = true,
                lastReadAt = streamingReadAt,
                loadedMessageTimestamps = listOf(200L),
                persistedUnreadCount = 0,
            ),
        )
    }

    @Test
    fun unloadedIncrementDeduplicatesIdsAndSubtractsRemovalOrReplacement() {
        // 占位+定稿同 id 并存只计一次。
        assertEquals(
            1,
            unloadedUnreadCountAfterNewAssistantMessages(
                previousUnreadCount = 0,
                previousAssistantIds = emptySet(),
                assistantMessages = listOf("a1" to 200L, "a1" to 200L),
                lastReadAt = 100L,
            ),
        )
        // 未加载期间删除已计助手消息回减。
        assertEquals(
            0,
            unloadedUnreadCountAfterNewAssistantMessages(
                previousUnreadCount = 1,
                previousAssistantIds = setOf("a1"),
                assistantMessages = emptyList(),
                lastReadAt = 100L,
                previousAssistantCreatedAtMillis = mapOf("a1" to 200L),
            ),
        )
        // 替换：旧 id 回减，新 id 计入。
        assertEquals(
            1,
            unloadedUnreadCountAfterNewAssistantMessages(
                previousUnreadCount = 1,
                previousAssistantIds = setOf("a1"),
                assistantMessages = listOf("a2" to 300L),
                lastReadAt = 100L,
                previousAssistantCreatedAtMillis = mapOf("a1" to 200L),
            ),
        )
    }

    @Test
    fun firstUnloadedConversationDoesNotCountAllHistoryUnread() {
        // 首次出现即未加载且 lastReadAt=0：按归一目标取 updatedAt，旧历史不全屏未读，仅之后新回复计入。
        val normalizedReadAt = normalizedConversationLastReadAt(
            lastReadAt = 0L,
            updatedAt = 500L,
            now = 1000L,
        )
        assertEquals(500L, normalizedReadAt)
        assertEquals(
            0,
            unloadedUnreadCountAfterNewAssistantMessages(
                previousUnreadCount = 0,
                previousAssistantIds = emptySet(),
                assistantMessages = listOf("old-1" to 200L, "old-2" to 500L),
                lastReadAt = normalizedReadAt,
            ),
        )
        assertEquals(
            1,
            unloadedUnreadCountAfterNewAssistantMessages(
                previousUnreadCount = 0,
                previousAssistantIds = emptySet(),
                assistantMessages = listOf("old-1" to 200L, "new-1" to 700L),
                lastReadAt = normalizedReadAt,
            ),
        )
        // 负 lastReadAt 与 updatedAt<=0 边界归一（updatedAt 优先，其次 now）。
        assertEquals(700L, normalizedConversationLastReadAt(lastReadAt = -5L, updatedAt = 700L, now = 1000L))
        assertEquals(1000L, normalizedConversationLastReadAt(lastReadAt = -5L, updatedAt = 0L, now = 1000L))
        // 卸载落基线：窗口不完整时取 max，窗口完整时用精确派生值。
        assertEquals(
            3,
            unloadedBaselineAfterUnload(
                existingUnreadCount = 3,
                windowDerivedUnreadCount = 1,
                isCompleteWindow = false,
            ),
        )
        assertEquals(
            1,
            unloadedBaselineAfterUnload(
                existingUnreadCount = 3,
                windowDerivedUnreadCount = 1,
                isCompleteWindow = true,
            ),
        )
    }

    @Test
    fun normalizedLastReadAtRecomputesPollutedUnreadBaselineButKeepsNormalRows() {
        // 负数 lastReadAt：SQL 旧基线按 created_at > -5 计得全部历史 3 条；归一到 updatedAt=500 后重算为 1。
        val negativeNormalized = normalizedConversationLastReadAt(lastReadAt = -5L, updatedAt = 500L, now = 1000L)
        assertEquals(500L, negativeNormalized)
        assertEquals(
            1,
            unreadBaselineAfterLastReadAtNormalization(
                rawLastReadAt = -5L,
                normalizedLastReadAt = negativeNormalized,
                previousBaseline = 3,
                recomputedBaseline = 1,
            ),
        )
        // 0 且 updatedAt<=0：归一到 now=1000，历史不再计未读（重算 0）。
        val zeroNormalized = normalizedConversationLastReadAt(lastReadAt = 0L, updatedAt = 0L, now = 1000L)
        assertEquals(1000L, zeroNormalized)
        assertEquals(
            0,
            unreadBaselineAfterLastReadAtNormalization(
                rawLastReadAt = 0L,
                normalizedLastReadAt = zeroNormalized,
                previousBaseline = 3,
                recomputedBaseline = 0,
            ),
        )
        // 正常正值 lastReadAt：归一不变，原 SQL 基线原样保留，不被清零/改写。
        assertEquals(
            2,
            unreadBaselineAfterLastReadAtNormalization(
                rawLastReadAt = 100L,
                normalizedLastReadAt = 100L,
                previousBaseline = 2,
                recomputedBaseline = 0,
            ),
        )
    }
}
