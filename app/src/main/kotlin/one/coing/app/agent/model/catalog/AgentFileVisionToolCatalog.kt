package one.coing.app.agent.model.catalog

import org.json.JSONArray
import org.json.JSONObject

/** 文件路径到模型视觉输入的通用能力，不依赖任何个人数据 Provider。 */
internal object AgentFileVisionToolCatalog {
    fun appendTo(tools: JSONArray) {
        tools.put(
            AgentToolSchema.function(
                name = "read_image",
                description = "读取用户指定路径或系统相册 URI 中的一张图片，并作为视觉输入提供给模型。通过 Android 原生解码，直接支持 HEIC/HEIF、JPEG、PNG、WebP 等格式，无需先在终端转码或用 ffmpeg 拼图（Linux 终端里的 ffmpeg 默认不能正确解码 HEIC 分块图）。图片仅在当前轮次可见，下一轮会自动清理；同一轮最多调用一次，需要查看多张图片时，等待当前图片返回并观察后先在文字中简要记录关键结论，再在下一轮读取下一张，避免切图后丢失前面图片的观察结果。",
                parameters = JSONObject()
                    .put("type", "object")
                    .put(
                        "properties",
                        JSONObject().put(
                            "path",
                            JSONObject()
                                .put("type", "string")
                                .put("maxLength", 1_024)
                                .put("description", "任意绝对图片路径、file URI 或系统相册 content URI；本机路径由 Root 读取"),
                        ),
                    )
                    .put("required", JSONArray(listOf("path"))),
            ),
        )
    }
}
