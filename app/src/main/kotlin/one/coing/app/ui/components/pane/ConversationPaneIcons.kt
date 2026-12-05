package one.coing.app.ui.components.pane

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 侧边栏专用品牌矢量标识；功能与操作图标统一复用 `MiuixIcons.Glass`。
 */
internal object ConversationPaneIcons {
    /**
     * coing 双 C 帆船品牌标识：与启动器图标同一份源图（coing_sail_arc.svg），
     * 按 24dp 视口等比缩放的填充路径。配合实色圆形印章作为反白核心图形。
     */
    val BrandSail: ImageVector by lazy {
        ImageVector.Builder(
            name = "PaneBrandSail",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(18.95f, 1.52f)
                arcTo(7.39f, 7.39f, 0f, false, false, 18.44f, 15.07f)
                arcTo(31.44f, 31.44f, 0f, false, false, 3.88f, 18.41f)
                arcTo(14.82f, 14.82f, 0f, false, true, 18.95f, 1.52f)
                close()
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(21.1f, 22.46f)
                arcTo(19.4f, 19.4f, 0f, false, false, 2.89f, 22.56f)
                arcTo(10.73f, 10.73f, 0f, false, true, 21.1f, 22.46f)
                close()
            }
        }.build()
    }
}
