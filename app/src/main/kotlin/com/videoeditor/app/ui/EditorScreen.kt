package com.videoeditor.app.ui

import android.view.TextureView
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import com.videoeditor.core.CutMotion
import com.videoeditor.app.media.drawCover
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import com.videoeditor.core.AutoCutStrength
import com.videoeditor.app.media.AutoCutOutcome
import com.videoeditor.app.media.LiveFrames
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import com.videoeditor.core.ClipTools
import com.videoeditor.core.EditorTool
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoFilter
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vignette
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.KeyboardVoice
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.videoeditor.app.App
import com.videoeditor.app.data.LibraryKind
import com.videoeditor.app.media.CanvasFormat
import com.videoeditor.core.Align
import com.videoeditor.core.Clip
import androidx.compose.foundation.layout.PaddingValues
import com.videoeditor.core.Compound
import com.videoeditor.core.FrameState
import com.videoeditor.core.Framing
import com.videoeditor.app.media.ExportSpeed
import com.videoeditor.core.MediaKind
import com.videoeditor.core.TimelineOps
import com.videoeditor.core.Track
import kotlinx.coroutines.delay

/** Step 2: the editing screen - preview, play/pause, timeline and toolbars. */
@Composable
fun EditorScreen(app: App, projectId: Long, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ctl = remember { EditorController(app, projectId, scope) }
    DisposableEffect(Unit) { onDispose { ctl.release() } }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                ctl.player.pause()
                ctl.save()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val launchReview=rememberReviewLauncher(ctl,app)
    var speedDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var exportSpeed by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(ExportSpeed.ORIGINAL) }
    val notifyPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){
        ctl.export(exportSpeed)
    }
    if(speedDialog){
        Dialog(onDismissRequest={speedDialog=false}){
            Surface(shape=RoundedCornerShape(18.dp),color=Panel,contentColor=Color.White){
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
                    verticalArrangement=Arrangement.spacedBy(12.dp)){
                    Text("Export speed",fontWeight=FontWeight.Bold,fontSize=20.sp)
                    Text(ctl.resolution.label+"  ·  "+formatTime(ctl.timeline.durationMs)+" → "+
                        formatTime(exportSpeed.duration(ctl.timeline.durationMs)),color=Accent,fontSize=15.sp)
                    for(pair in ExportSpeed.values().toList().chunked(2)){
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                            for(option in pair){
                                val chosen=option==exportSpeed
                                Button({exportSpeed=option},modifier=Modifier.weight(1f).testTag("rate"+option.name),
                                    colors=ButtonDefaults.buttonColors(containerColor=if(chosen)Accent else Color(0xff30323a),
                                        contentColor=if(chosen)Color.Black else Color.White)){
                                    Text(option.label,fontSize=16.sp)
                                }
                            }
                        }
                    }
                    Text("Entire video · Keep voice pitch",fontSize=13.sp,color=Color.LightGray)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){
                        TextButton({speedDialog=false},Modifier.testTag("rateCancel")){Text("Cancel")}
                        Spacer(Modifier.width(10.dp))
                        Button({
                            speedDialog=false
                            val permission=android.Manifest.permission.POST_NOTIFICATIONS
                            val prefs=app.getSharedPreferences("export_permissions",0)
                            if(android.os.Build.VERSION.SDK_INT>=33 && app.checkSelfPermission(permission)!=android.content.pm.PackageManager.PERMISSION_GRANTED && !prefs.getBoolean("asked",false)){
                                prefs.edit().putBoolean("asked",true).apply()
                                notifyPermission.launch(permission)
                            }else ctl.export(exportSpeed)
                        },Modifier.testTag("rateExport")){Text("Export")}
                    }
                }
            }
        }
    }
    val exportView = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(ctl.exporting) {
        val was = exportView.keepScreenOn
        if (ctl.exporting) exportView.keepScreenOn = true
        onDispose { exportView.keepScreenOn = was }
    }

    val playing by ctl.player.isPlaying.collectAsState()

    // Keep the picker and destination alive independently of the library window.
    var pendingLibrary by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<LibraryKind?>(null) }
    fun acceptLibraryFiles(uris:List<android.net.Uri>) {
        val destination=pendingLibrary ?: return
        pendingLibrary=null
        if(uris.isEmpty())return
        if(ctl.library==null)ctl.library=destination
        ctl.importToLibrary(destination,uris.distinct())
    }
    val libraryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        acceptLibraryFiles(it)
    }
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) {
        acceptLibraryFiles(it)
    }
    fun chooseFiles(target:LibraryKind,gallery:Boolean=false) {
        pendingLibrary=target
        ctl.libraryNotice=null
        try {
            if(gallery) {
                val request=androidx.activity.result.PickVisualMediaRequest.Builder()
                    .setMediaType(ActivityResultContracts.PickVisualMedia.VideoOnly).build()
                galleryPicker.launch(request)
            } else libraryPicker.launch(arrayOf(target.mime))
        } catch(e:Exception) {
            pendingLibrary=null
            ctl.libraryNotice=if(gallery)"Gallery unavailable. Try Files & Google Drive." else "File picker unavailable. Try Add Folder."
        }
    }
    val greenPicker = rememberMediaImporter(videoOnly=false,multiple=false){ uris ->
        uris.firstOrNull()?.let { ctl.addOverlay(it,true) }
    }
    val importOverlay = rememberMediaImporter(videoOnly = false, multiple = false) { uris ->
        uris.firstOrNull()?.let { ctl.addOverlay(it) }
    }
    val importOverlayLibrary = rememberMediaImporter(videoOnly = false, multiple = true) { uris ->
        ctl.importToLibrary(LibraryKind.OVERLAYS, uris)
    }
    val importMain = rememberMediaImporter(videoOnly = false, multiple = true) { uris ->
        ctl.appendMedia(uris)
    }
    var showStretch by remember { mutableStateOf(false) }
    var showToolSearch by remember { mutableStateOf(false) }
    var searchAnchorMs by remember { mutableStateOf(0L) }
    fun searchableOverlay(): Clip? {
        val selected = ctl.timeline.selected
        return selected?.takeIf { it.track == Track.OVERLAY && !it.isCompound }
            ?: ctl.timeline.track(Track.OVERLAY).filter { !it.isCompound && it.contains(ctl.player.positionMs.value) }.maxByOrNull { it.layer }
    }
    fun toolUnavailable(tool: EditorTool): String? {
        val selected = ctl.timeline.selected
        val main = selected?.track == Track.MAIN
        val video = selected?.kind == MediaKind.VIDEO
        val visual = selected?.let { it.track == Track.MAIN || it.track == Track.OVERLAY } == true
        return when(tool) {
            EditorTool.REMOVE_BG, EditorTool.RESTORE_BG -> {
                val overlay = searchableOverlay()
                if(overlay == null) "Select an overlay at the playhead first"
                else {
                    val removed = com.videoeditor.core.Visual.parse(overlay.style).matte.isNotEmpty()
                    if(tool == EditorTool.RESTORE_BG && !removed) "No removed background to restore"
                    else if(tool == EditorTool.REMOVE_BG && removed) "Background already removed; use Restore BG"
                    else null
                }
            }
            EditorTool.EXTRACT_AUDIO -> if(video && selected?.isAudible == true) null else "Select a video with audio"
            EditorTool.MUTE -> if(selected?.isAudible == true && selected.audio.volume != 0f) null else "Select an audible clip"
            EditorTool.UNMUTE -> if(selected?.isAudible == true && selected.audio.volume == 0f) null else "Select a muted clip"
            EditorTool.KEYFRAME -> if(video || selected?.kind == MediaKind.IMAGE) null else "Select a video or image"
            EditorTool.SPLIT, EditorTool.COPY, EditorTool.DUPLICATE, EditorTool.DELETE -> if(selected != null) null else "Select a clip first"
            EditorTool.SPLIT_SCENES -> if(video) null else "Select a video first"
            EditorTool.TRANSITION -> if(main) null else "Select a main clip first"
            EditorTool.AUTO_CUT -> if(main && video) null else "Select a main video first"
            EditorTool.VOICE_ENHANCE -> if(selected?.isAudible == true) null else "Select a clip with audio"
            EditorTool.CROP, EditorTool.MIRROR -> if(visual && selected?.isCompound == false) null else "Select a video or image"
            EditorTool.UNCOMPOUND -> if(selected?.isCompound == true) null else "Select a compound clip"
            EditorTool.PASTE -> if(EditorController.clipboard != null) null else "Copy a clip first"
            EditorTool.AUTO_DUCK -> if(selected?.track == Track.OVERLAY && video && selected.isAudible) null else "Select a video overlay with audio"
            EditorTool.TEXT_STYLE, EditorTool.EDIT_TEXT -> if(selected?.kind == MediaKind.TEXT) null else "Select a text clip"
            else -> null
        }
    }
    fun executeTool(tool: EditorTool) {
        if(toolUnavailable(tool) != null) return
        showToolSearch = false
        val selected = ctl.timeline.selected
        when(tool) {
            EditorTool.REMOVE_BG, EditorTool.RESTORE_BG -> {
                val overlay = searchableOverlay() ?: return
                if(selected?.id != overlay.id) ctl.select(overlay.id)
                ctl.removeOverlayBg()
            }
            EditorTool.VIDEO_FX -> ctl.library = LibraryKind.VIDEO_FX
            EditorTool.SOUND_FX -> ctl.library = LibraryKind.SOUND_FX
            EditorTool.BG_MUSIC -> ctl.library = LibraryKind.MUSIC
            EditorTool.ADD_VIDEO -> ctl.openTimelineVideo()
            EditorTool.RECENT -> ctl.openRecent()
            EditorTool.OVERLAY_FOLDER -> ctl.library = LibraryKind.OVERLAYS
            EditorTool.IMAGE_SEARCH -> { ctl.player.pause(); ctl.imageSearch = true }
            EditorTool.ADD_OVERLAY -> importOverlay()
            EditorTool.CAPTIONS -> ctl.captionSheet = true
            EditorTool.TEXT -> ctl.addText()
            EditorTool.VOICE -> ctl.openTool("Voice")
            EditorTool.ISOLATE_VOICE -> ctl.toggleIsolateVoice()
            EditorTool.EXTRACT_AUDIO -> ctl.extractAudio()
            EditorTool.MUTE, EditorTool.UNMUTE -> ctl.toggleMute()
            EditorTool.KEYFRAME -> ctl.toggleKeyframe()
            EditorTool.SPLIT -> ctl.split()
            EditorTool.SPLIT_SCENES -> ctl.splitScenes()
            EditorTool.TRANSITION -> ctl.openTool("Transition")
            EditorTool.VOICE_ENHANCE -> ctl.openVoice()
            EditorTool.GREEN_SCREEN -> if(selected?.track == Track.OVERLAY) ctl.openTool("Green screen") else greenPicker()
            EditorTool.AUTO_CUT -> ctl.autoCut()
            EditorTool.CROP -> ctl.openTool("Crop")
            EditorTool.MIRROR -> ctl.mirrorSelected()
            EditorTool.COMPOUND -> ctl.startCompound()
            EditorTool.UNCOMPOUND -> ctl.uncompoundSelected()
            EditorTool.COPY -> ctl.copySelected()
            EditorTool.PASTE -> ctl.paste()
            EditorTool.DUPLICATE -> ctl.duplicateSelected()
            EditorTool.DELETE -> ctl.deleteSelected()
            EditorTool.AUTO_DUCK -> ctl.toggleDucking()
            EditorTool.TEXT_STYLE -> ctl.textStyleSheet = true
            EditorTool.EDIT_TEXT -> ctl.editingTextId = selected?.id
            EditorTool.WIDTH_HEIGHT -> showStretch = true
        }
    }
    // Status messages are shown as a small pill over the top of the preview. It does not take
    // touches and never covers the timeline, so gestures keep working while it is visible.
    var shownMessage by remember { mutableStateOf<String?>(null) }
    val message = ctl.message
    LaunchedEffect(message) {
        if (message != null) {
            shownMessage = message
            ctl.message = null // restarts this effect, so the timer lives in its own effect below
        }
    }
    LaunchedEffect(shownMessage) {
        if (shownMessage != null) {
            kotlinx.coroutines.delay(2500)
            shownMessage = null
        }
    }

    Box(Modifier.fillMaxSize().background(Bg)) {
        Column(Modifier.fillMaxSize()) {
            // top bar: close, project name, quality label, export
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.Close, contentDescription = "Close project")
                }
                ProjectFormatMenu(ctl, Modifier.weight(1f))
                IconButton(
                    onClick = { ctl.player.pause(); searchAnchorMs = ctl.player.positionMs.value; showToolSearch = true },
                    enabled = ctl.loaded && ctl.busy == null && ctl.multiPick == null,
                    modifier = Modifier.testTag("toolSearchButton"),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = "Search tools")
                }
                ResolutionMenu(ctl)
                Button(
                    modifier=Modifier.testTag("openExport"),
                    onClick = {
                        ctl.player.pause()
                        exportSpeed=ExportSpeed.ORIGINAL
                        speedDialog=true
                    },
                    enabled = ctl.loaded && ctl.busy == null,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal=13.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black),
                ) {
                    Text("Export", fontWeight = FontWeight.SemiBold)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
            }

            // video preview
            Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black).padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                if (ctl.loaded) LivePreview(ctl)
            }

            Row(Modifier.fillMaxWidth().padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                        PlayheadTime(ctl)
                        Text(formatTime(ctl.timeline.durationMs),fontSize=11.sp,lineHeight=13.sp,color=Color.LightGray,maxLines=1)
                    }
                    FormatMenu(ctl)
                }
                IconButton(onClick = { ctl.player.toggle() }) {
                    Icon(
                        if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        modifier = Modifier.size(34.dp),
                    )
                }
                Row(Modifier.weight(1f),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically) {
                Text(
                    "W\u00D7H",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (showStretch) Accent else Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Panel)
                        .clickable { showStretch = !showStretch }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
                IconButton(onClick = { ctl.undo() }, enabled = ctl.canUndo) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                }
                IconButton(onClick = { ctl.redo() }, enabled = ctl.canRedo) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                }
            }

            }

            // W x H panel: make the selected clip (or the one under the playhead) wider / taller
            if (showStretch) {
                val target = ctl.timeline.selected?.takeIf { it.track == Track.MAIN || it.track == Track.OVERLAY }
                    ?: TimelineOps.locate(ctl.timeline, ctl.player.positionMs.collectAsState().value)?.clip
                if (target != null) {
                    Column(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 12.dp, vertical = 4.dp)) {
                        StretchSlider("Width", target.stretchX) { ctl.stretch(target.id, it, target.stretchY) }
                        StretchSlider("Height", target.stretchY) { ctl.stretch(target.id, target.stretchX, it) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (target.track == Track.OVERLAY) "Overlay" else "Main video",
                                fontSize = 12.sp, color = Color.Gray, modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { ctl.stretch(target.id, 1f, 1f) }) { Text("Reset") }
                            TextButton(onClick = { showStretch = false }) { Text("Done") }
                        }
                    }
                }
            }

            // timeline
            TimelineView(ctl, Modifier.fillMaxWidth().height(remember(ctl.timeline){timelineHeight(ctl.timeline)}), onAddMedia = { importMain() })

            // toolbars
            val selected = ctl.timeline.selected
            val clipboard = EditorController.clipboard
            var shelf by remember(selected?.id,ctl.multiPick!=null) { mutableStateOf("") }
            androidx.activity.compose.BackHandler(enabled=shelf.isNotEmpty()){shelf=""}
            if (ctl.multiPick != null) {
                MultiSelectBar(ctl,app,launchReview)
            } else if (selected == null) {
                Row(Modifier.fillMaxWidth().background(Panel).padding(vertical=7.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    if(shelf.isNotEmpty()) IconButton(onClick={shelf=""}){
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft,"Back to tools")
                    }
                    key(shelf) {
                        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                            when(shelf) {
                                "Audio" -> {
                                    ToolButton(Icons.Filled.MusicNote,"BG Music"){ctl.library=LibraryKind.MUSIC}
                                    ToolButton(Icons.Filled.GraphicEq,"Sound FX"){ctl.library=LibraryKind.SOUND_FX}
                                    ToolButton(Icons.Filled.Mic,"Voice"){ctl.openTool("Voice")}
                                    ToolButton(Icons.Filled.KeyboardVoice,"Isolate voice",on=ctl.isolateOn){ctl.toggleIsolateVoice()}
                                }
                                "Overlay" -> {
                                    ToolButton(Icons.Filled.Add,"Add overlay"){importOverlay()}
                                    ToolButton(Icons.Filled.Folder,"Overlay Folder"){ctl.library=LibraryKind.OVERLAYS}
                                    ToolButton(Icons.Filled.Search,"Image Search"){ctl.player.pause();ctl.imageSearch=true}
                                    ToolButton(Icons.Filled.Wallpaper,"Green screen"){ctl.player.pause();greenPicker()}
                                }
                                else -> {
                                    ToolButton(Icons.Filled.ContentCut,"Edit"){
                                        TimelineOps.locate(ctl.timeline,ctl.player.positionMs.value)?.let{ctl.select(it.clip.id)}
                                    }
                                    ToolButton(Icons.Filled.MusicNote,"Audio"){shelf="Audio"}
                                    ToolButton(Icons.Filled.TextFields,"Text"){ctl.addText()}
                                    ToolButton(Icons.Filled.Layers,"Overlay"){shelf="Overlay"}
                                    ToolButton(Icons.Filled.ClosedCaption,"Captions"){ctl.captionSheet=true}
                                    ToolButton(Icons.Filled.History,"Recent"){ctl.openRecent()}
                                    ToolButton(Icons.Filled.Movie,"Video FX"){ctl.library=LibraryKind.VIDEO_FX}
                                    ToolButton(Icons.Filled.MergeType,"Compound"){ctl.startCompound()}
                                    if(clipboard!=null) ToolButton(Icons.Filled.ContentPaste,"Paste"){ctl.paste()}
                                }
                            }
                        }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().background(Panel).padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
                    IconButton(onClick={ctl.select(null)}) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft,"Back",modifier=Modifier.size(30.dp))
                    }
                    // Keep Delete pinned beside Back so horizontal scrolling never hides it.
                    ToolButton(Icons.Filled.Delete,"Delete",modifier=Modifier.testTag("pinnedDelete")){ctl.deleteSelected()}
                    val main=selected.track==Track.MAIN
                    val overlay=selected.track==Track.OVERLAY
                    val scroll=key(selected.id){rememberScrollState()}
                    Row(Modifier.weight(1f).horizontalScroll(scroll)){
                        if(selected.kind==MediaKind.TEXT){
                            ToolButton(Icons.Filled.Edit,"Edit"){ctl.editingTextId=selected.id}
                            ToolButton(Icons.Filled.Palette,"Style"){ctl.textStyleSheet=true}
                        }
                        var panel by remember(selected.id){ mutableStateOf("") }
                        if(main && selected.kind==MediaKind.VIDEO){
                            if(!selected.isCompound) ToolButton(Icons.Filled.AutoFixHigh,"Cut Silence"){ctl.autoCut()}
                            ToolButton(Icons.Filled.CompareArrows,"Trim",modifier=Modifier.testTag("openTrim")){ctl.player.pause();panel="trim"}
                            if(panel=="trim") CutRange(selected.sourceUri,selected.sourceDurationMs,selected.sourceStartMs,selected.sourceEndMs,
                                {panel=""}){a,b->ctl.applyTrim(selected.id,a,b);panel=""}
                        }
                        ToolButton(Icons.Filled.ContentCut,"Split"){ctl.split()}
                        if(selected.kind==MediaKind.VIDEO || selected.kind==MediaKind.IMAGE || (selected.isCompound && (main || overlay))){
                            val zoomStyle=com.videoeditor.core.Visual.parse(selected.style)
                            ToolButton(Icons.Filled.ZoomIn,"Zoom",on=zoomStyle.hasZoom,modifier=Modifier.testTag("openZoom")){ctl.player.pause();panel="zoom"}
                            if(panel=="zoom") ClipZoom(zoomStyle.zoomStart,zoomStyle.zoomEnd,{panel=""}){start,end->ctl.setClipZoom(selected.id,start,end);panel=""}
                        }
                        
                        if(overlay && selected.isAudible && selected.kind==MediaKind.VIDEO)
                            ToolButton(Icons.Filled.GraphicEq,"Auto Ducking",on=selected.audio.duckMain){ctl.toggleDucking()}
                        if(overlay && !selected.isCompound){
                            val removed=ctl.previewVisual(selected).matte.isNotEmpty()
                            ToolButton(Icons.Filled.Person,if(removed)"Restore BG" else "Remove BG",on=removed){ctl.removeOverlayBg()}
                        }
                        if(selected.kind==MediaKind.VIDEO || selected.kind==MediaKind.IMAGE){
                            val playhead by ctl.player.positionMs.collectAsState()
                            val atKey=selected.contains(playhead) && ClipTools.near(selected,playhead)!=null
                            ToolButton(Icons.Filled.Diamond,if(atKey)"Remove key" else "Keyframe",on=atKey){ctl.toggleKeyframe()}
                        }
                        if(selected.isAudible){
                            val muted=selected.audio.volume==0f
                            ToolButton(if(muted) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,if(muted)"Unmute" else "Mute",on=muted){ctl.toggleMute()}
                        }
                        if(selected.kind==MediaKind.VIDEO){
                            ToolButton(Icons.Filled.MusicNote,"Extract Audio"){ctl.extractAudio()}
                            ToolButton(Icons.Filled.Movie,"Split Scenes"){ctl.splitScenes()}
                        }
                        if(main) ToolButton(Icons.Filled.SwapHoriz,"Transition"){ctl.openTool("Transition")}
                        if(selected.isAudible) ToolButton(Icons.Filled.RecordVoiceOver,"Voice enhance"){ctl.openVoice()}
                        if(selected.isCompound) ToolButton(Icons.Filled.CallSplit,"Uncompound"){ctl.uncompoundSelected()}
                        ToolButton(Icons.Filled.MergeType,"Compound"){ctl.startCompound()}
                        ToolButton(Icons.Filled.ContentCopy,"Copy"){ctl.copySelected()}
                        if(clipboard!=null) ToolButton(Icons.Filled.ContentPaste,"Paste"){ctl.paste()}
                        ToolButton(Icons.Filled.FileCopy,"Duplicate"){ctl.duplicateSelected()}
                        if(main || overlay){
                            ToolButton(Icons.Filled.Crop,"Crop"){ctl.openTool("Crop")}
                            ToolButton(Icons.Filled.Flip,"Mirror"){ctl.mirrorSelected()}
                            ToolButton(Icons.Filled.Wallpaper,"Green screen"){
                                if(main){ctl.player.pause();greenPicker()}else ctl.openTool("Green screen")
                            }
                        }
                        if(main){
                            ToolButton(Icons.Filled.KeyboardVoice,"Isolate voice",on=ctl.isolateOn){ctl.toggleIsolateVoice()}
                            ToolButton(Icons.AutoMirrored.Filled.ArrowBack,"Move left"){ctl.moveSelectedMain(-1)}
                            ToolButton(Icons.AutoMirrored.Filled.ArrowForward,"Move right"){ctl.moveSelectedMain(1)}
                        }
                        if(selected.name==com.videoeditor.core.Captions.AUTO_NAME){
                            ToolButton(Icons.Filled.ClosedCaption,"Captions"){ctl.captionSheet=true}
                            ToolButton(Icons.Filled.DeleteSweep,"Remove all"){ctl.removeAutoCaptions()}
                        }
                    }
                }
            }
        }

        if (ctl.voiceOpen) VoicePanel(ctl, Modifier.align(Alignment.BottomCenter))
        if (ctl.processingDialogShown) ProcessingDialog(ctl)

        shownMessage?.let { text ->
            Box(
                Modifier.align(Alignment.TopCenter)
                    .padding(top = 72.dp, start = 24.dp, end = 24.dp)
                    .background(Color(0xE6202124), RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("statusMessage")
            ) {
                Text(text, color = Color.White, fontSize = 13.sp)
            }
        }
    }

    if (showToolSearch) ToolSearchDialog(
        app = app,
        anchorMs = searchAnchorMs,
        onDismiss = { showToolSearch = false },
        unavailable = ::toolUnavailable,
        onChoose = ::executeTool,
        onInsert = { item ->
            if (ctl.insertSearchedMedia(item, searchAnchorMs)) {
                showToolSearch = false
                true
            } else false
        },
    )

    ctl.autoCutReview?.let { review ->
        AutoCutSheet(ctl, review)
    }

    if(ctl.tool.isNotEmpty()) VisualTools(ctl)
    if (ctl.captionSheet) CaptionSheet(ctl)
    ctl.editingTextId?.let { TextEditDialog(ctl, it) }
    if (ctl.textStyleSheet) TextStyleSheet(ctl)

    ctl.library?.let { kind ->
        LaunchedEffect(kind) { ctl.player.pause() }
        LibraryDialog(
            app = app,
            kind = kind,
            onDismiss = { ctl.library = null },
            onAdd = { if(kind==LibraryKind.OVERLAYS) importOverlayLibrary() else chooseFiles(kind) },
            onVideoSource = { target, gallery -> chooseFiles(target,gallery) },
            importStatus = ctl.libraryNotice,
            mainInsert = ctl.insertOnMain,
            onSearch = { ctl.imageSearch = true },
            onKindChange = { ctl.library = it },
            onInsert = { ctl.insertFromLibrary(LibraryKind.valueOf(it.kind), it) },
        )
    }

    if (ctl.imageSearch) ImageSearchDialog(app, onDismiss = { ctl.imageSearch = false }, onSaved = {
        ctl.imageSearch = false
        ctl.library = LibraryKind.OVERLAYS
    })

    ctl.busy?.let { busy ->
        Dialog(onDismissRequest = { }, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
            Surface(shape = RoundedCornerShape(16.dp), color = Panel) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(busy.label, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    val p = busy.progress
                    if (p != null) {
                        LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Text("${(p * 100).toInt()}%", fontSize = 12.sp, color = Color.Gray)
                    } else {
                        CircularProgressIndicator()
                    }
                    if(ctl.scanningScenes)TextButton(onClick={ctl.cancelScan()}){Text("Cancel")}
                    if(ctl.removingBg)TextButton(onClick={ctl.cancelCutout()}){Text("Cancel")}
                    if (ctl.exporting) {
                        Text("You can switch apps. Export continues in the background.",fontSize=13.sp,textAlign=TextAlign.Center)
                        TextButton(onClick = { ctl.cancelExport() }, modifier = Modifier.testTag("exportCancel")) { Text("Cancel export") }
                    }
                    if (ctl.captionsRunning) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { ctl.stopCaptionWork() }, modifier = Modifier.testTag("captionsCancel")) { Text("Cancel") }
                    }
                }
            }
        }
    }
}

