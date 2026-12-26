package one.coing.app.ui.app

import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import one.coing.app.data.model.AppearanceSettings
import one.coing.app.ui.components.TopLayerState
import top.yukonga.miuix.kmp.blur.Backdrop

internal val LocalAppearanceSettings = compositionLocalOf { AppearanceSettings() }
internal val LocalResolvedDarkMode = compositionLocalOf { false }
internal val LocalPlatformDensity = compositionLocalOf<Density?> { null }
internal val LocalHorizontalCutoutSides = compositionLocalOf { WindowInsetsSides.Horizontal }
internal val LocalShowTopBarBackButton = compositionLocalOf { true }
// 与 LocalShowTopBarBackButton 分离：被覆盖的下层页面在转场/栈保留期间仍可保留返回键视觉，
// 但非顶层 entry 不得向无障碍语义树暴露可读、可激活的返回按钮。
internal val LocalEnableTopBarBackButtonSemantics = compositionLocalOf { true }
internal val LocalGlassSceneBackdrop = staticCompositionLocalOf<Backdrop?> { null }
internal val LocalGlassPageBackdrop = staticCompositionLocalOf<Backdrop?> { null }
internal val LocalTopLayer = staticCompositionLocalOf<TopLayerState?> { null }
/** 底部悬浮 dock 占位高度：二级列表页用它留出底部滚动余量，不遮挡最后一项。 */
internal val LocalTabDockInset = compositionLocalOf { 0.dp }
