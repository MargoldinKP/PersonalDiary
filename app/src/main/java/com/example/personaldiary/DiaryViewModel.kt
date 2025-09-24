package com.example.personaldiary

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.personaldiary.data.DiaryDatabase
import com.example.personaldiary.data.DiaryRepository
import com.example.personaldiary.data.DiaryRepository.Companion.NO_TAGS_SENTINEL
import com.example.personaldiary.data.NoteEntity
import com.example.personaldiary.data.TagEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class UiState(
    val notes: List<NoteEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val selectedTags: Set<String> = emptySet(),
    val editorNoteId: Long? = null,
    val editorContent: String = "",
    val editorTags: String = ""
)

class DiaryViewModel(private val repository: DiaryRepository) : ViewModel() {
    private val selectedTags = MutableStateFlow<Set<String>>(emptySet())

    private val notesFlow = selectedTags
        .flatMapLatest { tags -> repository.observeNotesFilteredByTags(tags.toList()) }

    val uiState: StateFlow<UiState> = combine(
        notesFlow,
        repository.observeUsedTags(),
        selectedTags
    ) { notes, tags, selected ->
        UiState(
            notes = notes,
            tags = tags,
            selectedTags = selected
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun toggleTag(tagName: String) {
        // Special handling for sentinel: allow toggling off when it's the only one
        if (tagName == NO_TAGS_SENTINEL) {
            val current = selectedTags.value
            selectedTags.value = if (current.size == 1 && current.contains(NO_TAGS_SENTINEL)) {
                emptySet()
            } else {
                setOf(NO_TAGS_SENTINEL)
            }
            return
        }

        val next = selectedTags.value.toMutableSet()
        if (next.contains(tagName)) next.remove(tagName) else next.add(tagName)
        // Ensure exclusivity with sentinel
        next.remove(NO_TAGS_SENTINEL)
        selectedTags.value = next
    }

    fun toggleNoTags() = toggleTag(NO_TAGS_SENTINEL)

    fun startEditing(note: NoteEntity?) {
        val tags = "" // tags can be loaded if needed; keeping simple input field
        uiState.value.let {
            _setEditor(
                id = note?.id,
                content = note?.content ?: "",
                tags = tags
            )
        }
    }

    private val _editorState = MutableStateFlow(Triple<Long?, String, String>(null, "", ""))
    private fun _setEditor(id: Long?, content: String, tags: String) {
        _editorState.value = Triple(id, content, tags)
    }

    fun updateEditorContent(text: String) {
        val (id, _, tags) = _editorState.value
        _editorState.value = Triple(id, text, tags)
    }

    fun updateEditorTags(text: String) {
        val (id, content, _) = _editorState.value
        _editorState.value = Triple(id, content, text)
    }

    fun saveEditor(onDone: () -> Unit) {
        val (id, content, tagsText) = _editorState.value
        val tags = tagsText.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        viewModelScope.launch {
            repository.createOrUpdateNote(id, content, tags)
            onDone()
        }
    }

    fun deleteNote(noteId: Long) {
        viewModelScope.launch { repository.deleteNote(noteId) }
    }

    fun saveNote(id: Long?, content: String, tags: List<String>, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.createOrUpdateNote(id, content, tags)
            onDone()
        }
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val db = DiaryDatabase.get(context)
                val repo = DiaryRepository(db.noteDao(), db.tagDao())
                @Suppress("UNCHECKED_CAST")
                return DiaryViewModel(repo) as T
            }
        }
    }

    fun loadTagsForNote(noteId: Long, onLoaded: (List<TagEntity>) -> Unit) {
        viewModelScope.launch {
            val tags = repository.getNoteTags(noteId)
            onLoaded(tags)
        }
    }
}


