package com.example.calmmoment.feature.moment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.media.MediaPlaybackController
import com.example.calmmoment.data.content.UpdateResult
import java.time.Instant
import java.time.ZoneId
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
    data class Ready(val deck: DailyDeck) : MomentUiState {
        constructor(item: ContentItem) : this(
            DailyDeck(
                items = listOf(item),
                currentIndex = 0,
                snapshot = com.example.calmmoment.domain.daily.DailyPoolSnapshot(
                    java.time.LocalDate.MIN, "preview", 0, 1,
                    listOf(item.id), listOf(item.id), 0, 0,
                ),
            ),
        )
        val item: ContentItem get() = deck.items[deck.currentIndex]
    }
    data class Error(val message: String) : MomentUiState
}

class MomentViewModel(
    private val coordinator: MomentCoordinator,
    private val nowProvider: () -> Instant = Instant::now,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val zoneProvider: () -> ZoneId = ZoneId::systemDefault,
    private val mediaController: MediaPlaybackController? = null,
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
                val deck = try {
                    coordinator.open(observedAt, zoneProvider())
                } catch (error: Exception) {
                    mutableUiState.value = MomentUiState.Error(error.message ?: "content_unavailable")
                    return@withLock
                }
                mutableUiState.value = MomentUiState.Ready(deck)
            }
            startRefresh(observedAt)
        }
    }

    fun refreshInBackground() {
        startRefresh(nowProvider())
    }

    fun onAppBackgrounded() {
        mediaController?.detach()
        val observedAt = nowProvider()
        viewModelScope.launch(workDispatcher) {
            sessionEventMutex.withLock { coordinator.onBackgrounded(observedAt) }
        }
    }

    fun onBackgrounded() = onAppBackgrounded()

    fun onPageChanged(index: Int) {
        viewModelScope.launch(workDispatcher) {
            sessionEventMutex.withLock {
                coordinator.onPageChanged(index)
                val ready = mutableUiState.value as? MomentUiState.Ready ?: return@withLock
                val deck = ready.deck
                if (index in deck.items.indices) {
                    mutableUiState.value = MomentUiState.Ready(
                        deck.copy(currentIndex = index, snapshot = deck.snapshot.copy(cursor = index)),
                    )
                }
            }
        }
    }

    fun onRoundExhausted() {
        viewModelScope.launch(workDispatcher) {
            sessionEventMutex.withLock {
                coordinator.onRoundExhausted()?.let { mutableUiState.value = MomentUiState.Ready(it) }
            }
        }
    }

    private fun startRefresh(observedAt: Instant) {
        val job = synchronized(refreshLock) {
            if (refreshJob?.isActive == true) return
            viewModelScope.launch(workDispatcher, start = CoroutineStart.LAZY) {
                val result = runCatching { coordinator.refreshInBackground(observedAt) }.getOrNull()
                if (result is UpdateResult.Activated) {
                    sessionEventMutex.withLock {
                        runCatching { coordinator.open(observedAt, zoneProvider()) }
                            .onSuccess { mutableUiState.value = MomentUiState.Ready(it) }
                    }
                }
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
