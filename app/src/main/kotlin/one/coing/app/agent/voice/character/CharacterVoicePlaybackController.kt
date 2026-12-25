package one.coing.app.agent.voice.character

import android.content.Context
import android.media.MediaPlayer
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import one.coing.app.R
import one.coing.app.core.AppStrings

/**
 * 单例语音条播放器：同时只播一条，切会话/退后台调用 [stop]。
 * v1 不做进度拖动，只提供播放/暂停与完成状态。
 */
internal object CharacterVoicePlaybackController {
    data class State(
        val messageId: String? = null,
        val playing: Boolean = false,
        val paused: Boolean = false,
        val playedIds: Set<String> = emptySet(),
        val error: String? = null,
    )

    private const val PREFS_NAME = "character_voice_playback"
    private const val KEY_PLAYED_IDS = "played_ids"

    private val mutableState = MutableStateFlow(State())
    val state: StateFlow<State> = mutableState.asStateFlow()
    private var player: MediaPlayer? = null
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        val application = context.applicationContext
        appContext = application
        val loaded = runCatching {
            application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getStringSet(KEY_PLAYED_IDS, emptySet())
                .orEmpty()
                .toSet()
        }.getOrDefault(emptySet())
        mutableState.value = mutableState.value.copy(playedIds = loaded)
    }

    fun toggle(messageId: String, filePath: String) {
        val current = mutableState.value
        if (current.messageId == messageId) {
            when {
                current.playing -> {
                    pause()
                    return
                }
                current.paused && player != null -> {
                    resume()
                    return
                }
            }
        }
        play(messageId, filePath)
    }

    fun play(messageId: String, filePath: String) {
        stopInternal(keepPlayed = true)
        val file = File(filePath.removePrefix("file://"))
        if (!file.isFile || !file.canRead()) {
            mutableState.value = mutableState.value.copy(
                messageId = messageId,
                playing = false,
                paused = false,
                error = AppStrings.get(
                    R.string.character_voice_error_playback_file_missing,
                    "音频文件不存在，请重新合成",
                ),
            )
            return
        }
        val instance = MediaPlayer()
        try {
            instance.setOnPreparedListener { prepared ->
                if (player !== prepared) return@setOnPreparedListener
                prepared.start()
                val played = mutableState.value.playedIds + messageId
                mutableState.value = State(
                    messageId = messageId,
                    playing = true,
                    paused = false,
                    playedIds = played,
                    error = null,
                )
                persistPlayedIds(played)
            }
            instance.setOnCompletionListener {
                stopInternal(keepPlayed = true)
            }
            instance.setOnErrorListener { _, _, _ ->
                val playedIds = mutableState.value.playedIds
                runCatching {
                    if (player === instance) player = null
                    instance.release()
                }
                mutableState.value = State(
                    messageId = messageId,
                    playing = false,
                    paused = false,
                    playedIds = playedIds,
                    error = AppStrings.get(
                        R.string.character_voice_error_playback_failed,
                        "播放失败，请重试",
                    ),
                )
                true
            }
            instance.setDataSource(file.absolutePath)
            player = instance
            instance.prepareAsync()
            mutableState.value = mutableState.value.copy(
                messageId = messageId,
                playing = false,
                paused = false,
                error = null,
            )
        } catch (_: Exception) {
            if (player === instance) player = null
            runCatching { instance.release() }
            mutableState.value = mutableState.value.copy(
                messageId = messageId,
                playing = false,
                paused = false,
                error = AppStrings.get(
                    R.string.character_voice_error_playback_failed,
                    "播放失败，请重试",
                ),
            )
        }
    }

    fun pause() {
        val instance = player ?: return
        runCatching { if (instance.isPlaying) instance.pause() }
        mutableState.value = mutableState.value.copy(playing = false, paused = true, error = null)
    }

    fun resume() {
        val instance = player ?: return
        runCatching {
            instance.start()
            mutableState.value = mutableState.value.copy(playing = true, paused = false, error = null)
        }.onFailure {
            mutableState.value = mutableState.value.copy(
                playing = false,
                paused = false,
                error = AppStrings.get(
                    R.string.character_voice_error_playback_failed,
                    "播放失败，请重试",
                ),
            )
        }
    }

    fun stop() {
        stopInternal(keepPlayed = true)
    }

    private fun stopInternal(keepPlayed: Boolean) {
        player?.let { instance ->
            runCatching { if (instance.isPlaying) instance.stop() }
            runCatching { instance.release() }
        }
        player = null
        val current = mutableState.value
        mutableState.value = current.copy(
            messageId = null,
            playing = false,
            paused = false,
            error = null,
            playedIds = if (keepPlayed) current.playedIds else emptySet(),
        )
    }

    private fun persistPlayedIds(playedIds: Set<String>) {
        val context = appContext ?: return
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putStringSet(KEY_PLAYED_IDS, playedIds)
                .apply()
        }
    }
}
