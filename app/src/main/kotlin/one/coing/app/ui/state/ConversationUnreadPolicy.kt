package one.coing.app.ui.state

/**
 * 会话未读计数判定：
 * - 只有聊天页在前台且该会话是当前选中会话时，才视为已读（清零）；
 * - 已加载会话按助手消息时间与 last_read_at 实时派生；
 * - 未加载会话以库内计数为基线，并用卸载后仍保留/新到的助手消息时间兜底，
 *   避免后台/定时/外部归档回复写进已卸载会话后未读消失。
 */
internal fun conversationUnreadCountFor(
    conversationId: String,
    selectedConversationId: String?,
    chatScreenForeground: Boolean,
    isConversationLoaded: Boolean,
    lastReadAt: Long,
    loadedMessageTimestamps: List<Long>,
    persistedUnreadCount: Int,
    loadedAssistantMessageIds: List<String> = emptyList(),
    forcedUnreadAssistantIds: Set<String> = emptySet(),
): Int {
    if (chatScreenForeground && conversationId == selectedConversationId) return 0
    val derived = if (loadedAssistantMessageIds.size == loadedMessageTimestamps.size) {
        loadedMessageTimestamps.indices.count { index ->
            val createdAtMillis = loadedMessageTimestamps[index]
            (createdAtMillis > lastReadAt && createdAtMillis > 0L) ||
                loadedAssistantMessageIds[index] in forcedUnreadAssistantIds
        }
    } else {
        unreadCountFromAssistantTimestamps(loadedMessageTimestamps, lastReadAt)
    }
    if (!isConversationLoaded) return maxOf(persistedUnreadCount, derived)
    return derived
}

internal fun unreadCountFromAssistantTimestamps(
    assistantCreatedAtMillis: List<Long>,
    lastReadAt: Long,
): Int = assistantCreatedAtMillis.count { it > lastReadAt && it > 0L }

internal fun unreadCountFromAssistantMessages(
    assistantMessages: List<Pair<String, Long>>,
    lastReadAt: Long,
    forcedUnreadAssistantIds: Set<String> = emptySet(),
): Int = assistantMessages.count { (id, createdAtMillis) ->
    (createdAtMillis > lastReadAt && createdAtMillis > 0L) || id in forcedUnreadAssistantIds
}

/**
 * 未加载会话收到新助手消息时增量更新未读基线：
 * - 列表内按消息 id 去重（占位与定稿同 id 并存只计一次）；
 * - 仅当消息 createdAtMillis 晚于 lastReadAt 且大于 0 时计未读；
 * - 前态已计未读的助手消息若被删除或替换（不再属于当前未读 id 集合）则回减。
 */
internal fun unloadedUnreadCountAfterNewAssistantMessages(
    previousUnreadCount: Int,
    previousAssistantIds: Set<String>,
    assistantMessages: List<Pair<String, Long>>,
    lastReadAt: Long,
    previousAssistantCreatedAtMillis: Map<String, Long> = emptyMap(),
): Int {
    val dedupedCreatedAtById = LinkedHashMap<String, Long>()
    assistantMessages.forEach { (id, createdAtMillis) ->
        val existing = dedupedCreatedAtById[id]
        dedupedCreatedAtById[id] = if (existing == null) createdAtMillis else maxOf(existing, createdAtMillis)
    }
    val currentUnreadIds = dedupedCreatedAtById
        .filterValues { it > lastReadAt && it > 0L }
        .keys
    val previousUnreadIds = previousAssistantCreatedAtMillis
        .filterValues { it > lastReadAt && it > 0L }
        .keys
    val removed = previousUnreadIds.count { it !in currentUnreadIds }
    val added = currentUnreadIds.count { it !in previousAssistantIds }
    return (previousUnreadCount.coerceAtLeast(0) - removed).coerceAtLeast(0) + added
}

/**
 * 聊天页前台停留期间到达的助手消息及时把 lastReadAt 推进到该消息时间，避免进程被杀后未读复活。
 * - 结果钳制到 now，未来时间戳不得把 lastReadAt 推到未来落盘；
 * - 不得越过仍在流式的助手消息 createdAt（只推进到 earliestPending - 1），
 *   避免流式首字时间被当作已读落盘后，杀进程/切后台期间写完的回复不再计未读。
 */
