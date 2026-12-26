package one.coing.app.ui.components.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeChatActionMenuPlacementTest {
    private val visible = intArrayOf(0, 0, 1080, 1920)

    private fun place(
        anchorLeft: Int = 100,
        anchorTop: Int = 300,
        anchorRight: Int = 300,
        anchorBottom: Int = 360,
        menuWidth: Int = 200,
        menuHeight: Int = 50,
        visibleLeft: Int = visible[0],
        visibleTop: Int = visible[1],
        visibleRight: Int = visible[2],
        visibleBottom: Int = visible[3],
        gapPx: Int = 16,
        marginPx: Int = 16,
        alignEnd: Boolean = false,
    ) = placeWeChatActionMenu(
        anchorLeft = anchorLeft,
        anchorTop = anchorTop,
        anchorRight = anchorRight,
        anchorBottom = anchorBottom,
        menuWidth = menuWidth,
        menuHeight = menuHeight,
        visibleLeft = visibleLeft,
        visibleTop = visibleTop,
        visibleRight = visibleRight,
        visibleBottom = visibleBottom,
        gapPx = gapPx,
        marginPx = marginPx,
        alignEnd = alignEnd,
    )

    @Test
    fun placesBelowWhenSpaceIsEnough() {
        val placement = place()
        assertEquals(100, placement.x)
        assertEquals(376, placement.y)
        assertFalse(placement.above)
    }

    @Test
    fun exactFitBelowStillPrefersBelow() {
        // safeBottom = 800 - 16 = 784；belowY = 718 + 16 = 734，加菜单高 50 恰好贴底。
        val placement = place(
            anchorTop = 658,
            anchorBottom = 718,
            gapPx = 16,
            marginPx = 16,
            visibleBottom = 800,
        )
        assertEquals(734, placement.y)
        assertFalse(placement.above)
    }

    @Test
    fun flipsAboveWhenBelowSpaceIsInsufficient() {
        val placement = place(
            anchorTop = 700,
            anchorBottom = 760,
            visibleBottom = 800,
        )
        assertEquals(634, placement.y) // 700 - 16 - 50
        assertTrue(placement.above)
        assertEquals(100, placement.x)
    }

    @Test
    fun clampsIntoVisibleAreaWhenNeitherBelowNorAboveFits() {
        val placement = place(
            anchorTop = 60,
            anchorBottom = 140,
            anchorRight = 200,
            menuWidth = 100,
            menuHeight = 100,
            visibleRight = 400,
            visibleBottom = 200,
            gapPx = 8,
            marginPx = 16,
        )
        // safeTop = 16, safeBottom = 184；上下都放不下，钳制后完整落在可视区内。
        assertEquals(84, placement.y)
        assertTrue(placement.y >= 16)
        assertTrue(placement.y + 100 <= 184)
        assertFalse(placement.above)
        assertEquals(100, placement.x)
    }

    @Test
    fun picksAboveWhenAboveSpaceIsLargerAndNeitherSideFits() {
        // safe [16, 484]；anchor 300..340；menuH=300，gap=10。
        // 下方可用 = 484 - 350 = 134；上方可用 = 300 - 10 - 16 = 274，上方更大。
        // 上方候选 y = 300 - 10 - 300 = -10 被钳到 safeTop=16（错用 aboveY-safeTop 会选下方并钳到 184）。
        val placement = place(
            anchorTop = 300,
            anchorBottom = 340,
            menuHeight = 300,
            visibleBottom = 500,
            gapPx = 10,
            marginPx = 16,
        )
        assertEquals(16, placement.y)
        assertTrue(placement.y >= 16)
        assertTrue(placement.y + 300 <= 484)
    }

    @Test
    fun picksBelowWhenBelowSpaceIsLargerAndNeitherSideFits() {
        // safe [16, 484]；anchor 100..140；menuH=400，gap=10。
        // 下方可用 = 484 - 150 = 334；上方可用 = 100 - 10 - 16 = 74，下方更大。
        // 下方候选 y = 150 被钳到 484 - 400 = 84（上方候选会钳到 16）。
        val placement = place(
            anchorTop = 100,
            anchorBottom = 140,
            menuHeight = 400,
            visibleBottom = 500,
            gapPx = 10,
            marginPx = 16,
        )
        assertEquals(84, placement.y)
        assertTrue(placement.y + 400 <= 484)
    }

    @Test
    fun clampsTopWhenBothSidesInsufficientAndMenuIsTall() {
        val placement = place(
            anchorTop = 140,
            anchorBottom = 180,
            menuHeight = 260,
            visibleBottom = 400,
            gapPx = 8,
            marginPx = 16,
        )
        // safe [16, 384]，menuHeight=260；belowY=188 超底，aboveY=140-8-260=-128 超顶。
        val safeTop = 16
        val safeBottom = 384
        assertTrue(placement.y >= safeTop)
        assertTrue(placement.y + 260 <= safeBottom)
        assertFalse(placement.above)
    }

    @Test
    fun clampsHorizontallyAtRightEdge() {
        val placement = place(
            anchorLeft = 300,
            anchorRight = 380,
            visibleRight = 400,
            marginPx = 16,
            menuWidth = 200,
        )
        // safeRight = 384；preferredX = 300 → 300 + 200 > 384，钳到 384 - 200 = 184。
        assertEquals(184, placement.x)
        assertTrue(placement.x + 200 <= 384)
    }

    @Test
    fun clampsHorizontallyAtLeftEdge() {
        val placement = place(
            anchorLeft = 20,
            anchorRight = 50,
            visibleLeft = 0,
            marginPx = 16,
            menuWidth = 200,
            alignEnd = true,
        )
        // 右对齐 preferredX = 50 - 200 = -150 → 钳到安全左边距 16。
        assertEquals(16, placement.x)
    }

    @Test
    fun alignEndAnchorsToBubbleRightEdgeForSelfMessages() {
        val placement = place(
            anchorLeft = 100,
            anchorRight = 300,
            menuWidth = 120,
            menuHeight = 50,
            alignEnd = true,
        )
        assertEquals(180, placement.x) // 300 - 120
        assertEquals(376, placement.y)
        assertFalse(placement.above)
    }

    @Test
    fun fallsBackWhenMenuIsWiderThanVisibleArea() {
        val placement = place(
            anchorLeft = 100,
            anchorRight = 200,
            menuWidth = 400,
            visibleRight = 300,
            marginPx = 16,
        )
        assertEquals(16, placement.x)
    }

    @Test
    fun fallsBackWhenMenuIsTallerThanVisibleArea() {
        val placement = place(
            anchorTop = 100,
            anchorBottom = 160,
            menuHeight = 400,
            visibleBottom = 300,
            marginPx = 16,
        )
        assertEquals(16, placement.y)
    }

    @Test
    fun tinyVisibleAreaDropsMarginInsteadOfProducingNegativeSize() {
        val placement = place(
            anchorLeft = 0,
            anchorTop = 10,
            anchorRight = 20,
            anchorBottom = 20,
            menuWidth = 50,
            menuHeight = 20,
            visibleLeft = 0,
            visibleTop = 0,
            visibleRight = 30,
            visibleBottom = 30,
            marginPx = 16,
        )
        // 可视区 30x30 小于两倍边距 → 水平/垂直边距退 0，菜单仍贴边可见。
        assertEquals(0, placement.x)
        assertEquals(10, placement.y)
        assertTrue(placement.y + 20 <= 30)
    }
}
