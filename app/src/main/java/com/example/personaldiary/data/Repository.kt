package com.example.personaldiary.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant

class DiaryRepository(
    private val noteDao: NoteDao,
    private val tagDao: TagDao
) {
    fun observeAllNotes(): Flow<List<NoteWithTags>> {
        return noteDao.observeNotesOrdered().combine(tagDao.observeTagsUsed()) { notes, _ -> notes }
            .map { notes ->
                // Tags will be loaded on demand via query below when filtering; for main list, show empty until needed
                notes.map { NoteWithTags(it.id, it.content, it.updatedAt, emptyList()) }
            }
    }

    fun observeNotesFilteredByTags(selectedTags: List<String>): Flow<List<NoteEntity>> {
        return if (selectedTags.isEmpty()) {
            noteDao.observeNotesOrdered()
        } else if (selectedTags.size == 1 && selectedTags.first() == NO_TAGS_SENTINEL) {
            noteDao.observeNotesWithoutTags()
        } else {
            tagDao.observeNotesByAllTags(selectedTags, selectedTags.size)
        }
    }

    fun observeUsedTags(): Flow<List<TagEntity>> = tagDao.observeTagsUsed()

    suspend fun createOrUpdateNote(
        id: Long?,
        content: String,
        tags: List<String>
    ): Long {
        val note = NoteEntity(id = id ?: 0, content = content, updatedAt = Instant.now().toEpochMilli())
        val noteId = if (id == null || id == 0L) noteDao.insertNote(note) else {
            noteDao.updateNote(note)
            id
        }

        noteDao.clearTagsForNote(noteId)
        val tagIds = tags.mapNotNull { name ->
            val existing = tagDao.getTagByName(name)
            val tagId = existing?.id ?: run {
                val newId = tagDao.insertTag(TagEntity(name = name))
                if (newId == -1L) tagDao.getTagByName(name)?.id else newId
            }
            tagId
        }
        val refs = tagIds.map { tagId -> NoteTagCrossRef(noteId = noteId, tagId = tagId) }
        noteDao.insertNoteTagCrossRefs(refs)
        return noteId
    }

    suspend fun deleteNote(noteId: Long) {
        noteDao.deleteNote(NoteEntity(id = noteId, content = "", updatedAt = Instant.now().toEpochMilli()))
    }

    suspend fun getNoteTags(noteId: Long): List<TagEntity> = tagDao.getTagsForNote(noteId)

    companion object {
        const val NO_TAGS_SENTINEL = "__NO_TAGS__"
    }
}


