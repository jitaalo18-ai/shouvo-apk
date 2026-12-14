package com.videoeditor.app.ui

import android.graphics.Bitmap
import android.net.Uri
import android.view.TextureView
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.videoeditor.app.data.LibrarySort
import androidx.compose.ui.platform.testTag
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.videoeditor.app.media.Thumbnails
import com.videoeditor.app.App
import com.videoeditor.app.data.LibraryItemEntity
import com.videoeditor.app.data.LibraryKind
import com.videoeditor.app.data.RemoveCheck
import com.videoeditor.core.MediaKind
import kotlinx.coroutines.launch

/**
 * Steps 5-7: the Video FX, Sound FX and Background Music libraries. One screen, three separate
 * libraries (separate records and separate storage folders). Items are shared by all projects.
 */
@Composable
fun LibraryDialog(
    app: App,
    kind: LibraryKind,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onInsert: (LibraryItemEntity) -> Unit,
    onSearch: () -> Unit = {},
    onKindChange: (LibraryKind) -> Unit = {},
    recent: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val preferences = remember { app.getSharedPreferences("library_display", 0) }
    var sort by remember(kind) { mutableStateOf(runCatching { LibrarySort.valueOf(preferences.getString("sort_${kind.name}", "NEWEST")!!) }.getOrDefault(LibrarySort.NEWEST)) }
    var sortMenu by remember { mutableStateOf(false) }
    var copying by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var favourites by rememberSaveable { mutableStateOf(false) }
    val videoLibrary = kind == LibraryKind.VIDEO_FX || kind == LibraryKind.TRENDING
    var browsing by rememberSaveable(kind) { mutableStateOf(false) }
    val showFavourites = favourites && kind != LibraryKind.OVERLAYS
    val combined = !recent && videoLibrary && showFavourites
    val allItems = androidx.compose.runtime.key(kind, combined) {
        val stream = remember { if (combined) app.library.observeVideoFavourites() else app.library.observe(kind) }
        stream.collectAsState(initial = emptyList()).value
    }
    val items = allItems.filter { (!recent || browsing || it.recent) && (!showFavourites || it.favourite) }
    var renaming by remember { mutableStateOf<LibraryItemEntity?>(null) }
    var removing by remember { mutableStateOf<RemoveCheck?>(null) }
    var previewImage by remember { mutableStateOf<LibraryItemEntity?>(null) }
    var mediaFilter by remember(kind) { mutableStateOf("All") }
    var previewError by remember { mutableStateOf<String?>(null) }

    // Preview: one small player; the clip that is playing is shown inside its own thumbnail box.
    val context = LocalContext.current
    var playingId by remember { mutableStateOf<Long?>(null) }
    val previewPlayer = remember { ExoPlayer.Builder(context.applicationContext).build() }
    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                playingId = null; previewError = "This video cannot be previewed."
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) playingId = null
            }
        }
        previewPlayer.addListener(listener)
        onDispose { previewPlayer.release() }
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, previewPlayer) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) { previewPlayer.pause(); playingId = null }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val togglePreview: (LibraryItemEntity) -> Unit = { item ->
        if (app.library.mediaKind(item) == MediaKind.IMAGE) {
            previewPlayer.stop(); playingId = null; previewImage = item
        } else if (playingId == item.id) {
            previewPlayer.stop()
            playingId = null
        } else {
            previewPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(app.library.file(item))))
            previewPlayer.prepare()
            previewPlayer.play()
            playingId = item.id
        }
    }
    var query by remember(kind) { mutableStateOf("") }
    val shown = sort.apply(items.filter { (query.isBlank() || it.name.contains(query.trim(), ignoreCase = true)) &&
        (mediaFilter == "All" || (mediaFilter == "Images") == (app.library.mediaKind(it) == MediaKind.IMAGE)) })

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if(recent) "Recent" else if(kind == LibraryKind.TRENDING) "Video FX" else if(kind == LibraryKind.MUSIC || kind == LibraryKind.SOUND_FX) "Add audio" else kind.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                }
                if (recent) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (tab in listOf(LibraryKind.VIDEO_FX,LibraryKind.TRENDING,LibraryKind.SOUND_FX,LibraryKind.MUSIC)) {
                            FilterChip(selected = kind == tab, onClick = {
                                previewPlayer.stop(); playingId=null; query=""; favourites=false
                                browsing=false; notice=null; previewError=null; onKindChange(tab)
                            }, label = { Text(if(tab==LibraryKind.MUSIC) "BG Music" else tab.title, fontSize=12.sp) },
                                modifier=Modifier.testTag("libraryTab_${tab.name}"))
                        }
                    }
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick={
                            previewPlayer.stop(); playingId=null; query=""; favourites=false
                            browsing=!browsing; notice=null
                        },modifier=Modifier.testTag("browseRecent")) { Text(if(browsing)"Done" else "From Library") }
                        FilterChip(selected=showFavourites,onClick={
                            previewPlayer.stop();playingId=null;favourites=!favourites;query=""
                        },label={Text("Favourites")},modifier=Modifier.testTag("libraryTab_FAVOURITES"))
                    }
                } else if (kind == LibraryKind.MUSIC || kind == LibraryKind.SOUND_FX) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (tab in listOf(LibraryKind.MUSIC, LibraryKind.SOUND_FX)) {
                            FilterChip(selected = kind == tab, onClick = {
                                previewPlayer.stop()
                                playingId = null
                                notice = null; favourites = false
                                onKindChange(tab)
                            }, label = { Text(if (tab == LibraryKind.MUSIC) "BG Music" else "Sound FX") },
                                modifier = Modifier.testTag("libraryTab_${tab.name}"))
                        }
                        FilterChip(selected=showFavourites,onClick={
                            previewPlayer.stop();playingId=null;favourites=!favourites;query=""
                        },label={Text("Favourites")},modifier=Modifier.testTag("libraryTab_FAVOURITES"))
                    }
                }
                if (!recent && videoLibrary) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (tab in listOf(LibraryKind.VIDEO_FX, LibraryKind.TRENDING)) {
                            FilterChip(selected = kind == tab && !showFavourites, onClick = { favourites = false; previewPlayer.stop(); playingId = null; query = ""; notice = null; onKindChange(tab) }, label = { Text(tab.title) }, modifier = Modifier.testTag("libraryTab_${tab.name}"))
                        }
                        FilterChip(selected = showFavourites, onClick = {
                            favourites = true; previewPlayer.stop(); playingId = null; query = ""; notice = null
                        }, label = { Text("Favourites") }, modifier = Modifier.testTag("libraryTab_FAVOURITES"))
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (!showFavourites && !browsing) {
                Button(onClick = onAdd, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(kind.addLabel)
                }
                FolderImportButton(app, kind, recent) { previewPlayer.stop(); playingId = null }
                }
                if (kind == LibraryKind.OVERLAYS) {
                    TextButton(onClick = { previewPlayer.stop(); playingId = null; onSearch() }, modifier = Modifier.testTag("overlayImageSearch")) { Text("Image Search") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (filter in listOf("All", "Images", "Videos")) {
                            FilterChip(selected = mediaFilter == filter, onClick = { mediaFilter = filter; previewPlayer.stop(); playingId = null }, label = { Text(filter) })
                        }
                    }
                }
                previewError?.let { Text(it, color = Color.Red) }
                notice?.let { Text(it, fontSize = 12.sp) }
                Box {
                    TextButton(onClick = { sortMenu = true }, modifier = Modifier.testTag("librarySort")) { Text("Sort: ${sort.label}") }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        for (option in LibrarySort.entries) DropdownMenuItem(text = { Text(option.label) }, onClick = {
                            sort = option; preferences.edit().putString("sort_${kind.name}", option.name).apply()
                            previewPlayer.stop(); playingId = null; sortMenu = false
                        })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (browsing) "Choose Add to Recent, then tap Done."
                    else if (recent) "${items.size} saved here. Removing from Recent keeps the original. Tap + to insert."
                    else if (showFavourites) "${items.size} favourites. Removing a star keeps the file." else "${items.size} saved inside the app. Originals can be deleted from your phone. Tap + to insert at the playhead.",
                    fontSize = 12.sp,
                    color = Color.Gray,
                )
                run {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it; previewPlayer.stop(); playingId = null },
                        singleLine = true,
                        placeholder = { Text("Search by name") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (shown.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (items.isEmpty()) { if (showFavourites) "No favourites here yet." else if(recent && !browsing) "Choose From Library or import a file." else "Nothing saved yet." } else "No item matches \"${query.trim()}\".", color = Color.Gray)
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        items(shown, key = { it.id }) { item ->
                            LibraryRow(
                                app = app,
                                kind = LibraryKind.valueOf(item.kind),
                                item = item,
                                playing = playingId == item.id,
                                player = previewPlayer,
                                onTogglePreview = { togglePreview(item) },
                                onInsert = { onInsert(item) },
                                onRename = { renaming = item },
                                onFavourite = { scope.launch {
                                    if (playingId == item.id && showFavourites) { previewPlayer.stop(); playingId = null }
                                    app.library.toggleFavourite(item.id)
                                } },
                                recent = recent,
                                browsing = browsing,
                                onRecent = {
                                    if (playingId==item.id) { previewPlayer.stop(); playingId=null }
                                    scope.launch { app.library.setRecent(item.id,!item.recent) }
                                },
                                copying = copying,
                                onCopyTrending = { scope.launch {
                                    copying = true
                                    try {
                                        val saved = app.library.importItems(LibraryKind.TRENDING, listOf(Uri.fromFile(app.library.file(item))), recent)
                                        check(saved.size == 1) { "Could not copy. Check free storage." }
                                        app.library.rename(saved.single().id, item.name)
                                        notice = "Copied to Trending"
                                    } catch(e: kotlinx.coroutines.CancellationException) { throw e }
                                    catch(e: Exception) { notice = e.message ?: "Copy failed." }
                                    finally { copying = false }
                                } },
                                onRemove = { scope.launch { removing = app.library.checkRemove(item.id) } },
                            )
                        }
                    }
                }
            }
        }

        previewImage?.let { item ->
            SavedImagePreview(app, item, onDismiss = { previewImage = null }, onInsert = { onInsert(item) })
        }

        renaming?.let { item ->
            var text by remember(item.id) { mutableStateOf(item.name) }
            AlertDialog(
                onDismissRequest = { renaming = null },
                title = { Text("Rename") },
                text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
                confirmButton = {
                    TextButton(
                        enabled = text.isNotBlank(),
                        onClick = {
                            scope.launch { app.library.rename(item.id, text) }
                            renaming = null
                        },
                    ) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
            )
        }

        removing?.let { check ->
            val used = check.usedInProjects
            AlertDialog(
                onDismissRequest = { removing = null },
                title = { Text("Remove from ${LibraryKind.valueOf(check.item.kind).title}?") },
                text = {
                    Text(
                        if (used.isEmpty()) {
                            "\"${check.item.name}\" will be deleted from the app. The original file on your phone is not touched."
                        } else {
                            "\"${check.item.name}\" is used in ${used.size} project(s): ${used.joinToString()}.\n\n" +
                                "It will be removed from the library, but those projects keep working: " +
                                "the saved file is only deleted once no project uses it any more."
                        },
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (playingId == check.item.id) { previewPlayer.stop(); playingId = null }
                            scope.launch { app.library.remove(check.item.id) }
                            removing = null
                        },
                    ) { Text("Remove") }
                },
                dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
            )
        }
    }
}

