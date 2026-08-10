package com.example.mobiletexteditor.versioncontrol

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.mobiletexteditor.data.VersionEntity
import com.example.mobiletexteditor.ui.EditorViewModel
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiffViewScreen(
    viewModel: EditorViewModel,
    versionHistory: List<VersionEntity>,
    onBack: () -> Unit
) {
    var selectedFrom by remember { mutableStateOf<Int?>(null) }
    var selectedTo by remember { mutableStateOf<Int?>(null) }
    var diffLines by remember { mutableStateOf<List<String>>(emptyList()) }
    val coroutineScope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Version History") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp)) {
            Text("Tap two versions to compare, or Restore to roll back.", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))

            LazyColumn(modifier = Modifier.weight(1f)) {
                items(versionHistory) { version ->
                    VersionRow(
                        version = version,
                        isSelected = version.versionNumber == selectedFrom || version.versionNumber == selectedTo,
                        onSelect = {
                            selectedFrom = selectedTo
                            selectedTo = version.versionNumber
                        },
                        onRestore = { viewModel.rollbackTo(version.versionNumber) }
                    )
                }
            }

            val from = selectedFrom
            val to = selectedTo
            if (from != null && to != null) {
                Button(onClick = {
                    coroutineScope.launch {
                        diffLines = viewModel.diffBetween(from, to)
                    }
                }) { Text("Compare v$from -> v$to") }
            }

            if (diffLines.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Divider()
                LazyColumn(modifier = Modifier.height(200.dp)) {
                    items(diffLines) { line ->
                        val color = when {
                            line.startsWith("+") -> Color(0xFF2E7D32)
                            line.startsWith("-") -> Color(0xFFC62828)
                            else -> Color.Unspecified
                        }
                        Text(line, color = color, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionRow(
    version: VersionEntity,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onRestore: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.clickable(onClick = onSelect)) {
            Text(
                "v${version.versionNumber}" + (version.label?.let { " — $it" } ?: ""),
                color = if (isSelected) Color(0xFF1565C0) else Color.Unspecified
            )
        }
        TextButton(onClick = onRestore) { Text("Restore") }
    }
}
