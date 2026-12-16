package one.coing.app.ui.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import one.coing.app.ui.components.EtaMonospace
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 正文、思考与微信气泡共用同一套渲染器，只在字号、墨色浓度与留白节奏上区分层级。
 * WeChat 按真微信/fake-world 量取：正文 16sp、行高 24sp、字距 0、段距 8dp。
 */
internal enum class MarkdownTone { Answer, Thinking, WeChat }

internal val EditorialLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

/**
 * 一次渲染所需的全部样式。按主题与语气整体记忆，块级组件只读取不再推导，
 * 避免每个段落各自拼一遍 TextStyle。
 */
@Immutable
internal class MarkdownStyle(
    val tone: MarkdownTone,
    val isDark: Boolean,
    val body: TextStyle,
    private val headings: List<TextStyle>,
    val code: TextStyle,
    val table: TextStyle,
    val textColor: Color,
    val strongColor: Color,
    val quoteTextColor: Color,
    val secondaryColor: Color,
    val markerColor: Color,
    val subtleBorderColor: Color,
    val ruleColor: Color,
    val quoteBackground: Color,
    val quoteBarColor: Color,
    val codeBackground: Color,
    val codeHeaderBackground: Color,
    val tableHeaderBackground: Color,
    val inline: MarkdownInlineStyle,
) {
    fun heading(level: Int): TextStyle = headings[(level - 1).coerceIn(0, headings.lastIndex)]

    /** 引用块内的排版样式：保持清晰可读的次主墨色，而不是退化成发虚的说明灰。 */
    fun quoted(): MarkdownStyle = MarkdownStyle(
        tone = tone,
        isDark = isDark,
        body = if (tone == MarkdownTone.WeChat) {
            // fake-world 引用 text-sm 14sp、行高比 1.5。
            body.copy(color = quoteTextColor, fontSize = 14.sp, lineHeight = 21.sp)
        } else {
            body.copy(color = quoteTextColor)
        },
        headings = headings.map { it.copy(color = strongColor) },
        code = code,
        table = table.copy(color = quoteTextColor),
        textColor = quoteTextColor,
        strongColor = strongColor,
        quoteTextColor = quoteTextColor,
        secondaryColor = secondaryColor,
        markerColor = markerColor,
        subtleBorderColor = subtleBorderColor,
        ruleColor = ruleColor,
        quoteBackground = quoteBackground,
        quoteBarColor = quoteBarColor,
        codeBackground = codeBackground,
        codeHeaderBackground = codeHeaderBackground,
        tableHeaderBackground = tableHeaderBackground,
        inline = inline,
    )
}