/** Drop-down to switch the video format: original shape, 16:9, 9:16 or 1:1. */
@Composable
private fun ResolutionMenu(ctl:EditorController){
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.testTag("exportSize").clip(RoundedCornerShape(8.dp)).background(Panel)
            .clickable(enabled=ctl.busy==null){open=true}.padding(horizontal=6.dp,vertical=10.dp),
            verticalAlignment=Alignment.CenterVertically){
            Text(ctl.resolution.label,fontWeight=FontWeight.SemiBold,fontSize=13.sp)
            Icon(Icons.Filled.ArrowDropDown,contentDescription="Export resolution",modifier=Modifier.size(16.dp))
        }
        DropdownMenu(expanded=open,onDismissRequest={open=false},containerColor=Panel){
            for(q in com.videoeditor.app.media.ExportSize.values().reversed()){
                val (w,h)=ctl.outputPixels(q)
                DropdownMenuItem(modifier=Modifier.testTag("size_${q.name}"),text={
                    Text("${q.label}   •   $w × $h",color=if(q==ctl.resolution)Accent else Color.White)
                },onClick={ctl.chooseResolution(q);open=false})
            }
        }
    }
}

@Composable
private fun ProjectFormatMenu(ctl: EditorController, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                .clickable(enabled = ctl.loaded && ctl.busy == null) { open = true }
                .testTag("projectFormatButton").padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Nock Nock ${com.videoeditor.app.BuildConfig.VERSION_NAME}", color=Accent,
                    fontWeight=FontWeight.Bold, fontSize=11.sp, lineHeight=14.sp, maxLines=1)
                Text(ctl.projectName, fontSize=14.sp, lineHeight=18.sp, maxLines=1,
                    overflow=TextOverflow.Ellipsis, fontWeight=FontWeight.SemiBold)
            }
            Icon(Icons.Filled.ArrowDropDown, contentDescription="Project aspect ratio", modifier=Modifier.size(16.dp))
        }
        FormatOptions(ctl, open, { open = false }, "projectFormat")
    }
}

