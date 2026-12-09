package one.coing.app.ui.model

import one.coing.app.data.model.ConversationBranchMessage

internal fun List<AgentChatMessageUi>.branchMessageOutline(): List<ConversationBranchMessage> = mapIndexed { index, message ->
    ConversationBranchMessage(
        id = message.id,
        sortIndex = index,
        type = when (message) {
            is UserMessageUi -> "user"
            is AgentMessageUi -> "assistant"
            is SystemNoticeMessageUi -> "system_notice"
            is ThinkingMessageUi -> "thinking"
            is ToolActivityMessageUi -> "tool"
            is ToolSummaryMessageUi -> "tool_summary"
            is MediaMessageUi -> "media"
            is InteractionMessageUi -> "interaction"
            else -> ""
        },
        hasContent = message is AgentMessageUi && message.content.isNotBlank() && !message.isStreaming,
        noticeCode = (message as? SystemNoticeMessageUi)?.code?.wireValue.orEmpty(),
    )
}