@Composable
internal fun rememberMarkdownStyle(tone: MarkdownTone): MarkdownStyle {
    val colors = MiuixTheme.colorScheme
    val textStyles = MiuixTheme.textStyles
    // Miuix 的 LocalColors / LocalTextStyles 持有原地更新的可变对象，引用跨浅深色切换保持不变；
    // 必须按实际读取的 Color 与 TextStyle 值作为 remember key，否则热切换主题后正文仍沿用旧色。
    val surface = colors.surface
    val onSurface = colors.onSurface
    val surfaceContainer = colors.surfaceContainer
    val primary = colors.primary
    val body1 = textStyles.body1
    val body2 = textStyles.body2
    return remember(tone, surface, onSurface, surfaceContainer, primary, body1, body2) {
        // WeChat 与 Answer 同属正文层级（16sp/body1），只在 strongColor 与行高盒上单独区分。
        val answer = tone != MarkdownTone.Thinking
        val wechat = tone == MarkdownTone.WeChat
        val isDark = surface.luminance() < 0.5f
        // 统一将 onSurface 归一为纯墨色基色后再按层级分配浓度，确保细线、引用与正文视觉重量稳定。
        val ink = onSurface.copy(alpha = 1f)
        val strongColor = if (wechat) {
            ink.copy(alpha = if (isDark) 0.96f else 1f)
        } else if (answer) {
            ink.copy(alpha = if (isDark) 0.95f else 0.95f)
        } else {
            ink.copy(alpha = if (isDark) 0.80f else 0.74f)
        }
        val textColor = if (wechat) {
            ink.copy(alpha = if (isDark) 0.92f else 0.95f)
        } else if (answer) {
            ink.copy(alpha = if (isDark) 0.88f else 0.86f)
        } else {
            ink.copy(alpha = if (isDark) 0.66f else 0.56f)
        }
        val quoteTextColor = if (answer) {
            ink.copy(alpha = if (isDark) 0.80f else 0.76f)
        } else {
            ink.copy(alpha = if (isDark) 0.62f else 0.52f)
        }
        val secondaryColor = if (answer) {
            ink.copy(alpha = if (isDark) 0.65f else 0.52f)
        } else {
            ink.copy(alpha = if (isDark) 0.54f else 0.44f)
        }
        val markerColor = if (answer) {
            ink.copy(alpha = if (isDark) 0.54f else 0.44f)
        } else {
            ink.copy(alpha = if (isDark) 0.48f else 0.40f)
        }
        val body = (if (answer) body1 else body2).copy(
            fontSize = if (answer) 16.sp else 13.5.sp,
            lineHeight = when {
                wechat -> WECHAT_LINE_HEIGHT_SP.sp
                answer -> ANSWER_LINE_HEIGHT_SP.sp
                else -> THINKING_LINE_HEIGHT_SP.sp
            },
            letterSpacing = if (answer && !wechat) 0.1.sp else 0.sp,
            color = textColor,
            // 微信气泡行高盒严格 24sp：Trim.Both + 去字体内边距，否则
            // Editorial 的 Trim.None 会被字体度量撑到约 27.3dp 行顶距。
            lineHeightStyle = if (wechat) WeChatLineHeightStyle else EditorialLineHeightStyle,
            platformStyle = if (wechat) {
                PlatformTextStyle(includeFontPadding = false)
            } else {
                body1.platformStyle
            },
        )
        // 中文无衬线体下 SemiBold 与常规字重接近；标题与重点统一使用 Bold + 实墨色拉开层级。
        val headings = if (wechat) {
            listOf(
                body.copy(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = strongColor),
                body.copy(fontSize = 17.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, color = strongColor),
                body.copy(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = strongColor),
                body.copy(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = strongColor),
            )
        } else if (answer) {
            listOf(
                body.copy(
                    fontSize = 20.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    color = strongColor,
                ),
                body.copy(
                    fontSize = 18.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.1).sp,
                    color = strongColor,
                ),
                body.copy(
                    fontSize = 16.5.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = strongColor,
                ),
                body.copy(
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = strongColor,
                ),
            )
        } else {
            listOf(
                body.copy(
                    fontSize = 14.sp,
                    lineHeight = THINKING_LINE_HEIGHT_SP.sp,
                    fontWeight = FontWeight.Bold,
                    color = strongColor,
                ),
            )
        }
        val inlineCodeColor = if (answer) {
            ink.copy(alpha = if (isDark) 0.93f else 0.90f)
        } else {
            strongColor
        }
        MarkdownStyle(
            tone = tone,
            isDark = isDark,
            body = body,
            headings = headings,
            code = TextStyle(
                fontFamily = EtaMonospace,
                fontSize = if (answer) 13.sp else 12.sp,
                lineHeight = when {
                    wechat -> 19.sp
                    answer -> 20.sp
                    else -> 18.sp
                },
                color = inlineCodeColor,
                lineHeightStyle = EditorialLineHeightStyle,
            ),
            table = body.copy(
                fontSize = if (answer) 14.sp else 13.sp,
                lineHeight = when {
                    wechat -> 20.sp
                    answer -> 21.sp
                    else -> 19.sp
                },
            ),
            textColor = textColor,
            strongColor = strongColor,
            quoteTextColor = quoteTextColor,
            secondaryColor = secondaryColor,
            markerColor = markerColor,
            subtleBorderColor = ink.copy(alpha = if (isDark) 0.13f else 0.075f),
            ruleColor = ink.copy(alpha = if (isDark) 0.11f else 0.065f),
            quoteBackground = ink.copy(alpha = if (isDark) 0.065f else 0.034f),
            quoteBarColor = ink.copy(alpha = if (isDark) 0.28f else 0.18f),
            codeBackground = surfaceContainer,
            codeHeaderBackground = ink.copy(alpha = if (isDark) 0.045f else 0.025f),
            tableHeaderBackground = ink.copy(alpha = if (isDark) 0.075f else 0.038f),
            inline = MarkdownInlineStyle(
                linkColor = primary,
                codeBackground = ink.copy(alpha = if (isDark) 0.12f else 0.06f),
                strongColor = strongColor,
                codeColor = inlineCodeColor,
            ),
        )
    }
}

