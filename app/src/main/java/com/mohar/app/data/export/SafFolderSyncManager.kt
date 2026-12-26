package com.mohar.app.data.export

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

/**
 * Manages persistent Storage Access Framework (SAF) folder exports & imports for
 * mohar_transactions.csv (UTF-8 with BOM) and mohar_transactions.jsonl.
 */
class SafFolderSyncManager(private val context: Context) {

    companion object {
        const val CSV_FILENAME = "mohar_transactions.csv"
        const val JSONL_FILENAME = "mohar_transactions.jsonl"
    }

    suspend fun writeSyncFiles(
        treeUriString: String,
        csvContent: String,
        jsonlContent: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val treeUri = Uri.parse(treeUriString)
            val root = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("Selected sync folder is no longer accessible.")
            writeTextFile(root, CSV_FILENAME, "text/csv", csvContent)
            writeTextFile(root, JSONL_FILENAME, "application/x-ndjson", jsonlContent)
        }
    }

    suspend fun readTextFromUri(fileUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(fileUri)?.use { input ->
                input.readBytes().toString(StandardCharsets.UTF_8)
            } ?: error("Unable to open selected file.")
        }
    }

    suspend fun readSyncFileFromFolder(
        treeUriString: String,
        preferJsonl: Boolean = false
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val treeUri = Uri.parse(treeUriString)
            val root = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("Sync folder is not accessible.")
            val targetName = if (preferJsonl) JSONL_FILENAME else CSV_FILENAME
            val file = root.findFile(targetName)
                ?: root.findFile(if (preferJsonl) CSV_FILENAME else JSONL_FILENAME)
                ?: error("No $CSV_FILENAME or $JSONL_FILENAME found in selected folder.")
            val text = context.contentResolver.openInputStream(file.uri)?.use {
                it.readBytes().toString(StandardCharsets.UTF_8)
            } ?: error("Failed to read ${file.name}")
            (file.name ?: targetName) to text
        }
    }

    private fun writeTextFile(
        dir: DocumentFile,
        fileName: String,
        mimeType: String,
        content: String
    ) {
        val existing = dir.findFile(fileName)
        val doc = existing ?: dir.createFile(mimeType, fileName)
            ?: error("Could not create $fileName in selected folder.")
        context.contentResolver.openOutputStream(doc.uri, "wt")?.use { out ->
            out.write(content.toByteArray(StandardCharsets.UTF_8))
            out.flush()
        } ?: error("Could not write to $fileName.")
    }
}
