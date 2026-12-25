package one.coing.app.ui.screens.providers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import one.coing.app.R
import one.coing.app.agent.voice.audio.SpeechFailure
import one.coing.app.agent.voice.character.CharacterVoiceProtocol
import one.coing.app.data.model.SpeechProviderSetting
import one.coing.app.data.model.SpeechProtocol
import one.coing.app.data.model.VideoProviderSetting
import one.coing.app.data.repository.SpeechProviderRepository
import one.coing.app.ui.components.ScaffoldPage
import one.coing.app.ui.components.SettingsTextField
import one.coing.app.ui.components.StatusError
import one.coing.app.ui.components.StatusSuccess
import one.coing.app.ui.components.currentGlassOverlayBackdrop
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun VoiceProviderEditorScreen(
    isVideo: Boolean,
    providerId: String?,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    var loaded by remember { mutableStateOf(false) }
    var speechProtocol by remember { mutableStateOf(SpeechProtocol.FISH) }
    var name by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf(if (isVideo) "" else SpeechProviderSetting.FISH_DEFAULT_BASE_URL) }
    var model by remember { mutableStateOf(if (isVideo) "" else SpeechProviderSetting.FISH_DEFAULT_MODEL) }
    var voice by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var enabled by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(providerId, isVideo) {
        if (providerId != null) {
            if (isVideo) {
                SpeechProviderRepository.videoProviderById(providerId)?.let { provider ->
                    name = provider.name
                    baseUrl = provider.baseUrl
                    model = provider.model
                    enabled = provider.isEnabled
                    apiKey = ProviderKeyReader.read(provider.id)
                }
            } else {
                SpeechProviderRepository.providerById(providerId)?.let { provider ->
                    speechProtocol = provider.protocol
                    name = provider.name
                    baseUrl = provider.baseUrl
                    model = provider.model
                    voice = provider.voice
                    enabled = provider.isEnabled
                    apiKey = ProviderKeyReader.read(provider.id)
                }
            }
        }
        loaded = true
    }

    val protocolLabels = listOf(
        stringResource(R.string.voice_protocol_fish),
        stringResource(R.string.voice_protocol_mimo),
        stringResource(R.string.voice_protocol_bailian),
        stringResource(R.string.voice_protocol_openai),
    )
    val modelOptions = SpeechProviderSetting.modelsFor(speechProtocol)
    val currentModelIndex = modelOptions.indexOf(model).let { if (it >= 0) it else 0 }

    fun currentSpeechSetting(): SpeechProviderSetting = SpeechProviderSetting(
        id = providerId.orEmpty(),
        name = name.trim(),
        protocol = speechProtocol,
        baseUrl = baseUrl.trim().ifEmpty { SpeechProviderSetting.defaultBaseUrl(speechProtocol) },
        model = model.trim().ifEmpty { SpeechProviderSetting.defaultModel(speechProtocol) },
        voice = voice.trim(),
        isEnabled = enabled,
        hasApiKey = apiKey.isNotBlank(),
    )
    val testBlockedReason = if (isVideo) {
        null
    } else {
        CharacterVoiceProtocol.testConnectionBlockedReason(currentSpeechSetting())
    }

    ScaffoldPage(
        title = stringResource(
            when {
                isVideo && providerId == null -> R.string.voice_provider_add_video
                isVideo -> R.string.voice_provider_edit_video
                providerId == null -> R.string.voice_provider_add_speech
                else -> R.string.voice_provider_edit_speech
            },
        ),
        onBack = onBack,
    ) {
        if (!loaded) return@ScaffoldPage
        item(key = "form") {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingsTextField(
                        label = stringResource(R.string.voice_provider_name),
                        value = name,
                        onChange = { name = it; message = null },
                    )
                    if (!isVideo) {
                        GlassDropdownPreference(
                            title = stringResource(R.string.voice_provider_protocol),
                            items = protocolLabels,
                            selectedIndex = speechProtocol.ordinal,
                            backdrop = currentGlassOverlayBackdrop(),
                            onSelectedIndexChange = { index ->
                                SpeechProtocol.entries.getOrNull(index)?.let { next ->
                                    speechProtocol = next
                                    if (baseUrl.isBlank() || SpeechProtocol.entries.any {
                                            SpeechProviderSetting.defaultBaseUrl(it) == baseUrl.trim().trimEnd('/')
                                        }
                                    ) {
                                        baseUrl = SpeechProviderSetting.defaultBaseUrl(next)
                                    }
                                    model = SpeechProviderSetting.defaultModel(next)
                                    message = null
                                }
                            },
                        )
                    }
                    SettingsTextField(
                        label = stringResource(R.string.voice_provider_base_url),
                        value = baseUrl,
                        onChange = { baseUrl = it; message = null },
                    )
                    if (!isVideo) {
                        GlassDropdownPreference(
                            title = stringResource(R.string.voice_provider_model),
                            items = modelOptions,
                            selectedIndex = currentModelIndex,
                            backdrop = currentGlassOverlayBackdrop(),
                            onSelectedIndexChange = { index ->
                                modelOptions.getOrNull(index)?.let { model = it; message = null }
                            },
                        )
                        SettingsTextField(
                            label = stringResource(R.string.voice_provider_model_custom),
                            value = model,
                            onChange = { model = it; message = null },
                        )
                        SettingsTextField(
                            label = stringResource(R.string.voice_provider_default_voice),
                            value = voice,
                            onChange = { voice = it; message = null },
                        )
                    } else {
                        SettingsTextField(
                            label = stringResource(R.string.voice_provider_model),
                            value = model,
                            onChange = { model = it; message = null },
                        )
                    }
                    SettingsTextField(
                        label = stringResource(R.string.voice_provider_api_key),
                        value = apiKey,
                        secret = true,
                        onChange = { apiKey = it; message = null },
                    )
                    SwitchPreference(
                        title = stringResource(R.string.voice_provider_enabled),
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                    )
                    if (isVideo) {
                        Text(
                            text = stringResource(R.string.voice_provider_video_not_connected),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.voice_provider_test_billing_note),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        testBlockedReason?.let { reason ->
                            Text(
                                text = reason,
                                style = MiuixTheme.textStyles.footnote2,
                                color = StatusError,
                            )
                        }
                        TextButton(
                            text = stringResource(
                                if (busy) R.string.voice_provider_testing else R.string.voice_provider_test,
                            ),
                            enabled = !busy && apiKey.isNotBlank() && name.isNotBlank() && testBlockedReason == null,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.textButtonColors(),
                            onClick = {
                                if (busy) return@TextButton
                                busy = true
                                message = null
                                val draft = CharacterVoiceProtocol.testProvider(currentSpeechSetting())
                                val testVoice = draft.voice.trim().ifBlank {
                                    SpeechProviderSetting.defaultTestVoice(draft.protocol)
                                }
                                scope.launch {
                                    try {
                                        val audio = CharacterVoiceProtocol.synthesize(
                                            provider = draft,
                                            apiKey = apiKey,
                                            text = CharacterVoiceProtocol.TEST_TEXT,
                                            voiceId = testVoice,
                                        )
                                        message = resources.getString(R.string.voice_provider_test_success, audio.size)
                                        messageIsError = false
                                    } catch (error: Exception) {
                                        if (error is CancellationException) throw error
                                        val raw = (error as? SpeechFailure)?.userMessage
                                            ?: error.message
                                            ?: resources.getString(R.string.voice_provider_test_failed)
                                        message = CharacterVoiceProtocol.redactKey(raw, apiKey)
                                        messageIsError = true
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                        )
                    }
                    message?.let { text ->
                        Text(
                            text = text,
                            style = MiuixTheme.textStyles.footnote2,
                            color = if (messageIsError) StatusError else StatusSuccess,
                        )
                    }
                    TextButton(
                        text = stringResource(R.string.voice_provider_save),
                        enabled = !busy && name.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = {
                            if (busy) return@TextButton
                            if (name.isBlank()) {
                                message = resources.getString(R.string.voice_provider_name_required)
                                messageIsError = true
                                return@TextButton
                            }
                            busy = true
                            scope.launch {
                                try {
                                    if (isVideo) {
                                        val draft = VideoProviderSetting(
                                            id = providerId.orEmpty(),
                                            name = name.trim(),
                                            baseUrl = baseUrl.trim(),
                                            model = model.trim(),
                                            isEnabled = enabled,
                                            hasApiKey = apiKey.isNotBlank(),
                                        )
                                        if (providerId == null) {
                                            SpeechProviderRepository.addVideoProvider(draft, apiKey)
                                        } else {
                                            SpeechProviderRepository.updateVideoProvider(draft, apiKey)
                                        }
                                    } else {
                                        val draft = currentSpeechSetting()
                                        if (providerId == null) {
                                            SpeechProviderRepository.addCustom(draft, apiKey)
                                        } else {
                                            SpeechProviderRepository.update(draft, apiKey)
                                        }
                                    }
                                    onBack()
                                } catch (error: Exception) {
                                    if (error is CancellationException) throw error
                                    val raw = error.message ?: resources.getString(R.string.voice_provider_save_failed)
                                    message = CharacterVoiceProtocol.redactKey(raw, apiKey)
                                    messageIsError = true
                                } finally {
                                    busy = false
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

private object ProviderKeyReader {
    fun read(providerId: String): String = SpeechProviderRepository.apiKey(providerId)
}
