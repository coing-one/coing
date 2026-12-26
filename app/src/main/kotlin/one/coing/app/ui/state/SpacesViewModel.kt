package one.coing.app.ui.state

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import one.coing.app.data.db.SpaceEntity
import one.coing.app.data.repository.SpaceRepository
import one.coing.app.ui.screens.spaces.SpaceCacheClearResult
import one.coing.app.ui.screens.spaces.SpaceWebViewPool

internal class SpacesViewModel(application: Application) : AndroidViewModel(application) {
    var spaces by mutableStateOf<List<SpaceEntity>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    var notice by mutableStateOf<String?>(null)

    init {
        SpaceRepository.initialize(application)
        // 进程被杀后恢复到空间打开页时，viewer 依赖列表数据；不在列表页也能拿到空间。
        load()
    }

    fun load() {
        viewModelScope.launch {
            runCatching {
                val list = withContext(Dispatchers.IO) { SpaceRepository.list() }
                spaces = list
                loaded = true
            }.onFailure { notice = it.message ?: "SPACE_LOAD_FAILED" }
        }
    }

    fun spaceById(id: String): SpaceEntity? = spaces.firstOrNull { it.id == id }

    fun addUrl(name: String, url: String, onDone: (SpaceEntity?) -> Unit = {}) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { SpaceRepository.addUrl(getApplication(), name, url) }
            }
            result.onSuccess { created ->
                refresh()
                onDone(created)
            }.onFailure { notice = it.message ?: "ADD_URL_FAILED" }
        }
    }

    fun addLocal(name: String, uris: List<Uri>, onDone: (SpaceEntity?) -> Unit = {}) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { SpaceRepository.addLocal(getApplication(), name, uris) }
            }
            result.onSuccess { created ->
                refresh()
                onDone(created)
            }.onFailure { notice = it.message ?: "ADD_LOCAL_FAILED" }
        }
    }

    fun rename(id: String, name: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { SpaceRepository.rename(getApplication(), id, name) }
                refresh()
            }.onFailure { notice = it.message ?: "SPACE_OP_FAILED" }
        }
    }

    fun togglePin(space: SpaceEntity) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    SpaceRepository.setPinned(getApplication(), space.id, !space.isPinned)
                }
                refresh()
            }.onFailure { notice = it.message ?: "SPACE_OP_FAILED" }
        }
    }

    fun touch(space: SpaceEntity) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { SpaceRepository.touch(getApplication(), space.id) }
                refresh()
            }.onFailure { notice = it.message ?: "SPACE_OP_FAILED" }
        }
    }

    fun delete(space: SpaceEntity) {
        viewModelScope.launch {
            runCatching {
                SpaceWebViewPool.deleteSpace(getApplication(), space.id)
                withContext(Dispatchers.IO) { SpaceRepository.delete(getApplication(), space.id) }
                refresh()
            }.onFailure { notice = it.message ?: "SPACE_OP_FAILED" }
        }
    }

    fun clearCache(space: SpaceEntity) {
        viewModelScope.launch {
            runCatching {
                val poolResult = SpaceWebViewPool.clearCache(getApplication(), space)
                val localCleared = runCatching {
                    withContext(Dispatchers.IO) {
                        SpaceRepository.clearLocalCacheFiles(getApplication(), space.id)
                    }
                }.isSuccess
                notice = when {
                    poolResult == SpaceCacheClearResult.CLEARED && localCleared -> "CACHE_CLEARED"
                    poolResult == SpaceCacheClearResult.FAILED && !localCleared -> "CACHE_FAILED"
                    else -> "CACHE_PARTIAL"
                }
            }.onFailure {
                if (it is CancellationException) throw it
                notice = "CACHE_FAILED"
            }
        }
    }

    private suspend fun refresh() {
        val list = withContext(Dispatchers.IO) { SpaceRepository.list() }
        spaces = list
        loaded = true
    }
}
