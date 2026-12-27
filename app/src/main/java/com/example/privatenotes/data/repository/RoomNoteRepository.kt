package com.example.privatenotes.data.repository

import androidx.room.withTransaction
import com.example.privatenotes.data.local.AppDatabase
import com.example.privatenotes.data.local.DeletionMarkerEntity
import com.example.privatenotes.data.local.NoteEntity
import com.example.privatenotes.data.local.NoteWithTags
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.UUID

// Leave room for timestamp parameters on SQLite builds with the 999-bind limit.
private const val BATCH_SIZE = 900

/** Room-backed [NoteRepository]. */
class RoomNoteRepository(
    private val database: AppDatabase,
    private val timeSource: TimeSource = TimeSource.System,
) : NoteRepository {

    private val noteDao = database.noteDao()
    private val markerDao = database.deletionMarkerDao()

    override fun observeActiveNotes(): Flow<List<NoteEntity>> = noteDao.observeActive()

    override fun observeTrash(): Flow<List<NoteEntity>> = noteDao.observeTrash()

    override fun observeTrashPreviews(term: String) =
        noteDao.observeTrashPreviews(LikePattern.escape(term.trim()))

    override fun observeNotes(term: String, tagId: String?): Flow<List<NoteWithTags>> =
        noteDao.observeNotesWithTags(LikePattern.escape(term.trim()), tagId)

    override fun observePreviews(term: String, tagId: String?) =
        noteDao.observePreviews(LikePattern.escape(term.trim()), tagId)

    override fun observeActiveTags() = database.tagDao().observeActiveTags().distinctUntilChanged()

    override fun search(term: String): Flow<List<NoteEntity>> =
        noteDao.search(LikePattern.escape(term))

    override suspend fun findById(id: String): NoteEntity? = noteDao.findById(id)

    override suspend fun createNote(title: String, content: String): String {
        val now = timeSource.nowMillis()
        val id = UUID.randomUUID().toString()
        noteDao.insert(
            NoteEntity(
                id = id,
                title = title,
                content = content,
                createdAt = now,
                updatedAt = now,
            ),
        )
        return id
    }

    override suspend fun updateNote(id: String, title: String, content: String) {
        // The note may have been deleted while an editor still held unsaved input; a stale
        // write must not resurrect it.
        if (noteDao.updateActive(id, title, content, timeSource.nowMillis()) == 0) {
            throw IllegalStateException("笔记已被删除，无法保存；当前输入仍保留在编辑器中")
        }
    }

    override suspend fun moveToTrash(id: String) {
        moveToTrashAll(listOf(id))
    }

    override suspend fun moveToTrashAll(ids: List<String>): List<String> = database.withTransaction {
        val now = timeSource.nowMillis()
        ids.distinct().chunked(BATCH_SIZE).flatMap { batch ->
            val active = noteDao.activeStamps(batch).map { it.id }
            if (active.isNotEmpty()) noteDao.trashBatch(active, now)
            active
        }
    }

    override suspend fun restoreFromTrash(id: String) {
        restoreFromTrashAll(listOf(id))
    }

    override suspend fun restoreFromTrashAll(ids: List<String>): Int = database.withTransaction {
        val now = timeSource.nowMillis()
        ids.chunked(BATCH_SIZE).sumOf { noteDao.restoreBatch(it, now) }
    }

    override suspend fun deletePermanentlyAll(ids: List<String>): List<String> = database.withTransaction {
        val now = timeSource.nowMillis()
        ids.distinct().chunked(BATCH_SIZE).flatMap { batch ->
            noteDao.activeStamps(batch).map { note ->
                markerDao.insert(
                    DeletionMarkerEntity(
                        noteId = note.id,
                        deletedAt = maxOf(now, note.updatedAt + 1),
                        lastKnownUpdatedAt = note.updatedAt,
                        schemaVersion = DeletionMarkerEntity.CURRENT_FORMAT_VERSION,
                    ),
                )
                noteDao.deleteById(note.id)
                note.id
            }
        }
    }

    override suspend fun permanentlyDelete(id: String) {
        database.withTransaction {
            val note = noteDao.findStamp(id) ?: return@withTransaction
            if (note.deletedAt == null) {
                throw IllegalStateException("Only a trashed note can be permanently deleted")
            }
            markerDao.insert(
                DeletionMarkerEntity(
                    noteId = note.id,
                    deletedAt = note.deletedAt,
                    lastKnownUpdatedAt = note.updatedAt,
                    schemaVersion = DeletionMarkerEntity.CURRENT_FORMAT_VERSION,
                ),
            )
            noteDao.deleteById(id)
        }
    }

    override suspend fun purgeExpiredTrash(nowMillis: Long): Int {
        val cutoff = nowMillis - NoteRepository.TRASH_RETENTION_MILLIS
        var purged = 0
        database.withTransaction {
            val expired = noteDao.findExpiredTrash(cutoff)
            for (note in expired) {
                val deletedAt = note.deletedAt ?: continue
                markerDao.insert(
                    DeletionMarkerEntity(
                        noteId = note.id,
                        deletedAt = deletedAt,
                        lastKnownUpdatedAt = note.updatedAt,
                        schemaVersion = DeletionMarkerEntity.CURRENT_FORMAT_VERSION,
                    ),
                )
                noteDao.deleteById(note.id)
                purged++
            }
        }
        return purged
    }

    override suspend fun activeNoteCount(): Int = noteDao.countActive()
}
