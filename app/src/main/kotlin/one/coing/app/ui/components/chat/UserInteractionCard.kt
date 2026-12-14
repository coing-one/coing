package one.coing.app.ui.components.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import one.coing.app.R
import one.coing.app.agent.interaction.UserInteractionPayload
import one.coing.app.agent.interaction.UserInteractionRegistry
import one.coing.app.ui.model.InteractionKind
import one.coing.app.ui.model.InteractionMessageUi
import one.coing.app.ui.model.InteractionStatus
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 会话内交互卡片：`ask_user` 提问卡 / `request_approval` 审批卡。
 * pending 时可点选选项、输入文本或批准/拒绝，应答经 [UserInteractionRegistry]
 * 回给正在等待的工具执行器；终态（已答复/未答复）只展示结果，不再可点。
 */
@Composable
internal fun UserInteractionCard(
    message: InteractionMessageUi,
    assistantOverlay: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val wechat = LocalWeChatChat.current?.takeUnless { assistantOverlay }
    val horizontalPad = when {
        wechat != null -> 0.dp
        assistantOverlay -> 14.dp
        else -> 20.dp
    }
    val maxCardWidth = when {
        wechat != null -> 1000.dp
        assistantOverlay -> 280.dp
        else -> 340.dp
    }
    val surfaceBg = wechat?.palette?.otherBubble ?: MiuixTheme.colorScheme.surfaceContainerHigh
    val borderColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)

    // 本地即时反馈：应答提交成功后先行展示，投影层的终态更新随后覆盖为同一结果。
    var localAnswer by remember(message.id) { mutableStateOf<String?>(null) }
    var localExpired by remember(message.id) { mutableStateOf(false) }
    var draft by remember(message.id) { mutableStateOf("") }

    val effectiveStatus = when {
        message.status != InteractionStatus.Pending -> message.status
        localAnswer != null -> InteractionStatus.Answered
        localExpired -> InteractionStatus.Unanswered
        else -> InteractionStatus.Pending
    }
    val effectiveAnswer = localAnswer ?: message.answer

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = if (wechat != null) 0.dp else 6.dp),
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = maxCardWidth)
                .then(
                    if (wechat != null) {
                        // 微信模式：对方气泡形态，无卡片边框
                        Modifier.clip(RoundedCornerShape(4.dp)).background(surfaceBg)
                    } else {
                        Modifier.squircleSurface(color = surfaceBg, cornerRadius = 18.dp)
                            .squircleBorder(1.dp, borderColor, 18.dp)
                    },
                )
                .padding(
                    horizontal = if (wechat != null) 10.dp else 14.dp,
                    vertical = if (wechat != null) 10.dp else 12.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (wechat == null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = if (message.kind == InteractionKind.Approval) {
                        Icons.Rounded.FactCheck
                    } else {
                        Icons.Rounded.HelpOutline
                    },
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(
                        if (message.kind == InteractionKind.Approval) {
                            R.string.interaction_approval_title
                        } else {
                            R.string.interaction_question_title
                        },
                    ),
                    style = MiuixTheme.textStyles.subtitle,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
            Text(
                text = message.prompt,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
            )
            if (message.details.isNotBlank()) {
                Text(
                    text = message.details,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            when (effectiveStatus) {
                InteractionStatus.Pending -> {
                    Text(
                        text = stringResource(R.string.interaction_waiting),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    if (message.kind == InteractionKind.Approval) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                text = stringResource(R.string.interaction_reject),
                                onClick = {
                                    if (UserInteractionRegistry.respond(
                                            message.requestId,
                                            UserInteractionPayload.ANSWER_REJECTED,
                                        )
                                    ) {
                                        localAnswer = UserInteractionPayload.ANSWER_REJECTED
                                    } else {
                                        localExpired = true
                                    }
                                },
                                colors = ButtonDefaults.textButtonColors(),
                                minHeight = 36.dp,
                                textStyle = MiuixTheme.textStyles.body2,
                            )
                            TextButton(
                                text = stringResource(R.string.interaction_approve),
                                onClick = {
                                    if (UserInteractionRegistry.respond(
                                            message.requestId,
                                            UserInteractionPayload.ANSWER_APPROVED,
                                        )
                                    ) {
                                        localAnswer = UserInteractionPayload.ANSWER_APPROVED
                                    } else {
                                        localExpired = true
                                    }
                                },
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                minHeight = 36.dp,
                                textStyle = MiuixTheme.textStyles.body2,
                            )
                        }
                    } else {
                        message.options.forEach { option ->
                            TextButton(
                                text = option,
                                onClick = {
                                    if (UserInteractionRegistry.respond(message.requestId, option)) {
                                        localAnswer = option
                                    } else {
                                        localExpired = true
                                    }
                                },
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                minHeight = 36.dp,
                                textStyle = MiuixTheme.textStyles.body2,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (message.allowText) {
                            BasicTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                textStyle = MiuixTheme.textStyles.body1.copy(
                                    color = MiuixTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .squircleSurface(
                                        color = MiuixTheme.colorScheme.surfaceContainer,
                                        cornerRadius = 12.dp,
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                decorationBox = { inner ->
                                    if (draft.isBlank()) {
                                        Text(
                                            text = stringResource(R.string.interaction_text_hint),
                                            style = MiuixTheme.textStyles.body1,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                    inner()
                                },
                            )
                            TextButton(
                                text = stringResource(R.string.interaction_submit),
                                onClick = {
                                    val answer = draft.trim()
                                    if (answer.isNotEmpty()) {
                                        if (UserInteractionRegistry.respond(message.requestId, answer)) {
                                            localAnswer = answer
                                        } else {
                                            localExpired = true
                                        }
                                    }
                                },
                                enabled = draft.isNotBlank(),
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                minHeight = 36.dp,
                                textStyle = MiuixTheme.textStyles.body2,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                InteractionStatus.Answered -> {
                    val answerText = if (message.kind == InteractionKind.Approval) {
                        stringResource(
                            if (effectiveAnswer == UserInteractionPayload.ANSWER_APPROVED) {
                                R.string.interaction_approved
                            } else {
                                R.string.interaction_rejected
                            },
                        )
                    } else {
                        effectiveAnswer
                    }
                    Text(
                        text = "${stringResource(R.string.interaction_answered)}：$answerText",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                InteractionStatus.Unanswered -> {
                    Text(
                        text = stringResource(R.string.interaction_unanswered),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}