@Composable
private fun LibraryRow(
    app: App,
    kind: LibraryKind,
    item: LibraryItemEntity,
    playing: Boolean,
    player: ExoPlayer,
    onTogglePreview: () -> Unit,
    onInsert: () -> Unit,
    onRename: () -> Unit,
    onRemove: () -> Unit,
    copying: Boolean,
    onCopyTrending: () -> Unit,
    onFavourite: () -> Unit,
    recent: Boolean,
    browsing: Boolean,
    onRecent: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Panel)
            .clickable(onClick = onInsert)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val thumb = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
        if (kind == LibraryKind.VIDEO_FX || kind == LibraryKind.TRENDING || kind == LibraryKind.OVERLAYS) {
            val context = LocalContext.current.applicationContext
            val uri = remember(item.id) { Uri.fromFile(app.library.file(item)).toString() }
            val bitmap by produceState<Bitmap?>(initialValue = null, uri) {
                value = if (app.library.mediaKind(item) == MediaKind.IMAGE) com.videoeditor.app.media.WebImages.preview(context, Uri.parse(uri), 160)
                else Thumbnails.representative(context, uri, item.durationMs)
            }
            // Tap the box to play / stop the clip inside it.
            Box(thumb.background(Color(0xFF22252C)).clickable(onClick = onTogglePreview), contentAlignment = Alignment.Center) {
                bitmap?.let {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (playing) {
                    // cover the square box without distorting the video
                    val aspect = item.aspect.coerceIn(0.2f, 5f)
                    val w = if (aspect >= 1f) 56.dp * aspect else 56.dp
                    val h = if (aspect >= 1f) 56.dp else 56.dp / aspect
                    AndroidView(
                        factory = { ctx -> TextureView(ctx).also { player.setVideoTextureView(it) } },
                        onRelease = {
                            try {
                                player.clearVideoTextureView(it)
                            } catch (e: Exception) {
                                // player already released
                            }
                        },
                        modifier = Modifier.requiredSize(w, h),
                    )
                }
                Icon(
                    if (app.library.mediaKind(item) == MediaKind.IMAGE) Icons.Filled.Visibility else if (playing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = if (app.library.mediaKind(item) == MediaKind.IMAGE) "Preview image" else if (playing) "Stop preview" else "Play preview",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp).background(Color(0x80000000), CircleShape).padding(2.dp),
                )
            }
        } else {
            // Tap the box to listen to the sound / stop it.
            Box(
                thumb.background(if (playing) Accent else Color(0xFF22252C)).clickable(onClick = onTogglePreview),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (app.library.mediaKind(item) == MediaKind.IMAGE) Icons.Filled.Visibility else if (playing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = if (app.library.mediaKind(item) == MediaKind.IMAGE) "Preview image" else if (playing) "Stop preview" else "Play preview",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            Text(if (app.library.mediaKind(item) == MediaKind.IMAGE) "Image" else formatTime(item.durationMs), fontSize = 12.sp, color = Color.Gray)
            if (kind != LibraryKind.OVERLAYS) {
                TextButton(onClick = onFavourite, contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.testTag("favourite_${item.id}")) {
                    Icon(if (item.favourite) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = if (item.favourite) "Remove from favourites" else "Add to favourites",
                        tint = if (item.favourite) Color(0xFFFFD54F) else Accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Favourite", fontSize = 11.sp)
                }
            }
            if (kind != LibraryKind.OVERLAYS && (!recent || browsing)) {
                TextButton(onClick=onRecent,contentPadding=PaddingValues(0.dp),modifier=Modifier.testTag("recent_${item.id}")) {
                    Icon(Icons.Filled.History,null,Modifier.size(16.dp),tint=if(item.recent) Accent else Color.Gray)
                    Spacer(Modifier.width(4.dp))
                    Text(if(item.recent)"In Recent ✓" else "Add to Recent",fontSize=11.sp)
                }
            }
            if (kind == LibraryKind.VIDEO_FX) TextButton(enabled = !copying, onClick = onCopyTrending, contentPadding = PaddingValues(0.dp)) { Text("Copy to Trending", fontSize = 11.sp) }
        }
        IconButton(onClick = onInsert) { Icon(Icons.Filled.Add, contentDescription = "Insert ${item.name}") }
        IconButton(onClick = onRename) { Icon(Icons.Filled.Edit, contentDescription = "Rename") }
        if (recent) {
            if (!browsing) IconButton(onClick=onRecent,modifier=Modifier.testTag("removeRecent_${item.id}")) {
                Icon(Icons.Filled.RemoveCircleOutline,contentDescription="Remove from Recent")
            }
        } else IconButton(onClick = onRemove) { Icon(Icons.Filled.Delete, contentDescription = "Remove") }
    }
}

@Composable
private fun SavedImagePreview(app: App, item: LibraryItemEntity, onDismiss: () -> Unit, onInsert: () -> Unit) {
    val bitmap by produceState<Bitmap?>(null, item.id) {
        value = com.videoeditor.app.media.WebImages.preview(app, Uri.fromFile(app.library.file(item)))
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().testTag("savedImagePreview"), color = Bg) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.name, modifier = Modifier.weight(1f), maxLines = 2)
                    TextButton(onClick = onDismiss) { Text("Close preview") }
                }
                Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF363942)), contentAlignment = Alignment.Center) {
                    bitmap?.let { Image(it.asImageBitmap(), "Saved image", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                        ?: Text("Loading image…")
                }
                Button(onClick = onInsert, modifier = Modifier.fillMaxWidth()) { Text("Insert overlay") }
            }
        }
    }
}
