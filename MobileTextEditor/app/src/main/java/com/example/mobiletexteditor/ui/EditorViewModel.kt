package com.example.mobiletexteditor.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.mobiletexteditor.autosave.AutosaveManager
import com.example.mobiletexteditor.data.AppDatabase
import com.example.mobiletexteditor.data.FileEntity
import com.example.mobiletexteditor.data.VersionEntity
import com.example.mobiletexteditor.editor.FileManager
import com.example.mobiletexteditor.editor.UndoRedoManager
import com.example.mobiletexteditor.versioncontrol.DeltaManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class FileType { KOTLIN, MARKDOWN, PLAIN }

data class EditorUiState(
    val bufferText: String = "",
    val displayName: String = "untitled",
    val isReadOnly: Boolean = false,
    val wordWrapEnabled: Boolean = true,
    val fileType: FileType = FileType.PLAIN,
    val recoveryAvailable: Boolean = false,
    val versionHistory: List<VersionEntity> = emptyList(),
    val hasActiveFile: Boolean = false,
    val errorMessage: String? = null,
    val isSearchVisible: Boolean = false,
    val searchQuery: String = "",
    val matchCount: Int = 0,
    val currentMatchIndex: Int = -1
)

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val fileManager = FileManager(application)
    private val undoRedo = UndoRedoManager()
    private val autosave = AutosaveManager(application)
    private val deltaManager = DeltaManager(db.versionDao(), db.fileDao())

    private var activeUri: Uri? = null
    private var activeFileId: Long? = null

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    val recentFiles = db.fileDao().recentFiles()

    init {
        _uiState.value = _uiState.value.copy(recoveryAvailable = autosave.hasRecoverableSession())
        startAutosave()
    }

    private fun startAutosave() {
        autosave.start(viewModelScope, activeFileId) { _uiState.value.bufferText }
    }

    fun restoreFromCrash() {
        val recovered = autosave.readRecoveredText()
        undoRedo.initialize(recovered)
        _uiState.value = _uiState.value.copy(bufferText = recovered, recoveryAvailable = false)
    }

    fun dismissRecovery() {
        autosave.clearRecoverySession()
        _uiState.value = _uiState.value.copy(recoveryAvailable = false)
    }

    fun newFile() {
        activeUri = null
        activeFileId = null
        undoRedo.initialize("")
        _uiState.value = EditorUiState(bufferText = "", displayName = "untitled", hasActiveFile = false)
    }

    fun openFile(uri: Uri) {
        viewModelScope.launch {
            val name = fileManager.displayNameOf(uri)
            if (!fileManager.isSupportedFile(name)) {
                val supported = FileManager.SUPPORTED_EXTENSIONS.joinToString(", ") { ".$it" }
                _uiState.value = _uiState.value.copy(
                    errorMessage = "\"$name\" isn't a supported file type. Supported: $supported"
                )
                return@launch
            }

            fileManager.takePersistablePermission(uri)
            val text = fileManager.readText(uri)
            activeUri = uri

            val fileEntity = FileEntity(displayName = name, uriString = uri.toString())
            val fileId = db.fileDao().insert(fileEntity)
            activeFileId = fileId
            deltaManager.createBaseVersion(fileId, text)

            undoRedo.initialize(text)
            _uiState.value = _uiState.value.copy(
                bufferText = text,
                displayName = name,
                fileType = inferFileType(name),
                versionHistory = deltaManager.history(fileId),
                hasActiveFile = true
            )
        }
    }

    fun onTextChanged(newText: String) {
        if (_uiState.value.isReadOnly) return
        undoRedo.recordEdit(newText)
        _uiState.value = _uiState.value.copy(bufferText = newText)
    }

    fun undo() {
        _uiState.value = _uiState.value.copy(bufferText = undoRedo.undo())
    }

    fun redo() {
        _uiState.value = _uiState.value.copy(bufferText = undoRedo.redo())
    }

    fun toggleWordWrap() {
        _uiState.value = _uiState.value.copy(wordWrapEnabled = !_uiState.value.wordWrapEnabled)
    }

    fun setReadOnly(readOnly: Boolean) {
        val fileId = activeFileId ?: return
        viewModelScope.launch {
            db.fileDao().setReadOnly(fileId, readOnly)
            _uiState.value = _uiState.value.copy(isReadOnly = readOnly)
        }
    }

    /** Save = write to disk (SAF) AND record a new delta version (no duplication). */
    fun save(label: String? = null) {
        val uri = activeUri ?: return
        val fileId = activeFileId ?: return
        viewModelScope.launch {
            try {
                fileManager.writeText(uri, _uiState.value.bufferText)
                deltaManager.saveNewVersion(fileId, _uiState.value.bufferText, label)
                _uiState.value = _uiState.value.copy(
                    versionHistory = deltaManager.history(fileId),
                    errorMessage = null
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(errorMessage = "Save failed: ${e.message}")
            }
        }
    }

    fun saveAs(newUri: Uri) {
        viewModelScope.launch {
            try {
                // Write FIRST — this is the part that actually matters.
                fileManager.writeText(newUri, _uiState.value.bufferText)

                // Persisting the permission is a "nice to have" for reopening later.
                // Some providers (e.g. Downloads) reject this — don't let it block the save.
                try {
                    fileManager.takePersistablePermission(newUri)
                } catch (permissionError: Exception) {
                    // Ignored on purpose — the write above already succeeded.
                }

                activeUri = newUri
                val name = fileManager.displayNameOf(newUri)
                val fileEntity = FileEntity(displayName = name, uriString = newUri.toString())
                val fileId = db.fileDao().insert(fileEntity)
                activeFileId = fileId
                deltaManager.createBaseVersion(fileId, _uiState.value.bufferText)
                _uiState.value = _uiState.value.copy(
                    displayName = name,
                    fileType = inferFileType(name),
                    versionHistory = deltaManager.history(fileId),
                    hasActiveFile = true,
                    errorMessage = null
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(errorMessage = "Save As failed: ${e.message}")
            }
        }
    }

    fun dismissError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    fun toggleSearch() {
        _uiState.value = _uiState.value.copy(isSearchVisible = !_uiState.value.isSearchVisible)
    }

    private fun findAllMatches(text: String, query: String): List<IntRange> {
        if (query.isEmpty()) return emptyList()
        val matches = mutableListOf<IntRange>()
        var index = text.indexOf(query)
        while (index != -1) {
            matches.add(index until index + query.length)
            index = text.indexOf(query, index + 1)
        }
        return matches
    }

    fun updateSearchQuery(query: String) {
        val matches = findAllMatches(_uiState.value.bufferText, query)
        _uiState.value = _uiState.value.copy(
            searchQuery = query,
            matchCount = matches.size,
            currentMatchIndex = if (matches.isEmpty()) -1 else 0
        )
    }

    fun findNext() {
        val matches = findAllMatches(_uiState.value.bufferText, _uiState.value.searchQuery)
        if (matches.isEmpty()) return
        val next = (_uiState.value.currentMatchIndex + 1) % matches.size
        _uiState.value = _uiState.value.copy(currentMatchIndex = next, matchCount = matches.size)
    }

    fun findPrevious() {
        val matches = findAllMatches(_uiState.value.bufferText, _uiState.value.searchQuery)
        if (matches.isEmpty()) return
        val idx = _uiState.value.currentMatchIndex
        val prev = if (idx <= 0) matches.size - 1 else idx - 1
        _uiState.value = _uiState.value.copy(currentMatchIndex = prev, matchCount = matches.size)
    }

    fun replaceCurrent(replacement: String) {
        val query = _uiState.value.searchQuery
        if (query.isEmpty()) return
        val matches = findAllMatches(_uiState.value.bufferText, query)
        val idx = _uiState.value.currentMatchIndex
        if (idx !in matches.indices) return
        val newText = _uiState.value.bufferText.replaceRange(matches[idx].first, matches[idx].last + 1, replacement)
        onTextChanged(newText)
        val newMatches = findAllMatches(newText, query)
        _uiState.value = _uiState.value.copy(
            matchCount = newMatches.size,
            currentMatchIndex = if (newMatches.isEmpty()) -1 else idx.coerceAtMost(newMatches.size - 1)
        )
    }

    fun replaceAll(replacement: String) {
        val query = _uiState.value.searchQuery
        if (query.isEmpty()) return
        onTextChanged(_uiState.value.bufferText.replace(query, replacement))
        _uiState.value = _uiState.value.copy(matchCount = 0, currentMatchIndex = -1)
    }

    fun rollbackTo(versionNumber: Int) {
        val fileId = activeFileId ?: return
        viewModelScope.launch {
            val restored = deltaManager.rollbackTo(fileId, versionNumber)
            undoRedo.initialize(restored)
            _uiState.value = _uiState.value.copy(
                bufferText = restored,
                versionHistory = deltaManager.history(fileId)
            )
        }
    }

    suspend fun diffBetween(fromVersion: Int, toVersion: Int): List<String> {
        val fileId = activeFileId ?: return emptyList()
        return deltaManager.diffBetween(fileId, fromVersion, toVersion)
    }

    private fun inferFileType(name: String): FileType = when {
        name.endsWith(".kt") || name.endsWith(".kts") -> FileType.KOTLIN
        name.endsWith(".md") || name.endsWith(".markdown") -> FileType.MARKDOWN
        else -> FileType.PLAIN
    }

    override fun onCleared() {
        autosave.stop()
        super.onCleared()
    }
}
