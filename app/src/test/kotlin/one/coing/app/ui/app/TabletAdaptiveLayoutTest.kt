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
                        onOpenPermissions = {},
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
    fun dualPaneSettingsRendersSideBySideSuppressesRootDetailBackAndMigratesAcrossRotation() {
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

            val settingsRouteLabel = activity.getString(R.string.route_settings)
            val homePromptLabel = activity.getString(R.string.ui_how_can_i_help_you_e75391)
            assertNotNull("Tablet Home docked sidebar should expose Settings button", findNodeWithLabel(activity, settingsRouteLabel))
            assertNotNull("Tablet Home chat stage should render simultaneously", findNodeWithText(activity, homePromptLabel))

            // 从平板停靠侧栏进入设置页：左侧主列表与右侧空状态提示并排呈现。
            clickByLabel(activity, settingsRouteLabel)
            pumpFrames(activity, frameClock, frames = 40)

            val settingsTitle = activity.getString(R.string.ui_set_up_7debf9)
            val emptyHint = activity.getString(R.string.settings_select_item_hint)
            val backLabel = activity.getString(R.string.action_back)
            val appearanceTitle = activity.getString(R.string.appearance_title)
            val modelProvidersTitle = activity.getString(R.string.ui_model_provider_e8c7f5)
            val providerCategoryVideoLabel = activity.getString(R.string.provider_category_video)
            val speechCategoryLabel = activity.getString(R.string.provider_category_speech)
            val speechTitle = activity.getString(R.string.speech_settings_title)
            val speechSettingsSummary = activity.getString(R.string.provider_speech_settings_summary)
            val speechRecognitionTitle = activity.getString(R.string.speech_recognition_title)
            val speechSynthesisTitle = activity.getString(R.string.speech_synthesis_title)

            val leftTitleBounds = findNodeWithText(activity, settingsTitle)?.boundsInWindow
            val hintBounds = findNodeWithText(activity, emptyHint)?.boundsInWindow
            assertNotNull("Expected left master Settings title", leftTitleBounds)
            assertNotNull("Expected right detail placeholder hint", hintBounds)
            assertTrue(
                "Master Settings and detail placeholder must sit side-by-side: left=$leftTitleBounds right=$hintBounds",
                leftTitleBounds!!.right < hintBounds!!.left,
            )
            assertBackButtonCount(
                activity,
                backLabel,
                1,
                "Only left master pane should show back button initially",
            )

            // 点击左侧条目在右栏打开根详情页（depth == 1）：隐藏冗余顶栏返回键。
            scrollAndClickInMasterSettings(activity, frameClock, appearanceTitle)
            pumpFrames(activity, frameClock, frames = 12)

            assertEquals("Empty placeholder should disappear once detail item opens", null, findNodeWithText(activity, emptyHint))
            val lightPreviewBounds = findNodeWithText(activity, activity.getString(R.string.appearance_theme_light))?.boundsInWindow
            assertNotNull("Appearance detail content should render in right pane", lightPreviewBounds)
            assertTrue(
                "Right detail content must render to the right of master list",
                lightPreviewBounds!!.left > leftTitleBounds.right,
            )
            assertBackButtonCount(
                activity,
                backLabel,
                1,
                "Right root detail page (depth == 1) must hide redundant TopBarBackButton",
            )

            // 旧语音设置入口已收编进模型提供商页的语音分类：先进入模型提供商根详情（depth == 1），
            // 再切到语音分类点击收编后的语音设置入口（depth == 2），最后深入语音识别（depth == 3）。
            scrollAndClickInMasterSettings(activity, frameClock, modelProvidersTitle)
            pumpFrames(activity, frameClock, frames = 20)

            assertBackButtonCount(
                activity,
                backLabel,
                1,
                "Model providers root detail page (depth == 1) must hide redundant TopBarBackButton",
            )
            assertNotNull(
                "Model providers category tabs should render in right pane",
                findClickableNodeWithLabel(activity, providerCategoryVideoLabel),
            )

            // 切到语音分类：语音设置入口只在语音分类下出现（设置主列表已无旧入口）。
            clickByLabel(activity, speechCategoryLabel)
            pumpFrames(activity, frameClock, frames = 20)
            assertNotNull(
                "Speech category should expose the migrated speech settings entry",
                findSpeechSettingsEntry(activity, speechTitle, speechSettingsSummary),
            )
            clickSpeechSettingsEntry(activity, speechTitle, speechSettingsSummary)
            pumpFrames(activity, frameClock, frames = 40)

            val speechRootBackButtons = assertBackButtonCount(
                activity,
                backLabel,
                2,
                "Speech settings detail (depth == 2) must show right-pane TopBarBackButton",
            )
            assertTrue(
                "Right-pane back button should sit in the right detail pane",
                speechRootBackButtons[1].boundsInWindow.left > 600f,
            )
            assertNotNull(
                "Speech settings screen should render speech recognition entry",
                findClickableNodeWithLabel(activity, speechRecognitionTitle),
            )

            // 继续深入语音识别（depth == 3）：右栏保持返回键，点击仅退回上一级。
            clickByLabel(activity, speechRecognitionTitle)
            pumpFrames(activity, frameClock, frames = 40)

            val nestedBackButtons = assertBackButtonCount(
                activity,
                backLabel,
                2,
                "Drilling into nested SpeechRecognition detail (depth == 3) must show right-pane TopBarBackButton",
            )
            assertTrue(
                "Right-pane back button should sit in the right detail pane",
                nestedBackButtons[1].boundsInWindow.left > 600f,
            )

            // 旋至窄屏竖屏（420dp < 761dp）：无缝将右栏详情栈迁移回主导航栈，保留当前三级子页面不丢失。
            applyRuntimeQualifiers(activity, "w420dp-h880dp-xhdpi")
            pumpFrames(activity, frameClock, frames = 12)

            assertNotNull(
                "Active 3rd-level detail title must survive wide -> narrow rotation",
                findNodeWithText(activity, speechRecognitionTitle),
            )
            assertEquals(
                "Master Settings list should not remain side-by-side on narrow screen",
                null,
                findNodeWithText(activity, settingsTitle),
            )
            // 窄屏下顶层三级详情页自带返回按钮，且左移脱离右栏范围（x < 100px）。
            val narrowTopBackButton = findBackButtons(activity, backLabel).last()
            assertTrue(
                "Expected full-screen detail back button near left edge on narrow screen, got ${narrowTopBackButton.boundsInWindow}",
                narrowTopBackButton.boundsInWindow.left < 100f,
            )

            // 再旋回平板横屏（960dp >= 761dp）：主导航栈尾部详情路径自动迁回右栏并恢复双栏主从视图。
            applyRuntimeQualifiers(activity, "w960dp-h600dp-xhdpi")
            pumpFrames(activity, frameClock, frames = 12)

            assertNotNull("Master Settings should reappear on left after rotating back to wide", findNodeWithText(activity, settingsTitle))
            assertNotNull("3rd-level SpeechRecognition detail must stay active on right after rotating back to wide", findNodeWithText(activity, speechRecognitionTitle))
            val restoredBackButtons = assertBackButtonCount(
                activity,
                backLabel,
                2,
                "Rotating back to wide screen must restore 2 back buttons (master + top detail)",
            )

            // 点击右栏返回按钮：只退一层到语音设置详情（depth == 2），右栏返回键仍在。
            val poppedRight = restoredBackButtons[1].config[SemanticsActions.OnClick].action?.invoke()
            assertEquals(true, poppedRight)
            pumpFrames(activity, frameClock, frames = 40)
            assertBackButtonCount(
                activity,
                backLabel,
                2,
                "Popping SpeechRecognition must return exactly one level to SpeechSettings (depth == 2)",
            )
            assertNotNull(
                "SpeechSettings content should be visible after single-level pop",
                findClickableNodeWithLabel(activity, speechSynthesisTitle),
            )

            // 再点右栏返回按钮：退回模型提供商根详情页（depth == 1），右栏返回键隐藏。
            val secondRightBack = findBackButtons(activity, backLabel)
                .sortedBy { it.boundsInWindow.left }[1]
            assertEquals(true, secondRightBack.config[SemanticsActions.OnClick].action?.invoke())
            pumpFrames(activity, frameClock, frames = 40)
            assertBackButtonCount(
                activity,
                backLabel,
                1,
                "Root detail page (depth == 1) must hide redundant TopBarBackButton",
            )
            assertEquals(
                "SpeechSettings detail must be popped after returning to Model providers root detail",
                null,
                findClickableNodeWithLabel(activity, speechSynthesisTitle),
            )
            assertNotNull(
                "Model providers root detail should remain active after popping to depth == 1",
                findClickableNodeWithLabel(activity, providerCategoryVideoLabel),
            )

            // 点击左栏返回按钮退出设置页：退场滑出动画期间右栏不得闪烁回“选择一个设置项”空状态。
            val exitSettingsButton = findBackButtons(activity, backLabel).single()
            assertEquals(true, exitSettingsButton.config[SemanticsActions.OnClick].action?.invoke())
            pumpFrames(activity, frameClock, frames = 3)
            assertEquals(
                "Exiting Dual-Pane Settings must not flash empty placeholder mid-transition",
                null,
                findNodeWithText(activity, emptyHint),
            )
            pumpFrames(activity, frameClock, frames = 40)
            assertNotNull("Should return to Home after exiting Settings", findNodeWithText(activity, homePromptLabel))

            // 退场彻底卸载后重新打开设置页：右栏已清理完毕并恢复初始空状态提示。
            clickByLabel(activity, settingsRouteLabel)
            pumpFrames(activity, frameClock, frames = 40)
            assertNotNull("Re-opening Dual-Pane Settings should start with clean placeholder", findNodeWithText(activity, emptyHint))
        } finally {
            ReflectionHelpers.setField(appInfo, "localeConfigRes", previousLocaleConfig)
            tearDownActivity(controller, scope, recomposer)
        }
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
