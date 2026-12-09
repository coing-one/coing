package one.coing.app.ui.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentCommandTest {

    private fun skill(
        id: String,
        name: String,
        enabled: Boolean = true,
        installed: Boolean = true,
    ) = SkillItemUi(
        id = id,
        name = name,
        description = "desc-$name",
        source = "user",
        enabled = enabled,
        installed = installed,
        capabilities = emptyList(),
    )

    private fun commands(vararg skills: SkillItemUi): List<AgentCommand> =
        AgentCommands.build(skills.toList(), modelSummary = "切换模型")

    @Test
    fun plainTextAndEscapesAreNotCommands() {
        val cmds = commands(skill("s1", "翻译"))
        assertTrue(AgentCommands.parse("你好", cmds) is AgentCommandInput.Text)
        assertTrue(AgentCommands.parse("//翻译 你好", cmds) is AgentCommandInput.Text)
        assertTrue(AgentCommands.parse("/", cmds) is AgentCommandInput.Text)
        assertTrue(AgentCommands.parse("／翻译 你好", cmds) is AgentCommandInput.Text)
        assertTrue(AgentCommands.parse("/不存在的命令 任务", cmds) is AgentCommandInput.Text)
    }

    @Test
    fun skillCommandStripsPrefixAndCarriesTask() {
        val cmds = commands(skill("s1", "翻译"))
        val parsed = AgentCommands.parse("/翻译 把这段话译成英文", cmds)
        val run = parsed as AgentCommandInput.SkillRun
        assertEquals("s1", run.skillId)
        assertEquals("把这段话译成英文", run.task)
    }

    @Test
    fun skillCommandWithoutTaskFallsBackToText() {
        val cmds = commands(skill("s1", "翻译"))
        assertTrue(AgentCommands.parse("/翻译", cmds) is AgentCommandInput.Text)
        assertTrue(AgentCommands.parse("/翻译   ", cmds) is AgentCommandInput.Text)
    }

    @Test
    fun disabledSkillStillExpandsAsCommand() {
        val cmds = commands(skill("s2", "周报", enabled = false))
        val command = cmds.first { it.skillId == "s2" }
        assertEquals(false, command.skillEnabled)
        val parsed = AgentCommands.parse("/周报 写本周周报", cmds)
        assertEquals("s2", (parsed as AgentCommandInput.SkillRun).skillId)
    }

    @Test
    fun uninstalledSkillIsNotACommand() {
        val cmds = commands(skill("s3", "已卸载", installed = false))
        assertTrue(cmds.none { it.skillId == "s3" })
    }

    @Test
    fun modelCommandWithArgumentIsModelSwitch() {
        val cmds = commands()
        val parsed = AgentCommands.parse("/model gpt-x", cmds)
        assertEquals("gpt-x", (parsed as AgentCommandInput.ModelSwitch).query)
        // 无参数 /model 由面板交互处理，提交时按普通文本
        assertTrue(AgentCommands.parse("/model", cmds) is AgentCommandInput.Text)
    }

    @Test
    fun skillNamedModelGetsPrefixedToStayUnique() {
        val cmds = commands(skill("s9", "model"))
        val names = cmds.map { it.name }
        assertEquals(1, names.count { it == "model" })
        assertTrue("skill-model" in names)
        val parsed = AgentCommands.parse("/skill-model 做个任务", cmds)
        assertEquals("s9", (parsed as AgentCommandInput.SkillRun).skillId)
    }

    @Test
    fun filterPrefersPrefixThenContainsAndHidesAfterSpace() {
        val cmds = commands(skill("s1", "translate"), skill("s2", "transcribe"), skill("s3", "other"))
        val filtered = AgentCommands.filter("trans", cmds)
        // 命令表内技能按名排序（transcribe 在 translate 前），过滤保持表内顺序
        assertEquals(listOf("transcribe", "translate"), filtered.map { it.name })
        assertTrue(AgentCommands.filter("trans ", cmds).isEmpty())
        assertEquals(cmds, AgentCommands.filter("", cmds))
    }

    @Test
    fun commandNamesAreCaseInsensitive() {
        val cmds = commands(skill("s1", "Translate"))
        val parsed = AgentCommands.parse("/TRANSLATE hello", cmds)
        assertEquals("s1", (parsed as AgentCommandInput.SkillRun).skillId)
    }
}
