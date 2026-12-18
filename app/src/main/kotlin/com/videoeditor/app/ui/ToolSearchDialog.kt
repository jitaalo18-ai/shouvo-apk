package com.videoeditor.app.ui

import android.graphics.Bitmap
import android.net.Uri
import android.view.TextureView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.videoeditor.app.App
import com.videoeditor.app.data.LibraryItemEntity
import com.videoeditor.app.data.LibraryKind
import com.videoeditor.app.media.Thumbnails
import com.videoeditor.app.media.WebImages
import com.videoeditor.core.EditorTool
import com.videoeditor.core.LibraryNameSearch
import com.videoeditor.core.LibrarySearchName
import com.videoeditor.core.MediaKind
import com.videoeditor.core.ToolSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class FileSearchResults(
    val query: String,
    val inventory: List<LibraryItemEntity>,
    val matches: List<LibraryItemEntity>,
)

private fun LibraryKind.searchLabel(): String = when (this) {
    LibraryKind.RECENT_VIDEO -> "Recent · Video FX"
    LibraryKind.RECENT_SOUND -> "Recent · Sound FX"
    LibraryKind.RECENT_MUSIC -> "Recent · BG Music"
    LibraryKind.MUSIC -> "BG Music"
    else -> title
}

private fun LibraryKind.searchTrackLabel(media: MediaKind): String = when {
    media == MediaKind.VIDEO -> "Main timeline · Split & insert"
    media == MediaKind.IMAGE -> "Overlay track"
    this == LibraryKind.RECENT_MUSIC || this == LibraryKind.MUSIC -> "Music track"
    else -> "Sound FX track"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ToolSearchDialog(
    app: App,
    anchorMs: Long,
    onDismiss: () -> Unit,
    unavailable: (EditorTool) -> String?,
    onChoose: (EditorTool) -> Unit,
    onInsert: (LibraryItemEntity) -> Boolean,
) {
    var query by remember { mutableStateOf("") }
    val tools = remember(query) { ToolSearch.suggestions(query) }
    val flow = remember(app) { app.library.observeActive() }
    val inventory by flow.collectAsState(initial = emptyList())
    // Search a single live inventory on a worker; stale results for an older query must not be inserted.
    val snapshot by produceState<FileSearchResults?>(null, query, inventory) {
        val q = query
        val rows = inventory
        val found = if (q.isBlank()) emptyList() else withContext(Dispatchers.Default) {
            val items = rows.filter { !it.removed && runCatching { LibraryKind.valueOf(it.kind) }.isSuccess }
            val byId = items.associateBy { it.id }
            LibraryNameSearch.rankedIds(q, items.map { LibrarySearchName(it.id, it.name) })
                .mapNotNull { byId[it] }
        }
        value = FileSearchResults(q, rows, found)
    }
    val current = snapshot?.takeIf { it.query == query && it.inventory == inventory }
    val files = if (query.isBlank()) emptyList() else current?.matches.orEmpty()
    val searching = query.isNotBlank() && current == null
    val scroll = rememberLazyListState()

    val context = LocalContext.current.applicationContext
    val previewPlayer = remember(context) { ExoPlayer.Builder(context).build() }
    var playingId by remember { mutableStateOf<Long?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var imagePreview by remember { mutableStateOf<LibraryItemEntity?>(null) }
    var inserted by remember { mutableStateOf(false) }
    fun stopPreview() {
        previewPlayer.stop()
        previewPlayer.clearMediaItems()
        playingId = null
    }
    DisposableEffect(previewPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playingId = null
                previewError = "This file cannot be previewed."
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) playingId = null
            }
        }
        previewPlayer.addListener(listener)
        onDispose { previewPlayer.release() }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, previewPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) { previewPlayer.pause(); playingId = null }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(query) {
        stopPreview()
        previewError = null
        imagePreview = null
        scroll.scrollToItem(0)
    }
    LaunchedEffect(inventory) {
        if (playingId != null && inventory.none { it.id == playingId }) stopPreview()
        if (imagePreview != null && inventory.none { it.id == imagePreview?.id }) imagePreview = null
    }

    fun preview(item: LibraryItemEntity) {
        if (inserted) return
        previewError = null
        if (playingId == item.id) { stopPreview(); return }
        stopPreview()
        if (!app.library.file(item).isFile) { previewError = "The saved file is missing."; return }
        if (app.library.mediaKind(item) == MediaKind.IMAGE) { imagePreview = item; return }
        try {
            previewPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(app.library.file(item))))
            playingId = item.id
            previewPlayer.prepare()
            previewPlayer.play()
        } catch (_: Exception) {
            playingId = null
            previewError = "This file cannot be previewed."
        }
    }
    fun insert(item: LibraryItemEntity) {
        if (inserted) return
        // Double tap or long press plus release must never create a duplicate clip.
        if (inventory.none { it.id == item.id && !it.removed }) {
            previewError = "This saved file is no longer available."
            return
        }
        stopPreview()
        imagePreview = null
        inserted = true
        if (!onInsert(item)) {
            inserted = false
            previewError = "Could not add this file. Check that it is still available."
        }
    }

    Dialog(onDismissRequest = { stopPreview(); onDismiss() }) {
        Surface(shape = RoundedCornerShape(18.dp), color = Panel) {
            Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Search", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { stopPreview(); onDismiss() }) { Icon(Icons.Filled.Close, "Close tool search") }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it.take(80) },
                    modifier = Modifier.fillMaxWidth().testTag("toolSearchInput"),
                    placeholder = { Text("Tool or file name") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Clear search") } },
                    singleLine = true,
                )
                previewError?.let { Text(it, color = Color(0xFFFFB4AB), fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp)) }
                Spacer(Modifier.height(10.dp))
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).testTag("toolSuggestions"), state = scroll) {
                    if (searching) item(key = "mediaLoading") {
                        Text("Searching saved files…", color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(6.dp))
                    }
                    if (files.isNotEmpty()) {
                        item(key = "fileHeader") {
                            Text("Saved files · ${files.size}", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("Hold or tap + to add at ${formatTime(anchorMs)}", color = Color.LightGray,
                                fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp, bottom = 5.dp))
                        }
                        items(files, key = { "file_${it.id}" }) { item ->
                            SearchMediaRow(
                                app = app,
                                item = item,
                                playing = playingId == item.id,
                                player = previewPlayer,
                                onPreview = { preview(item) },
                                onInsert = { insert(item) },
                            )
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        }
                    }
                    if (tools.isNotEmpty()) {
                        item(key = "toolHeader") {
                            Text(if (query.isBlank()) "All tools" else "Tool suggestions", color = Accent,
                                fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = if(files.isEmpty()) 0.dp else 12.dp, bottom = 3.dp))
                        }
                        items(tools, key = { "tool_${it.name}" }) { item ->
                            val reason = unavailable(item)
                            Column(
                                Modifier.fillMaxWidth()
                                    .testTag("toolResult_${item.name}")
                                    .clickable(enabled = reason == null) { stopPreview(); onChoose(item) }
                                    .padding(vertical = 13.dp, horizontal = 6.dp)
                            ) {
                                Text(item.label, color = if(reason == null) Color.White else Color.LightGray, fontWeight = FontWeight.SemiBold)
                                if(reason != null) Text(reason, color = Color.LightGray, fontSize = 11.sp)
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        }
                    }
                    if (query.isNotBlank() && !searching && files.isEmpty() && tools.isEmpty()) item(key = "noResults") {
                        Text("No matching tools or files. Try a shorter name.", color = Color.LightGray,
                            modifier = Modifier.padding(vertical = 18.dp).testTag("searchNoResults"))
                    }
                }
            }
        }
    }

    imagePreview?.let { item ->
        val uri = remember(item.id) { Uri.fromFile(app.library.file(item)) }
        val bitmap by produceState<Bitmap?>(null, uri) { value = WebImages.preview(context, uri, 900) }
        AlertDialog(
            onDismissRequest = { imagePreview = null },
            title = { Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                if (bitmap != null) Image(bitmap!!.asImageBitmap(), null, Modifier.fillMaxWidth().heightIn(max = 300.dp), contentScale = ContentScale.Fit)
                else Text("Loading image…")
            },
            confirmButton = { TextButton(onClick = { insert(item) }) { Text("Add to overlay") } },
            dismissButton = { TextButton(onClick = { imagePreview = null }) { Text("Close preview") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchMediaRow(
    app: App,
    item: LibraryItemEntity,
    playing: Boolean,
    player: ExoPlayer,
    onPreview: () -> Unit,
    onInsert: () -> Unit,
) {
    val kind = LibraryKind.valueOf(item.kind)
    val media = app.library.mediaKind(item)
    val context = LocalContext.current.applicationContext
    val uri = remember(item.id, item.fileName) { Uri.fromFile(app.library.file(item)) }
    val thumbnail by produceState<Bitmap?>(null, uri, media) {
        value = when (media) {
            MediaKind.IMAGE -> WebImages.preview(context, uri, 160)
            MediaKind.VIDEO -> Thumbnails.representative(context, uri.toString(), item.durationMs)
            else -> null
        }
    }
    Row(
        Modifier.fillMaxWidth().testTag("mediaResult_${item.id}")
            .combinedClickable(onClickLabel = "Preview ${item.name}", onLongClickLabel = "Add to ${kind.searchTrackLabel(media)}",
                onClick = onPreview, onLongClick = onInsert)
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
            .background(if (playing) Accent.copy(alpha = 0.35f) else Color(0xFF2A3037)), contentAlignment = Alignment.Center) {
            thumbnail?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            if (playing && media == MediaKind.VIDEO) {
                AndroidView(
                    factory = { ctx -> TextureView(ctx).also { player.setVideoTextureView(it) } },
                    onRelease = { view -> runCatching { player.clearVideoTextureView(view) } },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            val icon = when {
                playing -> Icons.Filled.Stop
                media == MediaKind.IMAGE -> Icons.Filled.Visibility
                media == MediaKind.VIDEO && thumbnail == null -> Icons.Filled.Movie
                kind == LibraryKind.MUSIC || kind == LibraryKind.RECENT_MUSIC -> Icons.Filled.MusicNote
                else -> Icons.Filled.PlayArrow
            }
            Icon(icon, contentDescription = if(playing) "Stop preview" else "Preview ${item.name}",
                tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
            Text(item.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
            Text(kind.searchLabel() + if(item.favourite) " · ★" else "", fontSize = 11.sp, color = Accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if(media == MediaKind.IMAGE) "Image" else formatTime(item.durationMs),
                color = Color.LightGray, fontSize = 10.sp, maxLines = 1)
            Text(kind.searchTrackLabel(media), color = Color.LightGray, fontSize = 10.sp, maxLines = 2)
        }
        IconButton(onClick = onInsert, modifier = Modifier.testTag("mediaInsert_${item.id}")) {
            Icon(Icons.Filled.Add, "Add ${item.name} to ${kind.searchTrackLabel(media)}", tint = Accent)
        }
    }
}
