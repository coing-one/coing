package one.coing.app.ui.model

import androidx.compose.runtime.Immutable

/**
 * 斜杠命令模型与解析（参考 Oo0520/Eta-por 的 AgentCommand 设计思路自研，
 * 出处见 docs/THIRD_PARTY_NOTICES.md）。
 *
 * 命令只在消息开头触发：`//` 转义为普通文本、单个 `/`、全角 `／` 都按普通
 * 文本处理；无法识别的命令名按普通文本原样发送，不拦截用户输入。
 */
@Immutable
internal data class AgentCommand(
    /** 命令名（不带斜杠），解析时大小写不敏感。 */
    val name: String,
    /** 面板里的一句话说明。 */
    val summary: String,
    val kind: Kind,
    /** 技能命令的技能 id；内置命令为空。 */
    val skillId: String? = null,
    /** 技能是否已启用（面板徽章用）；未启用的技能命令本轮临时生效。 */
    val skillEnabled: Boolean = true,
) {
    enum class Kind {
        BuiltIn,
        Skill,
    }
}

internal sealed interface AgentCommandInput {
    /** 普通文本（包括未识别命令），原样发送。 */
    data class Text(val text: String) : AgentCommandInput

    /** 技能直调：剥离命令词后，task 作为本轮 prompt，skillId 本轮强制生效。 */
    data class SkillRun(val skillId: String, val task: String) : AgentCommandInput

    /** `/model` 带参数：参数为模型 id / modelId / 显示名，命中后只切模型不发送。 */
    data class ModelSwitch(val query: String) : AgentCommandInput
}

internal object AgentCommands {
    const val MODEL_COMMAND_NAME = "model"

    /**
     * 组装命令表：内置命令在前，技能按名展开（只要求 installed，未启用也展开）。
     * 技能名与内置命令或先出现的技能撞名时加 `skill-` 前缀，再撞则追加序号，
     * 保证解析唯一。
     */
    fun build(
        skills: List<SkillItemUi>,
        modelSummary: String,
    ): List<AgentCommand> {
        val result = mutableListOf(
            AgentCommand(
                name = MODEL_COMMAND_NAME,
                summary = modelSummary,
                kind = AgentCommand.Kind.BuiltIn,
            ),
        )
        val usedNames = mutableSetOf(MODEL_COMMAND_NAME)
        skills.filter { it.installed }.sortedBy { it.name.lowercase() }.forEach { skill ->
            var candidate = skill.name.trim().lowercase().replace(Regex("\\s+"), "-")
            if (candidate.isBlank()) candidate = skill.id.lowercase()
            var unique = candidate
            if (unique in usedNames) unique = "skill-$candidate"
            var suffix = 2
            while (unique in usedNames) {
                unique = "skill-$candidate-$suffix"
                suffix += 1
            }
            usedNames += unique
            result += AgentCommand(
                name = unique,
                summary = skill.description.ifBlank { skill.name },
                kind = AgentCommand.Kind.Skill,
                skillId = skill.id,
                skillEnabled = skill.enabled,
            )
        }
        return result
    }

    /** 解析一条待发送文本。commands 为 [build] 的产物。 */
    fun parse(raw: String, commands: List<AgentCommand>): AgentCommandInput {
        val text = raw.trim()
        if (!text.startsWith("/") || text.startsWith("//")) return AgentCommandInput.Text(raw)
        val body = text.substring(1)
        if (body.isBlank()) return AgentCommandInput.Text(raw)
        val firstSpace = body.indexOfFirst { it.isWhitespace() }
        val name = if (firstSpace < 0) body else body.substring(0, firstSpace)
        val rest = if (firstSpace < 0) "" else body.substring(firstSpace).trim()
        val command = commands.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: return AgentCommandInput.Text(raw)
        return when (command.kind) {
            AgentCommand.Kind.BuiltIn -> {
                // 目前唯一的内置命令是 /model；无参数时由面板交互处理，
                // 直接提交无参数 /model 按普通文本发送，不拦截。
                if (command.name == MODEL_COMMAND_NAME && rest.isNotBlank()) {
                    AgentCommandInput.ModelSwitch(rest)
                } else {
                    AgentCommandInput.Text(raw)
                }
            }
            AgentCommand.Kind.Skill -> {
                if (rest.isBlank()) {
                    // 只写技能名没写任务：按普通文本发送，提示用户补任务的成本最低。
                    AgentCommandInput.Text(raw)
                } else {
                    AgentCommandInput.SkillRun(skillId = command.skillId!!, task = rest)
                }
            }
        }
    }

    /**
     * 面板过滤：输入（不含斜杠）含空格说明已开始写参数，面板收起返回空；
     * 前缀匹配优先、包含匹配次之，内置命令保持在前。
     */
    fun filter(query: String, commands: List<AgentCommand>): List<AgentCommand> {
        if (query.any { it.isWhitespace() }) return emptyList()
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return commands
        val prefix = commands.filter { it.name.lowercase().startsWith(normalized) }
        val contains = commands.filter {
            it.name.lowercase().contains(normalized) && it !in prefix
        }
        return prefix + contains
    }
}
