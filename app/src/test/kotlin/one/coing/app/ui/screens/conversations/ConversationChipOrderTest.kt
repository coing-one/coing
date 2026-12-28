package one.coing.app.ui.screens.conversations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationChipOrderTest {
    @Test
    fun defaultOrderStartsWithDefaultChip() {
        assertEquals(
            listOf(
                ConversationChip.Default,
                ConversationChip.All,
                ConversationChip.Unread,
                ConversationChip.Pinned,
                ConversationChip.Character,
            ),
            DefaultConversationChipOrder,
        )
        assertEquals(DefaultConversationChipOrder, sanitizeConversationChipOrder(null))
        assertEquals(DefaultConversationChipOrder, sanitizeConversationChipOrder(""))
    }

    @Test
    fun sanitizeDropsUnknownAndDuplicatesAndAppendsMissing() {
        assertEquals(
            listOf(
                ConversationChip.Character,
                ConversationChip.Default,
                ConversationChip.All,
                ConversationChip.Unread,
                ConversationChip.Pinned,
            ),
            sanitizeConversationChipOrder("Character,Bogus,Default,Character"),
        )
    }

    @Test
    fun encodeRoundTripsThroughSanitize() {
        val order = listOf(
            ConversationChip.Pinned,
            ConversationChip.Character,
            ConversationChip.Default,
            ConversationChip.All,
            ConversationChip.Unread,
        )
        assertEquals(order, sanitizeConversationChipOrder(encodeConversationChipOrder(order)))
    }

    @Test
    fun moveSwapsAdjacentAndIgnoresOutOfRange() {
        val order = DefaultConversationChipOrder
        assertEquals(
            listOf(
                ConversationChip.All,
                ConversationChip.Default,
                ConversationChip.Unread,
                ConversationChip.Pinned,
                ConversationChip.Character,
            ),
            moveConversationChip(order, 0, 1),
        )
        assertEquals(order, moveConversationChip(order, 0, 0))
        assertEquals(order, moveConversationChip(order, -1, 2))
        assertEquals(order, moveConversationChip(order, 0, 99))
    }

    @Test
    fun defaultAndCharacterSplitByCharacterName() {
        assertTrue(conversationChipMatches(ConversationChip.Default, null, 0, false))
        assertTrue(conversationChipMatches(ConversationChip.Default, "  ", 0, false))
        assertFalse(conversationChipMatches(ConversationChip.Default, "小满", 0, false))
        assertTrue(conversationChipMatches(ConversationChip.Character, "小满", 0, false))
        assertFalse(conversationChipMatches(ConversationChip.Character, null, 0, false))
        assertTrue(conversationChipMatches(ConversationChip.All, "小满", 0, false))
        assertTrue(conversationChipMatches(ConversationChip.Unread, null, 3, false))
        assertFalse(conversationChipMatches(ConversationChip.Unread, null, 0, false))
        assertTrue(conversationChipMatches(ConversationChip.Pinned, null, 0, true))
        assertFalse(conversationChipMatches(ConversationChip.Pinned, null, 0, false))
    }
}