internal fun chatForegroundLastReadAt(
    currentLastReadAt: Long,
    latestAssistantCreatedAtMillis: Long,
    now: Long = Long.MAX_VALUE,
    pendingAssistantCreatedAtMillis: List<Long> = emptyList(),
): Long {
    val safeNow = now.coerceAtLeast(0L)
    val floor = currentLastReadAt.coerceIn(0L, safeNow)
    val latest = latestAssistantCreatedAtMillis.coerceIn(0L, safeNow)
    val pendingCap = pendingAssistantCreatedAtMillis
        .filter { it > 0L }
        .minOrNull()
        ?.minus(1L)
        ?.coerceAtLeast(0L)
    val target = if (pendingCap != null) minOf(latest, pendingCap) else latest
    return maxOf(floor, target)
}

/**
 * 离开聊天页时的 lastReadAt：
 * - 若仍有流式中的助手消息，不推进到该消息 createdAtMillis 之后（取 createdAt - 1），
 *   这样回复在退出后写完仍满足 createdAtMillis > lastReadAt 而计入未读；
 * - 加地板 currentLastReadAt（进入聊天/停留期间可证明已读的下限），
 *   已读消息不会因残留流式标记被退出动作打回旧时间而批量复活；结果钳制在 [0, now]。
 */
internal fun lastReadAtOnLeavingChat(
    now: Long,
    pendingAssistantCreatedAtMillis: List<Long>,
    currentLastReadAt: Long = 0L,
): Long {
    val safeNow = now.coerceAtLeast(0L)
    val floor = currentLastReadAt.coerceIn(0L, safeNow)
    val earliestPending = pendingAssistantCreatedAtMillis.filter { it > 0L }.minOrNull()
        ?: return safeNow
    val pendingBound = minOf(safeNow, earliestPending - 1L).coerceAtLeast(0L)
    return maxOf(floor, pendingBound)
}

/** 进入聊天页与离开共用同一套推进约束：不越过仍在流式的助手消息，且不回退到当前已读下限之前。 */
internal fun lastReadAtOnEnteringChat(
    now: Long,
    currentLastReadAt: Long = 0L,
    pendingAssistantCreatedAtMillis: List<Long> = emptyList(),
): Long = lastReadAtOnLeavingChat(
    now = now,
    pendingAssistantCreatedAtMillis = pendingAssistantCreatedAtMillis,
    currentLastReadAt = currentLastReadAt,
)

/**
 * 旧备份/旧库缺 lastReadAt（<=0）时归一为会话 updatedAt，避免全部历史助手消息被计未读；
 * 两者都无有效正时间时退到 now（仅把历史视为已读，之后的新回复才计未读）。
 */
internal fun normalizedConversationLastReadAt(
    lastReadAt: Long,
    updatedAt: Long,
    now: Long = System.currentTimeMillis(),
): Long = when {
    lastReadAt > 0L -> lastReadAt
    updatedAt > 0L -> updatedAt
    else -> now.coerceAtLeast(0L)
}

/**
 * B7/FIX5：lastReadAt 被归一改写（原值 <=0）时，旧 SQL/内存未读基线是按无效 last_read_at 算出的
 * （SQL 条件 created_at > last_read_at 会命中全部历史助手消息），不可沿用，改用按归一后 lastReadAt
 * 重算的基线；原值有效且归一未改变时原样保留旧基线，不误伤正常行。
 */
internal fun unreadBaselineAfterLastReadAtNormalization(
    rawLastReadAt: Long,
    normalizedLastReadAt: Long,
    previousBaseline: Int,
    recomputedBaseline: Int,
): Int = if (normalizedLastReadAt != rawLastReadAt) {
    recomputedBaseline.coerceAtLeast(0)
} else {
    previousBaseline.coerceAtLeast(0)
}

/**
 * 卸载落基线：窗口已覆盖全部消息时用精确派生值（允许删除后回减）；
 * 只是消息窗口子集（有更早消息）时取旧基线与窗口派生值较大者，避免基线被写小。
 */
internal fun unloadedBaselineAfterUnload(
    existingUnreadCount: Int,
    windowDerivedUnreadCount: Int,
    isCompleteWindow: Boolean,
): Int = if (isCompleteWindow) {
    windowDerivedUnreadCount.coerceAtLeast(0)
} else {
    maxOf(existingUnreadCount, windowDerivedUnreadCount).coerceAtLeast(0)
}
