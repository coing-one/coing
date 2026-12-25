package one.coing.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import one.coing.app.R
import one.coing.app.ui.app.LocalEnableTopBarBackButtonSemantics
import one.coing.app.ui.app.LocalShowTopBarBackButton
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 二级页面统一 OS4 玻璃返回按钮，保持图标、语义、RTL 方向与点击区域一致；双栏详情根页可按需隐藏。
 */
@Composable
fun TopBarBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
) {
    if (!LocalShowTopBarBackButton.current) return
    if (!LocalEnableTopBarBackButtonSemantics.current) {
        // 视觉保留（下层页面仍参与转场绘制，避免顶栏跳变），但清除整棵子树的语义，
        // 使被覆盖的下层返回键不可被无障碍服务读取或激活。
        Box(modifier = modifier.clearAndSetSemantics {}) {
            TopBarBackButtonContent(onClick = onClick, backdrop = backdrop)
        }
        return
    }
    TopBarBackButtonContent(onClick = onClick, modifier = modifier, backdrop = backdrop)
}

@Composable
private fun TopBarBackButtonContent(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
) {
    GlassIconButton(
        onClick = onClick,
        backdrop = backdrop,
        modifier = modifier,
    ) {
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward),
            contentDescription = stringResource(R.string.action_back),
            modifier = Modifier.size(28.dp),
            tint = MiuixTheme.colorScheme.onSurface,
        )
    }
}

/**
 * 玻璃顶栏内的动作按钮：统一 28.dp Symbol 图标尺寸，并在禁用态阻断点击与补齐无障碍语义。
 */
@Composable
internal fun TopBarActionButton(
    icon: VariableSymbol,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    backdrop: Backdrop? = null,
    tint: Color = MiuixTheme.colorScheme.onSurface,
) {
    val resolvedTint = if (enabled) tint else MiuixTheme.colorScheme.disabledOnSecondaryVariant
    GlassIconButton(
        onClick = { if (enabled) onClick() },
        backdrop = backdrop,
        modifier = modifier.then(if (!enabled) Modifier.semantics { disabled() } else Modifier),
    ) {
        Icon(
            painter = rememberSymbolPainter(icon),
            contentDescription = contentDescription,
            modifier = Modifier.size(28.dp),
            tint = resolvedTint,
        )
    }
}
