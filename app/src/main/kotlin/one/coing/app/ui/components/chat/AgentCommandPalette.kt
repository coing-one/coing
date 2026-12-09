package one.coing.app.ui.components.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import one.coing.app.R
import one.coing.app.ui.model.AgentCommand
import one.coing.app.ui.model.AgentModelProviderGroupUi
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 斜杠命令面板：贴在输入栏上方展开（与排队条带同一层级），列出内置命令与
 * 全部已装技能（未启用带徽章、本轮临时生效）；选 `/model` 后原地切换为
 * 模型列表，点选即切换当前会话模型。
 */
@Composable
internal fun AgentCommandPalette(
    commands: List<AgentCommand>,
    modelGroups: List<AgentModelProviderGroupUi>,
    showModels: Boolean,
    onCommandSelected: (AgentCommand) -> Unit,
    onModelSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .squircleSurface(
                color = MiuixTheme.colorScheme.surfaceContainerHigh,
                cornerRadius = 18.dp,
            )
            .padding(vertical = 6.dp),
    ) {
        Text(
            text = stringResource(
                if (showModels) R.string.command_palette_models_title else R.string.command_palette_title,
            ),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
        )
        Column(
            modifier = Modifier
                .heightIn(max = 264.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            if (showModels) {
                modelGroups.forEach { group ->
                    group.models.forEach { model ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onModelSelected(model.id) }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = model.displayName,
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = group.providerName,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (modelGroups.all { it.models.isEmpty() }) {
                    PaletteEmptyRow()
                }
            } else {
                commands.forEach { command ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onCommandSelected(command) }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "/${command.name}",
                            style = MiuixTheme.textStyles.body1,
                            color = MiuixTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                        Text(
                            text = command.summary,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (command.kind == AgentCommand.Kind.Skill && !command.skillEnabled) {
                            Text(
                                text = stringResource(R.string.command_skill_not_enabled),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (commands.isEmpty()) {
                    PaletteEmptyRow()
                }
            }
        }
    }
}

@Composable
private fun PaletteEmptyRow() {
    Text(
        text = stringResource(R.string.command_palette_empty),
        style = MiuixTheme.textStyles.body2,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
    )
}
