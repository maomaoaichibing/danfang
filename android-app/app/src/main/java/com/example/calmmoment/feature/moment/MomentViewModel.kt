package com.example.calmmoment.feature.moment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.calmmoment.core.model.ContentItem
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface MomentUiState {
    data object Loading : MomentUiState
    data class Ready(val item: ContentItem) : MomentUiState
    data class Error(val message: String) : MomentUiState
}

class MomentViewModel(
    private val coordinator: MomentCoordinator,
    private val nowProvider: () -> Instant = Instant::now,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow<MomentUiState>(MomentUiState.Loading)
    val uiState: StateFlow<MomentUiState> = mutableUiState.asStateFlow()
    private val sessionEventMutex = Mutex()
    private val refreshLock = Any()
    private var refreshJob: Job? = null

    init {
        open()
    }

    fun open() {
        val observedAt = nowProvider()
        viewModelScope.launch(workDispatcher) {
            sessionEventMutex.withLock {
                val item = try {
                    coordinator.open(observedAt)
                } catch (error: Exception) {
                    mutableUiState.value = MomentUiState.Error(error.message ?: "content_unavailable")
                    return@withLock
                }
                mutableUiState.value = MomentUiState.Ready(item)
            }
            startRefresh(observedAt)
        }
    }

    fun refreshInBackground() {
        startRefresh(nowProvider())
    }

    fun onBackgrounded() {
        val observedAt = nowProvider()
        viewModelScope.launch(workDispatcher) {
            sessionEventMutex.withLock { coordinator.onBackgrounded(observedAt) }
        }
    }

    private fun startRefresh(observedAt: Instant) {
        val job = synchronized(refreshLock) {
            if (refreshJob?.isActive == true) return
            viewModelScope.launch(workDispatcher, start = CoroutineStart.LAZY) {
                runCatching { coordinator.refreshInBackground(observedAt) }
            }.also { created ->
                refreshJob = created
                created.invokeOnCompletion {
                    synchronized(refreshLock) {
                        if (refreshJob === created) refreshJob = null
                    }
                }
            }
        }
        job.start()
    }
}
