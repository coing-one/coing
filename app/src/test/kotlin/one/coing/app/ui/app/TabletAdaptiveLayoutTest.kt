package one.coing.app.ui.app

import android.content.res.Configuration
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import one.coing.app.EtaApp
import one.coing.app.R
import one.coing.app.agent.runtime.ipc.AgentRuntimeWire
import one.coing.app.data.model.AppearanceSettings
import one.coing.app.data.model.AppearanceThemeMode
import one.coing.app.ui.components.pane.ConversationSidePaneScaffold
import one.coing.app.ui.components.pane.rememberConversationPaneState
import one.coing.app.ui.layout.calculateDualPaneMasterWidth
import one.coing.app.ui.layout.rememberIsWideScreen
import one.coing.app.ui.layout.rememberWindowWidthDp
import one.coing.app.ui.model.ConversationModeUi
import one.coing.app.ui.model.ConversationPaneUiState
import one.coing.app.ui.model.ConversationSummaryUi
import one.coing.app.ui.screens.settings.AppearanceSettingsScreen
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers
import top.yukonga.miuix.kmp.basic.Text

@RunWith(RobolectricTestRunner::class)
@Config(application = EtaApp::class, sdk = [36], qualifiers = "w960dp-h600dp-xhdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class TabletAdaptiveLayoutTest {
    private var frameTimeNanos: Long = 16_000_000L

    @Test
    @Config(qualifiers = "w600dp-h960dp-xhdpi")
    fun rememberIsWideScreenUsesUnscaledPlatformDensityWhenAppDensityScaled() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        val activity = controller.get()
        val frameClock = BroadcastFrameClock()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + frameClock)
        val recomposer = Recomposer(scope.coroutineContext)

        var appearance by mutableStateOf(
            AppearanceSettings(
                themeMode = AppearanceThemeMode.LIGHT,
                densityScale = 1.1f,
            ),
        )
        var observedWide by mutableStateOf(false)
        var observedWindowWidthDp by mutableStateOf(0.dp)
        var observedAppDensity by mutableStateOf(0f)

        try {
            mountWithDeterministicRecomposer(activity, scope, recomposer) {
                AgentAppTheme(appearance = appearance) {
                    observedWide = rememberIsWideScreen()
                    observedWindowWidthDp = rememberWindowWidthDp()
                    observedAppDensity = LocalDensity.current.density
                    Box(Modifier.fillMaxSize())
                }
            }
            pumpFrames(activity, frameClock, frames = 4)

            // 600dp 窗口在 xhdpi 下为 1200px；应用内密度放大到 1.1x（2.2f）后，窗口断点仍按系统原始密度 2.0f 判定为宽屏。
            assertEquals(2.2f, observedAppDensity, 0.001f)
            assertEquals(600f, observedWindowWidthDp.value, 0.5f)
            assertTrue("600dp tablet should stay wide when densityScale = 1.1f", observedWide)

            // 窄于 600dp 的窗口即使将应用内密度缩小到 0.8x（1.6f），也不应误触发宽屏布局。
            applyRuntimeQualifiers(activity, "w580dp-h960dp-xhdpi")
            appearance = appearance.copy(densityScale = 0.8f)
            pumpFrames(activity, frameClock, frames = 4)

            assertEquals(1.6f, observedAppDensity, 0.001f)
            assertEquals(580f, observedWindowWidthDp.value, 0.5f)
            assertFalse("580dp window should stay narrow even when densityScale = 0.8f", observedWide)
        } finally {
            tearDownActivity(controller, scope, recomposer)
        }
    }

    @Test
    @Config(qualifiers = "w960dp-h600dp-xhdpi")
    fun tabletDockedConversationSidePaneKeepsSidebarAndChatSimultaneouslyInteractiveAndAnimatesToggle() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        val activity = controller.get()
        val frameClock = BroadcastFrameClock()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + frameClock)
        val recomposer = Recomposer(scope.coroutineContext)

        var dockedExpanded by mutableStateOf(true)
        var selectedConversationId: String? = null
        var chatClicks = 0
        val paneState = ConversationPaneUiState(
            conversations = listOf(
                ConversationSummaryUi(
                    id = "conv-tablet-1",
                    title = "平板分栏测试会话",
                    preview = "验证并排交互",
                    timeLabel = "今天",
                    updatedAtMillis = System.currentTimeMillis(),
                    mode = ConversationModeUi.Chat,
                ),
            ),
            selectedConversationId = "conv-tablet-1",
            searchQuery = "",
        )

        try {
            mountWithDeterministicRecomposer(activity, scope, recomposer) {
                AgentAppTheme(appearance = AppearanceSettings(themeMode = AppearanceThemeMode.LIGHT)) {
                    ConversationSidePaneScaffold(
                        state = paneState,
                        paneState = rememberConversationPaneState(initialOpen = false),
                        backHandlerEnabled = true,
                        onSearchChange = {},
                        onNewConversation = {},
                        onConversationSelected = { selectedConversationId = it },
                        onConversationTogglePin = {},
                        onConversationRename = {},
                        onConversationExport = {},
                        onConversationDelete = {},
                        onOpenSettings = {},
                        onOpenModelProviders = {},
                        dockedExpanded = dockedExpanded,
                        onToggleDocked = { dockedExpanded = !dockedExpanded },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { chatClicks++ },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = "主舞台聊天交互区")
                        }
                    }
                }
            }
            pumpFrames(activity, frameClock, frames = 8)

            // 960dp * 0.28 = 268.8dp -> coerceIn(280.dp, 320.dp) = 280.dp = 560px (xhdpi)
            val expectedPaneWidthPx = 560f
            val sidebarRow = findNodeWithText(activity, "平板分栏测试会话")
            val chatStage = findClickableNodeWithText(activity, "主舞台聊天交互区")
            assertNotNull("Docked sidebar conversation item should be visible in semantics", sidebarRow)
            assertNotNull("Docked chat stage should remain in semantics while sidebar is open", chatStage)
            assertEquals(expectedPaneWidthPx, chatStage!!.boundsInWindow.left, 2f)
            assertEquals(1920f - expectedPaneWidthPx, chatStage.boundsInWindow.width, 2f)

            // 停靠展开态下侧栏与主舞台同时响应点击，不存在模态遮罩拦截或语义清空。
            clickByLabel(activity, "平板分栏测试会话")
            clickByLabel(activity, "主舞台聊天交互区")
            assertEquals("conv-tablet-1", selectedConversationId)
            assertEquals(1, chatClicks)

            // 收起停靠侧栏：弹簧过渡期主舞台左边界平滑左移，收起完成后占满全宽且侧栏移出语义树。
            dockedExpanded = false
            pumpFrames(activity, frameClock, frames = 4)
            val midCollapseLeft = findClickableNodeWithText(activity, "主舞台聊天交互区")!!.boundsInWindow.left
            assertTrue(
                "Expected smooth intermediate collapse position between 0 and $expectedPaneWidthPx, got $midCollapseLeft",
                midCollapseLeft in 1f..(expectedPaneWidthPx - 1f),
            )

            pumpFrames(activity, frameClock, frames = 40)
            val collapsedChat = findClickableNodeWithText(activity, "主舞台聊天交互区")!!
            assertEquals(0f, collapsedChat.boundsInWindow.left, 1f)
            assertEquals(1920f, collapsedChat.boundsInWindow.width, 1f)
            assertEquals(
                "Collapsed docked panel semantics must be cleared",
                null,
                findNodeWithText(activity, "平板分栏测试会话"),
            )

            // 再次展开停靠侧栏：平滑恢复并排分栏尺寸与双侧可交互态。
            dockedExpanded = true
            pumpFrames(activity, frameClock, frames = 40)
            val reExpandedChat = findClickableNodeWithText(activity, "主舞台聊天交互区")!!
            assertEquals(expectedPaneWidthPx, reExpandedChat.boundsInWindow.left, 2f)
            assertNotNull(findNodeWithText(activity, "平板分栏测试会话"))
        } finally {
            tearDownActivity(controller, scope, recomposer)
        }
    }

    @Test
    @Config(qualifiers = "w960dp-h600dp-xhdpi")
    fun meTabOpensSettingsGroupAndBackReturnsOnTablet() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        val activity = controller.get()
        val appInfo = activity.application.applicationInfo
        val previousLocaleConfig = ReflectionHelpers.getField<Int>(appInfo, "localeConfigRes")
        val frameClock = BroadcastFrameClock()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + frameClock)
        val recomposer = Recomposer(scope.coroutineContext)

        try {
            shadowOf(RuntimeEnvironment.getApplication()).declareComponentUnbindable(
                AgentRuntimeWire.serviceIntent().component,
            )
            ReflectionHelpers.setField(appInfo, "localeConfigRes", R.xml.locales_config)
            mountWithDeterministicRecomposer(activity, scope, recomposer) {
                AgentAppTheme(
                    appearance = AppearanceSettings(themeMode = AppearanceThemeMode.LIGHT),
                    provideGlassHost = true,
                ) {
                    AgentAppRoot()
                }
            }
            pumpFrames(activity, frameClock, frames = 12)

            // 四栏改造后冷启动进会话列表，底部 dock 四个 tab 均在语义树中，侧边栏设置入口已移除。
            val chatsLabel = activity.getString(R.string.wechat_tab_conversations)
            val charactersLabel = activity.getString(R.string.wechat_tab_characters)
            val spacesLabel = activity.getString(R.string.wechat_tab_spaces)
            val meLabel = activity.getString(R.string.wechat_tab_me)
            assertNotNull("Dock should expose Chats tab", findNodeWithLabel(activity, chatsLabel))
            assertNotNull("Dock should expose Characters tab", findNodeWithLabel(activity, charactersLabel))
            assertNotNull("Dock should expose Spaces tab", findNodeWithLabel(activity, spacesLabel))
            assertNotNull("Dock should expose Me tab", findNodeWithLabel(activity, meLabel))

            // 点「我」进入设置主页：外观切换（跟随系统/浅色/深色）在一级最上面，分组入口可见。
            clickContainingLabel(activity, meLabel)
            pumpFrames(activity, frameClock, frames = 40)
            val appearanceSystemLabel = activity.getString(R.string.appearance_theme_system)
            val groupLabel = activity.getString(R.string.wechat_me_group_conversation)
            assertNotNull("Me page should show appearance switcher", findNodeWithText(activity, appearanceSystemLabel))
            assertNotNull("Me page should show settings groups", findNodeWithText(activity, groupLabel))

            // 点分组进二级菜单：组内条目可见。
            clickContainingLabel(activity, groupLabel)
            pumpFrames(activity, frameClock, frames = 40)
            val appearanceTitle = activity.getString(R.string.appearance_title)
            assertNotNull(
                "Settings group should show its entries",
                findNodeWithText(activity, appearanceTitle),
            )

            // 返回键回「我」主页。
            clickContainingLabel(activity, activity.getString(R.string.action_back))
            pumpFrames(activity, frameClock, frames = 40)
            assertNotNull(
                "Back from settings group should return to Me page",
                findNodeWithText(activity, appearanceSystemLabel),
            )
        } finally {
            ReflectionHelpers.setField(appInfo, "localeConfigRes", previousLocaleConfig)
            tearDownActivity(controller, scope, recomposer)
        }
    }

    // dock tab 与设置行都是「可点击父节点 + 文本子节点」的未合并语义，
    // 按文本节点中心点找包含它的最小可点击祖先再触发点击。
    private fun clickContainingLabel(activity: ComponentActivity, label: String) {
        val labelNode = findNodeWithLabel(activity, label)
            ?: error("Expected node with label '$label'")
        val bounds = labelNode.boundsInWindow
        val centerX = (bounds.left + bounds.right) / 2f
        val centerY = (bounds.top + bounds.bottom) / 2f
        val target = collectSemanticsNodes(activity.window.decorView)
            .filter { node ->
                node.config.contains(SemanticsActions.OnClick) &&
                    centerX in node.boundsInWindow.left..node.boundsInWindow.right &&
                    centerY in node.boundsInWindow.top..node.boundsInWindow.bottom
            }
            .minByOrNull { it.boundsInWindow.width * it.boundsInWindow.height }
            ?: error("Expected clickable ancestor containing label '$label'")
        assertEquals(true, target.config[SemanticsActions.OnClick].action?.invoke())
    }

    @Test
    @Config(qualifiers = "w800dp-h600dp-xhdpi")
    fun appearanceSettingsUsesContainerWidthRatherThanGlobalWindowWidthForPreviewRatio() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        val activity = controller.get()
        val frameClock = BroadcastFrameClock()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + frameClock)
        val recomposer = Recomposer(scope.coroutineContext)
        var constrainToDetailPane by mutableStateOf(true)

        try {
            mountWithDeterministicRecomposer(activity, scope, recomposer) {
                AgentAppTheme(appearance = AppearanceSettings(themeMode = AppearanceThemeMode.LIGHT)) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = if (constrainToDetailPane) {
                                Modifier.width(460.dp).fillMaxHeight()
                            } else {
                                Modifier.fillMaxSize()
                            },
                        ) {
                            AppearanceSettingsScreen(onBack = {})
                        }
                    }
                }
            }
            pumpFrames(activity, frameClock, frames = 6)

            val lightLabel = activity.getString(R.string.appearance_theme_light)
            val narrowPaneCardBounds: Rect = findClickableNodeWithLabel(activity, lightLabel)!!.boundsInWindow
            assertTrue(
                "460dp Dual-Pane detail container should keep 1:1 preview card (taller than wide), got $narrowPaneCardBounds",
                narrowPaneCardBounds.height > narrowPaneCardBounds.width,
            )

            constrainToDetailPane = false
            pumpFrames(activity, frameClock, frames = 6)
            val fullTabletCardBounds: Rect = findClickableNodeWithLabel(activity, lightLabel)!!.boundsInWindow
            assertTrue(
                "800dp full-width container (>= 560dp) should switch to 2:1 wide preview card, got $fullTabletCardBounds",
                fullTabletCardBounds.width > fullTabletCardBounds.height,
            )
        } finally {
            tearDownActivity(controller, scope, recomposer)
        }
    }

    private fun scrollableCandidates(activity: ComponentActivity): List<SemanticsNode> =
        collectSemanticsNodes(activity.window.decorView)
            .filter { node -> node.config.contains(SemanticsActions.ScrollToIndex) }

    private fun expectedMasterPaneWidthPx(activity: ComponentActivity): Float {
        val metrics = activity.resources.displayMetrics
        val density = metrics.density.takeIf { it > 0f } ?: 1f
        val windowWidthDp = (metrics.widthPixels / density).dp
        return calculateDualPaneMasterWidth(windowWidthDp).value * density
    }

    private fun masterSettingsIdentityLabels(activity: ComponentActivity): Set<String> = setOf(
        activity.getString(R.string.appearance_title),
        activity.getString(R.string.ui_model_provider_e8c7f5),
        activity.getString(R.string.usage_stats_title),
        activity.getString(R.string.data_backup_title),
        activity.getString(R.string.ui_linux_tool_environment_314d22),
        activity.getString(R.string.image_gen_settings_title),
        activity.getString(R.string.web_tools_settings_title),
        activity.getString(R.string.conversation_title_settings_title),
        activity.getString(R.string.ui_memory_b55ff5),
        activity.getString(R.string.route_skills),
        activity.getString(R.string.route_mcp_servers),
        activity.getString(R.string.route_remote_agents),
        activity.getString(R.string.ui_permission_health_3048bb),
    )

    private fun containsClickableLabel(node: SemanticsNode, labels: Set<String>): Boolean {
        val pending = ArrayDeque<SemanticsNode>()
        node.children.forEach { pending.addLast(it) }
        while (pending.isNotEmpty()) {
            val current = pending.removeLast()
            if (current.config.contains(SemanticsActions.OnClick)) {
                val nodeLabels = current.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                    current.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                if (nodeLabels.any { it in labels }) return true
            }
            current.children.forEach { pending.addLast(it) }
        }
        return false
    }

    /**
     * 按身份选设置主列表，不再只靠 left 最小：
     * 双栏设置层打开时，语义树里可能同时保留设置层背后的 Home 会话列表（空态恰好 4 项，
     * left 同为 0）或右栏详情列表（left 约 693px），只按 left 最小会选中 Home 会话列表。
     * 主列表唯一身份特征：位于双栏主栏内（left≈0 且宽度≈calculateDualPaneMasterWidth），
     * 或可见可点击子项命中设置主列表专属条目。
     */
    private fun findMasterSettingsList(activity: ComponentActivity): SemanticsNode? {
        val verticalCandidates = scrollableCandidates(activity).filter { node ->
            val info = node.config.getOrNull(SemanticsProperties.CollectionInfo)
            info == null || info.columnCount == 1
        }
        if (verticalCandidates.isEmpty()) return null
        val expectedWidthPx = expectedMasterPaneWidthPx(activity)
        val geometryMatches = verticalCandidates.filter { node ->
            val bounds = node.boundsInWindow
            bounds.left <= 8f && abs(bounds.width - expectedWidthPx) <= 24f
        }
        if (geometryMatches.size == 1) return geometryMatches.single()
        val identityLabels = masterSettingsIdentityLabels(activity)
        val identityMatches = verticalCandidates.filter { node ->
            containsClickableLabel(node, identityLabels)
        }
        if (identityMatches.size == 1) return identityMatches.single()
        return null
    }

    private fun describeScrollCandidates(activity: ComponentActivity): String =
        scrollableCandidates(activity).joinToString(prefix = "[", postfix = "]", separator = "; ") { node ->
            val bounds = node.boundsInWindow
            val info = node.config.getOrNull(SemanticsProperties.CollectionInfo)
            "bounds=$bounds rowCount=${info?.rowCount ?: "unknown"} columnCount=${info?.columnCount ?: "unknown"}"
        }

    private fun describeGlobalLabelMatches(activity: ComponentActivity, label: String): String {
        val matches = collectSemanticsNodes(activity.window.decorView).filter { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } ||
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == label }
        }
        if (matches.isEmpty()) return "global label '$label' nodes: none"
        return "global label '$label' nodes: " + matches.joinToString(separator = "; ") { node ->
            val clickable = node.config.contains(SemanticsActions.OnClick)
            "bounds=${node.boundsInWindow} clickable=$clickable"
        }
    }

    private fun masterSettingsDiagnostics(
        activity: ComponentActivity,
        targetLabel: String,
        selectedMaster: SemanticsNode?,
    ): String = buildString {
        append("target='$targetLabel'")
        append("; selectedMasterBounds=${selectedMaster?.boundsInWindow ?: "none"}")
        append("; scrollCandidates=${describeScrollCandidates(activity)}")
        append("; ${describeGlobalLabelMatches(activity, targetLabel)}")
    }

    private fun findClickableInMasterPane(
        activity: ComponentActivity,
        masterList: SemanticsNode,
        label: String,
    ): SemanticsNode? {
        val masterBounds = masterList.boundsInWindow
        return collectSemanticsNodes(activity.window.decorView).firstOrNull { node ->
            node.config.contains(SemanticsActions.OnClick) &&
                node.boundsInWindow.left < masterBounds.right &&
                node.boundsInWindow.right > masterBounds.left &&
                (
                    node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } ||
                        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == label }
                    )
        }
    }

    private fun scrollAndClickInMasterSettings(
        activity: ComponentActivity,
        frameClock: BroadcastFrameClock,
        targetLabel: String,
    ) {
        val initialMaster = findMasterSettingsList(activity)
        assertNotNull(
            "Expected unique scrollable master Settings list in dual-pane layout; " +
                masterSettingsDiagnostics(activity, targetLabel, null),
            initialMaster,
        )
        val declaredItemCount = initialMaster!!
            .config.getOrNull(SemanticsProperties.CollectionInfo)
            ?.rowCount
            ?.takeIf { it > 0 }
        val maxScrollIndex = (declaredItemCount ?: 64) - 1
        var scrolledSteps = 0
        for (index in 0..maxScrollIndex) {
            val masterList = findMasterSettingsList(activity)
                ?: throw AssertionError(
                    "Master Settings list disappeared while looking for '$targetLabel' after " +
                        "$scrolledSteps scroll step(s); " +
                        masterSettingsDiagnostics(activity, targetLabel, null),
                )
            val target = findClickableInMasterPane(activity, masterList, targetLabel)
            if (target != null) {
                assertEquals(true, target.config[SemanticsActions.OnClick].action?.invoke())
                return
            }
            val scrollAction = masterList.config[SemanticsActions.ScrollToIndex].action
            val scrollResult = runCatching { scrollAction?.invoke(index) }
            if (scrollResult.isFailure) {
                if (declaredItemCount != null) {
                    throw AssertionError(
                        "Failed to scroll master Settings list to index $index " +
                            "(itemCount=$declaredItemCount) while looking for '$targetLabel'; " +
                            masterSettingsDiagnostics(activity, targetLabel, masterList),
                        scrollResult.exceptionOrNull(),
                    )
                }
                break
            }
            if (scrollResult.getOrNull() != true) {
                if (declaredItemCount != null) {
                    throw AssertionError(
                        "Master Settings list rejected ScrollToIndex($index) " +
                            "(itemCount=$declaredItemCount) while looking for '$targetLabel'; " +
                            masterSettingsDiagnostics(activity, targetLabel, masterList),
                    )
                }
                break
            }
            scrolledSteps++
            pumpFrames(activity, frameClock, frames = 4)
        }
        val finalMaster = findMasterSettingsList(activity)
        val target = finalMaster?.let { findClickableInMasterPane(activity, it, targetLabel) }
        assertNotNull(
            "Master Settings item '$targetLabel' not found after $scrolledSteps scroll step(s) " +
                "(itemCount=${declaredItemCount ?: "unknown"}); " +
                masterSettingsDiagnostics(activity, targetLabel, finalMaster),
            target,
        )
        assertEquals(true, target!!.config[SemanticsActions.OnClick].action?.invoke())
    }

    private fun findSpeechSettingsEntry(
        activity: ComponentActivity,
        title: String,
        summary: String,
    ): SemanticsNode? {
        val candidates = collectSemanticsNodes(activity.window.decorView).filter { node ->
            node.config.contains(SemanticsActions.OnClick) &&
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == title }
        }
        return candidates.firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == summary }
        } ?: candidates.lastOrNull()
    }

    private fun clickSpeechSettingsEntry(
        activity: ComponentActivity,
        title: String,
        summary: String,
    ) {
        val entry = findSpeechSettingsEntry(activity, title, summary)
        assertNotNull(
            "Expected clickable speech settings entry (title='$title') under Model providers -> Speech category",
            entry,
        )
        assertEquals(true, entry!!.config[SemanticsActions.OnClick].action?.invoke())
    }

    private fun applyRuntimeQualifiers(activity: ComponentActivity, qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        val appResources = RuntimeEnvironment.getApplication().resources
        val newConfig = Configuration(appResources.configuration)
        @Suppress("DEPRECATION")
        activity.resources.updateConfiguration(newConfig, appResources.displayMetrics)
        activity.onConfigurationChanged(newConfig)
        dispatchConfigurationChangedTree(activity.window.decorView, newConfig)
    }

    private fun dispatchConfigurationChangedTree(view: View, newConfig: Configuration) {
        view.dispatchConfigurationChanged(newConfig)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                dispatchConfigurationChangedTree(view.getChildAt(i), newConfig)
            }
        }
    }

    private fun mountWithDeterministicRecomposer(
        activity: ComponentActivity,
        scope: CoroutineScope,
        recomposer: Recomposer,
        content: @Composable () -> Unit,
    ) {
        scope.launch { recomposer.runRecomposeAndApplyChanges() }
        val composeView = ComposeView(activity).apply {
            setParentCompositionContext(recomposer)
            setContent(content)
        }
        activity.setContentView(composeView)
    }

    private fun tearDownActivity(
        controller: org.robolectric.android.controller.ActivityController<ComponentActivity>,
        scope: CoroutineScope,
        recomposer: Recomposer,
    ) {
        recomposer.cancel()
        scope.cancel()
        ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
        controller.pause().stop().destroy()
        ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
    }

    private fun pumpFrames(
        activity: ComponentActivity,
        frameClock: BroadcastFrameClock,
        frames: Int = 4,
    ) {
        val looper = shadowOf(Looper.getMainLooper())
        repeat(frames) {
            Snapshot.sendApplyNotifications()
            looper.idle()
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
            frameTimeNanos += 16_000_000L
            frameClock.sendFrame(frameTimeNanos)
            measureAndLayoutActivity(activity)
            looper.idle()
        }
    }

    private fun measureAndLayoutActivity(activity: ComponentActivity) {
        val metrics = activity.resources.displayMetrics
        val widthPx = metrics.widthPixels
        val heightPx = metrics.heightPixels
        val decor = activity.window.decorView
        forceLayoutTree(decor)
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, widthPx, heightPx)
    }

    private fun forceLayoutTree(view: View) {
        view.forceLayout()
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                forceLayoutTree(view.getChildAt(i))
            }
        }
    }

    private fun findBackButtons(activity: ComponentActivity, backLabel: String): List<SemanticsNode> =
        collectSemanticsNodes(activity.window.decorView).filter { node ->
            node.config.contains(SemanticsActions.OnClick) &&
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == backLabel }
        }

    private fun describeBackButtons(buttons: List<SemanticsNode>): String =
        if (buttons.isEmpty()) {
            "[]"
        } else {
            buttons.joinToString(prefix = "[", postfix = "]", separator = "; ") { node ->
                val descriptions = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                "bounds=${node.boundsInWindow} contentDescription=$descriptions"
            }
        }

    private fun assertBackButtonCount(
        activity: ComponentActivity,
        backLabel: String,
        expected: Int,
        scenario: String,
    ): List<SemanticsNode> {
        val buttons = findBackButtons(activity, backLabel).sortedBy { it.boundsInWindow.left }
        assertEquals(
            "$scenario; expected=$expected actual=${buttons.size}; " +
                "backButtons=${describeBackButtons(buttons)}",
            expected,
            buttons.size,
        )
        return buttons
    }

    private fun findNodeWithText(activity: ComponentActivity, text: String): SemanticsNode? =
        collectSemanticsNodes(activity.window.decorView).firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
        }

    private fun findNodeWithLabel(activity: ComponentActivity, label: String): SemanticsNode? =
        collectSemanticsNodes(activity.window.decorView).firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } ||
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == label }
        }

    private fun findClickableNodeWithText(activity: ComponentActivity, text: String): SemanticsNode? =
        collectSemanticsNodes(activity.window.decorView).firstOrNull { node ->
            node.config.contains(SemanticsActions.OnClick) &&
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
        }

    private fun findClickableNodeWithLabel(activity: ComponentActivity, label: String): SemanticsNode? =
        collectSemanticsNodes(activity.window.decorView).firstOrNull { node ->
            node.config.contains(SemanticsActions.OnClick) && (
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } ||
                    node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == label }
                )
        }

    private fun clickByLabel(activity: ComponentActivity, label: String) {
        val target = findClickableNodeWithLabel(activity, label)
            ?: error("Expected clickable node with label '$label'")
        val clicked = target.config[SemanticsActions.OnClick].action?.invoke()
        assertEquals(true, clicked)
    }

    private fun collectSemanticsNodes(root: View, unmerged: Boolean = false): List<SemanticsNode> {
        val result = mutableListOf<SemanticsNode>()
        fun visitView(view: View) {
            if (view is AbstractComposeView) {
                val child = view.getChildAt(0)
                if (child != null) {
                    val semanticsOwner = runCatching {
                        child.javaClass.getMethod("getSemanticsOwner").invoke(child)
                    }.getOrNull()
                    if (semanticsOwner != null) {
                        val rootMethod = if (unmerged) "getUnmergedRootSemanticsNode" else "getRootSemanticsNode"
                        val rootNode = runCatching {
                            semanticsOwner.javaClass.getMethod(rootMethod).invoke(semanticsOwner) as SemanticsNode
                        }.getOrNull()
                        if (rootNode != null) {
                            fun collect(node: SemanticsNode) {
                                result.add(node)
                                node.children.forEach(::collect)
                            }
                            collect(rootNode)
                        }
                    }
                }
            }
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) {
                    visitView(view.getChildAt(i))
                }
            }
        }
        visitView(root)
        return result
    }
}
