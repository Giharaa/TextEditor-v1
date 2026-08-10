package com.example.mobiletexteditor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import com.example.mobiletexteditor.highlighting.KotlinHighlighter
import com.example.mobiletexteditor.highlighting.MarkdownHighlighter


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onOpenFileRequested: () -> Unit,
    onSaveAsRequested: () -> Unit,
    onShowVersionHistory: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val recentFiles by viewModel.recentFiles.collectAsState(initial = emptyList())
    var sidebarOpen by remember { mutableStateOf(false) }
    var showSaveLabelDialog by remember { mutableStateOf(false) }
    var saveLabelInput by remember { mutableStateOf("") }

    if (uiState.recoveryAvailable) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissRecovery() },
            title = { Text("Recover unsaved changes?") },
            text = { Text("It looks like the app closed unexpectedly. Restore the last autosaved buffer?") },
            confirmButton = {
                TextButton(onClick = { viewModel.restoreFromCrash() }) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissRecovery() }) { Text("Discard") }
            }
        )
    }

    uiState.errorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissError() },
            title = { Text("Error") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissError() }) { Text("OK") }
            }
        )
    }
    if (showSaveLabelDialog) {
        AlertDialog(
            onDismissRequest = { showSaveLabelDialog = false },
            title = { Text("Save version") },
            text = {
                Column {
                    Text("Optionally name this snapshot (leave blank for an unnamed version):")
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = saveLabelInput,
                        onValueChange = { saveLabelInput = it },
                        label = { Text("Version name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.save(label = saveLabelInput.trim().ifBlank { null })
                    showSaveLabelDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveLabelDialog = false }) { Text("Cancel") }
            }
        )
    }

    var overflowMenuOpen by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(uiState.displayName + if (uiState.isReadOnly) "  (read-only)" else "") },
                navigationIcon = {
                    IconButton(onClick = { sidebarOpen = !sidebarOpen }) {
                        Icon(Icons.Filled.Menu, contentDescription = "Files")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.toggleSearch() }) {
                        Icon(Icons.Filled.Search, contentDescription = "Search")
                    }
                    IconButton(onClick = { viewModel.undo() }) {
                        Icon(Icons.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = { viewModel.redo() }) {
                        Icon(Icons.Filled.Redo, contentDescription = "Redo")
                    }
                    IconButton(onClick = {
                        if (uiState.hasActiveFile) {
                            saveLabelInput = ""
                            showSaveLabelDialog = true
                        } else {
                            onSaveAsRequested()
                        }
                    }) {
                        Icon(Icons.Filled.Save, contentDescription = "Save")
                    }
                    IconButton(onClick = { viewModel.setReadOnly(!uiState.isReadOnly) }) {
                        Icon(
                            if (uiState.isReadOnly) Icons.Filled.Lock else Icons.Filled.LockOpen,
                            contentDescription = if (uiState.isReadOnly) "Unlock file" else "Lock file as read-only"
                        )
                    }
                    IconButton(onClick = { overflowMenuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = overflowMenuOpen, onDismissRequest = { overflowMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Save As") },
                            onClick = { overflowMenuOpen = false; onSaveAsRequested() }
                        )
                        DropdownMenuItem(
                            text = { Text("Version History") },
                            onClick = { overflowMenuOpen = false; onShowVersionHistory() }
                        )
                    }
                }
            )
        }
    ) { padding ->
        Row(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (sidebarOpen) {
                RecentFilesSidebar(
                    recentFiles = recentFiles,
                    onNewFile = { viewModel.newFile(); sidebarOpen = false },
                    onOpenExisting = { onOpenFileRequested(); sidebarOpen = false },
                    modifier = Modifier.width(220.dp).fillMaxHeight()
                )
                Divider(modifier = Modifier.fillMaxHeight().width(1.dp))
            }

            // Main editor column: word-wrap row, then optional search bar, then the text field.
            // Each is its own full-width Row/section so nothing overlaps.
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {

                // --- Word wrap toggle row ---
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Word wrap")
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = uiState.wordWrapEnabled, onCheckedChange = { viewModel.toggleWordWrap() })
                }

                // --- Search / replace bar (only visible when toggled on) ---
                if (uiState.isSearchVisible) {
                    Divider()
                    SearchReplaceBar(
                        query = uiState.searchQuery,
                        matchCount = uiState.matchCount,
                        currentMatchIndex = uiState.currentMatchIndex,
                        onQueryChange = { viewModel.updateSearchQuery(it) },
                        onNext = { viewModel.findNext() },
                        onPrevious = { viewModel.findPrevious() },
                        onReplaceOne = { viewModel.replaceCurrent(it) },
                        onReplaceAll = { viewModel.replaceAll(it) },
                        onClose = { viewModel.toggleSearch() }
                    )
                    Divider()
                }

                // --- Main text editor ---
                // The field's TextFieldValue (text + cursor/selection) lives in local
                // Compose state so the user's cursor position survives recomposition.
                // We only overwrite it from uiState.bufferText when the text itself was
                // changed by something OTHER than typing in this field (undo/redo,
                // crash recovery, rollback, replace, opening a file) — otherwise every
                // keystroke would snap the cursor back to the end of the text.
                var textFieldValue by remember {
                    mutableStateOf(TextFieldValue(uiState.bufferText, TextRange(uiState.bufferText.length)))
                }
                if (uiState.bufferText != textFieldValue.text) {
                    val clampedCursor = textFieldValue.selection.end.coerceIn(0, uiState.bufferText.length)
                    textFieldValue = TextFieldValue(uiState.bufferText, TextRange(clampedCursor))
                }

                val searchQuery = uiState.searchQuery
                val currentMatchIndex = uiState.currentMatchIndex
                val fileType = uiState.fileType
                // Combines syntax highlighting (Kotlin/Markdown) with the search-match
                // overlay. Built from the live field text (not uiState.bufferText) so
                // colors update in the same frame as typing, with no one-frame lag.
                val editorVisualTransformation = remember(fileType, searchQuery, currentMatchIndex) {
                    VisualTransformation { annotated ->
                        val sourceText = annotated.text
                        val syntaxHighlighted = when (fileType) {
                            FileType.KOTLIN -> KotlinHighlighter.highlight(sourceText)
                            FileType.MARKDOWN -> MarkdownHighlighter.highlight(sourceText)
                            FileType.PLAIN -> AnnotatedString(sourceText)
                        }
                        val builder = AnnotatedString.Builder(syntaxHighlighted)
                        if (searchQuery.isNotEmpty()) {
                            var startIndex = sourceText.indexOf(searchQuery)
                            var matchNumber = 0
                            while (startIndex != -1) {
                                val background = if (matchNumber == currentMatchIndex) {
                                    Color(0xFFFFA726) // current match: stronger orange
                                } else {
                                    Color(0xFFFFF59D) // other matches: soft yellow
                                }
                                builder.addStyle(
                                    SpanStyle(background = background),
                                    startIndex,
                                    startIndex + searchQuery.length
                                )
                                startIndex = sourceText.indexOf(searchQuery, startIndex + 1)
                                matchNumber++
                            }
                        }
                        TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
                    }
                }

                BasicTextField(
                    value = textFieldValue,
                    onValueChange = { newValue ->
                        textFieldValue = newValue
                        if (newValue.text != uiState.bufferText) {
                            viewModel.onTextChanged(newValue.text)
                        }
                    },
                    readOnly = uiState.isReadOnly,
                    visualTransformation = editorVisualTransformation,
                    modifier = Modifier.fillMaxSize().padding(8.dp)
                )
            }
        }
    }
}

