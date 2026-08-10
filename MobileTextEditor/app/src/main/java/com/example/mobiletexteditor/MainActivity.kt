package com.example.mobiletexteditor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mobiletexteditor.ui.EditorScreen
import com.example.mobiletexteditor.ui.EditorViewModel
import com.example.mobiletexteditor.versioncontrol.DiffViewScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val viewModel: EditorViewModel = viewModel()
            var showHistory by remember { mutableStateOf(false) }

            val openDocumentLauncher = rememberLauncherForOpen(viewModel)
            val createDocumentLauncher = rememberLauncherForSaveAs(viewModel)

            MaterialTheme {
                Surface(modifier = Modifier) {
                    val uiState by viewModel.uiState.collectAsState()

                    if (showHistory) {
                        DiffViewScreen(
                            viewModel = viewModel,
                            versionHistory = uiState.versionHistory,
                            onBack = { showHistory = false }
                        )
                    } else {
                        EditorScreen(
                            viewModel = viewModel,
                            // Many storage providers report code/markdown files under generic
                            // or missing mime types (e.g. "application/octet-stream"), so a
                            // strict mime filter here would hide valid files from the picker.
                            // We show everything and let EditorViewModel.openFile() reject
                            // unsupported extensions (with a clear error message) instead.
                            onOpenFileRequested = { openDocumentLauncher.launch(arrayOf("*/*")) },
                            onSaveAsRequested = { createDocumentLauncher.launch(uiState.displayName) },
                            onShowVersionHistory = { showHistory = true }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberLauncherForOpen(viewModel: EditorViewModel) =
    androidx.activity.compose.rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.openFile(it) } }

@Composable
private fun rememberLauncherForSaveAs(viewModel: EditorViewModel) =
    androidx.activity.compose.rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> uri?.let { viewModel.saveAs(it) } }
