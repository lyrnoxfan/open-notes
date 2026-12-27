package com.example.privatenotes.feature.trash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.privatenotes.R
import com.example.privatenotes.data.local.NoteEntity
import com.example.privatenotes.data.repository.NoteRepository
import com.example.privatenotes.data.repository.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TrashUiState(
    val query: String = "",
    val notes: List<NoteEntity> = emptyList(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
)

/** Trash list, restore, and permanent deletion (§8). */
class TrashViewModel(
    private val repository: NoteRepository,
    private val timeSource: TimeSource,
) : ViewModel() {

    private val input = MutableStateFlow("")
    val query = input.asStateFlow()
    private val messages = Channel<Int>(Channel.BUFFERED)
    val notices = messages.receiveAsFlow()

    fun search(value: String) {
        input.value = value
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<TrashUiState> = query.flatMapLatest { value ->
        flow {
            emit(TrashUiState(query = value))
            if (value.isNotBlank()) delay(SEARCH_DELAY_MS)
            repository.observeTrashPreviews(value.trim()).collect {
                emit(TrashUiState(query = value, notes = it, isLoading = false))
            }
        }.catch {
            emit(TrashUiState(query = value, isLoading = false, loadFailed = true))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), TrashUiState())

    fun restore(noteId: String) = restoreAll(listOf(noteId))

    fun restoreAll(ids: List<String>) {
        perform(R.string.trash_restore_failed) {
            val count = repository.restoreFromTrashAll(ids)
            messages.send(if (count == ids.size) R.string.trash_restored else R.string.trash_changed)
        }
    }

    fun permanentlyDelete(noteId: String) {
        perform(R.string.trash_delete_failed) { repository.permanentlyDelete(noteId) }
    }

    fun purgeExpired() {
        perform(R.string.trash_cleanup_failed) { repository.purgeExpiredTrash(timeSource.nowMillis()) }
    }

    private fun perform(failure: Int, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                messages.send(failure)
            }
        }
    }

    companion object {
        private const val SEARCH_DELAY_MS = 250L
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(repository: NoteRepository, timeSource: TimeSource): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { TrashViewModel(repository, timeSource) }
            }
    }
}
