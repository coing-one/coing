package one.coing.app.ui.state

import one.coing.app.agent.model.provider.AgentModelClient
import one.coing.app.ui.model.AgentChatMessageUi
import one.coing.app.ui.model.AgentChatUiState
import one.coing.app.ui.model.UserMessageUi

/** 以用户轮次为边界同步裁剪展示消息与模型上下文。 */
internal object AgentConversationRevisionReducer {
    data class Boundary(
        val userMessage: UserMessageUi,
        val userMessageIndex: Int,
        val historyPrefix: List<AgentModelClient.ConversationMessage>,
        val journalPrefix: List<AgentModelClient.ConversationMessage> = historyPrefix,
        val laterTurnCount: Int,
        val contextWasCompacted: Boolean,
    )

    fun boundary(state: AgentChatUiState, targetMessageId: String): Boundary? {
        val targetIndex = state.messages.indexOfFirst { it.id == targetMessageId }
        if (targetIndex < 0) return null
        val userMessageIndex = (targetIndex downTo 0).firstOrNull { index ->
            (state.messages[index] as? UserMessageUi)?.displayOnly == false
        } ?: return null
        val userMessage = state.messages[userMessageIndex] as UserMessageUi
        val userMessageIndices = state.messages.indices.filter {
            (state.messages[it] as? UserMessageUi)?.displayOnly == false
        }
        val targetUserOrdinal = userMessageIndices.indexOf(userMessageIndex)
        if (targetUserOrdinal < 0) return null
        val turnsFromEnd = userMessageIndices.size - targetUserOrdinal

        val historySlice = sliceBeforeTurnFromTail(state.history, turnsFromEnd)
        val journalSlice = sliceBeforeTurnFromTail(state.journal, turnsFromEnd)

        // 优先保留已压缩的活跃 history；只有目标轮次已被折叠或使摘要失效时，才从原始 journal 重建。
        val (historyPrefix, compacted) = when {
            historySlice != null && !historySlice.invalidatesSummary -> {
                historySlice.prefix to false
            }
            journalSlice != null && !journalSlice.invalidatesSummary -> {
                journalSlice.prefix to false
            }
            historySlice != null -> {
                historySlice.cleanedPrefix to true
            }
            else -> {
                emptyList<AgentModelClient.ConversationMessage>() to true
            }
        }
        val journalPrefix = if (state.journal.isNotEmpty()) {
            journalSlice?.cleanedPrefix ?: emptyList()
        } else {
            historyPrefix
        }

        return Boundary(
            userMessage = userMessage,
            userMessageIndex = userMessageIndex,
            historyPrefix = historyPrefix,
            journalPrefix = journalPrefix,
            laterTurnCount = turnsFromEnd - 1,
            contextWasCompacted = compacted,
        )
    }

    private data class PrefixSlice(
        val prefix: List<AgentModelClient.ConversationMessage>,
        val invalidatesSummary: Boolean,
        val cleanedPrefix: List<AgentModelClient.ConversationMessage>,
    )

    private fun sliceBeforeTurnFromTail(
        source: List<AgentModelClient.ConversationMessage>,
        turnsFromEnd: Int,
    ): PrefixSlice? {
        if (source.isEmpty()) return null
        val userIndices = source.indices.filter { source[it].role == "user" }
        // 旧版本可能已经丢失前缀；只能对已有记录做尾部对齐，不能伪造恢复。
        val retainedUserOrdinal = userIndices.size - turnsFromEnd
        val cutIndex = userIndices.getOrNull(retainedUserOrdinal) ?: return null
        val prefix = source.take(cutIndex)
        val targetTurn = prefix.sumOf { it.compactedUserTurns + if (it.role == "user") 1 else 0 } + 1
        val invalidatesSummary = prefix.any { it.contextSummary && it.summaryThroughUserTurn >= targetTurn }
        val cleanedPrefix = if (invalidatesSummary) {
            prefix.filterNot { it.contextSummary && it.summaryThroughUserTurn >= targetTurn }
        } else {
            prefix
        }
        return PrefixSlice(
            prefix = prefix,
            invalidatesSummary = invalidatesSummary,
            cleanedPrefix = cleanedPrefix,
        )
    }

    fun deleteFromTurn(state: AgentChatUiState, targetMessageId: String): AgentChatUiState? {
        val boundary = boundary(state, targetMessageId) ?: return null
        return state.copy(
            messages = state.messages.take(boundary.userMessageIndex),
            history = boundary.historyPrefix,
            journal = boundary.journalPrefix,
            messageEdit = null,
        )
    }

