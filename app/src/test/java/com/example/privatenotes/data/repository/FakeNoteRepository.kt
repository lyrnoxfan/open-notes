package com.example.privatenotes.data.repository

import com.example.privatenotes.data.local.NoteEntity
import com.example.privatenotes.data.local.NoteWithTags
import com.example.privatenotes.data.local.TagEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf

/**
 * In-memory [NoteRepository] for editor tests.
 *
 * It can stall a write on demand, which is how the "older save must not overwrite newer text"
 * case gets exercised without depending on a real database timing.
 */
class FakeNoteRepository : NoteRepository {

    val notes = MutableStateFlow<List<NoteEntity>>(emptyList())

    /** Every content value written, in order, so ordering can be asserted. */
    val writeLog = mutableListOf<String>()

    var failWrites: Boolean = false
    var failDeletes: Boolean = false
    var slowUpdateMillis: Long = 0
    var slowCreateMillis: Long = 0
    var slowLoadMillis: Long = 0
    var createCount: Int = 0

    private var nextId = 0

    override fun observeActiveNotes(): Flow<List<NoteEntity>> = notes.map { rows -> rows.filter { it.deletedAt == null } }

    override fun observeTrash(): Flow<List<NoteEntity>> = notes.map { rows -> rows.filter { it.deletedAt != null } }

    override fun observeTrashPreviews(term: String) = observeTrash().map { rows ->
        rows.filter { it.title.contains(term, true) || it.content.contains(term, true) }
    }

    override fun observeNotes(term: String, tagId: String?): Flow<List<NoteWithTags>> =
        observeActiveNotes().map { list -> list.map { NoteWithTags(it, emptyList()) } }

    override fun observePreviews(term: String, tagId: String?) = observeNotes(term, tagId)

    override fun observeActiveTags(): Flow<List<TagEntity>> = flowOf(emptyList())

    override fun search(term: String): Flow<List<NoteEntity>> = notes

    override suspend fun findById(id: String): NoteEntity? {
        if (slowLoadMillis > 0) delay(slowLoadMillis)
        return notes.value.find { it.id == id }
    }

    override suspend fun createNote(title: String, content: String): String {
        if (slowCreateMillis > 0) delay(slowCreateMillis)
        if (failWrites) throw IllegalStateException("create failed")
        val id = "note-${nextId++}"
        createCount++
        writeLog += content
        notes.value = notes.value + NoteEntity(
            id = id,
            title = title,
            content = content,
            createdAt = 1L,
            updatedAt = 1L,
        )
        return id
    }

    override suspend fun updateNote(id: String, title: String, content: String) {
        if (slowUpdateMillis > 0) {
            val stall = slowUpdateMillis
            slowUpdateMillis = 0
            delay(stall)
        }
        if (failWrites) throw IllegalStateException("update failed")
        if (notes.value.none { it.id == id && it.deletedAt == null }) throw IllegalStateException("deleted note")
        writeLog += content
        notes.value = notes.value.map {
            if (it.id == id) it.copy(title = title, content = content, updatedAt = it.updatedAt + 1) else it
        }
    }

    override suspend fun moveToTrash(id: String) {
        if (failDeletes) throw IllegalStateException("delete failed")
        notes.value = notes.value.map { if (it.id == id) it.copy(deletedAt = it.updatedAt + 1, updatedAt = it.updatedAt + 1) else it }
    }

    override suspend fun moveToTrashAll(ids: List<String>): List<String> {
        if (failDeletes) throw IllegalStateException("delete failed")
        val active = notes.value.filter { it.id in ids && it.deletedAt == null }.map { it.id }
        active.forEach { moveToTrash(it) }
        return active
    }

    override suspend fun restoreFromTrash(id: String) {
        notes.value = notes.value.map { if (it.id == id) it.copy(deletedAt = null, updatedAt = it.updatedAt + 1) else it }
    }

    override suspend fun restoreFromTrashAll(ids: List<String>): Int {
        val trash = notes.value.filter { it.id in ids && it.deletedAt != null }
        trash.forEach { restoreFromTrash(it.id) }
        return trash.size
    }

    override suspend fun permanentlyDelete(id: String) {
        if (failDeletes) throw IllegalStateException("delete failed")
        notes.value = notes.value.filterNot { it.id == id }
    }

    override suspend fun deletePermanentlyAll(ids: List<String>): List<String> {
        if (failDeletes) throw IllegalStateException("delete failed")
        val active = notes.value.filter { it.id in ids && it.deletedAt == null }.map { it.id }
        active.forEach { permanentlyDelete(it) }
        return active
    }

    override suspend fun purgeExpiredTrash(nowMillis: Long): Int = 0

    override suspend fun activeNoteCount(): Int = notes.value.size
}