@Composable
private fun FormatMenu(ctl: EditorController) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).background(Panel)
                .clickable { open = true }.testTag("formatButton")
                .padding(start = 5.dp, end = 1.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(ctl.format.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Change video format",modifier=Modifier.size(16.dp))
        }
        FormatOptions(ctl, open, { open = false }, "format")
    }
}

@Composable
private fun FormatOptions(ctl: EditorController, open: Boolean, dismiss: () -> Unit, tagPrefix: String) {
    DropdownMenu(expanded = open, onDismissRequest = dismiss) {
        Text("Aspect ratio", color=Accent, fontSize=12.sp, fontWeight=FontWeight.SemiBold,
            modifier=Modifier.padding(horizontal=14.dp, vertical=8.dp))
        for (option in CanvasFormat.values()) {
            val chosen = option == ctl.format
            val ratio = option.ratio ?: ctl.timeline.main.firstOrNull()?.aspect ?: (16f / 9f)
            val width = if (ratio >= 1f) 28.dp else 28.dp * ratio
            val height = if (ratio <= 1f) 28.dp else 28.dp / ratio
            DropdownMenuItem(
                modifier = Modifier.testTag("${tagPrefix}_${option.name}"),
                leadingIcon = {
                    Box(Modifier.size(32.dp), contentAlignment=Alignment.Center) {
                        Box(Modifier.size(width, height).border(1.5.dp, if(chosen) Accent else Color.LightGray, RoundedCornerShape(2.dp)))
                    }
                },
                text = { Text(option.label, fontWeight=if(chosen) FontWeight.Bold else FontWeight.Normal,
                    color=if(chosen) Accent else Color.White) },
                trailingIcon = { if(chosen) Icon(Icons.Filled.Check, contentDescription="Selected", tint=Accent) },
                onClick = { ctl.chooseFormat(option); dismiss() },
            )
        }
    }
}