@Composable
private fun SearchReplaceBar(
    query: String,
    matchCount: Int,
    currentMatchIndex: Int,
    onQueryChange: (String) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onReplaceOne: (String) -> Unit,
    onReplaceAll: (String) -> Unit,
    onClose: () -> Unit
) {
    var replacement by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                label = { Text("Find") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                if (matchCount > 0) "${currentMatchIndex + 1}/$matchCount" else "0/0",
                style = MaterialTheme.typography.bodySmall
            )
            TextButton(onClick = onPrevious, enabled = matchCount > 0) { Text("↑") }
            TextButton(onClick = onNext, enabled = matchCount > 0) { Text("↓") }
            TextButton(onClick = onClose) { Text("✕") }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = replacement,
                onValueChange = { replacement = it },
                label = { Text("Replace with") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(4.dp))
            TextButton(onClick = { onReplaceOne(replacement) }, enabled = matchCount > 0) { Text("Replace") }
            TextButton(onClick = { onReplaceAll(replacement) }, enabled = matchCount > 0) { Text("All") }
        }
    }
}

@Composable
private fun RecentFilesSidebar(
    recentFiles: List<com.example.mobiletexteditor.data.FileEntity>,
    onNewFile: () -> Unit,
    onOpenExisting: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(8.dp)) {
        Text("Files", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onNewFile) { Text("+ New File") }
        TextButton(onClick = onOpenExisting) { Text("Open...") }
        Spacer(Modifier.height(16.dp))
        Text("Recent", style = MaterialTheme.typography.labelMedium)
        LazyColumnRecentFiles(recentFiles)
    }
}

@Composable
private fun LazyColumnRecentFiles(recentFiles: List<com.example.mobiletexteditor.data.FileEntity>) {
    androidx.compose.foundation.lazy.LazyColumn {
        items(recentFiles) { file ->
            Text(
                text = file.displayName,
                modifier = Modifier.padding(vertical = 6.dp)
            )
        }
    }
}
