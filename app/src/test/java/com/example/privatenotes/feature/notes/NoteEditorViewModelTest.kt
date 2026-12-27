package com.example.privatenotes.feature.notes

import androidx.lifecycle.viewModelScope
import com.example.privatenotes.data.FakeNoteSettings
import com.example.privatenotes.data.ReadingSize
import com.example.privatenotes.data.repository.FakeNoteRepository
import com.example.privatenotes.data.repository.FakeTagRepository
import com.example.privatenotes.data.repository.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Auto-save behaviour (§7.1) and the phase-2 acceptance criteria:
 * no manual saving, and a slow older save must never overwrite newer text.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NoteEditorViewModelTest {

    private val fixedTime = TimeSource { 42_000L }

    private val scheduler = TestCoroutineScheduler()
    private val mainDispatcher = StandardTestDispatcher(scheduler)

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(
        repository: FakeNoteRepository,
        tagRepository: FakeTagRepository = FakeTagRepository(),
        noteSettings: FakeNoteSettings = FakeNoteSettings(),
        noteId: String? = null,
        debounceMillis: Long = NoteEditorViewModel.DEFAULT_DEBOUNCE_MILLIS,
    ): NoteEditorViewModel {
        return NoteEditorViewModel(
            repository = repository,
            tagRepository = tagRepository,
            noteSettings = noteSettings,
            existingNoteId = noteId,
            timeSource = fixedTime,
            externalScope = backgroundScope,
            debounceMillis = debounceMillis,
        )
    }

    @Test
    fun readingPreferencesDoNotEditTheNoteOrItsTimestamp() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val id = repository.createNote("文章", "原文")
        val settings = FakeNoteSettings()
        val model = viewModel(repository, noteSettings = settings, noteId = id)
        runCurrent()
        val before = repository.notes.value.single()
        model.togglePreview()
        model.setReadingSize(ReadingSize.LARGE)
        model.flush()
        assertEquals(ReadingSize.LARGE, settings.readingSize.value)
        assertEquals(SaveStatus.Saved(before.updatedAt), model.uiState.value.saveStatus)
        assertEquals(before, repository.notes.value.single())
    }

    @Test
    fun `a stale editor never claims saving succeeded after external deletion`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val id = repository.createNote("title", "saved")
        val viewModel = viewModel(repository, noteId = id)
        runCurrent()
        repository.moveToTrash(id)
        viewModel.onContentChange("unsaved draft still available")
        viewModel.flush()
        assertTrue(viewModel.uiState.value.saveStatus is SaveStatus.Failed)
        assertEquals("unsaved draft still available", viewModel.uiState.value.content)
        assertEquals("saved", repository.notes.value.single().content)
        assertTrue(repository.notes.value.single().deletedAt != null)
    }

    @Test
    fun `delete failure can be retried without typing again`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val id = repository.createNote("title", "saved")
        val viewModel = viewModel(repository, noteId = id)
        runCurrent()
        repository.failDeletes = true
        viewModel.deleteNote()
        runCurrent()
        assertTrue(viewModel.uiState.value.saveStatus is SaveStatus.Failed)
        assertTrue(!viewModel.uiState.value.isDeleted)
        repository.failDeletes = false
        viewModel.deleteNote()
        runCurrent()
        assertTrue(viewModel.uiState.value.isDeleted)
        assertTrue(repository.notes.value.single().deletedAt != null)
    }

    @Test
    fun `deleting an untouched blank draft creates no empty trash row`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val viewModel = viewModel(repository)
        viewModel.deleteNote()
        runCurrent()
        assertTrue(viewModel.uiState.value.isDeleted)
        assertTrue(repository.notes.value.isEmpty())
    }

    @Test
    fun `moving to trash before debounce preserves the latest text for restore`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val id = repository.createNote("title", "old")
        val viewModel = viewModel(repository, noteId = id)
        runCurrent()
        viewModel.onContentChange("latest unsaved input")
        viewModel.deleteNote()
        runCurrent()
        assertTrue(viewModel.uiState.value.isDeleted)
        repository.restoreFromTrash(id)
        assertEquals("latest unsaved input", repository.notes.value.single().content)
    }

    @Test
    fun `trashing a new draft before debounce keeps a restorable copy`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val viewModel = viewModel(repository)
        viewModel.onContentChange("new draft")
        viewModel.deleteNote()
        runCurrent()
        assertTrue(viewModel.uiState.value.isDeleted)
        assertEquals("new draft", repository.notes.value.single().content)
        assertTrue(repository.notes.value.single().deletedAt != null)
    }

    @Test
    fun `failed final save prevents trashing and keeps the draft available`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val id = repository.createNote("title", "old")
        val viewModel = viewModel(repository, noteId = id)
        runCurrent()
        viewModel.onContentChange("keep this draft")
        repository.failWrites = true
        viewModel.deleteNote()
        runCurrent()
        assertTrue(!viewModel.uiState.value.isDeleted)
        assertTrue(viewModel.uiState.value.saveStatus is SaveStatus.Failed)
        assertNull(repository.notes.value.single().deletedAt)
        assertEquals("keep this draft", viewModel.uiState.value.content)
        repository.failWrites = false
        viewModel.flush()
        assertEquals("keep this draft", repository.notes.value.single().content)
    }

    @Test
    fun `deleting during the first slow save does not leave an orphan note`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository().apply { slowCreateMillis = 5_000 }
        val viewModel = viewModel(repository)
        viewModel.onContentChange("delete me")
        advanceTimeBy(1_100)
        runCurrent()
        viewModel.deleteNote()
        advanceTimeBy(6_000)
        runCurrent()
        assertTrue(viewModel.uiState.value.isDeleted)
        assertTrue(repository.notes.value.none { it.deletedAt == null })
    }

    @Test
    fun `an older completed save must not mark newer input as saved`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository().apply { slowCreateMillis = 5_000 }
        val viewModel = viewModel(repository)
        viewModel.onContentChange("old")
        advanceTimeBy(1_100)
        runCurrent()
        advanceTimeBy(4_500)
        viewModel.onContentChange("new")
        advanceTimeBy(500)
        runCurrent()
        assertEquals("old", repository.notes.value.single().content)
        assertTrue(viewModel.uiState.value.saveStatus is SaveStatus.Pending)
        advanceTimeBy(1_100)
        runCurrent()
        assertEquals("new", repository.notes.value.single().content)
        assertTrue(viewModel.uiState.value.saveStatus is SaveStatus.Saved)
    }

    @Test
    fun `input before an existing note finishes loading cannot overwrite it`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val id = repository.createNote("original", "keep me")
        repository.slowLoadMillis = 5_000
        val viewModel = viewModel(repository, noteId = id)
        runCurrent()
        viewModel.onContentChange("premature input")
        advanceTimeBy(6_000)
        runCurrent()
        assertEquals("keep me", repository.notes.value.single().content)
        assertEquals("keep me", viewModel.uiState.value.content)
    }

    @Test
    fun `undo to blank settles idle and redo still saves the draft`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val viewModel = viewModel(repository)
        viewModel.onContentChange("draft")
        viewModel.stepHistory(false)
        advanceTimeBy(1_100)
        runCurrent()
        assertEquals(SaveStatus.Idle, viewModel.uiState.value.saveStatus)
        assertTrue(repository.notes.value.isEmpty())
        viewModel.onContentChange("") // Unchanged buffer echo must not break redo.
        assertEquals("draft", viewModel.stepHistory(true)?.text)
        viewModel.flush()
        assertEquals(listOf("draft"), repository.writeLog)
    }

    @Test
    fun `text around media can be undone but removing its last reference clears history`() = runTest(mainDispatcher) {
        val viewModel = viewModel(FakeNoteRepository())
        val ref = InlineMediaSyntax.reference("file_1")
        viewModel.onContentChange(ref)
        assertTrue(!viewModel.uiState.value.canUndo)
        viewModel.onContentChange("text$ref")
        assertEquals(ref, viewModel.stepHistory(false)?.text)
        assertTrue(viewModel.uiState.value.canRedo)
        viewModel.onContentChange("")
        assertTrue(!viewModel.uiState.value.canUndo && !viewModel.uiState.value.canRedo)
    }

    @Test
    fun `typing is saved once after the debounce window`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val viewModel = viewModel(repository)
            viewModel.onContentChange("a")
            viewModel.onContentChange("ab")
            viewModel.onContentChange("abc")

            advanceTimeBy(900)
            assertTrue("nothing may be written before the debounce elapses", repository.writeLog.isEmpty())

            advanceTimeBy(200)
            runCurrent()

            assertEquals(listOf("abc"), repository.writeLog)
            assertTrue(viewModel.uiState.value.saveStatus is SaveStatus.Saved)
    }

    @Test
    fun `continuous typing resets the debounce instead of saving every keystroke`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val viewModel = viewModel(repository)
            repeat(10) {
                viewModel.onContentChange("draft-$it")
                advanceTimeBy(500)
            }
            assertEquals("no write while the user is still typing", 0, repository.writeLog.size)

            advanceTimeBy(600)
            runCurrent()

            assertEquals(listOf("draft-9"), repository.writeLog)
    }

    @Test
    fun `a slow older save never overwrites newer text`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val viewModel = viewModel(repository)
            // First write is deliberately slow, so a second edit lands while it is in flight.
            repository.slowUpdateMillis = 5_000
            viewModel.onContentChange("first")
            advanceTimeBy(1_100)
            runCurrent()

            viewModel.onContentChange("second")
            advanceTimeBy(1_100)
            runCurrent()

            advanceTimeBy(10_000)
            runCurrent()

            assertEquals(
                "the newest text must be the last thing written",
                "second",
                repository.writeLog.last(),
            )
            assertTrue(
                "no staleness left behind",
                repository.notes.value.single().content == "second",
            )
    }

    @Test
    fun `edits during an in-flight save are persisted afterwards`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val viewModel = viewModel(repository, noteId = null)
            viewModel.onContentChange("one")
            advanceTimeBy(1_100)
            runCurrent()

            repository.slowUpdateMillis = 3_000
            viewModel.onContentChange("two")
            advanceTimeBy(1_100)
            runCurrent()

            viewModel.onContentChange("three")
            advanceTimeBy(1_100)
            runCurrent()
            advanceTimeBy(10_000)
            runCurrent()

            assertEquals("three", repository.notes.value.single().content)
    }

    @Test
    fun `flush writes immediately without waiting for the debounce`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val viewModel = viewModel(repository)
            viewModel.onContentChange("leaving now")
            viewModel.flush()

            assertEquals(listOf("leaving now"), repository.writeLog)
            assertTrue(viewModel.uiState.value.saveStatus is SaveStatus.Saved)
    }

    @Test
    fun `a failed write is reported as failed and never as saved`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val viewModel = viewModel(repository)
            repository.failWrites = true

            viewModel.onContentChange("doomed")
            advanceTimeBy(1_100)
            runCurrent()

            val status = viewModel.uiState.value.saveStatus
            assertTrue("status must be Failed, was $status", status is SaveStatus.Failed)
            assertTrue((status as SaveStatus.Failed).message.isNotBlank())
    }

    @Test
    fun `leaving an untouched new editor creates no note`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val viewModel = viewModel(repository)
            viewModel.flush()
            advanceTimeBy(2_000)
            runCurrent()

            assertEquals(0, repository.createCount)
            assertEquals(0, repository.writeLog.size)
    }

    @Test
    fun `the first edit creates the note and later edits update the same one`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val viewModel = viewModel(repository)
            viewModel.onContentChange("hello")
            advanceTimeBy(1_100)
            runCurrent()

            viewModel.onContentChange("hello world")
            advanceTimeBy(1_100)
            runCurrent()

            assertEquals("exactly one note may be created", 1, repository.createCount)
            assertEquals(1, repository.notes.value.size)
            assertEquals("hello world", repository.notes.value.single().content)
            assertEquals(repository.notes.value.single().id, viewModel.uiState.value.noteId)
    }

    @Test
    fun `an existing note loads its content into the editor`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        runCurrent()
        repository.createNote("Title", "Body")
        val existingId = repository.notes.value.single().id

        val viewModel = viewModel(repository, noteId = existingId)
            advanceTimeBy(10)
            runCurrent()

            assertEquals("Title", viewModel.uiState.value.title)
            assertEquals("Body", viewModel.uiState.value.content)
            assertTrue(viewModel.uiState.value.isLoaded)
            assertNull(viewModel.uiState.value.loadError)
    }

    @Test
    fun `a tag added before the note exists is attached after the first save`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val tagRepository = FakeTagRepository()
        val viewModel = viewModel(repository, tagRepository)

        viewModel.addTag("工作")
        assertEquals("nothing to attach yet", 0, tagRepository.attachments.value.size)
        assertEquals(listOf("工作"), viewModel.uiState.value.tags.map { it.name })

        viewModel.onContentChange("正文")
        advanceTimeBy(1_100)
        runCurrent()

        val noteId = repository.notes.value.single().id
        assertEquals(1, tagRepository.attachments.value.size)
        assertEquals(noteId, tagRepository.attachments.value.single().noteId)
        assertTrue(viewModel.uiState.value.pendingTags.isEmpty())
    }

    @Test
    fun `adding a tag to an existing note survives editor ViewModel clearing`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val noteId = repository.createNote("title", "body")
        val tagRepository = FakeTagRepository()
        val viewModel = viewModel(repository, tagRepository, noteId = noteId)
        runCurrent()

        viewModel.addTag("持久标签")
        // Canceling the editor scope models navigation while its write is still queued.
        viewModel.viewModelScope.cancel()
        runCurrent()

        val tag = tagRepository.tags.value.single()
        assertEquals("持久标签", tag.name)
        assertEquals(
            listOf(FakeTagRepository.Attachment(noteId, tag.id)),
            tagRepository.attachments.value,
        )
    }

    @Test
    fun `duplicate tag names are not added twice`() = runTest(mainDispatcher) {
        val viewModel = viewModel(FakeNoteRepository(), FakeTagRepository())

        viewModel.addTag("工作")
        viewModel.addTag("  工作  ")
        viewModel.addTag("work")
        viewModel.addTag("WORK")

        viewModel.addTag("Work   Life")
        viewModel.addTag("Work Life")
        viewModel.addTag("字".repeat(41))

        assertEquals(listOf("工作", "work", "Work Life"), viewModel.uiState.value.tags.map { it.name })
    }

    @Test
    fun `removing a pending tag drops it from the editor`() = runTest(mainDispatcher) {
        val viewModel = viewModel(FakeNoteRepository(), FakeTagRepository())
        viewModel.addTag("临时")

        viewModel.removeTag(viewModel.uiState.value.tags.single())

        assertTrue(viewModel.uiState.value.tags.isEmpty())
    }

    @Test
    fun `toggling preview keeps the text and the note id`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val viewModel = viewModel(repository)

        viewModel.onContentChange("预览内容")
        advanceTimeBy(1_100)
        runCurrent()
        val noteId = viewModel.uiState.value.noteId

        viewModel.togglePreview()
        assertTrue(viewModel.uiState.value.isPreview)
        assertEquals("预览内容", viewModel.uiState.value.content)
        assertEquals(noteId, viewModel.uiState.value.noteId)

        viewModel.togglePreview()
        assertEquals("预览内容", viewModel.uiState.value.content)
        assertTrue(!viewModel.uiState.value.isPreview)
    }

    @Test
    fun `deleting stops further writes`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val viewModel = viewModel(repository)

        viewModel.onContentChange("draft")
        advanceTimeBy(1_100)
        runCurrent()
        val writesBefore = repository.writeLog.size

        viewModel.deleteNote()
        advanceTimeBy(100)
        runCurrent()

        viewModel.onContentChange("after delete")
        advanceTimeBy(2_000)
        runCurrent()

        assertEquals("nothing may be written after deletion", writesBefore, repository.writeLog.size)
        assertTrue(viewModel.uiState.value.isDeleted)
    }

    @Test
    fun `deleting with the trash off removes the note outright`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val settings = FakeNoteSettings(trashEnabled = false)
        val viewModel = viewModel(repository, noteSettings = settings)

        viewModel.onContentChange("gone either way")
        advanceTimeBy(1_100)
        runCurrent()

        viewModel.deleteNote()
        advanceTimeBy(100)
        runCurrent()

        assertTrue(viewModel.uiState.value.isDeleted)
        assertEquals("no note is left for the trash to hold", 0, repository.notes.value.size)
    }

    @Test
    fun `a failed delete keeps the editor open and says so`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val viewModel = viewModel(repository)

        viewModel.onContentChange("must not vanish")
        advanceTimeBy(1_100)
        runCurrent()
        val saved = repository.notes.value.single()

        repository.failDeletes = true
        viewModel.deleteNote()
        runCurrent()

        // isDeleted drives the automatic popBackStack: setting it after a failed write would look
        // exactly like a successful delete while the note is still there.
        assertTrue("the screen must not close", !viewModel.uiState.value.isDeleted)
        assertTrue(
            "the failure must be shown",
            viewModel.uiState.value.saveStatus is SaveStatus.Failed,
        )
        assertEquals("the note is untouched", saved, repository.notes.value.single())
    }

    @Test
    fun `deleting a note that was never saved just leaves`() = runTest(mainDispatcher) {
        val repository = FakeNoteRepository()
        val viewModel = viewModel(repository)

        viewModel.deleteNote()
        runCurrent()

        assertTrue(viewModel.uiState.value.isDeleted)
        assertTrue("nothing was ever written", repository.notes.value.isEmpty())
    }
}
