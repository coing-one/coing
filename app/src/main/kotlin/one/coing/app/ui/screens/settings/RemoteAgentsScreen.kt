package one.coing.app.ui.screens.settings

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import one.coing.app.agent.remote.RemoteAgentEvent
import one.coing.app.agent.remote.RemoteCapabilities
import one.coing.app.agent.remote.RemoteConnectionStatus
import one.coing.app.agent.remote.RemoteDirectoryEntry
import one.coing.app.agent.remote.RemoteHost
import one.coing.app.agent.remote.RemoteLiveTurn
import one.coing.app.agent.remote.RemotePart
import one.coing.app.agent.remote.RemotePrompt
import one.coing.app.agent.remote.RemoteProtocolRegistry
import one.coing.app.agent.remote.RemoteProtocols
import one.coing.app.agent.remote.RemoteServerConfig
import one.coing.app.agent.remote.RemoteSession
import one.coing.app.agent.remote.RemoteSessionInfo
import one.coing.app.agent.remote.RemoteTurn
import one.coing.app.ui.components.DialogActions
import one.coing.app.ui.components.ScaffoldPage
import one.coing.app.ui.components.currentGlassOverlayBackdrop
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

private object RemoteServerStore {
    private const val PREFS = "coing_remote_agents"
    private const val KEY = "servers"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(context: Context): List<RemoteServerConfig> = runCatching {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]").orEmpty()
        json.decodeFromString<List<RemoteServerConfig>>(raw)
    }.getOrDefault(emptyList())

    fun save(context: Context, servers: List<RemoteServerConfig>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, json.encodeToString(servers))
            .apply()
    }
}

