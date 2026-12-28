package one.coing.app.ui.wechat

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import one.coing.app.ui.navigation.AppTab
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.textureBlur

internal fun AppTab.icon(): ImageVector = when (this) {
    AppTab.Conversations -> WeChatChatTabIcon
    AppTab.Characters -> WeChatContactsTabIcon
    AppTab.Spaces -> WeChatCompassTabIcon
    AppTab.Me -> WeChatMeTabIcon
}

/** 列表底部为悬浮 dock 预留的动态余量：dock 高度 + 底部外边距 + 系统导航条高度。 */
@Composable
internal fun weChatDockContentInset() =
    (WeChatDockHeightDp + WeChatDockBottomMarginDp).dp +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/**
 * 悬浮底部 dock：左右 14、距底 14（加安全区），全圆胶囊。
 * 有 miuix-blur Backdrop 时用均匀磨砂模糊（textureBlur，整面同强度），
 * 不用渐进模糊——渐进有一端像素级锐利，看着像玻璃透字。
 * 无运行时着色器时退到磨砂令牌底色（alpha 0.82）；dock 外层不铺黑底，
 * 列表内容从其下方滚过，只剩柔和色块。
 */
@Composable
internal fun WeChatDock(
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
) {
    val palette = rememberWeChatUiPalette()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val shape = WeChatDockShape
    val blurModifier = if (backdrop != null) {
        Modifier.textureBlur(
            backdrop = backdrop,
            shape = shape,
            blurRadius = 24f,
            colors = BlurDefaults.blurColors(
                blendColors = listOf(BlendColorEntry(palette.dockBackground)),
            ),
        )
    } else {
        Modifier.background(palette.dockBackground)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = WeChatDockHorizontalMarginDp.dp,
                end = WeChatDockHorizontalMarginDp.dp,
                bottom = navBarBottom + WeChatDockBottomMarginDp.dp,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(WeChatDockHeightDp.dp)
                .shadow(
                    elevation = 24.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.45f),
                    spotColor = Color.Black.copy(alpha = 0.45f),
                )
                .clip(shape)
                .then(blurModifier)
                .border(1.dp, palette.dockBorder, shape)
                .drawWithContent {
                    drawContent()
                    val stroke = 1.dp.toPx()
                    // 顶部高光两端渐隐，不硬切。
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                palette.dockHighlight,
                                palette.dockHighlight,
                                Color.Transparent,
                            ),
                            startX = size.height / 2f,
                            endX = size.width - size.height / 2f,
                        ),
                        start = Offset(size.height / 2f, stroke / 2f),
                        end = Offset(size.width - size.height / 2f, stroke / 2f),
                        strokeWidth = stroke,
                    )
                    drawRoundRect(
                        color = palette.dockInnerRing,
                        style = Stroke(stroke),
                        cornerRadius = CornerRadius(size.height / 2f),
                    )
                }
                .padding(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    val iconTint = if (tab == AppTab.Conversations && selected) {
                        palette.wechatGreen
                    } else {
                        palette.dockText
                    }
                    val capsuleColor by animateColorAsState(
                        targetValue = if (selected) palette.dockSelected else Color.Transparent,
                        animationSpec = tween(durationMillis = 180),
                        label = "dockCapsule",
                    )
                    val capsuleHighlight by animateColorAsState(
                        targetValue = if (selected) palette.dockSelectedHighlight else Color.Transparent,
                        animationSpec = tween(durationMillis = 180),
                        label = "dockCapsuleHighlight",
                    )
                    val capsuleBorder by animateColorAsState(
                        targetValue = if (selected) palette.dockSelectedBorder else Color.Transparent,
                        animationSpec = tween(durationMillis = 180),
                        label = "dockCapsuleBorder",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(capsuleColor)
                            .border(1.dp, capsuleBorder, CircleShape)
                            .drawWithContent {
                                drawContent()
                                // 选中胶囊顶部内高光：两端渐隐，与 dock 外框同一语言。
                                val stroke = 1.dp.toPx()
                                val inset = size.height * 0.32f
                                drawLine(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            capsuleHighlight,
                                            capsuleHighlight,
                                            Color.Transparent,
                                        ),
                                        startX = inset,
                                        endX = size.width - inset,
                                    ),
                                    start = Offset(inset, stroke / 2f + 0.5.dp.toPx()),
                                    end = Offset(size.width - inset, stroke / 2f + 0.5.dp.toPx()),
                                    strokeWidth = stroke,
                                )
                            }
                            .clickable { onSelectTab(tab) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = tab.icon(),
                                contentDescription = stringResource(tab.labelRes),
                                tint = iconTint,
                                // 图标 viewport 为 28x24，按比例给 25x21.43 避免方形拉伸。
                                modifier = Modifier.size(width = 25.dp, height = 25.dp * 24f / 28f),
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(tab.labelRes),
                                fontSize = 10.5.sp,
                                lineHeight = 10.5.sp,
                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                color = palette.dockText,
                            )
                        }
                    }
                }
            }
        }
    }
}
