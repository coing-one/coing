package one.coing.app.ui.screens.settings

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import one.coing.app.R
import one.coing.app.agent.roleplay.UserPersona
import one.coing.app.data.provider.BuiltinProviders
import one.coing.app.data.model.AppearanceThemeMode
import one.coing.app.data.repository.AppearanceSettingsRepository
import one.coing.app.data.repository.CharacterRepository
import one.coing.app.data.repository.PersonaAvatarStore
import one.coing.app.data.repository.ProviderRepository
import one.coing.app.data.repository.RuntimeConfigRepository
import one.coing.app.ui.app.LocalAppearanceSettings
import one.coing.app.ui.app.LocalHorizontalCutoutSides
import one.coing.app.ui.components.CharacterAvatar
import one.coing.app.ui.navigation.AppRoute
import one.coing.app.ui.wechat.WeChatCardShape
import one.coing.app.ui.wechat.WeChatChipShape
import one.coing.app.ui.wechat.WeChatPageHorizontalMarginDp
import one.coing.app.ui.wechat.WeChatSettingsGroupSpacingDp
import one.coing.app.ui.wechat.weChatDockContentInset
import one.coing.app.ui.wechat.rememberWeChatUiPalette
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton

@Composable
internal fun MeScreen(
    context: Context,
    onNavigate: (AppRoute) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val palette = rememberWeChatUiPalette()
    val scope = rememberCoroutineScope()
    var persona by remember { mutableStateOf(UserPersona()) }
    var personaLoaded by remember { mutableStateOf(false) }
    var showEditName by remember { mutableStateOf(false) }
    var nameDraft by remember { mutableStateOf("") }
    val avatarVersion by PersonaAvatarStore.version.collectAsState()
    val avatarPath = remember(avatarVersion) { PersonaAvatarStore.pathIfExists(context) }
    val dockInset = weChatDockContentInset()

    val initialProviders = remember { ProviderRepository.cachedProviders() }
    val initialProviderId = remember { RuntimeConfigRepository.cachedSelectedProviderId() }
    val initialModelId = remember { RuntimeConfigRepository.cachedSelectedModelId() }
    val providers by ProviderRepository.providersFlow().collectAsStateWithLifecycle(initialValue = initialProviders)
    val selectedProviderId by RuntimeConfigRepository.selectedProviderIdFlow()
        .collectAsStateWithLifecycle(initialValue = initialProviderId)
    val selectedModelId by RuntimeConfigRepository.selectedModelIdFlow()
        .collectAsStateWithLifecycle(initialValue = initialModelId)
    val selectedProvider = remember(providers, selectedProviderId) {
        providers.firstOrNull { it.id == selectedProviderId }
    }
    val selectedModel = remember(selectedProvider, selectedModelId) {
        selectedProvider?.models?.firstOrNull { it.id == selectedModelId }
    }
    val providerSummary = selectedProvider?.let { provider ->
        val providerDisplayName = BuiltinProviders.defaultNameRes(provider.id, provider.name)
            ?.let { stringResource(it) } ?: provider.name
        "$providerDisplayName / ${selectedModel?.displayName ?: stringResource(R.string.settings_model_not_selected)}"
    } ?: stringResource(R.string.settings_not_configured)

    LaunchedEffect(Unit) {
        try {
            CharacterRepository.initialize(context)
            persona = withContext(Dispatchers.IO) { CharacterRepository.persona() }
            personaLoaded = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Toast.makeText(
                context.applicationContext,
                context.getString(R.string.character_error_load_persona),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(palette.page)) {
        val layoutDirection = LocalLayoutDirection.current
        val cutout = WindowInsets.displayCutout
            .union(WindowInsets.navigationBars)
            .only(LocalHorizontalCutoutSides.current)
            .asPaddingValues()
        val startPadding = cutout.calculateStartPadding(layoutDirection)
        val endPadding = cutout.calculateEndPadding(layoutDirection)
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(
                start = startPadding + WeChatPageHorizontalMarginDp.dp,
                end = endPadding + WeChatPageHorizontalMarginDp.dp,
                top = 10.dp,
                bottom = dockInset + 18.dp,
            ),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
                WeChatSettingsGroupSpacingDp.dp,
            ),
        ) {
            val backAction = onBack
            if (backAction != null) {
                item(key = "header") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(palette.controlBackground)
                                .border(1.dp, palette.controlBorder, CircleShape)
                                .clickable { backAction() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = palette.textPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
            item(key = "profile") {
                MeSettingsCard(palette) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CharacterAvatar(
                        name = persona.name.ifBlank { stringResource(R.string.character_default_user_name) },
                        avatarPath = avatarPath,
                        size = 58.dp,
                        shape = RoundedCornerShape(16.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = persona.name.ifBlank { stringResource(R.string.character_default_user_name) },
                                color = palette.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = stringResource(R.string.wechat_me_edit_name),
                                tint = palette.textFaint,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable {
                                        nameDraft = persona.name
                                        showEditName = true
                                    },
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = providerSummary,
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { onNavigate(AppRoute.ModelProviders) },
                        )
                    }
                }
                }
            }
            item(key = "settings_card") {
                // 外观与全部设置行同一张卡：三档在卡内顶部，其下「更多外观设置」进外观子页
                // （子页已无主题模式选择，不再重复），再接高频行与分组行，分割线一体贯通。
                val appearance = LocalAppearanceSettings.current
                  MeSettingsCard(palette) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.appearance_title),
                            color = palette.textPrimary,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(WeChatCardShape)
                                .background(palette.groupBar)
                                .padding(3.dp),
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(3.dp),
                        ) {
                            val modes = listOf(
                                AppearanceThemeMode.SYSTEM to R.string.appearance_theme_system,
                                AppearanceThemeMode.LIGHT to R.string.appearance_theme_light,
                                AppearanceThemeMode.DARK to R.string.appearance_theme_dark,
                            )
                            modes.forEach { (mode, labelRes) ->
                                val selected = appearance.themeMode == mode
                                val segmentColor by animateColorAsState(
                                    targetValue = if (selected) {
                                        palette.chipSelected
                                    } else {
                                        Color.Transparent
                                    },
                                    animationSpec = tween(durationMillis = 180),
                                    label = "appearanceSegment",
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(WeChatChipShape)
                                        .background(segmentColor)
                                        .border(
                                            1.dp,
                                            if (selected) palette.cardBorder
                                            else Color.Transparent,
                                            WeChatChipShape,
                                        )
                                        .clickable {
                                            scope.launch {
                                                AppearanceSettingsRepository.update { current ->
                                                    current.copy(themeMode = mode)
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(labelRes),
                                        color = if (selected) palette.textPrimary else palette.chipText,
                                        fontSize = 14.sp,
                                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    MeDivider(palette)
                    MeSettingsRow(
                        title = stringResource(R.string.wechat_me_more_appearance),
                        summary = stringResource(R.string.appearance_summary),
                        onClick = { onNavigate(AppRoute.AppearanceSettings) },
                        palette = palette,
                    )
                    MeDivider(palette)
                    MeSettingsRow(
                        title = stringResource(R.string.ui_model_provider_e8c7f5),
                        summary = providerSummary,
                        onClick = { onNavigate(AppRoute.ModelProviders) },
                        palette = palette,
                    )
                    MeDivider(palette)
                    MeSettingsRow(
                        title = stringResource(R.string.ui_memory_b55ff5),
                        onClick = { onNavigate(AppRoute.Memory) },
                        palette = palette,
                    )
                    MeDivider(palette)
                    MeSettingsRow(
                        title = stringResource(R.string.route_skills),
                        summary = stringResource(R.string.settings_skills_summary),
                        onClick = { onNavigate(AppRoute.Skills) },
                        palette = palette,
                    )
                    MeDivider(palette)
                    MeSettingsRow(
                        title = stringResource(R.string.route_scheduled_tasks),
                        onClick = { onNavigate(AppRoute.ScheduledTasks) },
                        palette = palette,
                    )
                    SettingsGroupId.entries.forEach { group ->
                        MeDivider(palette)
                        MeSettingsRow(
                            title = stringResource(group.titleRes),
                            onClick = { onNavigate(AppRoute.SettingsGroup(group.wireValue)) },
                            palette = palette,
                        )
                    }
                }
            }
        }
    }

    if (showEditName) {
        Dialog(onDismissRequest = { showEditName = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(WeChatCardShape)
                    .background(palette.card)
                    .padding(18.dp),
            ) {
                Text(
                    text = stringResource(R.string.wechat_me_edit_name),
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.controlBackground)
                        .border(1.dp, palette.controlBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        text = stringResource(R.string.action_cancel),
                        onClick = { showEditName = false },
                    )
                    TextButton(
                        text = stringResource(R.string.action_save),
                        enabled = nameDraft.isNotBlank(),
                        onClick = {
                            val clean = nameDraft.trim()
                            showEditName = false
                            if (clean.isNotBlank()) {
                                scope.launch {
                                    val saved = withContext(Dispatchers.IO) {
                                        runCatching {
                                            CharacterRepository.initialize(context)
                                            // 人物卡尚未加载完成时，以持久化的人设为底，避免默认 UserPersona 覆盖简介。
                                            val base = if (personaLoaded) {
                                                persona
                                            } else {
                                                CharacterRepository.persona()
                                            }
                                            CharacterRepository.savePersona(base.copy(name = clean))
                                            CharacterRepository.persona()
                                        }.getOrNull()
                                    }
                                    if (saved != null) {
                                        persona = saved
                                        personaLoaded = true
                                    } else {
                                        Toast.makeText(
                                            context.applicationContext,
                                            context.getString(R.string.character_error_save_persona),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}
