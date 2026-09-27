package com.example.calmmoment.feature.moment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.calmmoment.core.model.ContentItem
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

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

    init {
        open()
    }

    fun open() {
        viewModelScope.launch(workDispatcher) {
            val item = try {
                coordinator.open(nowProvider())
            } catch (error: Exception) {
                mutableUiState.value = MomentUiState.Error(error.message ?: "content_unavailable")
                return@launch
            }
            mutableUiState.value = MomentUiState.Ready(item)
            launch { coordinator.refreshInBackground(nowProvider()) }
        }
    }

    fun refreshInBackground() {
        viewModelScope.launch(workDispatcher) { coordinator.refreshInBackground(nowProvider()) }
    }

    fun onBackgrounded() {
        viewModelScope.launch(workDispatcher) { coordinator.onBackgrounded(nowProvider()) }
    }
}