    /**
     * 只删除指定的那一条消息，不动它后面的一轮。
     *
     * 与 [deleteFromTurn]（以用户轮次为边界截断）不同：这里只从展示列表里移除目标消息，
     * 并在模型上下文（history/journal）里同步移除对应条目。若目标是工具活动/媒体消息
     * （id 形如 `runId-tool-round-toolCallId`），还会清掉对应 tool 结果和 assistant 的
     * tool_call；移除后留下没有对应 assistant tool_calls 的孤立 tool 结果一并清掉，
     * 避免下一次请求被服务端拒绝。
     */
    fun deleteSingle(state: AgentChatUiState, targetMessageId: String): AgentChatUiState? {
        if (state.messages.none { it.id == targetMessageId }) return null
        val messages = state.messages.filterNot { it.id == targetMessageId }
        val history = pruneContext(state.history, targetMessageId)
        val journal = if (state.journal.isEmpty()) state.journal else pruneContext(state.journal, targetMessageId)
        return state.copy(messages = messages, history = history, journal = journal, messageEdit = null)
    }

    /** 移除目标消息（含 UI 与模型侧 id 差异、工具/媒体 id 映射），并清掉失去归属的 tool 结果。 */
    private fun pruneContext(
        source: List<AgentModelClient.ConversationMessage>,
        removedMessageId: String,
    ): List<AgentModelClient.ConversationMessage> {
        val removedMessageIds = buildSet {
            add(removedMessageId)
            // UI 助手消息 id 为 assistant-<runId>-<round>-<index>，模型侧为 assistant-<runId>-<round>。
            if (removedMessageId.startsWith("assistant-")) {
                val trimmed = removedMessageId.substringBeforeLast('-', missingDelimiterValue = "")
                if (trimmed.isNotBlank() && removedMessageId.substringAfterLast('-').toIntOrNull() != null) {
                    add(trimmed)
                }
            }
        }
        val removedToolCallIds = buildSet {
            val marker = removedMessageId.indexOf("-tool-")
            if (marker >= 0) {
                val afterRound = removedMessageId.substring(marker + "-tool-".length)
                val callId = afterRound.substringAfter('-', missingDelimiterValue = "")
                if (callId.isNotBlank() && callId != "unknown") add(callId)
            }
        }
        val trimmed = source.filterNot { message ->
            message.messageId in removedMessageIds ||
                (message.role == "tool" && message.toolCallId.isNotBlank() && message.toolCallId in removedToolCallIds)
        }
        val sanitized = trimmed.mapNotNull { message ->
            if (message.role != "assistant" || message.toolCallsJson.isBlank() || removedToolCallIds.isEmpty()) {
                return@mapNotNull message
            }
            val filtered = filterToolCalls(message.toolCallsJson, removedToolCallIds)
            if (filtered == null) return@mapNotNull message
            if (filtered == "[]" && message.content.isBlank()) null
            else message.copy(toolCallsJson = filtered)
        }
        val callIds = sanitized
            .filter { it.role == "assistant" && it.toolCallsJson.isNotBlank() }
            .flatMap { extractToolCallIds(it.toolCallsJson) }
            .toSet()
        return sanitized.filterNot { it.role == "tool" && it.toolCallId.isNotBlank() && it.toolCallId !in callIds }
    }

    /** 从 tool_calls JSON 里取出 id 字段；解析失败按空处理（宁可不裁剪，也不误删）。 */
    private fun extractToolCallIds(json: String): List<String> = runCatching {
        val array = org.json.JSONArray(json)
        (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.optString("id")?.takeIf { it.isNotBlank() }
        }
    }.getOrDefault(emptyList())

    /** 过滤掉被删除消息对应的 tool_call；返回 null 表示 JSON 不可解析，保持原样。 */
    private fun filterToolCalls(json: String, removedIds: Set<String>): String? = runCatching {
        val array = org.json.JSONArray(json)
        val kept = org.json.JSONArray()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
            val id = item?.optString("id").orEmpty()
            if (id !in removedIds) kept.put(item ?: array.opt(index))
        }
        kept.toString()
    }.getOrNull()

    fun visibleMessagesForEdit(
        messages: List<AgentChatMessageUi>,
        targetMessageId: String?,
    ): List<AgentChatMessageUi> {
        if (targetMessageId == null) return messages
        val targetIndex = messages.indexOfFirst { it.id == targetMessageId }
        return if (targetIndex < 0) messages else messages.take(targetIndex + 1)
    }
}
