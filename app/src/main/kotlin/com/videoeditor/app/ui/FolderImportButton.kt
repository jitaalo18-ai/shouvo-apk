package com.videoeditor.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.videoeditor.app.App
import com.videoeditor.app.data.*
import kotlinx.coroutines.*

@Composable
fun FolderImportButton(app: App, kind: LibraryKind, recent: Boolean = false, onOpen: () -> Unit) {
    val scope = rememberCoroutineScope()
    var destination by rememberSaveable { mutableStateOf(kind.name) }
    var progress by remember { mutableStateOf(FolderImportProgress()) }
    var job by remember { mutableStateOf<Job?>(null) }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null && !running) {
            val target = LibraryKind.valueOf(destination)
            progress = FolderImportProgress(); running = true; result = null
            job = scope.launch {
                try {
                    val completed = FolderImport.run(app, app.library, target, uri, recent) {
                        withContext(Dispatchers.Main.immediate) { progress = it }
                    }
                    result = "${target.title}: ${completed.summary()}." +
                        if (completed.imported == 0 && completed.skipped == 0 && completed.unreadableFolders == 0) " This folder is empty." else ""
                } catch (e: CancellationException) {
                    result = "Import stopped. Completed copies are kept. ${progress.summary()}."
                    throw e
                } catch (_: Exception) {
                    result = "Could not read this folder. Choose it again. ${progress.summary()}."
                } finally { running = false; job = null }
            }
        }
    }
    TextButton(onClick = {
        onOpen(); destination = kind.name
        try { picker.launch(null) } catch (_: Exception) { result = "No folder picker is available on this device." }
    }, enabled = !running, modifier = Modifier.testTag("addLibraryFolder")) {
        Icon(Icons.Default.CreateNewFolder, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp)); Text("Add Folder")
    }
    if (running) AlertDialog(onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text("Importing folder") }, text = { Column {
            Text("Saving to ${LibraryKind.valueOf(destination).title}, including subfolders.")
            Spacer(Modifier.height(12.dp)); LinearProgressIndicator(Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp)); Text(progress.summary())
            Text(progress.current, maxLines = 2)
        } }, confirmButton = { TextButton(onClick = { job?.cancel() }) { Text("Cancel") } })
    result?.let { message -> AlertDialog(onDismissRequest = { result = null },
        title = { Text("Folder import") }, text = { Text(message) },
        confirmButton = { TextButton(onClick = { result = null }) { Text("Done") } }) }
}
