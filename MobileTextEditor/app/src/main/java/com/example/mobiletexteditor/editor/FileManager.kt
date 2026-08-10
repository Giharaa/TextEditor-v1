package com.example.mobiletexteditor.editor

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.Charset

/**
 * Wraps content:// URI reads/writes via the Storage Access Framework.
 * Handles Open, Save, and Save As. "New" is just an empty in-memory buffer
 * with no URI until the first Save As.
 */
class FileManager(private val context: Context) {

    companion object {
        /** Extensions this editor knows how to handle (drives highlighting + the Open filter). */
        val SUPPORTED_EXTENSIONS = setOf("kt", "kts", "md", "markdown", "txt")
    }

    /** True if the given file name/URI has an extension this editor supports opening. */
    fun isSupportedFile(displayName: String): Boolean {
        val extension = displayName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        return extension in SUPPORTED_EXTENSIONS
    }

    suspend fun readText(uri: Uri, encoding: String = "UTF-8"): String = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { input ->
            BufferedReader(InputStreamReader(input, Charset.forName(encoding))).readText()
        } ?: throw IllegalStateException("Could not open input stream for $uri")
    }

    suspend fun writeText(uri: Uri, text: String, encoding: String = "UTF-8") = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
            OutputStreamWriter(output, Charset.forName(encoding)).use { it.write(text) }
        } ?: throw IllegalStateException("Could not open output stream for $uri")
    }

    /** Persist read/write permission across app restarts (needed for "Recent Files"). */
    fun takePersistablePermission(uri: Uri) {
        val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(uri, flags)
    }

    fun displayNameOf(uri: Uri): String {
        return uri.lastPathSegment?.substringAfterLast('/') ?: "untitled"
    }
}