@Composable
private fun StretchSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.sp, modifier = Modifier.width(52.dp))
        Slider(
            value = value.coerceIn(0.5f, 2f),
            onValueChange = onChange,
            valueRange = 0.5f..2f,
            modifier = Modifier.weight(1f),
        )
        Text("${(value * 100).toInt()}%", fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.width(48.dp))
    }
}

/**
 * AutoCut review: shows what will be removed (red) and kept (blue) for the chosen strength
 * before anything changes. Changing the strength re-plans instantly (no new analysis).
 */
@Composable
private fun AutoCutSheet(ctl: EditorController, review: AutoCutOutcome.Ready) {
    PauseDialog(review,ctl.autoCutStrength,ctl::cancelAutoCut){level->
        ctl.autoCutStrength=level
        ctl.applyAutoCut()
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun PauseDialog(review:AutoCutOutcome.Ready,initial:AutoCutStrength,cancel:()->Unit,confirm:(AutoCutStrength)->Unit) {
    val context=androidx.compose.ui.platform.LocalContext.current.applicationContext
    val prefs=remember(context){context.getSharedPreferences("cut_silence",android.content.Context.MODE_PRIVATE)}
    var level by remember(review){mutableStateOf(AutoCutStrength.values().firstOrNull{
        it.name==prefs.getString("default",null)
    } ?: initial)}
    val plan = remember(review,level) { review.planFor(level) }
    val clip = review.clip
    Dialog(onDismissRequest = { cancel() }) {
        Surface(shape = RoundedCornerShape(16.dp), color = Panel, modifier = Modifier.testTag("autocutSheet")) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                Text("AutoCut \u2014 remove pauses", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(4.dp))
                Text("Parts where nobody speaks are removed. The video file itself is not changed.", fontSize = 12.sp, color = Color.Gray)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (strength in AutoCutStrength.values()) {
                        val chosen = strength == level
                        Text(
                            strength.label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (chosen) Color.Black else Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (chosen) Color.White else Color(0xFF2C2F37))
                                .combinedClickable(onClick={level=strength},
                                    onLongClickLabel="Save as default",
                                    onLongClick={
                                        level=strength
                                        prefs.edit().putString("default",strength.name).apply()
                                        android.widget.Toast.makeText(context,strength.label+" saved as default",android.widget.Toast.LENGTH_SHORT).show()
                                    })
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                                .testTag("autocut_${strength.name}"),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                // kept (blue) and removed (red) parts of the clip
                Canvas(Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(4.dp))) {
                    val total = (clip.sourceEndMs - clip.sourceStartMs).coerceAtLeast(1).toFloat()
                    drawRect(Color(0xFFE5484D))
                    for (k in plan.keep) {
                        val x0 = (k.startMs - clip.sourceStartMs) / total * size.width
                        val x1 = (k.endMs - clip.sourceStartMs) / total * size.width
                        drawRect(Accent, topLeft = Offset(x0, 0f), size = Size((x1 - x0).coerceAtLeast(1f), size.height))
                    }
                }
                Spacer(Modifier.height(10.dp))
                val newLength = clip.durationMs - plan.removedMs
                Text(
                    String.format(
                        java.util.Locale.US, "Removes %.1f s in %d places \u00B7 %s \u2192 %s",
                        plan.removedMs / 1000f, plan.cuts + listOf(plan.keep.firstOrNull()?.startMs != clip.sourceStartMs, plan.keep.lastOrNull()?.endMs != clip.sourceEndMs).count { it },
                        formatTime(clip.durationMs), formatTime(newLength),
                    ),
                    fontSize = 13.sp,
                    modifier = Modifier.testTag("autocutSummary"),
                )
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { cancel() },modifier=Modifier.testTag("autocutCancel")) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { confirm(level) },
                        enabled = plan.keep.isNotEmpty() && plan.removedMs >= 60,
                        modifier = Modifier.testTag("autocutApply"),
                    ) { Text("Apply") }
                }
            }
        }
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, on: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.width(when { label.length>10 -> 88.dp; label.length>7 -> 72.dp; else -> 60.dp }).clip(RoundedCornerShape(8.dp))
            .background(if (on) Accent.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 4.dp)
            .semantics { if (on) stateDescription = "On" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = if (on) Accent else LocalContentColor.current)
        Spacer(Modifier.height(2.dp))
        // long labels ("Uncompound", "Green screen") get a slightly smaller font so they fit
        val size = when {
            label.length > 11 -> 10.sp
            label.length > 9 -> 10.sp
            else -> 11.sp
        }
        Text(label, fontSize = size, lineHeight = 13.sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, color = if (on) Accent else Color.LightGray)
    }
}

