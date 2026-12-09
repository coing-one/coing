package one.coing.app.ui.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import one.coing.app.ui.state.AgentAppState
import one.coing.app.ui.state.AgentMemoryStore
import one.coing.app.ui.state.AgentSkillsStore
import one.coing.app.ui.state.PermissionHealthStore

/** Activity 级状态所有者；配置变更只重建 UI，不替换正在运行的 Agent 会话。 */
internal class AgentAppViewModel(application: Application) : AndroidViewModel(application) {
    val state = AgentAppState(
        context = application,
        scope = viewModelScope,
    )
    val skills = AgentSkillsStore(application, viewModelScope)

    init {
        // 斜杠命令解析与命令面板共用同一份技能清单（含未启用技能）。
        state.commandSkillsProvider = { skills.skillsState.skills }
    }
    val memory = AgentMemoryStore(application, viewModelScope)
    val permissionHealth = PermissionHealthStore(application, viewModelScope)
    private val terminalHost = TerminalSessionHost.get(application)
    val terminalStore = terminalHost.terminal
    val consoleStore = terminalHost.console
}
