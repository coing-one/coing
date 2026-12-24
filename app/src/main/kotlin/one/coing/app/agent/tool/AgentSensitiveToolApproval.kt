package one.coing.app.agent.tool

import one.coing.app.agent.interaction.UserInteractionPayload
import org.json.JSONObject

/**
 * 敏感本地工具的审批策略：修改 MCP 配置与从本地目录安装 Skill 在执行前
 * 走现有会话审批卡（request_approval 同一套交互卡与无人值守拒绝语义）。
 */
internal object AgentSensitiveToolApproval {
    const val CONFIGURE_MCP = "eta_configure_mcp"
    const val SKILLS_INSTALL_LOCAL = "skills_install_local"

    val toolNames: Set<String> = setOf(CONFIGURE_MCP, SKILLS_INSTALL_LOCAL)

    fun requiresApproval(toolName: String, argumentsJson: String): Boolean = when (toolName) {
        CONFIGURE_MCP -> runCatching {
            JSONObject(argumentsJson.ifBlank { "{}" }).optString("action").trim().lowercase()
        }.getOrDefault("") in setOf("add", "update", "delete", "refresh", "set_tool")
        SKILLS_INSTALL_LOCAL -> true
        else -> false
    }

    fun approvalPayload(toolName: String, argumentsJson: String): UserInteractionPayload? {
        if (!requiresApproval(toolName, argumentsJson)) return null
        val args = runCatching { JSONObject(argumentsJson.ifBlank { "{}" }) }.getOrNull() ?: return null
        val (prompt, details) = when (toolName) {
            CONFIGURE_MCP -> {
                val action = args.optString("action").trim().lowercase()
                val server = args.optString("server").trim()
                val name = args.optString("name").trim()
                val url = args.optString("url").trim()
                val tool = args.optString("tool").trim()
                val detail = buildList {
                    if (server.isNotBlank()) add("server=$server")
                    if (name.isNotBlank()) add("name=$name")
                    if (url.isNotBlank()) add("url=$url")
                    if (tool.isNotBlank()) add("tool=$tool")
                    if (args.has("is_enabled")) add("is_enabled=${args.optBoolean("is_enabled")}")
                    if (args.has("enable_all")) add("enable_all=${args.optBoolean("enable_all")}")
                }.joinToString(" · ")
                "修改 MCP 配置（$action）" to detail
            }
            SKILLS_INSTALL_LOCAL -> {
                val directory = args.optString("directory").trim()
                val replace = args.optBoolean("replaceExisting", false)
                val expected = args.optString("expectedReplacementId").trim()
                val detail = buildList {
                    if (directory.isNotBlank()) add("directory=$directory")
                    if (replace) add("replaceExisting=true")
                    if (expected.isNotBlank()) add("expectedReplacementId=$expected")
                }.joinToString(" · ")
                "从本地目录安装 Skill" to detail
            }
            else -> return null
        }
        return UserInteractionPayload(
            kind = UserInteractionPayload.KIND_APPROVAL,
            prompt = prompt,
            details = details,
            options = emptyList(),
            allowText = false,
        )
    }
}
