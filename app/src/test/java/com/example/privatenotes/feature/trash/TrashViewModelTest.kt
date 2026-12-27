package com.example.privatenotes.feature.trash

import com.example.privatenotes.R
import com.example.privatenotes.data.repository.FakeNoteRepository
import com.example.privatenotes.data.repository.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrashViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeNoteRepository()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun searchHidesStaleResultsAndRestoresOnlyMatches() = runTest(dispatcher) {
        val ids = listOf("会议记录", "会议安排", "日记").map { repository.createNote("", it) }
        repository.moveToTrashAll(ids)
        val model = TrashViewModel(repository, TimeSource.System)
        backgroundScope.launch { model.uiState.collect {} }
        runCurrent()
        assertEquals(3, model.uiState.value.notes.size)
        model.search("日记")
        advanceTimeBy(100)
        model.search("会议")
        advanceTimeBy(249)
        assertTrue(model.uiState.value.isLoading)
        assertTrue(model.uiState.value.notes.isEmpty())
        advanceTimeBy(1)
        runCurrent()
        val matches = model.uiState.value.notes.map { it.id }
        assertEquals(ids.take(2), matches)
        model.restoreAll(matches)
        assertEquals(R.string.trash_restored, model.notices.first())
        model.search("")
        runCurrent()
        assertEquals(ids.last(), model.uiState.value.notes.single().id)
    }

    @Test
    fun failedDeletionReportsErrorAndLeavesNoteInTrash() = runTest(dispatcher) {
        val id = repository.createNote("保留", "")
        repository.moveToTrash(id)
        repository.failDeletes = true
        val model = TrashViewModel(repository, TimeSource.System)
        model.permanentlyDelete(id)
        assertEquals(R.string.trash_delete_failed, model.notices.first())
        assertEquals(id, repository.observeTrash().first().single().id)
    }
}
