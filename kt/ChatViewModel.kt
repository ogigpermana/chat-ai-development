package com.igoy86.ollamachat.ui.viewmodel

import androidx.lifecycle.*
import com.igoy86.ollamachat.domain.model.Message
import com.igoy86.ollamachat.repository.ChatRepository
import kotlinx.coroutines.launch

import kotlinx.coroutines.Job

sealed class ChatUiState {
    object Idle : ChatUiState()
    object Loading : ChatUiState()
    data class Error(val message: String) : ChatUiState()
}

class ChatViewModel(
    private val repository: ChatRepository
) : ViewModel() {

    val messages: LiveData<List<Message>> = repository.messages.asLiveData()

    private val _uiState = MutableLiveData<ChatUiState>(ChatUiState.Idle)
    val uiState: LiveData<ChatUiState> = _uiState
	
	private var streamingJob: Job? = null

    fun sendMessage(input: String) {
        if (input.isBlank()) return

        streamingJob = viewModelScope.launch {
            _uiState.value = ChatUiState.Loading

            val result = repository.sendMessage(input.trim())

            _uiState.value = if (result.isSuccess) {
                ChatUiState.Idle
            } else {
                ChatUiState.Error(
                    result.exceptionOrNull()?.message ?: "Unknown error"
                )
            }
        }
    }
	
	fun stopStreaming() {
        streamingJob?.cancel()
        _uiState.value = ChatUiState.Idle
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }
}

class ChatViewModelFactory(
    private val repository: ChatRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ChatViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ChatViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
