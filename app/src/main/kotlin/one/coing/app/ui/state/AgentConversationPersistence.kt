package one.coing.app.ui.state

import android.content.Context
import androidx.room.withTransaction
import one.coing.app.agent.model.provider.AgentModelClient
import one.coing.app.agent.roleplay.RoleplayBinding
import one.coing.app.agent.roleplay.RoleplayMessageState
import one.coing.app.data.model.ReasoningEffort
import one.coing.app.data.db.EtaDatabase
import one.coing.app.data.repository.ConversationBranchRepository
import one.coing.app.ui.model.AgentChatHomeUiState
import one.coing.app.ui.model.AgentChatMessageUi
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 只在事务提交后推进保存基线，不持有输入草稿、待发送图片等临时 UI 状态。 */
internal class AgentConversationPersistence(initial: AgentConversationStore.Snapshot? = null) {
    private val mutex = Mutex()
    // 未对齐的会话不进入基线，首次保存按新会话整段写入，重排 sort_index。
    private var saved = initial?.let { snapshot -> project(snapshot) - snapshot.unalignedConversationIds }.orEmpty()
    // 已提交但尚未进入 Main 状态的分支必须合入旧快照，直到保存队列观察到发布后的状态。
    private var unpublishedBranches = emptyMap<String, Content>()

    suspend fun save(context: Context, snapshot: AgentConversationStore.Snapshot) = mutex.withLock {
        val projected = project(snapshot)
        val current = unpublishedBranches + projected
        AgentConversationStore.saveChanges(context, snapshot.selectedConversationId, current, saved)
        saved = current
        unpublishedBranches = unpublishedBranches - projected.keys
    }

    suspend fun branch(
        context: Context,
        sourceId: String,
        targetMessageId: String,
        branchId: String,
        title: String,
        now: Long,
        projectId: String? = null,
    ): AgentChatHomeUiState = mutex.withLock {
        val database = EtaDatabase.get(context)
        val state = database.withTransaction {
            ConversationBranchRepository.create(database, sourceId, targetMessageId, branchId, title, now)
            checkNotNull(AgentConversationStore.loadConversation(context, branchId))
        }
        val content = Content(state, title, now, projectId = projectId, lastReadAt = now)
        saved = saved + (branchId to content)
        unpublishedBranches = unpublishedBranches + (branchId to content)
        state
    }

    suspend fun adoptConversation(
        id: String,
        state: AgentChatHomeUiState,
        title: String,
        updatedAt: Long,
        isPinned: Boolean = false,
        projectId: String? = null,
        lastReadAt: Long? = null,
        isMuted: Boolean? = null,
    ) = mutex.withLock {
        // 采纳已持久化窗口只换消息窗口，不重置已读/免打扰基线；
        // 未显式传入时沿用旧基线，避免下次保存把未变更的会话行整行重写。
        val previous = saved[id]
        saved = saved + (id to Content(
            state, title, updatedAt, isPinned, projectId,
            lastReadAt = lastReadAt ?: previous?.lastReadAt ?: 0L,
            isMuted = isMuted ?: previous?.isMuted ?: false,
        ))
    }

    /**
     * 前插已持久化的不可变历史页时同步前移保存基线起点，不触碰尾部尚未落盘的流式差异。
     * 仅在旧起点与前插区间严格连续时推进；若存在 sort_index 空洞则留给下次保存整段对齐。
     */
    suspend fun prependEarlierMessages(
        id: String,
        earlierMessages: List<AgentChatMessageUi>,
        expectedPreviousStartIndex: Int,
        newStartIndex: Int,
    ) = mutex.withLock {
        val current = saved[id] ?: return@withLock
        if (!current.isConversationLoaded || current.messageStartIndex != expectedPreviousStartIndex) return@withLock
        if (newStartIndex + earlierMessages.size != expectedPreviousStartIndex) return@withLock
        saved = saved + (id to current.copy(
            messages = earlierMessages + current.messages,
            messageStartIndex = newStartIndex,
        ))
    }

    suspend fun forgetConversation(id: String) = mutex.withLock {
        saved = saved - id
    }

    private fun project(snapshot: AgentConversationStore.Snapshot): Map<String, Content> =
        snapshot.conversationsById.mapValues { (id, state) ->
            Content(
                state = state,
                title = snapshot.titles[id].orEmpty(),
                updatedAt = snapshot.updatedAt[id] ?: 0L,
                isPinned = id in snapshot.pinnedIds,
                projectId = snapshot.projectIds[id],
                lastReadAt = snapshot.lastReadAt[id] ?: 0L,
                isMuted = id in snapshot.mutedIds,
            )
        }

    internal data class Content(
        val title: String,
        val updatedAt: Long,
        val isPinned: Boolean,
        val projectId: String?,
        val reasoningEffort: ReasoningEffort,
        val appliedRuntimeRunIds: List<String>,
        val roleplay: RoleplayBinding?,
        val roleplayMessages: RoleplayMessageState,
        val modelId: String?,
        val messages: List<AgentChatMessageUi>,
        val history: List<AgentModelClient.ConversationMessage>,
        val journal: List<AgentModelClient.ConversationMessage>,
        val isConversationLoaded: Boolean,
        val messageStartIndex: Int,
        val lastReadAt: Long = 0L,
        val isMuted: Boolean = false,
    ) {
        constructor(
            state: AgentChatHomeUiState,
            title: String,
            updatedAt: Long,
            isPinned: Boolean = false,
            projectId: String? = null,
            lastReadAt: Long = 0L,
            isMuted: Boolean = false,
        ) : this(
            title, updatedAt, isPinned, projectId, state.reasoningEffort, state.appliedRuntimeRunIds,
            state.roleplay, if (state.roleplay == null) RoleplayMessageState() else state.roleplayMessages,
            state.modelId, state.messages, state.history, state.journal.ifEmpty { state.history },
            state.isConversationLoaded, state.messageStartIndex, lastReadAt, isMuted,
        )

        fun sameMetadata(other: Content): Boolean =
            title == other.title && updatedAt == other.updatedAt && isPinned == other.isPinned &&
                projectId == other.projectId &&
                reasoningEffort == other.reasoningEffort &&
                appliedRuntimeRunIds == other.appliedRuntimeRunIds && roleplay == other.roleplay &&
                roleplayMessages == other.roleplayMessages && modelId == other.modelId &&
                lastReadAt == other.lastReadAt && isMuted == other.isMuted
    }
}
