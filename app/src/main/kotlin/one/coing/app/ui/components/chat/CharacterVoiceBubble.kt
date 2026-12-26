package one.coing.app.ui.components.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import one.coing.app.R
import one.coing.app.agent.voice.character.CharacterVoicePlaybackController
import one.coing.app.ui.model.MediaMessageUi
import one.coing.app.ui.state.CharacterVoiceBridge
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 角色回复语音条：微信样式为白气泡 + 喇叭 + 时长 + 宽度随时长 + 未播红点，
 * 点按播放/暂停（播放时图标呼吸动画），长按展开「转文字 / 重新合成」。
 * 非微信界面同组件使用主题色。失败时显示真实原因与重试按钮。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CharacterVoiceBubble(
    message: MediaMessageUi,
    wechat: WeChatChatUi?,
    voiceQueue: List<Pair<String, String>> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val playback by CharacterVoicePlaybackController.state.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val revealState = LocalWeChatActionReveal.current
    val failed = message.status == "failed"
    val synthesizing = message.status == "synthesizing"
    val playing = playback.messageId == message.id && playback.playing
    val playbackError = playback.error?.takeIf { playback.messageId == message.id }
    val unread = !failed && !synthesizing && message.id !in playback.playedIds
    var showActionsLocal by remember(message.id) { mutableStateOf(false) }
    val showActions = if (wechat != null) {
        revealState?.revealedMessageId == message.id
    } else {
        showActionsLocal
    }
    val hiddenTextIds by CharacterVoiceBridge.hiddenTextIds.collectAsStateWithLifecycle()
    val textHidden = message.id in hiddenTextIds
    fun hideActions() {
        if (wechat != null) revealState?.hide() else showActionsLocal = false
    }
    val seconds = ((message.durationMs + 999L) / 1000L).coerceAtLeast(1L)
    val bubbleWidth = (72L + seconds * 3L).coerceIn(96L, 220L).toInt().dp
    val synthesisFailedText = stringResource(R.string.character_voice_error_synthesis_failed)

    val background = when {
        failed -> MiuixTheme.colorScheme.error.copy(alpha = 0.12f)
        wechat != null -> wechat.palette.otherBubble
        else -> MiuixTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = when {
        failed -> MiuixTheme.colorScheme.error
        wechat != null -> wechat.palette.text
        else -> MiuixTheme.colorScheme.onSurface
    }
    val accentColor = when {
        failed -> MiuixTheme.colorScheme.error
        wechat != null -> wechat.palette.text
        else -> MiuixTheme.colorScheme.primary
    }
    val shape = if (wechat != null) {
        RoundedCornerShape(WeChatMetrics.BubbleCornerDp.dp)
    } else {
        RoundedCornerShape(18.dp)
    }
    val transition = rememberInfiniteTransition(label = "character_voice_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "character_voice_pulse_alpha",
    )

    val containerModifier = if (wechat != null) {
        modifier
    } else {
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
    }

    Column(modifier = containerModifier) {
        if (failed) {
            Row(
                modifier = Modifier
                    .widthIn(max = 260.dp)
                    .clip(shape)
                    .background(background)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.character_voice_bar_failed,
                        message.error.ifBlank { synthesisFailedText },
                    ),
                    style = MiuixTheme.textStyles.body2,
                    color = contentColor,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                TextButton(
                    text = stringResource(R.string.character_voice_bar_retry),
                    colors = ButtonDefaults.textButtonColors(textColor = contentColor),
                    onClick = { CharacterVoiceBridge.requestRetry(message.id) },
                )
            }
        } else if (synthesizing) {
            Box {
                Row(
                    modifier = Modifier
                        .width(bubbleWidth)
                        .clip(shape)
                        .background(background)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = stringResource(R.string.character_voice_bar_synthesizing),
                        tint = accentColor.copy(alpha = pulse),
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.character_voice_bar_synthesizing),
                        style = MiuixTheme.textStyles.body1,
                        color = contentColor.copy(alpha = 0.7f),
                    )
                }
                if (wechat != null) {
                    WeChatBubbleTail(
                        color = background,
                        isSelf = false,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = (-WeChatMetrics.BubbleTailProtrusionDp).dp),
                    )
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    Row(
                        modifier = Modifier
                            .width(bubbleWidth)
                            .clip(shape)
                            .background(background)
                            .combinedClickable(
                                onClick = {
                                    CharacterVoicePlaybackController.toggleQueue(
                                        voiceQueue,
                                        message.id,
                                        message.filePath,
                                    )
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (wechat != null) {
                                        revealState?.reveal(
                                            message.id,
                                            android.os.SystemClock.elapsedRealtime(),
                                        )
                                    } else {
                                        showActionsLocal = !showActionsLocal
                                    }
                                },
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VolumeUp,
                            contentDescription = stringResource(R.string.character_voice_bar_play_desc),
                            tint = accentColor,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    alpha = if (playing) pulse else 1f
                                    val scale = if (playing) 0.92f + 0.13f * pulse else 1f
                                    scaleX = scale
                                    scaleY = scale
                                },
                        )
                        Text(
                            text = stringResource(R.string.character_voice_bar_duration, seconds.toString()),
                            style = MiuixTheme.textStyles.body1,
                            color = contentColor,
                        )
                        if (message.excerpt) {
                            Text(
                                text = stringResource(R.string.character_voice_bar_excerpt),
                                style = MiuixTheme.textStyles.footnote2,
                                color = contentColor.copy(alpha = 0.7f),
                            )
                        }
                    }
                    if (wechat != null) {
                        WeChatBubbleTail(
                            color = background,
                            isSelf = false,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .offset(x = (-WeChatMetrics.BubbleTailProtrusionDp).dp),
                        )
                    }
                    if (showActions) {
                        WeChatActionMenu(
                            actions = buildList {
                                if (!failed) {
                                    add(
                                        WeChatMenuAction(
                                            icon = ChatActionIcons.Volume,
                                            label = stringResource(R.string.character_voice_bar_replay),
                                            onClick = {
                                                hideActions()
                                                CharacterVoicePlaybackController.replay(message.id, message.filePath)
                                            },
                                        ),
                                    )
                                }
                                add(
                                    WeChatMenuAction(
                                        icon = ChatActionIcons.Refresh,
                                        label = stringResource(R.string.character_voice_bar_resynthesize),
                                        onClick = {
                                            hideActions()
                                            CharacterVoiceBridge.requestRetry(message.id)
                                        },
                                    ),
                                )
                                add(
                                    WeChatMenuAction(
                                        icon = ChatActionIcons.Copy,
                                        label = stringResource(
                                            if (textHidden) R.string.character_voice_bar_show_text
                                            else R.string.character_voice_bar_hide_text,
                                        ),
                                        onClick = {
                                            hideActions()
                                            CharacterVoiceBridge.toggleTextHidden(message.id)
                                        },
                                    ),
                                )
                            },
                            alignEnd = false,
                            onDismiss = { hideActions() },
                        )
                    }
                }
                if (unread) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFA5151)),
                    )
                }
            }
        }
        playbackError?.let { reason ->
            Text(
                text = stringResource(R.string.character_voice_bar_playback_error, reason),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp),
            )
        }
    }
}
