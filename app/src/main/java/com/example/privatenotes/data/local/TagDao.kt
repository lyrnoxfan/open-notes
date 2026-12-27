package com.example.privatenotes.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class TagUsage(val id: String, val name: String, val noteCount: Int)

@Dao
interface TagDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(tag: TagEntity): Long

    @Update
    suspend fun update(tag: TagEntity)

    @Query("SELECT * FROM tags WHERE id = :id")
    suspend fun findById(id: String): TagEntity?

    @Query("SELECT * FROM tags WHERE name = :name")
    suspend fun findByName(name: String): TagEntity?

    @Query("SELECT * FROM tags ORDER BY name ASC")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("""
        SELECT * FROM tags WHERE EXISTS (
            SELECT 1 FROM note_tag_refs refs JOIN notes ON notes.id = refs.noteId
            WHERE refs.tagId = tags.id AND notes.deletedAt IS NULL
        ) ORDER BY name ASC
    """)
    fun observeActiveTags(): Flow<List<TagEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun attach(crossRef: NoteTagCrossRef)

    @Query("DELETE FROM note_tag_refs WHERE noteId = :noteId AND tagId = :tagId")
    suspend fun detach(noteId: String, tagId: String)

    @Query("SELECT tagId FROM note_tag_refs WHERE noteId = :noteId")
    suspend fun tagIdsForNote(noteId: String): List<String>

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun delete(id: String): Int

    @Query("SELECT * FROM tags WHERE id IN (:ids) ORDER BY name ASC")
    suspend fun findByIds(ids: List<String>): List<TagEntity>

    /** Count every attachment, including those restored with a trashed note. */
    @Query("""
        SELECT tags.id, tags.name, COUNT(refs.noteId) AS noteCount
        FROM tags LEFT JOIN note_tag_refs AS refs ON refs.tagId = tags.id
        GROUP BY tags.id, tags.name
        ORDER BY tags.name ASC
    """)
    fun observeUsage(): Flow<List<TagUsage>>

    @Query("SELECT COUNT(*) FROM note_tag_refs WHERE tagId = :tagId")
    suspend fun usageCount(tagId: String): Int

    @Query("SELECT * FROM tags ORDER BY name ASC")
    suspend fun findAll(): List<TagEntity>

    @Query("SELECT noteId FROM note_tag_refs WHERE tagId = :tagId")
    suspend fun noteIdsForTag(tagId: String): List<String>
}
