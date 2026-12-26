package one.coing.app.ui.screens.characters

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import one.coing.app.R
import one.coing.app.agent.roleplay.CharacterProfile
import one.coing.app.agent.roleplay.CharacterVoiceConfig
import one.coing.app.agent.voice.audio.SpeechFailure
import one.coing.app.agent.voice.character.CharacterVoicePlaybackController
import one.coing.app.agent.voice.character.CharacterVoiceProtocol
import one.coing.app.agent.voice.character.FishVoiceItem
import one.coing.app.agent.voice.character.VoiceSampleError
import one.coing.app.agent.voice.character.VoiceSampleStore
import one.coing.app.data.model.SpeechProtocol
import one.coing.app.data.model.VoiceSource
import one.coing.app.data.repository.SpeechProviderRepository
import one.coing.app.ui.components.SettingsTextField
import one.coing.app.ui.components.StatusError
import one.coing.app.ui.components.StatusSuccess
import one.coing.app.ui.components.currentGlassOverlayBackdrop
import one.coing.app.ui.navigation.AppRoute
import one.coing.app.ui.state.CharacterLibraryStore
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CharacterVoiceCard(
    profile: CharacterProfile,
    store: CharacterLibraryStore,
    onNavigate: (AppRoute) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val providers by SpeechProviderRepository.providersFlow()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val keyedProviders = remember(providers) { providers.filter { it.hasApiKey && it.isEnabled } }
    var draft by remember(profile.id, profile.updatedAt) { mutableStateOf(profile.card.characterVoice) }
    var persistedSamplePath by remember(profile.id) {
        mutableStateOf(profile.card.characterVoice.samplePath)
    }
    var authChecked by rememberSaveable(profile.id) {
        mutableStateOf(profile.card.characterVoice.samplePath.isNotBlank())
    }
    var authorizedSamplePath by rememberSaveable(profile.id) {
        mutableStateOf(profile.card.characterVoice.samplePath)
    }
    var sampleDurationMs by rememberSaveable(profile.id) { mutableStateOf(0L) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var fishVoices by remember(profile.id) { mutableStateOf<List<FishVoiceItem>>(emptyList()) }
    var fishHasMore by remember(profile.id) { mutableStateOf(false) }
    var fishLoading by remember(profile.id) { mutableStateOf(false) }
    var fishListFetched by remember(profile.id) { mutableStateOf(false) }
    val bindSavedText = stringResource(R.string.character_voice_bind_saved)
    val previewPlayingText = stringResource(R.string.character_voice_preview_playing)
    val previewFailedText = stringResource(R.string.character_voice_preview_failed)
    val previewAuthHint = stringResource(R.string.character_voice_preview_auth_required)

    val selectedProvider = keyedProviders.firstOrNull { it.id == draft.providerId }
        ?: if (draft.providerId.isBlank()) {
            keyedProviders.firstOrNull { it.protocol.wireValue == draft.providerType }
        } else {
            null
        }
    val providerResolved = selectedProvider != null && selectedProvider.id == draft.providerId
    val disabledProvider = providers.firstOrNull {
        it.id == draft.providerId && !it.isEnabled
    }
    val sourceOptions = remember(selectedProvider) {
        buildList {
            if (selectedProvider != null && CharacterVoiceProtocol.supportsUploadClone(selectedProvider.protocol)) {
                add(VoiceSource.UPLOAD_CLONE)
            }
            add(VoiceSource.EXISTING_VOICE_ID)
            if (selectedProvider != null && CharacterVoiceProtocol.supportsSamplePerRequest(selectedProvider.protocol)) {
                add(VoiceSource.SAMPLE_PER_REQUEST)
            }
        }
    }
    val currentSource = VoiceSource.fromWireValue(draft.voiceSource)
        .takeIf { it in sourceOptions } ?: sourceOptions.first()

    fun persistedConfig(config: CharacterVoiceConfig): CharacterVoiceConfig {
        val authorized = config.samplePath.isBlank() ||
            (authChecked && authorizedSamplePath == config.samplePath)
        return if (authorized) {
            config
        } else {
            config.copy(
                samplePath = "",
                status = if (config.voiceId.isNotBlank()) "ready" else "unconfigured",
            )
        }
    }

    fun resetAuthorization() {
        authChecked = false
        authorizedSamplePath = ""
    }

    fun deleteSample(path: String) {
        if (path.isBlank()) return
        scope.launch(Dispatchers.IO) { VoiceSampleStore.delete(context, path) }
    }

    fun persist(config: CharacterVoiceConfig, onSaved: (CharacterVoiceConfig) -> Unit = {}) {
        val previousPersisted = persistedSamplePath
        val previousDraft = draft.samplePath
        val persisted = persistedConfig(config)
        val strippedUnsaved = config.samplePath.takeIf {
            it.isNotBlank() && persisted.samplePath.isBlank() && it != previousPersisted
        }
        if (strippedUnsaved != null) deleteSample(strippedUnsaved)
        draft = persisted
        store.setCharacterVoice(profile.id, persisted) { saved ->
            // 已落库的旧样本由仓库在保存成功后删除；这里只清理从未落库的草稿样本，避免孤儿文件。
            if (previousDraft.isNotBlank() && previousDraft != previousPersisted && previousDraft != saved.samplePath) {
                deleteSample(previousDraft)
            }
            persistedSamplePath = saved.samplePath
            onSaved(saved)
        }
    }

    val samplePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val oldPath = draft.samplePath
            val imported = withContext(Dispatchers.IO) {
                VoiceSampleStore.import(context, profile.id, uri)
            }
            if (imported.error != null) {
                message = resources.getString(voiceSampleErrorRes(imported.error))
                messageIsError = true
            } else {
                // 数据库仍指向旧样本：旧样本等到新绑定落库成功后再删；仅立即清理从未落库的草稿样本。
                if (oldPath.isNotBlank() && oldPath != imported.path && oldPath != persistedSamplePath) {
                    withContext(Dispatchers.IO) { VoiceSampleStore.delete(context, oldPath) }
                }
                sampleDurationMs = imported.durationMs
                resetAuthorization()
                draft = draft.copy(
                    samplePath = imported.path,
                    voiceId = if (currentSource == VoiceSource.UPLOAD_CLONE) "" else draft.voiceId,
                    status = if (currentSource == VoiceSource.SAMPLE_PER_REQUEST) "ready" else "unconfigured",
                    error = "",
                )
                message = null
                messageIsError = false
            }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.character_voice_title),
                style = MiuixTheme.textStyles.headline1,
                color = MiuixTheme.colorScheme.onSurface,
            )
            SwitchPreference(
                title = stringResource(R.string.character_voice_enabled),
                summary = stringResource(R.string.character_voice_enabled_summary),
                checked = draft.enabled,
                enabled = !busy,
                onCheckedChange = { enabled ->
                    persist(draft.copy(enabled = enabled))
                    message = null
                },
            )
            if (keyedProviders.isEmpty()) {
                Text(
                    text = stringResource(R.string.character_voice_provider_none),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                TextButton(
                    text = stringResource(R.string.character_voice_go_providers),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { onNavigate(AppRoute.ModelProviders) },
                )
            }
            if (keyedProviders.isNotEmpty()) {
            val providerLabels = keyedProviders.map { provider -> provider.name }
            val providerIndex = keyedProviders.indexOfFirst { it.id == selectedProvider?.id }.coerceAtLeast(0)
            GlassDropdownPreference(
                title = stringResource(R.string.character_voice_provider),
                items = providerLabels,
                selectedIndex = providerIndex,
                backdrop = currentGlassOverlayBackdrop(),
                enabled = !busy,
                onSelectedIndexChange = { index ->
                    keyedProviders.getOrNull(index)?.let { provider ->
                        val oldSample = draft.samplePath
                        val next = draft.copy(
                            providerId = provider.id,
                            providerType = provider.protocol.wireValue,
                            voiceSource = when {
                                provider.protocol == SpeechProtocol.MIMO &&
                                    CharacterVoiceProtocol.supportsSamplePerRequest(provider.protocol) ->
                                    VoiceSource.SAMPLE_PER_REQUEST.wireValue
                                else -> VoiceSource.EXISTING_VOICE_ID.wireValue
                            },
                            voiceId = "",
                            samplePath = "",
                            status = "unconfigured",
                            error = "",
                        )
                        resetAuthorization()
                        fishVoices = emptyList()
                        fishHasMore = false
                        fishListFetched = false
                        if (oldSample.isNotBlank() && oldSample != persistedSamplePath) deleteSample(oldSample)
                        persist(next)
                        message = null
                    }
                },
            )
            if (!providerResolved && draft.providerType.isNotBlank()) {
                Text(
                    text = stringResource(R.string.character_voice_need_reconfigure),
                    style = MiuixTheme.textStyles.footnote2,
                    color = StatusError,
                )
            }
            val sourceLabels = listOfNotNull(
                stringResource(R.string.character_voice_source_upload)
                    .takeIf { VoiceSource.UPLOAD_CLONE in sourceOptions },
                stringResource(R.string.character_voice_source_existing)
                    .takeIf { VoiceSource.EXISTING_VOICE_ID in sourceOptions },
                stringResource(R.string.character_voice_source_sample)
                    .takeIf { VoiceSource.SAMPLE_PER_REQUEST in sourceOptions },
            )
            GlassDropdownPreference(
                title = stringResource(R.string.character_voice_source),
                items = sourceLabels,
                selectedIndex = sourceOptions.indexOf(currentSource).coerceAtLeast(0),
                backdrop = currentGlassOverlayBackdrop(),
                enabled = !busy,
                onSelectedIndexChange = { index ->
                    sourceOptions.getOrNull(index)?.let { source ->
                        val oldSample = draft.samplePath
                        if (source == VoiceSource.EXISTING_VOICE_ID) {
                            if (oldSample.isNotBlank() && oldSample != persistedSamplePath) deleteSample(oldSample)
                            resetAuthorization()
                        }
                        draft = draft.copy(
                            voiceSource = source.wireValue,
                            voiceId = if (source == VoiceSource.UPLOAD_CLONE) "" else draft.voiceId,
                            samplePath = if (source == VoiceSource.EXISTING_VOICE_ID) "" else draft.samplePath,
                            status = when (source) {
                                VoiceSource.EXISTING_VOICE_ID -> if (draft.voiceId.isNotBlank()) "ready" else "unconfigured"
                                VoiceSource.SAMPLE_PER_REQUEST -> if (draft.samplePath.isNotBlank()) "ready" else "unconfigured"
                                VoiceSource.UPLOAD_CLONE -> if (draft.voiceId.isNotBlank()) "ready" else "unconfigured"
                            },
                            error = "",
                        )
                        message = null
                    }
                },
            )
            when (currentSource) {
                VoiceSource.UPLOAD_CLONE -> {
                    Text(
                        text = stringResource(
                            if (selectedProvider?.protocol == SpeechProtocol.BAILIAN) {
                                R.string.character_voice_bailian_note
                            } else {
                                R.string.character_voice_fish_note
                            },
                        ),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    VoiceSamplePickerButton(
                        samplePath = draft.samplePath,
                        durationMs = sampleDurationMs,
                        busy = busy,
                        onClick = { samplePicker.launch("audio/*") },
                    )
                    VoiceAuthorizationRow(
                        checked = authChecked,
                        onCheckedChange = {
                            authChecked = it
                            authorizedSamplePath = if (it) draft.samplePath else ""
                        },
                    )
                    SettingsTextField(
                        label = stringResource(R.string.character_voice_transcript),
                        value = draft.transcript,
                        singleLine = false,
                        onChange = { draft = draft.copy(transcript = it) },
                    )
                    if (draft.voiceId.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.character_voice_voice_id_value, draft.voiceId),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    TextButton(
                        text = stringResource(
                            if (draft.status == "cloning") R.string.character_voice_cloning
                            else R.string.character_voice_clone,
                        ),
                        enabled = !busy && authChecked && draft.samplePath.isNotBlank() && selectedProvider != null,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = {
                            val provider = selectedProvider ?: return@TextButton
                            if (busy) return@TextButton
                            val previousPersisted = persistedSamplePath
                            val previousDraft = draft.samplePath
                            busy = true
                            message = null
                            store.cloneCharacterVoice(
                                id = profile.id,
                                provider = provider,
                                apiKey = SpeechProviderRepository.apiKey(provider.id),
                                config = draft.copy(
                                    providerId = provider.id,
                                    providerType = provider.protocol.wireValue,
                                    voiceSource = VoiceSource.UPLOAD_CLONE.wireValue,
                                ),
                            ) { result ->
                                if (previousDraft.isNotBlank() && previousDraft != previousPersisted &&
                                    previousDraft != result.samplePath
                                ) {
                                    deleteSample(previousDraft)
                                }
                                draft = result
                                persistedSamplePath = result.samplePath
                                busy = false
                                message = if (result.status == "failed") result.error else bindSavedText
                                messageIsError = result.status == "failed"
                            }
                        },
                    )
                }
                VoiceSource.EXISTING_VOICE_ID -> {
                    Text(
                        text = stringResource(R.string.character_voice_existing_note),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    SettingsTextField(
                        label = stringResource(R.string.character_voice_voice_id),
                        value = draft.voiceId,
                        onChange = {
                            draft = draft.copy(
                                voiceId = it,
                                status = if (it.isNotBlank()) "ready" else "unconfigured",
                                error = "",
                            )
                            message = null
                        },
                    )
                    if (selectedProvider?.protocol == SpeechProtocol.FISH) {
                        TextButton(
                            text = stringResource(
                                if (fishLoading) R.string.character_voice_fish_fetching
                                else R.string.character_voice_fish_fetch,
                            ),
                            enabled = !busy && !fishLoading,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.textButtonColors(),
                            onClick = {
                                val provider = selectedProvider ?: return@TextButton
                                if (fishLoading) return@TextButton
                                val key = SpeechProviderRepository.apiKey(provider.id)
                                if (key.isBlank()) {
                                    message = resources.getString(
                                        R.string.character_voice_error_api_key_missing,
                                    )
                                    messageIsError = true
                                    return@TextButton
                                }
                                fishLoading = true
                                message = null
                                scope.launch {
                                    try {
                                        val list = CharacterVoiceProtocol.fetchFishVoices(provider, key)
                                        fishVoices = list.items
                                        fishHasMore = list.hasMore
                                        fishListFetched = true
                                        if (list.items.isEmpty()) {
                                            message = resources.getString(
                                                R.string.character_voice_fish_empty,
                                            )
                                            messageIsError = false
                                        }
                                    } catch (error: Exception) {
                                        if (error is CancellationException) throw error
                                        val raw = (error as? SpeechFailure)?.userMessage
                                            ?: error.message
                                            ?: resources.getString(R.string.character_voice_fish_list_failed)
                                        message = CharacterVoiceProtocol.redactKey(raw, key)
                                        messageIsError = true
                                    } finally {
                                        fishLoading = false
                                    }
                                }
                            },
                        )
                        fishVoices.forEach { voice ->
                            val selected = draft.voiceId == voice.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (voice.selectable && !busy) {
                                            Modifier.clickable {
                                                draft = draft.copy(
                                                    voiceId = voice.id,
                                                    status = "ready",
                                                    error = "",
                                                )
                                                message = null
                                            }
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = voice.title,
                                        style = MiuixTheme.textStyles.body1,
                                        color = if (voice.selectable) {
                                            MiuixTheme.colorScheme.onSurface
                                        } else {
                                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                                        },
                                    )
                                    Text(
                                        text = listOf(voice.state)
                                            .plus(voice.languages)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · "),
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                                if (selected) {
                                    Text(
                                        text = stringResource(R.string.character_voice_fish_selected),
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = StatusSuccess,
                                    )
                                }
                            }
                        }
                        if (fishListFetched && fishHasMore) {
                            Text(
                                text = stringResource(R.string.character_voice_fish_has_more),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                    TextButton(
                        text = stringResource(R.string.character_voice_save_bind),
                        enabled = !busy && draft.voiceId.isNotBlank() && selectedProvider != null,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = {
                            val provider = selectedProvider ?: return@TextButton
                            persist(
                                draft.copy(
                                    providerId = provider.id,
                                    providerType = provider.protocol.wireValue,
                                    voiceSource = VoiceSource.EXISTING_VOICE_ID.wireValue,
                                    samplePath = "",
                                    status = "ready",
                                    error = "",
                                ),
                            )
                            message = bindSavedText
                            messageIsError = false
                        },
                    )
                }
                VoiceSource.SAMPLE_PER_REQUEST -> {
                    Text(
                        text = stringResource(R.string.character_voice_sample_per_request_note),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    VoiceSamplePickerButton(
                        samplePath = draft.samplePath,
                        durationMs = sampleDurationMs,
                        busy = busy,
                        onClick = { samplePicker.launch("audio/*") },
                    )
                    VoiceAuthorizationRow(
                        checked = authChecked,
                        onCheckedChange = {
                            authChecked = it
                            authorizedSamplePath = if (it) draft.samplePath else ""
                        },
                    )
                    TextButton(
                        text = stringResource(R.string.character_voice_save_bind),
                        enabled = !busy && authChecked && draft.samplePath.isNotBlank() && selectedProvider != null,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = {
                            val provider = selectedProvider ?: return@TextButton
                            persist(
                                draft.copy(
                                    providerId = provider.id,
                                    providerType = provider.protocol.wireValue,
                                    voiceSource = VoiceSource.SAMPLE_PER_REQUEST.wireValue,
                                    voiceId = "",
                                    status = "ready",
                                    error = "",
                                ),
                            )
                            message = bindSavedText
                            messageIsError = false
                        },
                    )
                }
            }
            }
            CharacterVoiceStatusLine(
                draft = draft,
                providerResolved = providerResolved,
                providerDisabled = disabledProvider != null,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    text = stringResource(R.string.character_voice_preview),
                    enabled = !busy && selectedProvider != null &&
                        (draft.voiceId.isNotBlank() || draft.samplePath.isNotBlank()) &&
                        (
                            currentSource != VoiceSource.SAMPLE_PER_REQUEST ||
                                (authChecked && authorizedSamplePath == draft.samplePath)
                            ),
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColors(),
                    onClick = {
                        val provider = selectedProvider ?: return@TextButton
                        val sendSample = currentSource == VoiceSource.SAMPLE_PER_REQUEST
                        if (sendSample && !(authChecked && authorizedSamplePath == draft.samplePath)) {
                            message = resources.getString(R.string.character_voice_preview_auth_required)
                            messageIsError = true
                            return@TextButton
                        }
                        if (provider.protocol == SpeechProtocol.FISH &&
                            currentSource != VoiceSource.SAMPLE_PER_REQUEST &&
                            draft.voiceId.isBlank()
                        ) {
                            message = resources.getString(R.string.character_voice_error_fish_voice_required)
                            messageIsError = true
                            return@TextButton
                        }
                        if (currentSource != VoiceSource.SAMPLE_PER_REQUEST && draft.voiceId.isBlank()) {
                            message = resources.getString(R.string.character_voice_error_voice_id_missing)
                            messageIsError = true
                            return@TextButton
                        }
                        val key = SpeechProviderRepository.apiKey(provider.id)
                        busy = true
                        message = null
                        scope.launch {
                            try {
                                var sampleBytes: ByteArray? = null
                                if (sendSample) {
                                    val sample = withContext(Dispatchers.IO) {
                                        VoiceSampleStore.read(context, draft.samplePath)
                                    }
                                    sampleBytes = sample.bytes
                                    if (sampleBytes == null) {
                                        message = if (sample.error == VoiceSampleError.TOO_LARGE) {
                                            resources.getString(R.string.character_voice_error_sample_too_large)
                                        } else {
                                            resources.getString(R.string.character_voice_error_sample_missing)
                                        }
                                        messageIsError = true
                                        return@launch
                                    }
                                }
                                val audio = CharacterVoiceProtocol.synthesize(
                                    provider = provider,
                                    apiKey = key,
                                    text = resources.getString(R.string.character_voice_preview_text, profile.card.name),
                                    voiceId = if (sendSample) "" else draft.voiceId,
                                    sampleBytes = if (sendSample) sampleBytes else null,
                                    sampleMimeType = if (sendSample) VoiceSampleStore.mimeType(draft.samplePath) else "",
                                )
                                val dir = File(context.cacheDir, "character_voice_preview").apply { mkdirs() }
                                val file = File(dir, "preview-${profile.id}.mp3")
                                withContext(Dispatchers.IO) { file.writeBytes(audio) }
                                CharacterVoicePlaybackController.play("preview-${profile.id}", file.absolutePath)
                                message = previewPlayingText
                                messageIsError = false
                            } catch (error: Exception) {
                                if (error is CancellationException) throw error
                                val raw = (error as? SpeechFailure)?.userMessage
                                    ?: error.message ?: previewFailedText
                                message = CharacterVoiceProtocol.redactKey(raw, key)
                                messageIsError = true
                            } finally {
                                busy = false
                            }
                        }
                    },
                )
                TextButton(
                    text = stringResource(R.string.character_voice_change),
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColors(),
                    onClick = {
                        resetAuthorization()
                        persist(
                            draft.copy(
                                voiceId = "",
                                samplePath = "",
                                transcript = "",
                                status = "unconfigured",
                                error = "",
                            ),
                        )
                        message = null
                    },
                )
                TextButton(
                    text = stringResource(R.string.character_voice_delete),
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColors(textColor = StatusError),
                    onClick = {
                        resetAuthorization()
                        persist(CharacterVoiceConfig(enabled = false))
                        message = null
                    },
                )
            }
            if (currentSource == VoiceSource.SAMPLE_PER_REQUEST &&
                selectedProvider != null &&
                draft.samplePath.isNotBlank() &&
                !(authChecked && authorizedSamplePath == draft.samplePath)
            ) {
                Text(
                    text = previewAuthHint,
                    style = MiuixTheme.textStyles.footnote2,
                    color = StatusError,
                )
            }
            Text(
                text = stringResource(R.string.character_voice_delete_note),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            message?.let { text ->
                Text(
                    text = text,
                    style = MiuixTheme.textStyles.footnote2,
                    color = if (messageIsError) StatusError else StatusSuccess,
                )
            }
        }
    }
}

@Composable
private fun VoiceSamplePickerButton(
    samplePath: String,
    durationMs: Long,
    busy: Boolean,
    onClick: () -> Unit,
) {
    val summary = if (samplePath.isBlank()) {
        stringResource(R.string.character_voice_pick_sample)
    } else {
        stringResource(
            R.string.character_voice_sample_selected,
            File(samplePath).name,
            if (durationMs > 0) (durationMs / 1000).toString() else "?",
        )
    }
    TextButton(
        text = summary,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.textButtonColors(),
        onClick = onClick,
    )
}

@Composable
private fun VoiceAuthorizationRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(
            state = ToggleableState(checked),
            onClick = { onCheckedChange(!checked) },
        )
        Text(
            text = stringResource(R.string.character_voice_sample_auth),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun CharacterVoiceStatusLine(
    draft: CharacterVoiceConfig,
    providerResolved: Boolean,
    providerDisabled: Boolean,
) {
    val ready = when (VoiceSource.fromWireValue(draft.voiceSource)) {
        VoiceSource.EXISTING_VOICE_ID -> draft.voiceId.isNotBlank()
        VoiceSource.SAMPLE_PER_REQUEST -> draft.samplePath.isNotBlank()
        VoiceSource.UPLOAD_CLONE -> draft.voiceId.isNotBlank()
    }
    val unknownError = stringResource(R.string.character_voice_error_unknown)
    val (text, color) = when {
        providerDisabled ->
            stringResource(R.string.character_voice_provider_disabled) to StatusError
        draft.providerType.isNotBlank() && !providerResolved ->
            stringResource(R.string.character_voice_need_reconfigure) to StatusError
        draft.status == "cloning" ->
            stringResource(R.string.character_voice_status_cloning) to MiuixTheme.colorScheme.onSurfaceVariantSummary
        draft.status == "failed" ->
            stringResource(
                R.string.character_voice_status_failed,
                draft.error.ifBlank { unknownError },
            ) to StatusError
        ready ->
            stringResource(R.string.character_voice_status_ready) to StatusSuccess
        else ->
            stringResource(R.string.character_voice_status_unconfigured) to MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Text(
        text = text,
        style = MiuixTheme.textStyles.footnote2,
        color = color,
    )
}

private fun voiceSampleErrorRes(error: VoiceSampleError): Int = when (error) {
        VoiceSampleError.FORMAT_UNSUPPORTED -> R.string.character_voice_error_format
        VoiceSampleError.DURATION_UNKNOWN -> R.string.character_voice_error_unknown_duration
        VoiceSampleError.TOO_SHORT -> R.string.character_voice_error_too_short
        VoiceSampleError.TOO_LONG -> R.string.character_voice_error_too_long
        VoiceSampleError.TOO_LARGE -> R.string.character_voice_error_sample_too_large
        VoiceSampleError.SAVE_FAILED -> R.string.character_voice_error_save_failed
}
