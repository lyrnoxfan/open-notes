package com.example.privatenotes.feature.notes

import com.example.privatenotes.data.FakeNoteSettings
import com.example.privatenotes.data.NoteOrder
import com.example.privatenotes.data.local.NoteEntity
import com.example.privatenotes.data.local.NoteWithTags
import com.example.privatenotes.data.local.TagEntity
import com.example.privatenotes.data.repository.FakeNoteRepository
import com.example.privatenotes.data.repository.NoteRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

@OptIn(ExperimentalCoroutinesApi::class)
class NoteListTagRegressionTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setup() = Dispatchers.setMain(dispatcher)
    @After fun cleanup() = Dispatchers.resetMain()
    private val a = TagEntity("a", "旅行", 1, 1)
    private val b = TagEntity("b", "工作", 1, 1)
    private val raw = FakeNoteRepository()
    private val tags = mapOf("one" to listOf(a), "two" to listOf(b), "shared" to listOf(a))
    private val repository = object : NoteRepository by raw {
        override fun observeActiveTags() = raw.observeActiveNotes().map { rows ->
            rows.flatMap { tags[it.id].orEmpty() }.distinctBy { it.id }.sortedBy { it.name }
        }
        override fun observePreviews(term: String, tagId: String?) = raw.notes.map { rows ->
            rows.filter { it.deletedAt == null && (it.title.contains(term) || it.content.contains(term)) &&
                (tagId == null || tags[it.id].orEmpty().any { t -> t.id == tagId }) }
                .map { NoteWithTags(it, tags[it.id].orEmpty()) }
        }
    }
    private fun seed() {
        raw.notes.value = listOf(NoteEntity("one", "甲", "杭州", 1, 1), NoteEntity("two", "乙", "会议", 1, 1))
    }
    @Test fun creationOrderIsIndependentOfLastEdit() {
        val old = NoteWithTags(NoteEntity("one", "甲", "", 1, 5), listOf(a))
        val recent = NoteWithTags(NoteEntity("two", "乙", "", 2, 3), listOf(b))
        val rows = listOf(old, recent)
        assertSame(rows, rows.orderedBy(NoteOrder.UPDATED))
        assertEquals(listOf(recent, old), rows.orderedBy(NoteOrder.CREATED))
        assertEquals(rows, rows.reversed().orderedBy(NoteOrder.OLDEST))
    }

    @Test fun searchAndTagSelectionDoNotEraseOtherAvailableFilters() = runTest(dispatcher) {
        seed()
        val vm = NoteListViewModel({ repository }, FakeNoteSettings())
        val collect = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceTimeBy(1)
        vm.onQueryChange("杭州")
        advanceTimeBy(300)
        assertEquals(listOf("one"), vm.uiState.value.notes.map { it.note.id })
        assertEquals(setOf("a", "b"), vm.uiState.value.tags.map { it.id }.toSet())
        vm.onQueryChange("")
        vm.startSelection("two")
        vm.onTagSelected("a")
        advanceTimeBy(1)
        assertFalse(vm.uiState.value.isSelecting)
        assertEquals("one", vm.uiState.value.notes.single().note.id)
        assertEquals(setOf("a", "b"), vm.uiState.value.tags.map { it.id }.toSet())
        collect.cancel()
    }
    @Test fun deletingLastSelectedTagClearsDeadFilterAndUndoRestoresTags() = runTest(dispatcher) {
        seed()
        val vm = NoteListViewModel({ repository }, FakeNoteSettings())
        val collect = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceTimeBy(1)
        vm.onTagSelected("a")
        advanceTimeBy(1)
        vm.deleteNote("one")
        advanceTimeBy(1)
        assertNull(vm.uiState.value.selectedTagId)
        assertEquals(listOf("two"), vm.uiState.value.notes.map { it.note.id })
        assertEquals(listOf("b"), vm.uiState.value.tags.map { it.id })
        vm.restoreSelected(listOf("one"))
        advanceTimeBy(1)
        assertEquals(setOf("a", "b"), vm.uiState.value.tags.map { it.id }.toSet())
        assertEquals(listOf(a), tags["one"])
        collect.cancel()
    }
    @Test fun deletingOneNoteKeepsSharedTagAvailable() = runTest(dispatcher) {
        seed()
        raw.notes.value += NoteEntity("shared", "丙", "别的文章", 1, 1)
        val vm = NoteListViewModel({ repository }, FakeNoteSettings())
        val collect = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceTimeBy(1)
        vm.deleteNote("one")
        advanceTimeBy(1)
        assertEquals(setOf("a", "b"), vm.uiState.value.tags.map { it.id }.toSet())
        collect.cancel()
    }

    @Test fun pendingSearchCannotSelectOldRowsAndTagChangesDoNotDebounce() = runTest(dispatcher) {
        seed()
        val vm = NoteListViewModel({ repository }, FakeNoteSettings())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        runCurrent()
        vm.onQueryChange("杭州")
        runCurrent()
        vm.selectAll()
        runCurrent()
        assertTrue(vm.uiState.value.isLoading)
        assertFalse(vm.uiState.value.isSelecting)
        advanceTimeBy(300)
        assertEquals("one", vm.uiState.value.notes.single().note.id)
        vm.onTagSelected("b")
        runCurrent()
        assertFalse(vm.uiState.value.isLoading)
        assertTrue(vm.uiState.value.isFilterEmpty)
    }

    @Test fun deletionFailureKeepsSelectionAndNeverOffersUndo() = runTest(dispatcher) {
        seed()
        val vm = NoteListViewModel({ repository }, FakeNoteSettings())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        raw.failDeletes = true
        vm.startSelection("one")
        val results = mutableListOf<List<String>>()
        vm.deleteSelected(true) { results.add(it) }
        vm.deleteNote("two") { results.add(it) }
        runCurrent()
        assertEquals(listOf(emptyList<String>(), emptyList<String>()), results)
        assertEquals(setOf("one"), vm.uiState.value.selection)
        raw.failDeletes = false
        vm.deleteSelected(true) { results.add(it) }
        runCurrent()
        assertEquals(listOf("one"), results.last())
        assertFalse(vm.uiState.value.isSelecting)
    }

    @Test fun sortPreferenceSurvivesRecreationWithoutRetainingSearchText() = runTest(dispatcher) {
        val settings = FakeNoteSettings()
        val vm = NoteListViewModel({ repository }, settings)
        vm.setOrder(NoteOrder.OLDEST)
        vm.onQueryChange("私密")
        val recreated = NoteListViewModel({ repository }, settings).uiState.value
        assertEquals(NoteOrder.OLDEST, recreated.order)
        assertEquals("", recreated.query)
    }
}