@Composable
internal fun RemoteAgentsScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var servers by remember { mutableStateOf(RemoteServerStore.load(context)) }
    var selectedServerId by remember { mutableStateOf(servers.firstOrNull()?.id) }
    var showAdd by remember { mutableStateOf(false) }
    val nameState = remember { TextFieldState() }
    val hostState = remember { TextFieldState() }
    val portState = remember { TextFieldState() }
    val tokenState = remember { TextFieldState() }

    var status by remember { mutableStateOf<RemoteConnectionStatus>(RemoteConnectionStatus.Disconnected) }
    var capabilities by remember { mutableStateOf<RemoteCapabilities?>(null) }
    var sessions by remember { mutableStateOf<List<RemoteSessionInfo>>(emptyList()) }
    var currentSessionPath by remember { mutableStateOf<String?>(null) }
    var turns by remember { mutableStateOf<List<RemoteTurn>>(emptyList()) }
    var liveTurn by remember { mutableStateOf<RemoteLiveTurn?>(null) }
    var running by remember { mutableStateOf(false) }
    var prompt by remember { mutableStateOf<RemotePrompt?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var session by remember { mutableStateOf<RemoteSession?>(null) }
    var statusJob by remember { mutableStateOf<Job?>(null) }

    val inputState = remember { TextFieldState() }
    var pendingAttachments by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    var showNewSession by remember { mutableStateOf(false) }
    var hosts by remember { mutableStateOf<List<RemoteHost>>(emptyList()) }
    var selectedHost by remember { mutableStateOf<RemoteHost?>(null) }
    var directoryPath by remember { mutableStateOf("") }
    var directoryEntries by remember { mutableStateOf<List<RemoteDirectoryEntry>>(emptyList()) }
    var selectedDirectory by remember { mutableStateOf<String?>(null) }

    fun addTurn(turn: RemoteTurn) {
        turns = turns + turn
    }

    fun updateLive(transform: (RemoteLiveTurn) -> RemoteLiveTurn) {
        liveTurn = transform(liveTurn ?: RemoteLiveTurn())
    }

    fun handleEvent(event: RemoteAgentEvent) {
        when (event) {
            is RemoteAgentEvent.Snapshot -> {
                turns = event.turns
                liveTurn = event.live
                running = event.running
                prompt = event.prompt
            }
            is RemoteAgentEvent.RunStarted -> {
                running = true
                liveTurn = RemoteLiveTurn()
            }
            is RemoteAgentEvent.TextDelta -> updateLive { live ->
                val parts = live.parts.toMutableList()
                val last = parts.lastOrNull()
                if (last is RemotePart.Text) {
                    parts[parts.lastIndex] = RemotePart.Text(last.text + event.delta)
                } else {
                    parts += RemotePart.Text(event.delta)
                }
                live.copy(parts = parts, textOpen = true)
            }
            RemoteAgentEvent.TextEnd -> updateLive { it.copy(textOpen = false) }
            is RemoteAgentEvent.ThinkingDelta -> updateLive { live ->
                val parts = live.parts.toMutableList()
                val last = parts.lastOrNull()
                if (last is RemotePart.Thinking) {
                    parts[parts.lastIndex] = RemotePart.Thinking(last.text + event.delta, done = false)
                } else {
                    parts += RemotePart.Thinking(event.delta, done = false)
                }
                live.copy(parts = parts)
            }
            RemoteAgentEvent.ThinkingEnd -> updateLive { live ->
                live.copy(parts = live.parts.map {
                    if (it is RemotePart.Thinking) it.copy(done = true) else it
                })
            }
            is RemoteAgentEvent.ToolStart -> updateLive { live ->
                live.copy(parts = live.parts + RemotePart.Tool(
                    toolCallId = event.toolCallId,
                    toolName = event.toolName,
                    argsJson = event.argsJson,
                    resultJson = null,
                    isError = false,
                    done = false,
                    elapsedMs = null,
                ))
            }
            is RemoteAgentEvent.ToolEnd -> updateLive { live ->
                live.copy(parts = live.parts.map { part ->
                    if (part is RemotePart.Tool && part.toolCallId == event.toolCallId) {
                        part.copy(
                            resultJson = event.resultJson,
                            isError = event.isError,
                            done = true,
                            elapsedMs = event.elapsedMs,
                        )
                    } else {
                        part
                    }
                })
            }
            is RemoteAgentEvent.RunFinished -> {
                liveTurn?.let { live ->
                    if (live.parts.isNotEmpty()) {
                        addTurn(RemoteTurn(role = "assistant", parts = live.parts))
                    }
                }
                liveTurn = null
                running = false
            }
            is RemoteAgentEvent.RunFailed -> {
                liveTurn = null
                running = false
                addTurn(RemoteTurn(role = "assistant", text = event.message, error = true))
            }
            is RemoteAgentEvent.UserMessageEcho -> {
                addTurn(RemoteTurn(role = "user", text = event.text, attachments = event.attachments))
            }
            is RemoteAgentEvent.SystemNote -> addTurn(RemoteTurn(role = "assistant", text = event.text))
            RemoteAgentEvent.Reset -> {
                turns = emptyList()
                liveTurn = null
                running = false
                prompt = null
            }
            is RemoteAgentEvent.PromptPosted -> prompt = event.prompt
            is RemoteAgentEvent.PromptResolved -> if (prompt?.id == event.id) prompt = null
            is RemoteAgentEvent.SessionsUpdated -> {
                sessions = event.sessions
                currentSessionPath = event.current
            }
            is RemoteAgentEvent.Notify -> notice = event.message
            is RemoteAgentEvent.ModelsUpdated,
            is RemoteAgentEvent.HeldUpdated,
            is RemoteAgentEvent.HistoryPage,
            -> Unit
        }
    }

    fun connect(config: RemoteServerConfig?) {
        statusJob?.cancel()
        statusJob = null
        runCatching { session?.close() }
        session = null
        status = RemoteConnectionStatus.Disconnected
        capabilities = null
        sessions = emptyList()
        currentSessionPath = null
        turns = emptyList()
        liveTurn = null
        prompt = null
        if (config == null) return
        val adapter = RemoteProtocolRegistry.adapterFor(config.protocolId)
        if (adapter == null) {
            status = RemoteConnectionStatus.Failed(one.coing.app.agent.remote.RemoteFailure.Kind.UnsupportedProtocol, config.protocolId)
            return
        }
        capabilities = adapter.capabilities
        val opened = adapter.open(config, scope) { event ->
            scope.launch { handleEvent(event) }
        }
        session = opened
        statusJob = scope.launch {
            opened.status.collect { status = it }
        }
        scope.launch {
            runCatching { opened.listSessions() }
        }
    }

    val selectedConfig = servers.firstOrNull { it.id == selectedServerId }
    DisposableEffect(selectedServerId, servers) {
        connect(selectedConfig)
        onDispose {
            statusJob?.cancel()
            runCatching { session?.close() }
            session = null
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val current = session
        if (current != null && uri != null) {
            scope.launch {
                val loaded = runCatching {
                    withContext(Dispatchers.IO) {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: error("无法读取图片")
                        val mime = context.contentResolver.getType(uri) ?: "image/*"
                        val name = uri.lastPathSegment ?: "image"
                        Triple(name, mime, bytes)
                    }
                }.getOrNull()
                if (loaded == null) {
                    notice = "读取图片失败"
                } else {
                    runCatching {
                        val id = current.uploadAttachment(loaded.first, loaded.second, loaded.third)
                        pendingAttachments = pendingAttachments + (id to loaded.first)
                    }.onFailure { notice = it.message ?: "上传附件失败" }
                }
            }
        }
    }

    fun loadDirectory(host: RemoteHost, path: String) {
        val current = session ?: return
        scope.launch {
            runCatching { current.listHostDirectory(host.id, path) }
                .onSuccess {
                    directoryPath = path
                    directoryEntries = it
                }
                .onFailure { notice = it.message ?: "读取目录失败" }
        }
    }

    fun openNewSessionPicker() {
        val current = session ?: return
        val caps = capabilities ?: return
        if (!caps.supportsNewSession) {
            notice = "当前协议不支持新建会话"
            return
        }
        if (!caps.newSessionNeedsTarget) {
            scope.launch { runCatching { current.newSession() }.onFailure { notice = it.message } }
            return
        }
        scope.launch {
            runCatching { current.newSessionHosts() }
                .onSuccess {
                    hosts = it
                    selectedHost = null
                    selectedDirectory = null
                    directoryEntries = emptyList()
                    showNewSession = true
                }
                .onFailure { notice = it.message ?: "读取机器列表失败" }
        }
    }

    ScaffoldPage(
        title = "远程智能体",
        onBack = onBack,
        overlay = {
            if (showAdd) {
                GlassDialog(
                    show = true,
                    backdrop = currentGlassOverlayBackdrop(),
                    title = "添加 HAPI 服务器",
                    onDismissRequest = { showAdd = false },
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassTextField(
                            state = nameState,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            label = "名称",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        GlassTextField(
                            state = hostState,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            label = "主机（IP 或域名）",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        GlassTextField(
                            state = portState,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            label = "端口",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        GlassTextField(
                            state = tokenState,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            label = "令牌（可选）",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        DialogActions(
                            modifier = Modifier.padding(top = 8.dp),
                            confirmText = "保存",
                            onCancel = { showAdd = false },
                            onConfirm = {
                                val name = nameState.text.toString().trim()
                                val host = hostState.text.toString().trim()
                                val port = portState.text.toString().trim().toIntOrNull() ?: 3006
                                if (name.isBlank() || host.isBlank()) {
                                    notice = "名称和主机不能为空"
                                } else {
                                    val config = RemoteServerConfig(
                                        id = java.util.UUID.randomUUID().toString(),
                                        name = name,
                                        host = host,
                                        port = port,
                                        authToken = tokenState.text.toString(),
                                        protocolId = RemoteProtocols.HAPI_ID,
                                    )
                                    servers = servers + config
                                    RemoteServerStore.save(context, servers)
                                    selectedServerId = config.id
                                    nameState.clearText()
                                    hostState.clearText()
                                    portState.clearText()
                                    tokenState.clearText()
                                    showAdd = false
                                }
                            },
                        )
                    }
                }
            }
            if (showNewSession) {
                GlassDialog(
                    show = true,
                    backdrop = currentGlassOverlayBackdrop(),
                    title = "新建远程会话",
                    onDismissRequest = { showNewSession = false },
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val host = selectedHost
                        if (host == null) {
                            Text("选择机器", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            hosts.forEach { item ->
                                val blocker = when (item.blocker) {
                                    null -> null
                                    one.coing.app.agent.remote.RemoteHostBlocker.RunnerUpgradeRequired -> "runner 需要升级"
                                    one.coing.app.agent.remote.RemoteHostBlocker.Offline -> "机器离线"
                                    one.coing.app.agent.remote.RemoteHostBlocker.NoAgents -> "没有可用 agent"
                                    one.coing.app.agent.remote.RemoteHostBlocker.NoDirectory -> "没有可用目录"
                                }
                                TextButton(
                                    text = if (blocker == null) item.name else "${item.name}（$blocker）",
                                    enabled = item.spawnable,
                                    onClick = {
                                        selectedHost = item
                                        selectedDirectory = null
                                        val root = item.roots.firstOrNull() ?: "/"
                                        loadDirectory(item, root)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else if (selectedDirectory == null) {
                            Text("目录：$directoryPath", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(text = "上一级", onClick = {
                                    val parent = directoryPath.trimEnd('/').substringBeforeLast('/', "/").ifBlank { "/" }
                                    loadDirectory(host, parent)
                                })
                                TextButton(text = "选择此目录", onClick = { selectedDirectory = directoryPath })
                            }
                            directoryEntries.filter { it.isDirectory }.forEach { entry ->
                                TextButton(
                                    text = entry.name,
                                    onClick = { loadDirectory(host, entry.path) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else {
                            Text("选择 agent（目录：${selectedDirectory}）", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            host.agents.forEach { agent ->
                                TextButton(
                                    text = agent.label,
                                    onClick = {
                                        val current = session
                                        if (current != null) {
                                            scope.launch {
                                                runCatching {
                                                    val path = current.spawnSession(host.id, selectedDirectory.orEmpty(), agent.id)
                                                    if (path != null) current.switchSession(path)
                                                }.onSuccess {
                                                    showNewSession = false
                                                }.onFailure { notice = it.message ?: "新建会话失败" }
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        DialogActions(
                            modifier = Modifier.padding(top = 8.dp),
                            confirmText = "关闭",
                            onCancel = { showNewSession = false },
                            onConfirm = { showNewSession = false },
                        )
                    }
                }
            }
        },
    ) {
        item(key = "servers") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SmallTitle("HAPI 服务器")
                Column(modifier = Modifier.weight(1f)) {}
                TextButton(text = "添加", onClick = { showAdd = true })
            }
            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (servers.isEmpty()) {
                        Text("尚未配置远程服务器", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                    servers.forEach { server ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                text = if (server.id == selectedServerId) "● ${server.name}" else server.name,
                                onClick = { selectedServerId = server.id },
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(text = "删除", onClick = {
                                servers = servers.filterNot { it.id == server.id }
                                RemoteServerStore.save(context, servers)
                                if (selectedServerId == server.id) selectedServerId = servers.firstOrNull()?.id
                            })
                        }
                    }
                }
            }
        }
        item(key = "connection") {
            val config = selectedConfig
            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = when (val s = status) {
                            RemoteConnectionStatus.Disconnected -> "未连接"
                            RemoteConnectionStatus.Connecting -> "连接中…"
                            RemoteConnectionStatus.Connected -> "已连接"
                            is RemoteConnectionStatus.Reconnecting -> "重连中（第 ${s.attempt} 次）"
                            is RemoteConnectionStatus.Failed -> "连接失败：${s.kind} ${s.detail.orEmpty()}"
                        },
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    if (config != null) {
                        Text(
                            text = "${config.host}:${config.port}",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(text = "重连", onClick = { connect(config) })
                            TextButton(text = "刷新会话", onClick = {
                                scope.launch { runCatching { session?.listSessions() } }
                            })
                            TextButton(text = "+ 新建会话", onClick = { openNewSessionPicker() })
                        }
                    }
                    notice?.let {
                        Text(it, style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.error)
                    }
                }
            }
        }
        item(key = "sessions") {
            if (sessions.isNotEmpty()) {
                SmallTitle("会话")
                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        sessions.forEach { info ->
                            TextButton(
                                text = (if (info.path == currentSessionPath) "● " else "") + (info.name ?: info.firstMessage.ifBlank { info.path }),
                                onClick = {
                                    scope.launch { runCatching { session?.switchSession(info.path) } }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
        prompt?.let { activePrompt ->
            item(key = "prompt") {
                SmallTitle("等待确认")
                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(activePrompt.question, style = MiuixTheme.textStyles.body1, color = MiuixTheme.colorScheme.onSurface)
                        if (activePrompt.actions.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                activePrompt.actions.forEach { action ->
                                    TextButton(text = action.label, onClick = {
                                        scope.launch { runCatching { session?.answerPrompt(activePrompt.id, action.value) } }
                                    })
                                }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                activePrompt.recommended?.let { value ->
                                    TextButton(text = "确认", onClick = {
                                        scope.launch { runCatching { session?.answerPrompt(activePrompt.id, value) } }
                                    })
                                }
                                if (activePrompt.allowSkip) {
                                    TextButton(text = "跳过", onClick = {
                                        scope.launch { runCatching { session?.answerPrompt(activePrompt.id, null) } }
                                    })
                                }
                            }
                        }
                    }
                }
            }
        }
        items(turns) { turn ->
            RemoteTurnCard(turn)
        }
        liveTurn?.let { live ->
            item(key = "live") {
                RemotePartsCard(live.parts, running = running)
            }
        }
        item(key = "composer") {
            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 24.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pendingAttachments.isNotEmpty()) {
                        Text(
                            text = "待发送附件：" + pendingAttachments.joinToString("、") { it.second },
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    GlassTextField(
                        state = inputState,
                        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
                        label = "发送消息",
                        enabled = status == RemoteConnectionStatus.Connected,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            text = "图片附件",
                            enabled = capabilities?.supportsAttachments == true && status == RemoteConnectionStatus.Connected,
                            onClick = { imagePicker.launch("image/*") },
                        )
                        TextButton(
                            text = if (running) "运行中…" else "发送",
                            enabled = status == RemoteConnectionStatus.Connected,
                            onClick = {
                                val current = session
                                val text = inputState.text.toString()
                                if (current != null && (text.isNotBlank() || pendingAttachments.isNotEmpty())) {
                                    val ids = pendingAttachments.map { it.first }
                                    scope.launch {
                                        val delivered = runCatching { current.sendMessage(text, ids) }.getOrDefault(false)
                                        if (delivered) {
                                            inputState.clearText()
                                            pendingAttachments = emptyList()
                                        } else {
                                            notice = "发送失败：连接未就绪"
                                        }
                                    }
                                }
                            },
                        )
                        if (running && capabilities?.supportsInterrupt == true) {
                            TextButton(text = "中断", onClick = {
                                scope.launch { runCatching { session?.interrupt() } }
                            })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteTurnCard(turn: RemoteTurn) {
    val roleLabel = if (turn.role == "user") "我" else "远程助手"
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 6.dp)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = roleLabel,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            turn.text?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MiuixTheme.textStyles.body1, color = if (turn.error) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.onSurface)
            }
            if (turn.parts.isNotEmpty()) {
                Text(
                    text = renderParts(turn.parts),
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
            if (turn.attachments.isNotEmpty()) {
                Text(
                    text = "附件：" + turn.attachments.joinToString("、") { it.name },
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun RemotePartsCard(parts: List<RemotePart>, running: Boolean) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 6.dp)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (running) "远程助手（运行中）" else "远程助手",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(
                text = renderParts(parts),
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun renderParts(parts: List<RemotePart>): String = parts.joinToString("\n") { part ->
    when (part) {
        is RemotePart.Text -> part.text
        is RemotePart.Thinking -> "[思考] ${part.text}"
        is RemotePart.Tool -> "[工具] ${part.toolName}" + (part.resultJson?.let { " → ${it.take(200)}" } ?: if (part.done) "" else " …")
    }
}