/**
 * The preview: main video at the bottom, overlays composited above it (nothing is merged into
 * the source files). The black box has the aspect ratio of the rendered output, so positions in
 * the preview and in the exported video match.
 *
 * Framing gestures on the main video: two fingers move, zoom and rotate it; one finger moves it
 * while the clip is selected; a tap selects / deselects it.
 */
@Composable
private fun LivePreview(ctl:EditorController){
    PreviewCanvas(ctl,ctl.player.positionMs.collectAsState().value)
}

@Composable
private fun PlayheadTime(ctl:EditorController){
    val clock=ctl.player.positionMs.collectAsState()
    val label by remember(clock){androidx.compose.runtime.derivedStateOf{formatTime(clock.value)}}
    Text(label,fontSize=12.sp,lineHeight=14.sp,fontWeight=FontWeight.Medium,maxLines=1)
}

@Composable
private fun PreviewCanvas(ctl: EditorController, position: Long) {
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
        val aspect = ctl.canvasAspect
        val canvasW: Dp = if (aspect > maxWidth / maxHeight) maxWidth else maxHeight * aspect
        val canvasH: Dp = canvasW / aspect
        val density = LocalDensity.current
        val canvasWPx = with(density) { canvasW.toPx() }
        val canvasHPx = with(density) { canvasH.toPx() }

        // `top` is the clip the user edits (a compound counts as one clip); `current` is what is
        // drawn: for a compound, the piece inside it that plays at this moment.
        val top = TimelineOps.locate(ctl.timeline, position)?.clip?.let { ClipTools.pose(it,position) }
        val current = TimelineOps.locate(ctl.flat, position)?.clip?.let { ClipTools.rendered(it,position) }
        val latest by rememberUpdatedState(top)

        // running state of the current framing gesture (unsnapped values) and the active guides
        val haptics = LocalHapticFeedback.current
        val gesture = remember { FramingGesture() }

        // small read-out (position, angle, zoom) shown while the video is being framed
        var readoutTick by remember { mutableStateOf(0L) }
        var showReadout by remember { mutableStateOf(false) }
        LaunchedEffect(readoutTick) {
            if (readoutTick != 0L) {
                showReadout = true
                delay(900)
                showReadout = false
            }
        }

        // Where a main clip sits: fitted into the frame, then zoomed / moved / rotated.
        fun placeFor(c: Clip): Modifier {
            val v=ctl.previewVisual(c)
            val clipAspect = c.aspect.coerceAtLeast(0.01f)*v.width/v.height
            val fitW: Dp = if (clipAspect > aspect) canvasW else canvasH * clipAspect
            // Keep the texture at its fitted size. Scaling its layer avoids layout
            // clamping above 100% and keeps the pivot at the clip centre.
            val w = fitW
            val h = fitW / clipAspect
            val zoom = TimelineOps.mainZoom(c)
            return Modifier
                .offset(x = canvasW * c.posX - w / 2, y = canvasH * c.posY - h / 2)
                .size(w, h)
                .graphicsLayer {
                    scaleX=zoom*c.stretchX
                    scaleY=zoom*c.stretchY
                    rotationZ=c.rotation
                }
                .sourceWindow(v)
        }
        val place: Modifier = if (current != null) placeFor(current) else Modifier
        val motion=remember(ctl.flat,ctl.draftVisual,ctl.allCuts){
            CutMotion(ctl.flat.main.map { it.copy(style=ctl.previewVisual(it).encode()) })
        }
        val pose=motion.at(position)
        val liveFrame by LiveFrames.frame.collectAsState()

        // Not clipped itself, so the selection border may reach outside the frame.
        Box(Modifier.size(canvasW, canvasH).testTag("videoFrame")) {
            Box(Modifier.matchParentSize().clip(RoundedCornerShape(10.dp)).background(Color.Black)) {
                Box(Modifier.matchParentSize().graphicsLayer {
                    scaleX=pose.scale;scaleY=pose.scale
                    rotationZ=pose.angle
                    translationX=size.width*pose.dx;translationY=size.height*pose.dy
                }) {
                if (current != null) {
                    AndroidView(
                        factory = { context ->
                            TextureView(context).also { ctl.player.main.setVideoTextureView(it) }
                        },
                        onRelease = {
                            try {
                                ctl.player.main.clearVideoTextureView(it)
                            } catch (e: Exception) {
                                // player already released
                            }
                        },
                        modifier = place,
                    )
                    // Image clips on the main track are drawn here.
                    if (current.kind == MediaKind.IMAGE) {
                        Thumb(
                            current.sourceUri, MediaKind.IMAGE, 0, place,
                            maxSize = 1280, contentScale = ContentScale.FillBounds, background = Color.Black,
                        )
                    }
                }

                }
                if(pose.amount>0) androidx.compose.foundation.Canvas(Modifier.matchParentSize()){
                    drawIntoCanvas { drawCover(it.nativeCanvas,size.width,size.height,pose) }
                }
                // While a trim handle is dragged: the exact frame at the moving edge.
                val trimmed = ctl.liveTrimPiece
                val frame = liveFrame
                if (trimmed != null && frame != null && frame.uri == trimmed.sourceUri) {
                    Box(Modifier.matchParentSize().background(Color.Black))
                    Image(
                        bitmap = frame.bitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = placeFor(trimmed).testTag("liveTrimFrame"),
                    )
                }

                // Touch layer for the main video. It lies above the video surface so the gestures
                // always arrive here, and below the overlays so they keep their own gestures.
                Box(
                    Modifier
                        .matchParentSize()
                        .testTag("previewCanvas")
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onLongPress = {
                                    latest?.let {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        ctl.longPress(it.id)
                                    }
                                },
                            ) { ctl.select(latest?.id) }
                        }
                        // finger(s) lifted: the guides go away
                        .onGestureEnd(Unit) {
                            ctl.alignGuides = 0
                            gesture.snapKey = 0
                            gesture.clipId = null     // the next gesture starts from where the clip is
                        }
                        .pointerInput(canvasWPx, canvasHPx, aspect) {
                            val tolerancePx = ALIGN_TOLERANCE.toPx()
                            detectTransformGestures { _, pan, zoom, rotation ->
                                val c = latest ?: return@detectTransformGestures
                                val twoFingers = zoom != 1f || rotation != 0f
                                if (twoFingers || c.selected) {
                                    val now = System.nanoTime()
                                    // a new gesture starts from where the clip is now
                                    if (gesture.clipId != c.id || now - gesture.lastEvent > 400_000_000L) {
                                        gesture.clipId = c.id
                                        gesture.x = c.posX
                                        gesture.y = c.posY
                                        gesture.zoom = TimelineOps.mainZoom(c)
                                        gesture.rotation = c.rotation
                                        gesture.snapKey = 0
                                    }
                                    gesture.lastEvent = now
                                    gesture.x = (gesture.x + pan.x / canvasWPx).coerceIn(0f, 1f)
                                    gesture.y = (gesture.y + pan.y / canvasHPx).coerceIn(0f, 1f)
                                    gesture.zoom = (gesture.zoom * zoom)
                                        .coerceIn(TimelineOps.MIN_MAIN_ZOOM, TimelineOps.MAX_MAIN_ZOOM)
                                    gesture.rotation += rotation
                                    // lock onto centre / edges / straight angles when close to them
                                    val snapped = Framing.snap(
                                        FrameState(gesture.x, gesture.y, gesture.zoom, gesture.rotation),
                                        c.aspect, aspect, c.stretchX, c.stretchY,
                                        toleranceX = tolerancePx / canvasWPx, toleranceY = tolerancePx / canvasHPx,
                                    )
                                    if (snapped.key and gesture.snapKey.inv() != 0) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    gesture.snapKey = snapped.key
                                    // centre / edge bits are the same as Align's
                                    ctl.alignGuides = snapped.key and 63
                                    ctl.transformMain(
                                        c.id, snapped.state.x, snapped.state.y, snapped.state.zoom, snapped.state.rotation,
                                    )
                                    readoutTick = now
                                }
                            }
                        },
                )

                val total = remember(ctl.timeline){ctl.timeline.durationMs}
                val ordered = remember(ctl.flat){ctl.flat.track(Track.OVERLAY).sortedBy { it.layer }}
                // overlays, including those inside compound clips (pieces of the flat timeline)
                for (clip in ordered) {
                    key(clip.id) {
                        if (position >= clip.timelineStartMs && position < clip.timelineEndMs && position < total) {
                            OverlayView(ctl, ClipTools.pose(clip,position),position, canvasW, canvasH, canvasWPx, canvasHPx)
                        }
                    }
                }
                // captions and texts on top of everything
                TextLayer(ctl, position, canvasW, canvasH, canvasWPx, canvasHPx)
            }

            if (top != null && (top.selected || ctl.multiPick?.contains(top.id) == true)) Box(placeFor(top).border(2.dp, GuideYellow))

            // sound being processed (Voice enhance): twinkling dots over the video, like Edits
            if (ctl.processingProgress != null) VoiceSparkles(Modifier.matchParentSize())

            // Smart alignment guides: thin yellow dotted lines through the frame centre / along the
            // frame edges the element is locked onto - only while it is being moved (never exported)
            val guides = ctl.alignGuides
            if (guides != 0) {
                Canvas(Modifier.matchParentSize().testTag("alignGuides")) {
                    val dots = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                    val stroke = 1.5.dp.toPx()
                    val inset = stroke / 2f
                    // a soft dark line under the yellow dots keeps them visible on bright / yellow video
                    val shade = Color.Black.copy(alpha = 0.45f)
                    fun line(a: Offset, b: Offset) {
                        drawLine(shade, a, b, stroke * 2.2f, pathEffect = dots)
                        drawLine(GuideYellow, a, b, stroke, pathEffect = dots)
                    }
                    fun vertical(x: Float) = line(Offset(x, 0f), Offset(x, size.height))
                    fun horizontal(y: Float) = line(Offset(0f, y), Offset(size.width, y))
                    if (guides and Align.CENTER_X != 0) vertical(size.width / 2f)
                    if (guides and Align.CENTER_Y != 0) horizontal(size.height / 2f)
                    if (guides and Align.LEFT != 0) vertical(inset)
                    if (guides and Align.RIGHT != 0) vertical(size.width - inset)
                    if (guides and Align.TOP != 0) horizontal(inset)
                    if (guides and Align.BOTTOM != 0) horizontal(size.height - inset)
                }
            }

            if (showReadout && top != null) {
                val (outW, outH) = ctl.canvasPixels
                val x = ((top.posX - 0.5f) * outW).toInt()
                val y = ((top.posY - 0.5f) * outH).toInt()
                val text = String.format(
                    java.util.Locale.US, "X%d Y%d %d\u00B0 %.2f\u00D7",
                    x, y, top.rotation.toInt(), TimelineOps.mainZoom(top),
                )
                Text(
                    text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                        .background(Color(0xCC1B1D23), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun OverlayView(ctl: EditorController, clip: Clip, position:Long, canvasW: Dp, canvasH: Dp, canvasWPx: Float, canvasHPx: Float) {
    val current by rememberUpdatedState(clip)
    val haptics = LocalHapticFeedback.current
    // a piece of a compound clip belongs to the compound: taps select the compound, and it is
    // framed through the compound (not moved on its own)
    val owner = Compound.ownerId(clip.id)
    val isPiece = owner != clip.id
    val picked = ctl.multiPick?.contains(owner) == true
    val v=ctl.previewVisual(clip)
    val animatedScale=clip.scale*ClipTools.zoomFactor(clip,position,v)
    val w = canvasW * animatedScale * clip.stretchX * v.width
    val h = canvasW * animatedScale / clip.aspect.coerceAtLeast(0.01f) * clip.stretchY * v.height
    // Keep the texture within the canvas constraints. Scale the render AND its
    // pointer nodes together, otherwise large overlays lose their right/bottom hit area.
    val factor = maxOf(1f, w / canvasW, h / canvasH)
    val baseW = w / factor
    val baseH = h / factor
    val latestFactor by rememberUpdatedState(factor)
    var modifier = Modifier
        .offset(x = canvasW * clip.posX - baseW / 2, y = canvasH * clip.posY - baseH / 2)
        .size(baseW, baseH)
        .graphicsLayer { scaleX=factor; scaleY=factor; rotationZ=clip.rotation }
        .testTag("overlay_${clip.id}")
        .pointerInput(clip.id) {
            detectTapGestures(
                onLongPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    ctl.longPress(owner)
                },
            ) { ctl.select(owner) }
        }
    if (clip.selected && !isPiece) {
        val drag = remember(clip.id) { OverlayDrag() }
        modifier = modifier
            .onGestureEnd(clip.id) {
                if (drag.active) ctl.endGesture()
                drag.active = false
                drag.guides = 0
                ctl.alignGuides = 0
            }
            .pointerInput(clip.id, canvasWPx, canvasHPx) {
                val tolerancePx = ALIGN_TOLERANCE.toPx()
                // one finger drags; two fingers resize and rotate
                detectTransformGestures { _, pan, zoom, rotation ->
                    val c = current
                    if (!drag.active) {
                        drag.active = true
                        drag.x = c.posX
                        drag.y = c.posY
                    }
                    // the unsnapped position follows the finger, so the overlay can leave a guide again
                    val radians = Math.toRadians(c.rotation.toDouble())
                    val cos = kotlin.math.cos(radians).toFloat()
                    val sin = kotlin.math.sin(radians).toFloat()
                    drag.x += (pan.x*cos-pan.y*sin)*latestFactor / canvasWPx
                    drag.y += (pan.x*sin+pan.y*cos)*latestFactor / canvasHPx
                    val scale = c.scale * zoom
                    val turn = c.rotation + rotation
                    val wPx = canvasWPx * scale * c.stretchX * ctl.previewVisual(c).width
                    val hPx = canvasWPx * scale / c.aspect.coerceAtLeast(0.01f) * c.stretchY * ctl.previewVisual(c).height
                    val (boxW, boxH) = Align.boundingBox(wPx, hPx, turn)
                    val snapped = Align.snap(drag.x, drag.y, boxW, boxH, canvasWPx, canvasHPx, tolerancePx)
                    if (Align.newlyOn(drag.guides, snapped.guides)) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    drag.guides = snapped.guides
                    ctl.alignGuides = snapped.guides
                    ctl.transform(c.id, snapped.x, snapped.y, scale, turn)
                }
            }
    }
    if (clip.selected || picked) modifier = modifier.border(2.dp, GuideYellow)
    Box(modifier.subjectMask(ctl,clip,v)) {
        if(v.key!=0) KeyPreview(ctl,clip,v)
        else if (clip.kind == MediaKind.IMAGE) {
            Thumb(
                clip.sourceUri, MediaKind.IMAGE, 0, Modifier.fillMaxSize().sourceWindow(v),
                maxSize = 1080, contentScale = ContentScale.FillBounds, background = Color.Transparent,
            )
        } else {
            AndroidView(
                factory = { context ->
                    TextureView(context).also { ctl.player.bindOverlayView(clip.id, it) }
                },
                onRelease = { ctl.player.bindOverlayView(clip.id, null) },
                modifier = Modifier.fillMaxSize().sourceWindow(v),
            )
        }
    }
}

/** How close (on screen) an element has to come to a guide to lock onto it. */
val ALIGN_TOLERANCE = 8.dp

/** Unsnapped centre of an overlay while it is dragged, and the guides shown. */
private class OverlayDrag {
    var active = false
    var x = 0.5f
    var y = 0.5f
    var guides = 0
}

/** Unsnapped values of the framing gesture in progress. */
private class FramingGesture {
    var clipId: String? = null
    var lastEvent = 0L
    var x = 0.5f
    var y = 0.5f
    var zoom = 1f
    var rotation = 0f
    var snapKey = 0
}

/**
 * Bar shown in multi-select mode (long-press a clip to start): tap or long-press clips on any
 * track - or overlays in the preview - to pick them, then make one compound clip of them.
 */
@Composable
private fun MultiSelectBar(ctl: EditorController,app:App,launchReview:(Clip)->Unit) {
    val count = ctl.pickCount
    var batch by remember { mutableStateOf<List<Clip>>(emptyList()) }
    val videos=ctl.timeline.clips.filter { ctl.multiPick?.contains(it.id)==true && it.kind==MediaKind.VIDEO }.sortedBy { it.timelineStartMs }
    if(batch.isNotEmpty()) FxReview(app,batch,ctl.multiPick.orEmpty().size) { finished ->
        batch=emptyList()
        if(finished) { ctl.cancelPicking(); ctl.library=LibraryKind.VIDEO_FX }
    }
    Column(Modifier.fillMaxWidth().background(Panel)) {
    val picked = ctl.multiPick?.size ?: 0
    Row(
        Modifier.fillMaxWidth().background(Panel).padding(horizontal = 4.dp, vertical = 6.dp).testTag("multiBar"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { ctl.cancelPicking() }) {
            Icon(Icons.Filled.Close, contentDescription = "Cancel selection")
        }
        Column(Modifier.weight(1f)) {
            Text(
                if (picked == 0) "Tap clips to select" else "$picked selected",
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            )
            Text(if(count>picked)"Compound includes $count" else "Tap clips on any track", fontSize = 11.sp, color = Color.Gray, maxLines = 1)
        }
        TextButton(onClick = { ctl.pickAll() }, modifier = Modifier.testTag("pickAll")) {
            Text(if (picked > 0 && picked == ctl.timeline.clips.size) "None" else "All")
        }
        IconButton(onClick = { ctl.deletePicked() }, enabled = picked > 0, modifier = Modifier.testTag("pickDelete")) {
            Icon(Icons.Filled.Delete, contentDescription = "Delete selected")
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal=10.dp), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Button(onClick={ctl.player.pause();batch=videos}, enabled=videos.isNotEmpty(),
            modifier=Modifier.weight(1f).testTag("pickFx"),contentPadding=PaddingValues(4.dp)) {
            Text("Add to Video FX",fontSize=11.sp,maxLines=2)
        }
        val target=videos.singleOrNull()?.takeIf { picked==1 && it.track==Track.MAIN }
        Button(onClick={target?.let(launchReview)},enabled=target!=null,
            modifier=Modifier.weight(.86f).testTag("myReview"),contentPadding=PaddingValues(2.dp)){
            Text("My Review",fontSize=12.sp,maxLines=1)
        }
        Button(onClick={target?.let{ctl.faster(it.id)}},enabled=target!=null && ctl.busy==null,
            modifier=Modifier.weight(.56f).testTag("speed15"),contentPadding=PaddingValues(1.dp)){
            Text("1.5×",fontSize=13.sp,maxLines=1)
        }
        Button(onClick={ctl.makeCompound()},enabled=count>=2,
            modifier=Modifier.weight(.83f).testTag("compoundMake"),contentPadding=PaddingValues(2.dp)){
            Text("Compound",fontSize=12.sp,maxLines=1)
        }
    }
    }
}
