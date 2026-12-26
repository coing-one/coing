package one.coing.app.ui.wechat

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private fun weChatVector(
    name: String,
    width: Float,
    height: Float,
    paths: List<VectorPath>,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = width.dp,
    defaultHeight = height.dp,
    viewportWidth = width,
    viewportHeight = height,
).apply {
    paths.forEach { path ->
        addPath(
            pathData = PathParser().parsePathString(path.data).toNodes(),
            pathFillType = PathFillType.EvenOdd,
            fill = if (path.filled) SolidColor(Color.Black) else null,
            stroke = if (path.filled) null else SolidColor(Color.Black),
            strokeLineWidth = path.strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
}.build()

private data class VectorPath(
    val data: String,
    val filled: Boolean = false,
    val strokeWidth: Float = 1.6f,
)

/** 会话：微信式双气泡（选中用微信绿填充）。 */
internal val WeChatChatTabIcon: ImageVector by lazy {
    weChatVector(
        "WeChatChatTab", 28f, 24f,
        listOf(
            VectorPath(
                "M14 1.8C7.4 1.8 2 6.2 2 11.7c0 3.1 1.7 5.8 4.4 7.5L5.5 23l4.6-2.4c1.2.4 2.5.6 3.9.6 6.6 0 12-4.4 12-9.5S20.6 1.8 14 1.8Z",
                filled = true,
            ),
        ),
    )
}

/** 角色：通讯录式人像。 */
internal val WeChatContactsTabIcon: ImageVector by lazy {
    weChatVector(
        "WeChatContactsTab", 28f, 24f,
        listOf(
            VectorPath(
                "M10.5 3.5a4.1 4.1 0 1 0 0 8.2a4.1 4.1 0 1 0 0 -8.2Z" +
                    "M2.6 21.4c.9-4 4-6.2 7.9-6.2 2.5 0 4.7.9 6.1 2.7" +
                    "M19.6 8.6h5.6M19.6 12.6h5.6M19.6 16.6h5.6",
            ),
        ),
    )
}

/** 空间：指南针。 */
internal val WeChatCompassTabIcon: ImageVector by lazy {
    weChatVector(
        "WeChatCompassTab", 28f, 24f,
        listOf(
            VectorPath("M23.4 12a9.4 9.4 0 1 1 -18.8 0a9.4 9.4 0 1 1 18.8 0Z"),
            VectorPath("M18.6 5.4L15.9 15.9L9.4 18.6L12.1 8.1Z", filled = true),
        ),
    )
}

/** 我：单人像。 */
internal val WeChatMeTabIcon: ImageVector by lazy {
    weChatVector(
        "WeChatMeTab", 28f, 24f,
        listOf(
            VectorPath(
                "M18.3 7.4a4.3 4.3 0 1 1 -8.6 0a4.3 4.3 0 1 1 8.6 0Z" +
                    "M5.4 21.6c1.1-4.3 4.4-6.6 8.6-6.6s7.5 2.3 8.6 6.6",
            ),
        ),
    )
}

internal val WeChatMuteBellIcon: ImageVector by lazy {
    weChatVector(
        "WeChatMuteBell", 24f, 24f,
        listOf(
            VectorPath(
                "M6 16v-5a6 6 0 1 1 12 0v5l1.6 2.6H4.4L6 16Z" +
                    "M10 21a2.2 2.2 0 0 0 4 0" +
                    "M4 4l16 16",
                strokeWidth = 1.7f,
            ),
        ),
    )
}
