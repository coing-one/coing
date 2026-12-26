package one.coing.app.data.db

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ConversationUnreadDaoTest {
    private lateinit var context: Context
    private lateinit var database: EtaDatabase
    private lateinit var dao: ConversationDao

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        database = Room.inMemoryDatabaseBuilder(context, EtaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.conversationDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun unreadCountDerivesFromLastReadAtAndAssistantMessagesOnly() = runBlocking {
        dao.insertConversations(
            listOf(
                ConversationEntity(
                    id = "c1",
                    title = "测试",
                    thinkingEnabled = false,
                    createdAt = 1L,
                    updatedAt = 2L,
                    lastReadAt = 100L,
                ),
            ),
        )
        dao.insertMessages(
            listOf(
                ConversationMessageEntity("m-old", "c1", 0, "assistant", "old", createdAtMillis = 50L),
                ConversationMessageEntity("m-new", "c1", 1, "assistant", "new", createdAtMillis = 150L),
                ConversationMessageEntity("m-user", "c1", 2, "user", "mine", createdAtMillis = 160L),
                ConversationMessageEntity("m-legacy", "c1", 3, "assistant", "legacy", createdAtMillis = 0L),
            ),
        )
        val before = dao.conversationIndex().single()
        assertEquals(100L, before.lastReadAt)
        assertFalse(before.isMuted)
        assertEquals(1, before.unreadCount)

        dao.updateConversationMuted("c1", true)
        val muted = dao.conversationIndex().single()
        assertTrue(muted.isMuted)
        assertTrue(dao.conversationIdentities().single().isMuted)

        dao.updateConversationLastReadAt("c1", 200L)
        val after = dao.conversationIndex().single()
        assertEquals(200L, after.lastReadAt)
        assertEquals(0, after.unreadCount)
    }
}
