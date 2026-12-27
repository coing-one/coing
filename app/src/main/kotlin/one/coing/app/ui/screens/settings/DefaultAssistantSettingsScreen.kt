package one.coing.app.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import one.coing.app.R
import one.coing.app.agent.voice.AssistantRoleHelper
import one.coing.app.config.PowerAssistantTarget
import one.coing.app.config.Prefs
import one.coing.app.ui.components.ScaffoldPage
import one.coing.app.ui.components.currentGlassOverlayBackdrop
import one.coing.app.ui.state.EnhancementSettingsHistory
import one.coing.app.ui.wechat.WeChatPageHorizontalMarginDp
import one.coing.app.ui.wechat.rememberWeChatUiPalette
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference

@Composable
internal fun DefaultAssistantSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val writeFailedMessage = stringResource(R.string.settings_write_failed)
    val openAssistantFailedMessage = stringResource(R.string.settings_open_assistant_failed)
    val palette = rememberWeChatUiPalette()
    val remote = rememberRemotePrefsState(context)
    val history = remember(context.applicationContext) { EnhancementSettingsHistory(context) }
    val targets = PowerAssistantTarget.entries
    val targetItems = targets.map { it.displayName() }
    var powerTarget by remember(remote.prefs) {
        mutableStateOf(remote.prefs?.let(Prefs::powerAssistantTarget) ?: history.powerTarget())
    }
    val onPowerTargetSelect: (Int) -> Unit = { index ->
        val target = targets.getOrNull(index)
        val targetPrefs = remote.prefs
        if (target != null && targetPrefs != null) {
            if (putStringSyncMe(targetPrefs, Prefs.Keys.POWER_KEY_ASSISTANT_TARGET, target.persistedValue)) {
                powerTarget = target
                history.recordCommittedTarget(target)
            } else {
                Toast.makeText(
                    context.applicationContext,
                    writeFailedMessage,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val openAssistantSettings: () -> Unit = {
        if (!AssistantRoleHelper.openSystemSettings(context)) {
            Toast.makeText(
                context.applicationContext,
                openAssistantFailedMessage,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    ScaffoldPage(
        title = stringResource(R.string.wechat_me_default_assistant_wake),
        onBack = onBack,
    ) {
        item(key = "assistant") {
            MeSettingsCard(palette, Modifier.padding(horizontal = WeChatPageHorizontalMarginDp.dp)) {
                MeSettingsRow(
                    title = stringResource(R.string.ui_eta_system_assistant_003e9b),
                    onClick = openAssistantSettings,
                    palette = palette,
                )
                if (remote.prefs != null || remote.hasConnectedFramework) {
                    MeDivider(palette)
                    GlassDropdownPreference(
                        title = stringResource(R.string.ui_long_press_the_power_button_1958d0),
                        items = targetItems,
                        selectedIndex = targets.indexOf(powerTarget),
                        backdrop = currentGlassOverlayBackdrop(),
                        onSelectedIndexChange = onPowerTargetSelect,
                        enabled = remote.prefs != null,
                    )
                    MeDivider(palette)
                    MeSwitchPref(
                        context = context,
                        prefs = remote.prefs,
                        title = stringResource(R.string.ui_automatically_set_default_assistant_f86963),
                        summary = stringResource(R.string.settings_auto_default_assistant_summary),
                        key = Prefs.Keys.ASSISTANT_AUTO_CONFIG,
                    )
                }
            }
        }
        if (remote.prefs != null || remote.hasConnectedFramework) {
            item(key = "circle_to_search") {
                MeSettingsCard(palette, Modifier.padding(horizontal = WeChatPageHorizontalMarginDp.dp)) {
                    MeSwitchPref(
                        context = context,
                        prefs = remote.prefs,
                        title = stringResource(R.string.ui_long_press_on_the_gesture_bar_triggers_a_circle_to_s_b80117),
                        key = Prefs.Keys.GESTURE_BAR_CIRCLE_TO_SEARCH,
                    )
                    MeDivider(palette)
                    MeSwitchPref(
                        context = context,
                        prefs = remote.prefs,
                        title = stringResource(R.string.ui_long_press_with_two_fingers_to_trigger_a_circle_sear_ab597a),
                        key = Prefs.Keys.DOUBLE_FINGER_CIRCLE_TO_SEARCH,
                    )
                }
            }
        }
    }
}

@Composable
private fun PowerAssistantTarget.displayName(): String = when (this) {
    PowerAssistantTarget.OEM -> stringResource(R.string.power_assistant_system_default)
    PowerAssistantTarget.GEMINI -> "Gemini"
    PowerAssistantTarget.ETA -> "coing"
}
