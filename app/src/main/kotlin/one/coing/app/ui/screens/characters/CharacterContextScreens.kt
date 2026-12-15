package one.coing.app.ui.screens.characters

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import one.coing.app.R
import one.coing.app.data.repository.PersonaAvatarStore
import one.coing.app.ui.components.CharacterAvatar
import one.coing.app.ui.state.CharacterLibraryStore
import one.coing.app.ui.components.ScaffoldPage
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CharacterPersonaScreen(store: CharacterLibraryStore, onBack: () -> Unit) {
    val personaTitle = stringResource(R.string.character_persona_title)
    val personaHint = stringResource(R.string.character_persona_description_hint)
    val nameLabel = stringResource(R.string.character_persona_name_label)
    val identityLabel = stringResource(R.string.character_persona_identity_label)
    val saveLabel = stringResource(R.string.character_persona_save)
    val context = LocalContext.current
    val avatarScope = rememberCoroutineScope()
    val avatarVersion by PersonaAvatarStore.version.collectAsState()
    val avatarPath = remember(avatarVersion) { PersonaAvatarStore.pathIfExists(context) }
    // 选图后先进 1:1 裁剪页，确认后才保存裁剪图；取消不改动原头像。
    var avatarCropUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) avatarCropUri = uri
    }
    avatarCropUri?.let { cropUri ->
        one.coing.app.ui.components.AvatarCropDialog(
            uri = cropUri,
            onCancel = { avatarCropUri = null },
            onConfirm = { bytes ->
                avatarCropUri = null
                avatarScope.launch {
                    withContext(Dispatchers.IO) { PersonaAvatarStore.saveBytes(context, bytes) }
                }
            },
        )
    }
    ScaffoldPage(title = personaTitle, onBack = onBack, modifier = Modifier.imePadding()) {
        item(key = "avatar") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CharacterAvatar(
                    name = store.personaDraft.name,
                    avatarPath = avatarPath,
                    size = 56.dp,
                    shape = RoundedCornerShape(8.dp),
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(
                        text = stringResource(R.string.character_persona_avatar_label),
                        style = MiuixTheme.textStyles.body1,
                    )
                    Text(
                        text = stringResource(R.string.character_persona_avatar_hint),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            text = stringResource(R.string.character_persona_avatar_choose),
                            onClick = { avatarPicker.launch("image/*") },
                            enabled = !store.busy,
                        )
                        if (avatarPath != null) {
                            TextButton(
                                text = stringResource(R.string.character_persona_avatar_clear),
                                onClick = {
                                    avatarScope.launch {
                                        withContext(Dispatchers.IO) { PersonaAvatarStore.clear(context) }
                                    }
                                },
                                enabled = !store.busy,
                            )
                        }
                    }
                }
            }
        }
        item(key = "name") { CharacterTextField(nameLabel, store.personaDraft.name, { store.updatePersona(name = it) }, !store.busy, singleLine = true) }
        item(key = "persona") { CharacterTextField(identityLabel, store.personaDraft.description, { store.updatePersona(description = it) }, !store.busy, minLines = 6) }
        item(key = "hint") { CharacterPageMessage(personaHint) }
        item(key = "save") {
            TextButton(
                text = saveLabel,
                onClick = { store.savePersona(onBack) },
                enabled = !store.busy,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp),
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        }
    }
}

@Composable
internal fun CharacterMemoryScreen(id: String, store: CharacterLibraryStore, onBack: () -> Unit) {
    val memoryTitle = stringResource(R.string.character_memory_title)
    val memoryHint = stringResource(R.string.character_memory_description_hint)
    val contentLabel = stringResource(R.string.character_memory_content_label)
    val reloadLabel = stringResource(R.string.character_memory_reload)
    val saveLabel = stringResource(R.string.character_memory_save)
    ScaffoldPage(title = memoryTitle, onBack = onBack, modifier = Modifier.imePadding()) {
        item { CharacterPageMessage(memoryHint) }
        item(key = "memory") {
            CharacterTextField(contentLabel, store.memoryDraft, store::updateMemory, !store.busy, minLines = 10)
        }
        item(key = "actions") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(
                    text = reloadLabel,
                    onClick = { store.loadMemory(id, force = true) },
                    enabled = !store.busy,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = saveLabel,
                    onClick = { store.saveMemory(id) },
                    enabled = !store.busy,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}
