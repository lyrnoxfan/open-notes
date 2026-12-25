package com.example.privatenotes.feature.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.privatenotes.data.NoteOrder
import com.example.privatenotes.data.NoteSettings
import com.example.privatenotes.data.local.NoteWithTags
import com.example.privatenotes.data.local.TagEntity
import com.example.privatenotes.data.repository.NoteRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal fun List<NoteWithTags>.orderedBy(order: NoteOrder) = when (order) {
    NoteOrder.UPDATED -> this // Already ordered by the DAO.
    NoteOrder.CREATED -> sortedByDescending { it.note.createdAt }
    NoteOrder.OLDEST -> sortedBy { it.note.createdAt }
}

data class NoteListUiState(
    val notes: List<NoteWithTags> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val query: String = "",
    val selectedTagId: String? = null,
    val isLoading: Boolean = true,
    /** Set when the encrypted store cannot be opened; never silently swallowed. */
    val errorMessage: String? = null,
    /** Notes picked for batch deletion; empty while no selection is going on. */
    val selection: Set<String> = emptySet(),
    val trashEnabled: Boolean = true,
    val order: NoteOrder = NoteOrder.UPDATED,
) {
    val isFiltering: Boolean get() = query.isNotBlank() || selectedTagId != null

    /** True when the list is empty because of the current filter, not because nothing exists. */
    val isFilterEmpty: Boolean get() = notes.isEmpty() && isFiltering

    val isSelecting: Boolean get() = selection.isNotEmpty()
}

/**
 * State for the note list: search, tag filter and batch selection feed one screen (§4.3, §7.3).
 *
 * The repository is supplied lazily: opening the encrypted database can fail (the Keystore key
 * may have been invalidated), and that failure belongs on screen as an error state rather than
 * as a crash during ViewModel construction.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class NoteListViewModel(
    private val repositoryProvider: () -> NoteRepository,
    private val noteSettings: NoteSettings,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val order = MutableStateFlow(noteSettings.listOrder)

    fun setOrder(value: NoteOrder) {
        order.value = value
        noteSettings.listOrder = value
    }
    private val selectedTagId = MutableStateFlow<String?>(null)
    private val selection = MutableStateFlow<Set<String>>(emptySet())

    /**
     * Typing runs a `LIKE '%term%'` over title and body, which cannot use an index and touches
     * every row. Waiting for the typing to settle turns one query per keystroke into one query per
     * search; clearing the box is not typing, so it stays immediate.
     */
    private val searchTerm = query.map { it.trim() }.distinctUntilChanged()
        .debounce { if (it.isEmpty()) 0L else SEARCH_DEBOUNCE_MILLIS }
        .distinctUntilChanged()

    private val results = combine(searchTerm, selectedTagId) { term, tagId -> term to tagId }
        .flatMapLatest { (term, tagId) ->
            repositoryProvider().observePreviews(term, tagId).map { rows -> Results(rows, term, tagId) }
        }

    private data class Results(
        val notes: List<NoteWithTags>,
        val term: String,
        val tagId: String?,
        val order: NoteOrder = NoteOrder.UPDATED,
    )

    // The catalog must not depend on the search/tag-filtered result. Otherwise searching
    // hides unrelated filters, and deleting the last result traps the UI in a dead tag.
    // Deleted notes keep their joins for undo/restore, but do not contribute list filters.
    private val availableTags = flow {
        emitAll(repositoryProvider().observeActiveTags())
    }.onEach { tags ->
        val selected = selectedTagId.value
        if (selected != null && tags.none { it.id == selected }) selectedTagId.value = null
    }

    private val sortedResults = combine(results, order) { result, mode ->
        if (mode == NoteOrder.UPDATED) result else {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                result.copy(notes = result.notes.orderedBy(mode), order = mode)
            }
        }
    }

    private val listData = combine(sortedResults, availableTags, query, selectedTagId) { result, tags, term, tagId ->
        // Never offer select-all on the previous query while the new query is settling.
        val pending = result.term != term.trim() || result.tagId != tagId
        NoteListUiState(
            order = result.order,
            notes = if (pending) emptyList() else result.notes,
            tags = tags,
            query = term,
            selectedTagId = tagId,
            isLoading = pending,
        )
    }

    val uiState: StateFlow<NoteListUiState> =
        combine(listData, selection, noteSettings.trashEnabled) { data, picked, trashOn ->
            data.copy(selection = picked, trashEnabled = trashOn)
        }
            .catch { throwable ->
                emit(
                    NoteListUiState(
                        isLoading = false,
                        errorMessage = throwable.message ?: throwable::class.java.simpleName,
                    ),
                )
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = NoteListUiState(order = order.value, trashEnabled = noteSettings.trashEnabled.value),
            )

    fun onQueryChange(value: String) {
        if (query.value != value) clearSelection()
        query.value = value
    }

    fun onTagSelected(tagId: String?) {
        clearSelection()
        selectedTagId.value = if (selectedTagId.value == tagId) null else tagId
    }

    fun clearFilters() {
        clearSelection()
        query.value = ""
        selectedTagId.value = null
    }

    // ---------------------------------------------------------------- selection

    /** Enters selection mode with one note picked; long-press is the entry point. */
    fun startSelection(noteId: String) {
        selection.value = setOf(noteId)
    }

    fun toggleSelected(noteId: String) {
        selection.update { if (noteId in it) it - noteId else it + noteId }
    }

    /** Picks every note currently visible, so a filter doubles as a way to scope the batch. */
    fun selectAll() {
        selection.value = uiState.value.notes.map { it.note.id }.toSet()
    }

    fun clearSelection() {
        selection.value = emptySet()
    }

    private val deleting = mutableSetOf<String>()

    fun deleteSelected(trashOn: Boolean, onDone: (List<String>) -> Unit) {
        delete(selection.value, trashOn, onDone)
    }

    fun deleteNote(noteId: String, onDone: (List<String>) -> Unit = {}) {
        delete(setOf(noteId), trashOn = true, onDone)
    }

    private fun delete(ids: Set<String>, trashOn: Boolean, onDone: (List<String>) -> Unit) {
        if (ids.isEmpty() || ids.any { it in deleting }) return
        // Never turn a swipe or an unconfirmed batch into a permanent delete on a settings race.
        if (trashOn != noteSettings.trashEnabled.value) return
        deleting.addAll(ids)
        viewModelScope.launch {
            val removed = try {
                val repo = repositoryProvider()
                if (trashOn) repo.moveToTrashAll(ids.toList()) else repo.deletePermanentlyAll(ids.toList())
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                emptyList()
            } finally {
                deleting.removeAll(ids)
            }
            if (removed.isNotEmpty()) selection.update { it - ids }
            onDone(removed)
        }
    }

    fun restoreSelected(ids: List<String>, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val restored = try {
                repositoryProvider().restoreFromTrashAll(ids) == ids.size
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                false
            }
            onDone(restored)
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        /**
         * Long enough that a word typed at speed produces one query, short enough that the list
         * feels like it filters as you type. A pinyin IME commits a run of characters at once, so
         * a composition does not produce a query per letter.
         */
        internal const val SEARCH_DEBOUNCE_MILLIS = 250L

        fun factory(
            repositoryProvider: () -> NoteRepository,
            noteSettings: NoteSettings,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { NoteListViewModel(repositoryProvider, noteSettings) }
        }
    }
}
