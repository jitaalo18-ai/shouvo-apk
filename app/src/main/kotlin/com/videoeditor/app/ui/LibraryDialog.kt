package com.videoeditor.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import android.net.Uri
import android.view.TextureView
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.foundation.Image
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
    onVideoSource: ((LibraryKind,Boolean)->Unit)? = null,
    importStatus:String?=null,
    mainInsert:Boolean=false,
) {
    val recentKinds=listOf(LibraryKind.RECENT_VIDEO, LibraryKind.RECENT_SOUND, LibraryKind.RECENT_MUSIC)
    val recent=kind in recentKinds
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // Keep the window open, but rebuild the selected folder's content and media player.
        var selected by rememberSaveable(kind) { mutableStateOf(kind) }
        val active=if(recent) selected else kind
        androidx.compose.runtime.key(if(recent) active else null) {
            LibraryContents(app, active, onDismiss, onAdd, onInsert, onSearch, recentKinds, onVideoSource, importStatus, mainInsert) { next ->
                if(recent) selected=next
                onKindChange(next)
            }
        }
    }
}

@Composable
private fun LibraryContents(
    app:App, kind:LibraryKind, onDismiss:()->Unit, onAdd:()->Unit,
    onInsert:(LibraryItemEntity)->Unit, onSearch:()->Unit,
    recentKinds:List<LibraryKind>, onVideoSource:((LibraryKind,Boolean)->Unit)?, importStatus:String?, mainInsert:Boolean, onKindChange:(LibraryKind)->Unit,
) {
    val recent=kind in recentKinds
    val scope = rememberCoroutineScope()
    val preferences = remember { app.getSharedPreferences("library_display", 0) }
    var sort by remember(kind) { mutableStateOf(runCatching { LibrarySort.valueOf(preferences.getString("sort_${kind.name}", "NEWEST")!!) }.getOrDefault(LibrarySort.NEWEST)) }
    var chooseVideo by remember(kind) { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var copying by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var favourites by rememberSaveable { mutableStateOf(false) }
    val videoLibrary = kind == LibraryKind.VIDEO_FX || kind == LibraryKind.TRENDING
    val showFavourites = (recent || videoLibrary) && favourites
    val items = androidx.compose.runtime.key(kind, showFavourites) {
        val stream = remember { if (showFavourites && !recent) app.library.observeVideoFavourites() else app.library.observe(kind) }
        stream.collectAsState(initial = emptyList()).value.let { all -> if(recent && showFavourites) all.filter { it.favourite } else all }
    }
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
                playingId = null; previewError = "This file cannot be previewed."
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

    androidx.compose.runtime.key(kind) {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if(mainInsert && videoLibrary) "Insert video" else if(recent) "Recent" else if(kind == LibraryKind.TRENDING) "Video FX" else if(kind == LibraryKind.MUSIC || kind == LibraryKind.SOUND_FX) "Add audio" else kind.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if(kind!=LibraryKind.OVERLAYS && !showFavourites)
                        LibraryBackup(app,kind,items) { previewPlayer.stop(); playingId=null }
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                }
                if (kind == LibraryKind.MUSIC || kind == LibraryKind.SOUND_FX) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (tab in listOf(LibraryKind.MUSIC, LibraryKind.SOUND_FX)) {
                            FilterChip(selected = kind == tab, onClick = {
                                previewPlayer.stop()
                                playingId = null
                                notice = null
                                onKindChange(tab)
                            }, label = { Text(if (tab == LibraryKind.MUSIC) "BG Music" else "Sound FX") },
                                modifier = Modifier.testTag("libraryTab_${tab.name}"))
                        }
                    }
                }
                if (recent) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        for(tab in recentKinds) {
                            val active=kind==tab
                            Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(10.dp))
                                .background(if(active) Accent else Panel)
                                .testTag("libraryTab_${tab.name}")
                                .selectable(selected=active,role=Role.Tab,onClick={
                                    if(active) favourites=false else onKindChange(tab)
                                }), contentAlignment=Alignment.Center) {
                                Text(tab.title, fontSize=13.sp, fontWeight=FontWeight.SemiBold,
                                    color=if(active) Bg else Color.White, maxLines=1)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text("${items.size} saved",Modifier.weight(1f),color=Accent,fontSize=14.sp)
                        FilterChip(selected=showFavourites, onClick={
                            favourites=!favourites
                            previewPlayer.stop()
                            playingId=null
                            query=""
                        },label={Text("Favourites")},modifier=Modifier.testTag("libraryTab_FAVOURITES"))
                    }
                } else if (videoLibrary) {
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (tab in listOf(LibraryKind.VIDEO_FX, LibraryKind.TRENDING)) {
                            FilterChip(selected = kind == tab && !showFavourites, onClick = { favourites = false; previewPlayer.stop(); playingId = null; query = ""; notice = null; onKindChange(tab) }, label = { Text(tab.title) }, modifier = Modifier.testTag("libraryTab_${tab.name}"))
                        }
                        FilterChip(selected = showFavourites, onClick = {
                            favourites = !favourites; previewPlayer.stop(); playingId = null; query = ""; notice = null
                        }, label = { Text("Favourites") }, modifier = Modifier.testTag("libraryTab_FAVOURITES"))
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (!showFavourites) {
                Button(onClick = {
                    previewPlayer.stop()
                    playingId=null
                    query=""
                    if(onVideoSource!=null && (videoLibrary || kind==LibraryKind.RECENT_VIDEO))
                        chooseVideo=!chooseVideo
                    else onAdd()
                }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(kind.addLabel)
                }
                if(chooseVideo && onVideoSource!=null) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        Button(onClick={chooseVideo=false;onVideoSource(kind,true)},modifier=Modifier.weight(1f)){
                            Text("Gallery")
                        }
                        Button(onClick={chooseVideo=false;onVideoSource(kind,false)},modifier=Modifier.weight(1.5f)){
                            Text("Files & Google Drive")
                        }
                    }
                }
                importStatus?.let { Text(it,color=Accent,fontSize=13.sp) }
                FolderImportButton(app, kind) { previewPlayer.stop(); playingId = null }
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
                    if(recent) "Tap + to insert at the playhead." else if (showFavourites) "${items.size} favourites. Tap a star to remove from Favourites. Your file stays in its original folder." else "${items.size} saved inside the app. Originals can be deleted from your phone. Tap + to insert at the playhead.",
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
                        Text(if (items.isEmpty()) { if (showFavourites) "No favourites yet. Tap the star beside a file." else "Nothing saved yet." } else "No item matches \"${query.trim()}\".", color = Color.Gray)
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
                                copying = copying,
                                onCopy = { target -> scope.launch {
                                    copying = true
                                    try {
                                        val saved = app.library.importItems(target, listOf(Uri.fromFile(app.library.file(item))))
                                        check(saved.size == 1) { "Could not copy. Check free storage." }
                                        app.library.rename(saved.single().id, item.name)
                                        notice = if(target==LibraryKind.TRENDING)"Copied to Trending" else "Copied to Recent • ${target.title}"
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
    onCopy: (LibraryKind) -> Unit,
    onFavourite: () -> Unit,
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
        if (kind == LibraryKind.VIDEO_FX || kind == LibraryKind.TRENDING || kind == LibraryKind.RECENT_VIDEO || kind == LibraryKind.OVERLAYS) {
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
            if (kind == LibraryKind.VIDEO_FX || kind == LibraryKind.TRENDING || kind.name.startsWith("RECENT_")) {
                TextButton(onClick = onFavourite, contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.testTag("favourite_${item.id}")) {
                    Icon(if (item.favourite) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = if (item.favourite) "Remove from favourites" else "Add to favourites",
                        tint = if (item.favourite) Color(0xFFFFD54F) else Accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Favourite", fontSize = 11.sp)
                }
            }
            val destination=when(kind){
                LibraryKind.VIDEO_FX,LibraryKind.TRENDING -> LibraryKind.RECENT_VIDEO
                LibraryKind.SOUND_FX -> LibraryKind.RECENT_SOUND
                LibraryKind.MUSIC -> LibraryKind.RECENT_MUSIC
                else -> null
            }
            if(destination!=null) TextButton(enabled=!copying,onClick={onCopy(destination)},contentPadding=PaddingValues(0.dp)){Text("Copy to Recent",fontSize=11.sp)}
            if (kind == LibraryKind.VIDEO_FX) TextButton(enabled = !copying, onClick = { onCopy(LibraryKind.TRENDING) }, contentPadding = PaddingValues(0.dp)) { Text("Copy to Trending", fontSize = 11.sp) }
        }
        IconButton(onClick = onInsert) { Icon(Icons.Filled.Add, contentDescription = "Insert ${item.name}") }
        IconButton(onClick = onRename) { Icon(Icons.Filled.Edit, contentDescription = "Rename") }
        IconButton(onClick = onRemove) { Icon(Icons.Filled.Delete, contentDescription = "Remove") }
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
