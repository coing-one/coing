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
     * 按 24dp 视口等比缩放后图形再绕中心缩到 80%，填充 Miuix 主题主蓝
     * （0xFF3482FF，与启动器图标一致）；各使用处仍可按场景以 tint 覆盖呈色。
     */
    val BrandSail: ImageVector by lazy {
        ImageVector.Builder(
            name = "PaneBrandSail",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color(0xFF3482FF))) {
                moveTo(17.56f, 3.62f)
                arcTo(5.91f, 5.91f, 0f, false, false, 17.15f, 14.46f)
                arcTo(25.15f, 25.15f, 0f, false, false, 5.50f, 17.13f)
                arcTo(11.86f, 11.86f, 0f, false, true, 17.56f, 3.62f)
                close()
            }
            path(fill = SolidColor(Color(0xFF3482FF))) {
                moveTo(19.28f, 20.37f)
                arcTo(15.52f, 15.52f, 0f, false, false, 4.71f, 20.45f)
                arcTo(8.58f, 8.58f, 0f, false, true, 19.28f, 20.37f)
                close()
            }
        }.build()
    }
}
