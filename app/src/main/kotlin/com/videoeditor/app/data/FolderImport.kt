package com.videoeditor.app.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.*
import kotlin.coroutines.coroutineContext

data class FolderImportProgress(val imported: Int = 0, val skipped: Int = 0, val unreadableFolders: Int = 0, val current: String = "") {
    fun summary() = "$imported imported · $skipped skipped" + if (unreadableFolders > 0) " · $unreadableFolders folders unreadable" else ""
}

/** Copies one file at a time; includes descendants, avoids cycles and duplicate document IDs. */
object FolderImport {
    suspend fun run(context: Context, repository: LibraryRepository, kind: LibraryKind, tree: Uri, recent: Boolean = false,
        onProgress: suspend (FolderImportProgress) -> Unit = {}): FolderImportProgress = withContext(Dispatchers.IO) {
        var progress = FolderImportProgress()
        val pending = java.util.ArrayDeque<String>()
        pending.add(DocumentsContract.getTreeDocumentId(tree))
        val visited = HashSet<String>()
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
        while (pending.isNotEmpty()) {
            coroutineContext.ensureActive()
            val folder = pending.removeFirst()
            if (!visited.add("dir:$folder")) continue
            val children = try {
                val rows = ArrayList<Triple<String, String, String>>()
                val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, folder)
                val cursor = context.contentResolver.query(uri, columns, null, null, null) ?: error("Folder unavailable")
                cursor.use { c ->
                    while (c.moveToNext()) {
                        coroutineContext.ensureActive()
                        rows += Triple(c.getString(0), c.getString(1) ?: "File", c.getString(2) ?: "")
                    }
                }
                rows
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                progress = progress.copy(unreadableFolders = progress.unreadableFolders + 1)
                onProgress(progress); continue
            }
            for ((id, name, mime) in children) {
                coroutineContext.ensureActive()
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) { pending.add(id); continue }
                if (!visited.add("file:$id")) continue
                progress = progress.copy(current = name); onProgress(progress)
                val count = try {
                    repository.import(kind, listOf(DocumentsContract.buildDocumentUriUsingTree(tree, id)), recent)
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { 0 }
                progress = if (count == 1) progress.copy(imported = progress.imported + 1)
                    else progress.copy(skipped = progress.skipped + 1)
                onProgress(progress)
            }
        }
        progress.copy(current = "").also { onProgress(it) }
    }
}
