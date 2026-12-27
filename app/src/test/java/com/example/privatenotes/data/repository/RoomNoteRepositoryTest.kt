package com.example.privatenotes.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.privatenotes.data.local.AppDatabase
import com.example.privatenotes.data.local.DeletionMarkerEntity
import com.example.privatenotes.data.local.NoteTagCrossRef
import com.example.privatenotes.data.local.TagEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/**
 * Repository behaviour for deletion, restore and trash expiry.
 *
 * In-memory database, so this exercises schema and transaction logic; encryption is covered on
 * device elsewhere.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomNoteRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: NoteRepository
    private var clock = 1_000_000L

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomNoteRepository(database, TimeSource { clock })
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `trash searches full text literally and restores only matching rows`() = runBlocking {
        val term = "会议%_\\"
        val longBody = "字".repeat(5000) + term
        val first = repository.createNote("", longBody)
        val second = repository.createNote(term, "正文")
        val other = repository.createNote("会议123\\", "")
        val active = repository.createNote(term, "")
        repository.moveToTrashAll(listOf(first, other))
        clock += 10
        repository.moveToTrash(second)

        val results = repository.observeTrashPreviews(" $term ").first()
        assertEquals(listOf(second, first), results.map { it.id })
        assertEquals(longBody.take(2048), results.last().content)
        assertEquals(2, repository.restoreFromTrashAll(results.map { it.id }))
        assertEquals(longBody, repository.findById(first)!!.content)
        assertEquals(listOf(other), repository.observeTrashPreviews("").first().map { it.id })
        assertNull(repository.findById(active)!!.deletedAt)
    }

    @Test
    fun `a new note is stamped with creation and update time`() = runBlocking {
        val id = repository.createNote("t", "c")

        val note = repository.findById(id)
        assertNotNull(note)
        assertEquals(clock, note!!.createdAt)
        assertEquals(clock, note.updatedAt)
        assertNull(note.deletedAt)
    }

    @Test
    fun `deleting moves the note out of the list and into the trash`() = runBlocking {
        val id = repository.createNote("t", "c")

        repository.moveToTrash(id)

        assertTrue(repository.observeActiveNotes().first().isEmpty())
        val trashed = repository.observeTrash().first()
        assertEquals(1, trashed.size)
        assertEquals(id, trashed.single().id)
        assertNotNull(trashed.single().deletedAt)
    }

    @Test
    fun `restoring brings the note back to the list`() = runBlocking {
        val id = repository.createNote("t", "c")
        repository.moveToTrash(id)

        repository.restoreFromTrash(id)

        assertEquals(listOf(id), repository.observeActiveNotes().first().map { it.id })
        assertTrue(repository.observeTrash().first().isEmpty())
        assertNull(repository.findById(id)!!.deletedAt)
    }

    @Test
    fun `a trashed note keeps its content until it is permanently deleted`() = runBlocking {
        val id = repository.createNote("title", "body")
        repository.moveToTrash(id)

        val trashed = repository.findById(id)!!
        assertEquals("title", trashed.title)
        assertEquals("body", trashed.content)
    }

    @Test(expected = IllegalStateException::class)
    fun `a note that is not in the trash cannot be permanently deleted`() = runBlocking {
        val id = repository.createNote("t", "c")

        repository.permanentlyDelete(id)
    }

    @Test
    fun `permanent deletion removes the note and leaves a marker`() = runBlocking {
        val id = repository.createNote("t", "c")
        repository.moveToTrash(id)
        val trashed = repository.findById(id)!!

        repository.permanentlyDelete(id)

        assertNull(repository.findById(id))
        val marker = database.deletionMarkerDao().findByNoteId(id)
        assertNotNull("permanent deletion must leave a tombstone (§5.3)", marker)
        assertEquals(trashed.deletedAt, marker!!.deletedAt)
        assertEquals(trashed.updatedAt, marker.lastKnownUpdatedAt)
        assertEquals(DeletionMarkerEntity.CURRENT_FORMAT_VERSION, marker.schemaVersion)
    }

    @Test
    fun `deletion markers remain backup compatible after database schema upgrades`() = runBlocking {
        val single = repository.createNote("single", "body")
        repository.moveToTrash(single)
        repository.permanentlyDelete(single)
        val batch = repository.createNote("batch", "body")
        repository.deletePermanentlyAll(listOf(batch))
        val expired = repository.createNote("expired", "body")
        repository.moveToTrash(expired)
        clock += NoteRepository.TRASH_RETENTION_MILLIS + 1
        assertEquals(1, repository.purgeExpiredTrash(clock))
        val snapshot = com.example.privatenotes.data.backup.BackupSnapshotReader(database, TimeSource { clock }).read("test")
        val json = com.example.privatenotes.data.backup.BackupJson()
        val restored = json.decode(json.encode(snapshot))
        assertEquals(setOf(single, batch, expired), restored.deletionMarkers.map { it.noteId }.toSet())
        assertTrue(restored.deletionMarkers.all { it.schemaVersion == DeletionMarkerEntity.CURRENT_FORMAT_VERSION })
    }

    @Test
    fun `previews search the entire body but return only a prefix and active tags`() = runBlocking {
        val body = "甲".repeat(50_000) + "末尾_%"
        val id = repository.createNote("长文", body)
        repository.createNote("不匹配", "末尾ab")
        val tag = TagEntity("tag", "使用中", 1, 1)
        val tags = database.tagDao()
        tags.insert(tag)
        tags.insert(TagEntity("unused", "未使用", 1, 1))
        tags.attach(NoteTagCrossRef(id, tag.id))
        val row = repository.observePreviews("末尾_%", null).first().single()
        assertEquals(body.take(2048), row.note.content)
        assertEquals(listOf(tag), row.tags)
        assertEquals(listOf(tag), repository.observeActiveTags().first())
        assertEquals(body, repository.observeNotes("末尾_%", tag.id).first().single().note.content)
        repository.moveToTrash(id)
        assertTrue(repository.observeActiveTags().first().isEmpty())
        repository.restoreFromTrash(id)
        assertEquals(listOf(tag), repository.observeActiveTags().first())
    }

    @Test
    fun `batch undo skips older trash and survives bind limits and clock rollback`() = runBlocking {
        val old = repository.createNote("old", "")
        repository.moveToTrash(old)
        val original = repository.findById(old)
        val first = repository.createNote("first", "")
        clock += 10
        val second = repository.createNote("second", "")
        val latest = clock
        clock = 1
        val ids = listOf(old, first) + List(1100) { "gone-$it" } + listOf(first, second)
        val moved = repository.moveToTrashAll(ids)
        assertEquals(listOf(first, second), moved)
        assertEquals(latest + 1, repository.findById(second)!!.deletedAt)
        assertEquals(2, repository.restoreFromTrashAll(moved))
        assertEquals(0, repository.restoreFromTrashAll(moved))
        assertEquals(latest + 2, repository.findById(second)!!.updatedAt)
        assertEquals(original, repository.findById(old))
        assertEquals(moved, repository.deletePermanentlyAll(ids))
        assertEquals(original, repository.findById(old))
    }

    @Test
    fun `batch trash removes every picked note at once`() = runBlocking {
        val first = repository.createNote("one", "body")
        val second = repository.createNote("two", "body")
        val kept = repository.createNote("kept", "body")

        repository.moveToTrashAll(listOf(first, second))

        // findById still returns trashed rows; "out of the list" means the active query, as in
        // the single-note delete test.
        assertEquals(listOf(kept), repository.observeActiveNotes().first().map { it.id })
        assertEquals(
            "both picked notes are in the trash",
            setOf(first, second),
            repository.observeTrash().first().map { it.id }.toSet(),
        )
    }

    @Test
    fun `batch permanent deletion leaves one marker per note`() = runBlocking {
        val first = repository.createNote("one", "body")
        val second = repository.createNote("two", "body")

        repository.deletePermanentlyAll(listOf(first, second))

        assertNull(repository.findById(first))
        assertNull(repository.findById(second))
        assertNotNull(database.deletionMarkerDao().findByNoteId(first))
        assertNotNull(database.deletionMarkerDao().findByNoteId(second))
    }

    @Test
    fun `expired trash is purged with markers while recent trash survives`() = runBlocking {
        val oldId = repository.createNote("old", "body")
        repository.moveToTrash(oldId)
        val oldDeletedAt = repository.findById(oldId)!!.deletedAt!!

        // The second note is deleted a full day later, so only the first crosses the window.
        clock += TimeUnit.DAYS.toMillis(1)
        val freshId = repository.createNote("fresh", "body")
        repository.moveToTrash(freshId)

        // One millisecond past the first note's window; the second is still a day away.
        clock = oldDeletedAt + NoteRepository.TRASH_RETENTION_MILLIS + 1

        val purged = repository.purgeExpiredTrash(clock)

        assertTrue("the note past the window is purged", repository.findById(oldId) == null)
        assertNotNull("the purged note leaves a marker", database.deletionMarkerDao().findByNoteId(oldId))
        assertNotNull("the recent note is untouched", repository.findById(freshId))
        assertTrue(purged >= 1)
    }

    @Test
    fun `a note just inside the window is not purged`() = runBlocking {
        val id = repository.createNote("t", "c")
        repository.moveToTrash(id)

        clock += NoteRepository.TRASH_RETENTION_MILLIS - 1
        repository.purgeExpiredTrash(clock)

        assertNotNull(repository.findById(id))
    }

    @Test
    fun `updating a note bumps updatedAt strictly`() = runBlocking {
        val id = repository.createNote("t", "c")
        val created = repository.findById(id)!!

        // A frozen clock must still move the timestamp forward, otherwise §9.5 cannot tell
        // which of two edits is newer.
        repository.updateNote(id, "t2", "c2")
        val first = repository.findById(id)!!
        repository.updateNote(id, "t3", "c3")
        val second = repository.findById(id)!!

        assertTrue(first.updatedAt > created.updatedAt)
        assertTrue(second.updatedAt > first.updatedAt)
        assertEquals("t3", second.title)
    }

    @Test
    fun `updating a trashed note reports failure without resurrecting it`() = runBlocking {
        val id = repository.createNote("t", "c")
        repository.moveToTrash(id)

        assertThrows(IllegalStateException::class.java) {
            runBlocking { repository.updateNote(id, "resurrected", "body") }
        }

        val note = repository.findById(id)!!
        assertEquals("t", note.title)
        assertTrue(note.deletedAt != null)
    }

    @Test
    fun `updating a missing note reports failure instead of creating one`() = runBlocking {
        assertThrows(IllegalStateException::class.java) {
            runBlocking { repository.updateNote("missing-id", "t", "c") }
        }

        assertNull(repository.findById("missing-id"))
        assertEquals(0, repository.activeNoteCount())
    }

    @Test
    fun `search finds notes by title and body but ignores the trash`() = runBlocking {
        val byTitle = repository.createNote("Groceries", "milk, eggs")
        val byBody = repository.createNote("Ideas", "write about groceries")
        val trashed = repository.createNote("Old groceries", "gone")
        repository.moveToTrash(trashed)

        val results = repository.search("groceries").first().map { it.id }.toSet()

        assertEquals("search covers title and body, case-insensitively", setOf(byTitle, byBody), results)
        assertFalse("notes in the trash must not surface in the list", results.contains(trashed))
    }

    @Test
    fun `the trash list is ordered by deletion time, newest first`() = runBlocking {
        val first = repository.createNote("a", "1")
        clock += 1_000
        val second = repository.createNote("b", "2")
        repository.moveToTrash(first)
        clock += 1_000
        repository.moveToTrash(second)

        assertEquals(listOf(second, first), repository.observeTrash().first().map { it.id })
    }
}
