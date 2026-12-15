package one.coing.app.ui.markdown

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownWeChatStyleTest {

    private fun paragraph(offset: Int) = MarkdownParagraph(offset, AnnotatedString("正文"))

    @Test
    fun weChatLineHeightIs24Sp() {
        // fake-world text-base 16px、line-height 1.5；改前实测行顶距约 61px，
        // 改后目标 24dp ≈ 54px（图宽 921px、约 2.238px/dp）。
        assertEquals(24, WECHAT_LINE_HEIGHT_SP)
    }

    @Test
    fun weChatParagraphGapIs8Sp() {
        // 段间额外间距 8dp，段间行顶距约 24+8=32dp。
        assertEquals(
            8.sp,
            markdownBlockGap(paragraph(0), paragraph(10), MarkdownTone.WeChat),
        )
        // 普通模式段距不变。
        assertEquals(
            11.sp,
            markdownBlockGap(paragraph(0), paragraph(10), MarkdownTone.Answer),
        )
    }

    @Test
    fun weChatCompactGapIsSmall() {
        assertEquals(
            2.sp,
            markdownCompactGap(paragraph(0), paragraph(10), MarkdownTone.WeChat),
        )
    }
}
