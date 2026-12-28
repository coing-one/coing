package one.coing.app.ui.screens.settings

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import one.coing.app.EtaApp
import one.coing.app.R
import one.coing.app.agent.accessibility.AgentAccessibilityService
import one.coing.app.config.Prefs
import one.coing.app.ui.state.EnhancementSettingsHistory
import one.coing.app.ui.wechat.WeChatSettingsCardShape
import one.coing.app.ui.wechat.WeChatSettingsRowHorizontalPaddingDp
import one.coing.app.ui.wechat.WeChatSettingsRowMinHeightDp
import one.coing.app.ui.wechat.WeChatUiPalette
import one.coing.app.ui.wechat.rememberWeChatUiPalette
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.SwitchPreference

@Composable
internal fun MeSettingsCard(
    palette: WeChatUiPalette,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(WeChatSettingsCardShape)
            .background(palette.card)
            .border(1.dp, palette.cardBorder, WeChatSettingsCardShape),
    ) {
        content()
    }
}

@Composable
internal fun MeSettingsRow(
    title: String,
    summary: String? = null,
    onClick: (() -> Unit)? = null,
    trailingText: String? = null,
    palette: WeChatUiPalette = rememberWeChatUiPalette(),
) {
    val action = onClick
    val clickModifier = action?.let { click -> Modifier.clickable { click() } } ?: Modifier
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = WeChatSettingsRowMinHeightDp.dp)
            .then(clickModifier)
            .padding(
                horizontal = WeChatSettingsRowHorizontalPaddingDp.dp,
                vertical = 12.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!summary.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = summary,
                    color = palette.textSecondary,
                    fontSize = 12.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingText != null) {
            Spacer(Modifier.width(8.dp))
            Text(text = trailingText, color = palette.textSecondary, fontSize = 13.sp, maxLines = 1)
        }
        if (action != null) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = palette.textFaint,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
internal fun MeDivider(palette: WeChatUiPalette) {
    // 分割线左内缩与行文字起点对齐，右端到卡边（zashboard 式）。
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = WeChatSettingsRowHorizontalPaddingDp.dp)
            .height(1.dp)
            .background(palette.divider),
    )
}

@Composable
internal fun MeSwitchPref(
    context: Context,
    prefs: SharedPreferences?,
    title: String,
    summary: String? = null,
    key: String,
    history: EnhancementSettingsHistory = remember(context.applicationContext) {
        EnhancementSettingsHistory(context)
    },
) {
    val enabled = prefs != null
    val default = Prefs.Keys.BOOLEAN_DEFAULTS[key] ?: true
    var checked by remember(prefs, key) {
        mutableStateOf(prefs?.getBoolean(key, default) ?: history.checked(key, default))
    }
    DisposableEffect(prefs, key) {
        val targetPrefs = prefs ?: return@DisposableEffect onDispose {}
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { changedPrefs, changedKey ->
            if (changedKey == key) {
                checked = changedPrefs.getBoolean(key, default)
            }
        }
        targetPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { targetPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val onToggle: (Boolean) -> Unit = { value ->
        val targetPrefs = prefs
        if (targetPrefs != null) {
            if (putBooleanSyncMe(targetPrefs, key, value)) {
                checked = value
                history.recordCommittedBoolean(key, value)
                if (key in Prefs.Keys.LOCAL_AGENT_KEYS) {
                    Prefs.reconcileAgentPreferences(EtaApp.serviceInstance)
                }
            } else {
                Toast.makeText(
                    context.applicationContext,
                    context.getString(R.string.settings_write_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    SwitchPreference(
        title = title,
        summary = summary,
        checked = checked,
        onCheckedChange = onToggle,
        enabled = enabled,
    )
}

internal fun putBooleanSyncMe(
    prefs: SharedPreferences,
    key: String,
    value: Boolean,
): Boolean = runCatching { prefs.edit().putBoolean(key, value).commit() }.getOrDefault(false)

internal fun putStringSyncMe(
    prefs: SharedPreferences,
    key: String,
    value: String,
): Boolean = runCatching { prefs.edit().putString(key, value).commit() }.getOrDefault(false)

internal data class RemotePrefsState(
    val prefs: SharedPreferences?,
    val hasConnectedFramework: Boolean,
)

@Composable
internal fun rememberRemotePrefsState(context: Context): RemotePrefsState {
    val history = remember(context.applicationContext) { EnhancementSettingsHistory(context) }
    var prefs by remember {
        mutableStateOf(Prefs.cachedRemotePreferencesForUi(EtaApp.serviceInstance))
    }
    var connected by remember { mutableStateOf(history.hasConnected) }
    DisposableEffect(Unit) {
        var lastService = EtaApp.serviceInstance
        val initialCached = Prefs.cachedRemotePreferencesForUi(lastService)
        if (initialCached != null) {
            prefs = initialCached
            connected = true
        }
        val listener = object : EtaApp.ServiceStateListener {
            override fun onServiceStateChanged(service: io.github.libxposed.service.XposedService?) {
                if (service === lastService && prefs != null) return
                lastService = service
                val resolved = runCatching { Prefs.remotePreferencesForUi(service) }.getOrNull()
                prefs = resolved
                if (resolved != null) {
                    history.captureConnected(resolved)
                    connected = true
                }
            }
        }
        EtaApp.addServiceStateListener(listener, notifyImmediately = initialCached == null)
        onDispose { EtaApp.removeServiceStateListener(listener) }
    }
    return RemotePrefsState(prefs, connected)
}

internal fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val expected = ComponentName(context, AgentAccessibilityService::class.java).flattenToString()
    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ).orEmpty()
    return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
}
