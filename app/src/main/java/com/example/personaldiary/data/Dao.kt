package com.example.personaldiary.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity): Long

    @Update
    suspend fun updateNote(note: NoteEntity)

    @Delete
    suspend fun deleteNote(note: NoteEntity)

    @Transaction
    @Query(
        """
        SELECT n.id, n.content, n.updatedAt FROM notes n
        ORDER BY n.updatedAt DESC
        """
    )
    fun observeNotesOrdered(): Flow<List<NoteEntity>>

    @Transaction
    @Query(
        """
        SELECT n.id, n.content, n.updatedAt FROM notes n
        LEFT JOIN note_tags nt ON nt.noteId = n.id
        WHERE nt.noteId IS NULL
        ORDER BY n.updatedAt DESC
        """
    )
    fun observeNotesWithoutTags(): Flow<List<NoteEntity>>

    @Query("DELETE FROM note_tags WHERE noteId = :noteId")
    suspend fun clearTagsForNote(noteId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNoteTagCrossRefs(refs: List<NoteTagCrossRef>)
}

@Dao
interface TagDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity): Long

    @Query("SELECT * FROM tags WHERE name = :name LIMIT 1")
    suspend fun getTagByName(name: String): TagEntity?

    @Query(
        """
        SELECT t.* FROM tags t
        WHERE EXISTS(
            SELECT 1 FROM note_tags nt WHERE nt.tagId = t.id
        )
        ORDER BY t.name COLLATE NOCASE
        """
    )
    fun observeTagsUsed(): Flow<List<TagEntity>>

    @Query(
        """
        SELECT n.id, n.content, n.updatedAt FROM notes n
        INNER JOIN note_tags nt ON nt.noteId = n.id
        INNER JOIN tags t ON t.id = nt.tagId
        WHERE t.name IN (:tagNames)
        GROUP BY n.id
        HAVING COUNT(DISTINCT t.name) = :requiredCount
        ORDER BY n.updatedAt DESC
        """
    )
    fun observeNotesByAllTags(tagNames: List<String>, requiredCount: Int): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT t.* FROM tags t
        INNER JOIN note_tags nt ON nt.tagId = t.id
        WHERE nt.noteId = :noteId
        ORDER BY t.name COLLATE NOCASE
        """
    )
    suspend fun getTagsForNote(noteId: Long): List<TagEntity>
}


