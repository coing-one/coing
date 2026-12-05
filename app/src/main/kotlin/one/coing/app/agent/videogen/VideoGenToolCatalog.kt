/*
 * Ported from BLACK-BIRTHDAY/Eta (https://github.com/BLACK-BIRTHDAY/Eta),
 * commit 77362f3597 "feat(media,mcp): add video generation support",
 * file agent/videogen/VideoGenToolCatalog.kt (Gemini schema branch).
 * Original work Copyright (C) the BLACK-BIRTHDAY/Eta contributors and
 * Mangi-11 (Eta upstream). Licensed under the GNU General Public License
 * v3.0; see LICENSE and docs/THIRD_PARTY_NOTICES.md.
 * Adaptations for coing: package renamed to one.coing.app; the GFLOW MCP
 * schema branch is not ported (Gemini/Veo route only); the result note now
 * states the video lands as a standalone media message in the conversation.
 */
package one.coing.app.agent.videogen

import one.coing.app.agent.model.catalog.AgentToolSchema
import org.json.JSONArray
import org.json.JSONObject

/**
 * `generate_video` 工具 Schema：按提示词调用 Google Gemini 视频生成（Veo / Omni 路线）。
 *
 * 与 `generate_image` 一样不在 [one.coing.app.agent.model.catalog.AgentToolCatalog] 主目录内，
 * 由 `AgentRuntimeRunExecutor.buildRunTools` 在聊天操作且视频功能启用时单独追加。
 * 生成结果落成会话里的独立视频消息（封面帧 + 时长角标、点击播放），视频本体不进模型历史。
 */
internal object VideoGenToolCatalog {
    const val TOOL_NAME = "generate_video"

    val names: Set<String> = setOf(TOOL_NAME)

    fun appendTo(target: JSONArray) {
        val properties = JSONObject()
            .put(
                "action",
                JSONObject()
                    .put("type", "string")
                    .put("enum", JSONArray(listOf("generate", "edit", "extend")))
                    .put(
                        "description",
                        "执行动作，默认 generate：generate（文/图/参考图生视频）、edit（按提示词编辑已有视频，需 Omni 模型）、extend（续写已有视频，需 Omni 模型）。",
                    ),
            )
            .put(
                "prompt",
                JSONObject()
                    .put("type", "string")
                    .put("description", "视频生成、编辑或续写提示词（必填），描述主体动作、镜头运镜、光影风格与声音氛围。"),
            )
            .put(
                "mode",
                JSONObject()
                    .put("type", "string")
                    .put("enum", JSONArray(listOf("t2v", "i2v", "r2v")))
                    .put("description", "action=generate 时的生成模式（省略时按 initial_frame / reference_images 自动推断）。"),
            )
            .put(
                "aspect_ratio",
                JSONObject()
                    .put("type", "string")
                    .put("enum", JSONArray(listOf("16:9", "9:16")))
                    .put("description", "画面比例；省略时遵循用户默认设置。"),
            )
            .put(
                "duration",
                JSONObject()
                    .put("type", "integer")
                    .put("minimum", 3)
                    .put("maximum", 15)
                    .put("description", "单段视频时长（秒）；Omni 1.2 支持 3~15 秒，Omni 1.1 支持 3~10 秒，Veo 3.1 支持 4/6/8 秒。"),
            )
            .put(
                "resolution",
                JSONObject()
                    .put("type", "string")
                    .put("enum", JSONArray(listOf("360p", "720p", "1080p", "4k")))
                    .put("description", "目标分辨率（Omni 支持 360p/720p/1080p/4k，Veo 3.1 支持 720p/1080p/4k；省略时遵循用户默认设置）。"),
            )
            .put(
                "model",
                JSONObject()
                    .put("type", "string")
                    .put("description", "可选模型覆盖（如 gemini-omni-1.2-flash、gemini-omni-1.1-flash、veo-3.1-generate-preview、veo-3.1-fast-generate-preview）；省略时使用用户默认模型。"),
            )
            .put(
                "initial_frame",
                JSONObject()
                    .put("type", "string")
                    .put("description", "首帧参考图（i2v 可用）：支持 latest_user_image、latest_generated_image、img_... 或公共存储图片路径。"),
            )
            .put(
                "end_frame",
                JSONObject()
                    .put("type", "string")
                    .put("description", "尾帧参考图（仅 Veo 模型 i2v 支持；Omni 模型不支持 end_frame）：支持 latest_user_image、latest_generated_image、img_... 或公共存储图片路径。"),
            )
            .put(
                "reference_images",
                JSONObject()
                    .put("type", "array")
                    .put("items", JSONObject().put("type", "string"))
                    .put("description", "角色/物体/风格参考图列表（Omni 最多 7 张，Veo 最多 3 张），支持 latest_user_image、latest_generated_image、img_... 或公共存储图片路径。"),
            )
            .put(
                "source_video",
                JSONObject()
                    .put("type", "string")
                    .put("description", "源视频引用（edit / extend 必填）：支持 \"latest_generated_video\"（本会话最近一条视频消息）或公共存储视频绝对路径。"),
            )
        target.put(
            AgentToolSchema.function(
                name = TOOL_NAME,
                description = "使用用户配置的 Google Gemini 视频接口生成、编辑或续写 AI 视频。视频生成耗时较长（通常 1~5 分钟），请务必在单次调用中提供完整清晰的提示词，不要无故重复调用。生成结果会作为一条独立的视频消息直接展示在当前对话中（仅供展示，你无法查看视频内容），无需在回复中再次描述或伪造视频链接。",
                parameters = JSONObject()
                    .put("type", "object")
                    .put("properties", properties)
                    .put("required", JSONArray(listOf("prompt"))),
            ),
        )
    }
}