/**
 * 相邻块之间的留白。源码中的空行只用于切分块，不直接占据高度；可见间距按语义分配：
 * 标题前更宽以开启新章节，标题与引导段后收紧使其贴近所属内容，分割线上下保持均等呼吸感。
 */
internal fun markdownBlockGap(previous: MarkdownBlock?, current: MarkdownBlock, tone: MarkdownTone): TextUnit {
    if (previous == null) return 0.sp
    if (tone == MarkdownTone.WeChat) {
        // 微信气泡段距：段间额外 8dp（段间行顶距约 32dp），其余块收紧协调。
        return when {
            previous is MarkdownRule || current is MarkdownRule -> 12.sp
            current is MarkdownHeading -> when (current.level) {
                1 -> 14.sp
                2 -> 12.sp
                else -> 10.sp
            }
            previous is MarkdownHeading -> 4.sp
            previous is MarkdownParagraph && current is MarkdownParagraph -> 8.sp
            previous is MarkdownParagraph && current is MarkdownList -> 4.sp
            else -> 8.sp
        }
    }
    val gap = when {
        previous is MarkdownRule || current is MarkdownRule -> 16f
        current is MarkdownHeading && previous is MarkdownHeading -> 8f
        current is MarkdownHeading -> when {
            current.level == 1 -> 22f
            current.level == 2 -> 20f
            else -> 16f
        }
        previous is MarkdownHeading && current is MarkdownMath -> 10f
        previous is MarkdownHeading -> 6f
        previous is MarkdownMath && current is MarkdownMath -> 12f
        previous is MarkdownMath || current is MarkdownMath -> 14f
        previous is MarkdownParagraph && current is MarkdownList -> 8f
        previous is MarkdownParagraph && current is MarkdownParagraph -> 11f
        else -> 13f
    }
    val scale = if (tone == MarkdownTone.Answer) 1f else THINKING_GAP_SCALE
    return (gap * scale).sp
}

/** 紧凑列表项内部：纯文本与子列表保持紧凑，嵌套引用、代码或表格时留出结构间距。 */
internal fun markdownCompactGap(
    previous: MarkdownBlock?,
    current: MarkdownBlock,
    tone: MarkdownTone,
): TextUnit {
    if (previous == null) return 0.sp
    val structured = previous.isStructuredContainer() || current.isStructuredContainer()
    return when {
        tone == MarkdownTone.WeChat -> if (structured) 6.sp else 2.sp
        structured -> if (tone == MarkdownTone.Answer) 8.sp else 6.sp
        else -> if (tone == MarkdownTone.Answer) 5.sp else 3.5.sp
    }
}

internal fun MarkdownBlock.isStructuredContainer(): Boolean = when (this) {
    is MarkdownQuote,
    is MarkdownCode,
    is MarkdownMath,
    is MarkdownAlert,
    is MarkdownTable,
    is MarkdownRule,
    -> true
    else -> false
}

internal const val ANSWER_LINE_HEIGHT_SP = 25
internal const val WECHAT_LINE_HEIGHT_SP = 24

/** 微信气泡行高样式：上下裁剪使行顶距严格等于 lineHeight。 */
internal val WeChatLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both,
)
internal const val THINKING_LINE_HEIGHT_SP = 21
private const val THINKING_GAP_SCALE = 0.75f
