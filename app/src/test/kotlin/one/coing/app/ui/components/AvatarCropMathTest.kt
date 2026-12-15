package one.coing.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class AvatarCropMathTest {

    @Test
    fun coverScaleFillsSquareFrame() {
        // 横图：高决定覆盖缩放；竖图：宽决定；方图：等比。
        assertEquals(0.5f, avatarCropCoverScale(2000, 1000, 500f), 0.001f)
        assertEquals(0.5f, avatarCropCoverScale(1000, 2000, 500f), 0.001f)
        assertEquals(0.5f, avatarCropCoverScale(1000, 1000, 500f), 0.001f)
        // 小图放大覆盖。
        assertEquals(2f, avatarCropCoverScale(250, 500, 500f), 0.001f)
    }

    @Test
    fun clampOffsetKeepsImageCoveringFrame() {
        // 2000x1000、框 500、缩放 0.5：缩放后 1000x500，
        // x ∈ [-500, 0]，y 恰好贴合只能为 0，不露白边。
        val (x1, y1) = avatarCropClampOffset(120f, 80f, 2000, 1000, 500f, 0.5f)
        assertEquals(0f, x1, 0.001f)
        assertEquals(0f, y1, 0.001f)
        val (x2, y2) = avatarCropClampOffset(-900f, -50f, 2000, 1000, 500f, 0.5f)
        assertEquals(-500f, x2, 0.001f)
        assertEquals(0f, y2, 0.001f)
        val (x3, y3) = avatarCropClampOffset(-250f, 0f, 2000, 1000, 500f, 0.5f)
        assertEquals(-250f, x3, 0.001f)
        assertEquals(0f, y3, 0.001f)
    }

    @Test
    fun sourceRectMapsFrameBackToImagePixels() {
        // 居中裁剪横图：源矩形 1000x1000，左偏移 500。
        val (left, top, size) = avatarCropSourceRect(
            imageWidth = 2000,
            imageHeight = 1000,
            framePx = 500f,
            scale = 0.5f,
            offsetX = -250f,
            offsetY = 0f,
        )
        assertEquals(500, left)
        assertEquals(0, top)
        assertEquals(1000, size)
        // 放大 2 倍后裁剪边长减半，位置随偏移映射。
        val (left2, top2, size2) = avatarCropSourceRect(
            imageWidth = 2000,
            imageHeight = 1000,
            framePx = 500f,
            scale = 1f,
            offsetX = -750f,
            offsetY = -250f,
        )
        assertEquals(750, left2)
        assertEquals(250, top2)
        assertEquals(500, size2)
    }

    @Test
    fun sourceRectClampsInsideImage() {
        // 偏移异常时源矩形仍钳制在图片内，不越界。
        val (left, top, size) = avatarCropSourceRect(
            imageWidth = 800,
            imageHeight = 600,
            framePx = 500f,
            scale = 1f,
            offsetX = -9999f,
            offsetY = 9999f,
        )
        assertEquals(300, left)
        assertEquals(0, top)
        assertEquals(500, size)
    }

    @Test
    fun outputSizeCapsAt1024WithoutUpscaling() {
        assertEquals(1024, avatarCropOutputSize(3000))
        assertEquals(1024, avatarCropOutputSize(1024))
        assertEquals(512, avatarCropOutputSize(512))
    }
}
