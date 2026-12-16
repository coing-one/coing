package one.coing.app.ui.app

import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Density
import one.coing.app.data.model.AppearanceSettings
import one.coing.app.ui.components.TopLayerState
import top.yukonga.miuix.kmp.blur.Backdrop

internal val LocalAppearanceSettings = compositionLocalOf { AppearanceSettings() }
internal val LocalResolvedDarkMode = compositionLocalOf { false }
internal val LocalPlatformDensity = compositionLocalOf<Density?> { null }
internal val LocalHorizontalCutoutSides = compositionLocalOf { WindowInsetsSides.Horizontal }
internal val LocalShowTopBarBackButton = compositionLocalOf { true }
internal val LocalGlassSceneBackdrop = staticCompositionLocalOf<Backdrop?> { null }
internal val LocalGlassPageBackdrop = staticCompositionLocalOf<Backdrop?> { null }
internal val LocalTopLayer = staticCompositionLocalOf<TopLayerState?> { null }
