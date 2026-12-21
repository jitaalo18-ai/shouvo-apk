package com.videoeditor.app.ui

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.videoeditor.app.App
import com.videoeditor.app.data.LibraryItemEntity
import com.videoeditor.app.data.LibraryKind
import com.videoeditor.app.data.clipFrom
import com.videoeditor.app.data.newClipId
import com.videoeditor.app.media.AutoCutEngine
import com.videoeditor.app.media.AutoCutOutcome
import com.videoeditor.app.media.CanvasFormat
import com.videoeditor.app.media.Exports
import com.videoeditor.app.media.ExportSize
import com.videoeditor.app.media.LiveFrames
import com.videoeditor.app.media.MediaProbe
import com.videoeditor.app.media.PlaybackController
import com.videoeditor.app.media.VoiceProcessing
import com.videoeditor.app.media.canvasSize
import com.videoeditor.app.captions.SpeechAudio
import com.videoeditor.core.AudioAnalysis
import com.videoeditor.core.ClipTools
import com.videoeditor.core.AudioFx
import com.videoeditor.core.AudioLevel
import com.videoeditor.core.AutoCutStrength
import com.videoeditor.core.VoiceEdits
import com.videoeditor.core.Clip
import com.videoeditor.app.captions.CaptionModel
import com.videoeditor.app.captions.CaptionModels
import com.videoeditor.app.captions.CaptionLanguage
import com.videoeditor.app.captions.AutoCaptioner
import com.videoeditor.core.Captions
import com.videoeditor.core.Compound
import com.videoeditor.core.MediaKind
import com.videoeditor.core.Snap
import com.videoeditor.core.Timeline
import com.videoeditor.core.TimelineOps
import com.videoeditor.core.Track
import com.videoeditor.core.Visual
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale

data class Busy(val label: String, val progress: Float? = null)
internal data class KeyframeSelection(val clipId: String, val sourceMs: Long)

/**
 * Timeline Editor state for one open project. Every edit produces a new immutable [Timeline]
 * (see TimelineOps), pushes it to the preview player and saves it to Room, so closing the app at
 * any moment keeps the project.
 */
class EditorController(private val app: App, val projectId: Long, uiScope: CoroutineScope) {
    /**
     * The screen's scope, pinned to the main thread. ExoPlayer and Compose state must only be touched
     * from the main thread; a plain composition scope does not promise which thread a coroutine
     * resumes on after a Room call (seen on the emulator: "Player is accessed on the wrong thread").
     */
    private val scope = CoroutineScope(uiScope.coroutineContext + Dispatchers.Main.immediate)
    val player = PlaybackController(app, scope)

    var timeline by mutableStateOf(Timeline())
        private set
    var projectName by mutableStateOf("")
        private set
    var loaded by mutableStateOf(false)
        private set
    var busy by mutableStateOf<Busy?>(null)
        private set
    var message by mutableStateOf<String?>(null)
    private var insertAnchor: Long? = null
    var insertOnMain by mutableStateOf(false)
        private set
    private var lastAudio = LibraryKind.MUSIC
    var libraryNotice by mutableStateOf<String?>(null)
    private var currentLibrary by mutableStateOf<LibraryKind?>(null)
    var library: LibraryKind?
        get() = currentLibrary
        set(value) {
            if (value == LibraryKind.MUSIC || value == LibraryKind.SOUND_FX) lastAudio = value
            if (value == null || value == LibraryKind.OVERLAYS) { insertAnchor = null; insertOnMain = false }
            if(currentLibrary!=value)libraryNotice=null
            currentLibrary = value
        }

    fun openRecent() = openAtPlayhead(LibraryKind.RECENT_VIDEO)

    fun toggleMute(){
        val c=timeline.selected ?: return
        commitEdit(Timeline(timeline.clips.map { if(it.id==c.id) ClipTools.mute(c) else it }))
    }

    fun extractAudio(){
        val t=ClipTools.extract(timeline,newClipId())
        if(t==timeline){message="This video has no audio";return}
        player.pause()
        commitEdit(t)
        message="Audio added on a separate track. Video muted."
    }

    private var chosenKeyframe by mutableStateOf<KeyframeSelection?>(null)
    internal val activeKeyframe: KeyframeSelection?
        get() = chosenKeyframe?.takeIf { key ->
            val c = timeline.selected
            c != null && c.id == key.clipId && key.sourceMs in c.sourceStartMs until c.sourceEndMs &&
                Visual.parse(c.style).points.any { it.ms == key.sourceMs }
        }
    private var joystickEditing = false
    private var joystickChanged = false

    fun toggleKeyframe(){
        val c=timeline.selected ?: return
        if(c.kind != MediaKind.VIDEO && c.kind != MediaKind.IMAGE) return
        player.pause()
        val t=position
        if(!c.contains(t)){ message="Move the playhead inside this clip"; return }
        val old=ClipTools.near(c,t)
        commitEdit(Timeline(timeline.clips.map { if(it.id==c.id) ClipTools.record(c,t,true) else it }))
        if(old!=null) chosenKeyframe=null
        message=if(old==null)"Keyframe added. Tap its joystick to adjust." else "Keyframe removed"
    }

    /** Tapping a marker seeks that exact source time and selects it without toggling the clip off. */
    internal fun selectKeyframe(clipId: String, sourceMs: Long) {
        if (!loaded || busy != null || multiPick != null) return
        val c=timeline.byId(clipId) ?: return
        if (c.kind != MediaKind.VIDEO && c.kind != MediaKind.IMAGE) return
        if (sourceMs !in c.sourceStartMs until c.sourceEndMs || Visual.parse(c.style).points.none { it.ms==sourceMs }) return
        if (joystickEditing) endKeyframeJoystick()
        player.pause()
        if (!c.selected) commitEdit(TimelineOps.select(timeline,clipId),undoable=false)
        chosenKeyframe=KeyframeSelection(clipId,sourceMs)
        player.seekTo(c.timelineStartMs+sourceMs-c.sourceStartMs)
    }

    internal fun dismissKeyframeJoystick() {
        if(joystickEditing) endKeyframeJoystick()
        chosenKeyframe=null
    }

    internal fun beginKeyframeJoystick(key: KeyframeSelection) {
        if (activeKeyframe!=key || busy!=null || multiPick!=null) return
        val c=timeline.byId(key.clipId) ?: return
        player.pause()
        // Keep selection anchored to the point even if playback was moved between touch events.
        val at=c.timelineStartMs+key.sourceMs-c.sourceStartMs
        if(position!=at) player.seekTo(at)
        dragOpen=false
        joystickChanged=false
        joystickEditing=true
    }

    internal fun moveKeyframeJoystick(key: KeyframeSelection, dx: Float, dy: Float) {
        if (!joystickEditing || activeKeyframe!=key || busy!=null || multiPick!=null) return
        val c=timeline.byId(key.clipId) ?: return
        val next=ClipTools.adjustKeyframe(c,key.sourceMs,dx,dy)
        if(next==c) return
        // The first event creates the undo state; subsequent events are part of that same gesture.
        commitEdit(Timeline(timeline.clips.map { if(it.id==c.id) next else it }), saveNow=false, undoable=!joystickChanged)
        joystickChanged=true
    }

    internal fun endKeyframeJoystick() {
        if (!joystickEditing) return
        joystickEditing=false
        if (joystickChanged) endGesture()
        joystickChanged=false
        dragOpen=false
    }

    private fun recordMotion(result:Timeline,id:String){
        val c=result.byId(id) ?: return
        if(com.videoeditor.core.Visual.parse(c.style).points.isEmpty()){
            commitEdit(result,saveNow=false)
            return
        }
        player.pause()
        val t=position
        if(c.contains(t))commitEdit(Timeline(result.clips.map { if(it.id==id) ClipTools.record(c,t,false) else it }),saveNow=false)
    }

    fun openTimelineAudio() = openAtPlayhead(lastAudio)
    fun openTimelineVideo() = openAtPlayhead(LibraryKind.VIDEO_FX, mainInsert = true)

    private fun openAtPlayhead(kind: LibraryKind, mainInsert: Boolean = false) {
        if (busy != null || !loaded) return
        player.pause()
        insertAnchor = position
        insertOnMain = mainInsert
        library = kind
    }
    var imageSearch by mutableStateOf(false)

    private val saveLock = Mutex()
    private var pendingSave: Job? = null

    // Output format (16:9, 9:16, 1:1 or the original shape). Stored per project in app preferences.
    private val settings = app.getSharedPreferences("project_settings", android.content.Context.MODE_PRIVATE)
    var format by mutableStateOf(
        try {
            CanvasFormat.valueOf(settings.getString("format_$projectId", null) ?: CanvasFormat.ORIGINAL.name)
        } catch (e: Exception) {
            CanvasFormat.ORIGINAL
        },
    )
        private set

    fun chooseFormat(value: CanvasFormat) {
        format = value
        settings.edit().putString("format_$projectId", value.name).apply()
    }

    private val targetAspect: Float
        get() = format.ratio ?: timeline.main.firstOrNull()?.aspect ?: (16f / 9f)

    /** Width / height of the output frame; the videos are fitted inside it. */
    val canvasAspect: Float
        get() {
            val (w, h) = canvasSize(targetAspect)
            return w.toFloat() / h
        }

    private val position: Long get() = player.positionMs.value

    private var flatKey: Pair<Timeline, Float>? = null
    private var flatValue: Timeline = Timeline()

    /** The timeline as it plays: compound clips replaced by the pieces inside them. */
    val flat: Timeline
        get() {
            val key = timeline to canvasAspect
            if (key != flatKey) {
                flatValue = Compound.flatten(timeline, canvasAspect)
                flatKey = key
            }
            return flatValue
        }

    init {
        current = this
        scope.launch { player.playbackProblem.collect { if (it != null) message = it } }
        scope.launch {
            projectName = app.projects.get(projectId)?.name ?: ""
            timeline = TimelineOps.normalize(app.projects.load(projectId))
            player.setTimeline(timeline)
            loaded = true
            processVoices()
        }

    }

    companion object {
        /** Sound analysis results, by source file and range (kept while the app runs). */
        private val levelCache = java.util.concurrent.ConcurrentHashMap<String, AudioLevel>()

        /**
         * Copied clip (Copy button). Kept for as long as the app runs, so a clip can be copied in
         * one project and pasted into another.
         */
        var clipboard by mutableStateOf<Clip?>(null)

        /** The open editor (used by the on-device tests to look at the state). */
        @Volatile
        var current: EditorController? = null
            private set
    }

    // ---- Undo / redo ---------------------------------------------------------------------
    private val undoStack = ArrayDeque<Timeline>()
    private val redoStack = ArrayDeque<Timeline>()
    private var dragOpen = false
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    private fun commitEdit(t: Timeline, saveNow: Boolean = true, undoable: Boolean = true) {
        if (undoable && t != timeline) {
            // a whole drag (many small changes) counts as one undo step
            if (saveNow || !dragOpen) {
                undoStack.addLast(timeline)
                if (undoStack.size > 50) undoStack.removeFirst()
            }
            dragOpen = !saveNow
            redoStack.clear()
            canUndo = true
            canRedo = false
        }
        timeline = t
        player.setTimeline(t, interactive = !saveNow)
        processVoices()
        if (saveNow) save() else saveSoon()
    }

    private fun restore(t: Timeline) {
        dragOpen = false
        timeline = t
        player.setTimeline(t)
        processVoices()
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
        save()
    }

    fun undo() {
        if (busy != null || undoStack.isEmpty()) return
        dismissKeyframeJoystick()
        multiPick = null
        redoStack.addLast(timeline)
        restore(undoStack.removeLast())
    }

    fun redo() {
        if (busy != null || redoStack.isEmpty()) return
        dismissKeyframeJoystick()
        multiPick = null
        undoStack.addLast(timeline)
        restore(redoStack.removeLast())
    }

    /** Saves the latest timeline. Runs on the app scope so it finishes even if the screen closes. */
    fun save() {
        pendingSave?.cancel()
        pendingSave = null
        // Never save before the project has been loaded: that would overwrite it with nothing.
        if (!loaded) return
        app.appScope.launch {
            saveLock.withLock { app.projects.save(projectId, timeline) }
            app.library.cleanUpRemoved()
        }
    }

    /** Used while dragging: saves shortly after the last change. */
    private fun saveSoon() {
        pendingSave?.cancel()
        pendingSave = scope.launch {
            delay(400)
            if(liveTrimClipId!=null)return@launch
            dragOpen = false
            save()
        }
    }

    fun select(id: String?) {
        dismissKeyframeJoystick()
        // while picking, a tap ticks / unticks a clip (any track) instead
        if (multiPick != null) {
            if (id != null) {
                val owner = Compound.ownerId(id)
                if (timeline.byId(owner) != null) togglePick(owner)
            }
            return
        }
        val target = if (id != null && timeline.selected?.id == id) null else id
        if (target == null && timeline.selected == null) return
        commitEdit(TimelineOps.select(timeline, target), undoable = false)
    }

    // ---- Step 3: Split -------------------------------------------------------------------

    fun toggleDucking() {
        val c=timeline.selected ?: return
        if(busy!=null || c.track!=Track.OVERLAY || !c.isAudible || c.kind!=MediaKind.VIDEO)return
        val on=!c.audio.duckMain
        commitEdit(VoiceEdits.change(timeline,setOf(c.id)){it.copy(duckMain=on)})
        message=if(on)"Auto ducking on • Main audio at 20% during overlay" else "Auto ducking off"
    }

    var scanningScenes by mutableStateOf(false)
        private set
    private var scanJob:Job?=null
    fun cancelScan(){scanJob?.cancel()}
    fun splitScenes(){
        val snapshot=timeline
        val clip=snapshot.selected ?: return
        if(busy!=null || clip.kind!=MediaKind.VIDEO)return
        player.pause()
        scanningScenes=true
        busy=Busy("Detecting scenes…",0f)
        scanJob=scope.launch {
            try {
                val cuts=com.videoeditor.app.media.SceneScan.scan(app,clip){ fraction ->
                    withContext(Dispatchers.Main){busy=Busy("Detecting scenes…",fraction)}
                }
                if(snapshot!=timeline)return@launch
                val result=TimelineOps.splitScenes(snapshot,clip.id,cuts,::newClipId)
                if(result.changed) {
                    commitEdit(result.timeline)
                    message="Split into ${result.timeline.clips.size-snapshot.clips.size+1} scenes • Undo to restore"
                } else message=result.reason
            } catch(e:kotlinx.coroutines.CancellationException) { throw e }
            catch(e:Exception) {
                android.util.Log.e("SceneScan","Analysis failed",e)
                message="Could not analyse this video. Try a different format or split manually."
            } finally {scanningScenes=false;busy=null;scanJob=null}
        }
    }

    fun split() {
        val clip = timeline.selected ?: return
        val result = TimelineOps.split(timeline, clip.id, position, ::newClipId)
        if (result.changed) commitEdit(result.timeline) else message = result.reason
    }

    // ---- Step 4: AutoCut -----------------------------------------------------------------

    /** AutoCut result waiting for the user to choose a strength and apply it (review sheet). */
    var autoCutReview by mutableStateOf<AutoCutOutcome.Ready?>(null)
        private set
    var autoCutStrength by mutableStateOf(AutoCutStrength.NORMAL)

    fun autoCut() {
        val clip = timeline.selected ?: return
        if (clip.isCompound) {
            message = "AutoCut works on single video clips. Tap Uncompound first, then AutoCut the clip you want."
            return
        }
        if (clip.track != Track.MAIN || clip.kind != MediaKind.VIDEO) {
            message = "AutoCut works on video clips."
            return
        }
        if (busy != null) return
        player.pause()
        busy = Busy("Finding the parts where nobody is speaking…", 0f)
        scope.launch {
            try {
                when (val outcome = AutoCutEngine.analyze(app, clip) { p -> busy = Busy("Finding the parts where nobody is speaking…", p) }) {
                    is AutoCutOutcome.Unchanged -> message = outcome.message
                    is AutoCutOutcome.Ready -> autoCutReview = outcome
                }
            } finally {
                busy = null
            }
        }
    }

    fun cancelAutoCut() {
        autoCutReview = null
    }

    // Only collect sections produced by this edit, leaving all adjacent clips and layers alone.
    private fun groupKept(t:Timeline, first:String, count:Int):Timeline {
        if(count<=1)return TimelineOps.select(t,first)
        val main=t.main
        val index=main.indexOfFirst{it.id==first}
        val ids=main.subList(index,index+count).map{it.id}
        val grouped=Compound.create(t,ids,::newClipId,canvasAspect)
        check(grouped.changed)
        return grouped.timeline
    }

    /** Applies the reviewed AutoCut with the chosen strength. */
    fun applyAutoCut() {
        val review = autoCutReview ?: return
        autoCutReview = null
        val now = timeline.byId(review.clip.id)
        if (now == null || now.sourceUri != review.clip.sourceUri || now.sourceStartMs != review.clip.sourceStartMs ||
            now.sourceEndMs != review.clip.sourceEndMs
        ) {
            message = "The clip changed while AutoCut was open. Run AutoCut again."
            return
        }
        val plan = review.planFor(autoCutStrength)
        if (plan.keep.isEmpty() || plan.removedMs < 60) {
            message = "Nothing to remove at this strength. Nothing was changed."
            return
        }
        val result = TimelineOps.applyKeepRanges(timeline, review.clip.id, plan.keep, ::newClipId)
        if (result.changed) {
            commitEdit(groupKept(result.timeline,review.clip.id,plan.keep.size))
            player.seekTo(review.clip.timelineStartMs)
            val seconds = String.format(Locale.US, "%.1f", plan.removedMs / 1000f)
            message = "AutoCut removed $seconds s of pauses (${plan.cuts} cuts)."
        } else {
            message = result.reason ?: "Nothing was changed."
        }
    }

    // ---- Steps 5-7: libraries ------------------------------------------------------------

    fun importToLibrary(kind: LibraryKind, uris: List<Uri>) {
        if (uris.isEmpty())return
        if(busy!=null){libraryNotice="Please finish the current task and retry.";return}
        libraryNotice="Saving to ${kind.title}…"
        busy = Busy("Saving to ${kind.title}…")
        scope.launch {
            try {
                val count = app.library.import(kind, uris)
                val status=when(count){
                    0 -> "Import failed. Choose a readable ${if(kind.mime=="video/*") "video" else "media file"} from phone storage."
                    uris.size -> "Saved to ${kind.title}. Tap + to insert."
                    else -> "$count of ${uris.size} files saved to ${kind.title}."
                }
                if(library==kind)libraryNotice=status else message=status
            } catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){
                android.util.Log.e("Library","Import failed",e)
                libraryNotice="Import failed. Check file access and available storage."
            } finally {
                busy = null
            }
        }
    }

    /** Timeline Add video inserts on MAIN. Ordinary Video FX/Recent/Overlay remain overlays. */
    fun insertFromLibrary(kind: LibraryKind, item: LibraryItemEntity) {
        val info = app.library.toMediaInfo(item)
        if (!app.library.file(item).exists() || item.removed) {
            message = "The saved file is missing."
            return
        }
        if (insertOnMain && (kind == LibraryKind.VIDEO_FX || kind == LibraryKind.TRENDING) && info.kind == MediaKind.VIDEO) {
            insertMainLibraryVideo(item, info, insertAnchor ?: position)
            library = null
            return
        }
        insertFreeLibraryItem(kind, item, info, insertAnchor ?: position)
        library = null
    }

    /** A single main-insertion path for Add video and global search; one undo restores both halves. */
    private fun insertMainLibraryVideo(item: LibraryItemEntity, info: com.videoeditor.app.media.MediaInfo, at: Long) {
        player.pause()
        val anchor = at.coerceIn(0L, timeline.durationMs)
        val clip = clipFrom(info, Track.MAIN, libraryItemId = item.id)
        val next = TimelineOps.select(TimelineOps.insertMainAt(timeline, anchor, clip, ::newClipId), clip.id)
        commitEdit(next)
        player.seekTo(next.byId(clip.id)!!.timelineStartMs)
        message = "Video inserted on main timeline. Undo to restore."
    }

    /** Search videos always split/insert on MAIN; still images and audio retain their own tracks. */
    fun insertSearchedMedia(item: LibraryItemEntity, anchorMs: Long): Boolean {
        if (!loaded || busy != null || multiPick != null) return false
        val kind = runCatching { LibraryKind.valueOf(item.kind) }.getOrNull() ?: return false
        if (item.removed || !app.library.file(item).isFile) {
            message = "The saved file is missing."
            return false
        }
        val info = app.library.toMediaInfo(item)
        if (info.kind != MediaKind.IMAGE && info.durationMs <= 0) {
            message = "This media file is not playable."
            return false
        }
        if (info.kind == MediaKind.VIDEO) {
            insertMainLibraryVideo(item, info, anchorMs)
        } else {
            player.pause()
            val anchor = anchorMs.coerceIn(0L, timeline.durationMs)
            insertFreeLibraryItem(kind, item, info, anchor)
            player.seekTo(anchor)
        }
        return true
    }

    private fun insertFreeLibraryItem(
        kind: LibraryKind,
        item: LibraryItemEntity,
        info: com.videoeditor.app.media.MediaInfo,
        anchor: Long,
    ) {
        when (kind) {
            LibraryKind.VIDEO_FX, LibraryKind.TRENDING, LibraryKind.RECENT_VIDEO, LibraryKind.OVERLAYS -> {
                val fit = if (info.aspect >= canvasAspect) 1f else info.aspect / canvasAspect
                val clip = clipFrom(info, Track.OVERLAY, timelineStartMs = anchor, libraryItemId = item.id)
                    .copy(posX = 0.5f, posY = 0.5f, scale = fit.coerceIn(TimelineOps.MIN_SCALE, 1f))
                commitEdit(TimelineOps.select(TimelineOps.addClip(timeline, clip), clip.id))
                message = "${if (kind == LibraryKind.OVERLAYS) "Overlay" else "Video FX"} added above the video."
            }
            LibraryKind.RECENT_SOUND, LibraryKind.RECENT_MUSIC, LibraryKind.SOUND_FX, LibraryKind.MUSIC -> {
                val track = if (kind == LibraryKind.SOUND_FX || kind == LibraryKind.RECENT_SOUND) Track.SFX else Track.MUSIC
                val raw = clipFrom(info, track, timelineStartMs = anchor, libraryItemId = item.id)
                val clip=if(track==Track.SFX)raw.copy(audio=raw.audio.copy(volume=2f)) else raw
                commitEdit(TimelineOps.select(TimelineOps.addClip(timeline, clip), clip.id))
                message = if (track == Track.SFX) "Sound FX added to timeline." else "BG Music added to timeline."
            }
        }
    }

    // ---- Step 8: Overlay -----------------------------------------------------------------

    var tool by mutableStateOf("")
    var draftVisual by mutableStateOf<com.videoeditor.core.Visual?>(null)
    var draftId by mutableStateOf("")
    var allCuts by mutableStateOf(false)

    private var cutJob:Job?=null
    var removingBg by mutableStateOf(false)
        private set
    fun cancelCutout(){cutJob?.cancel()}
    fun removeOverlayBg(){
        val clip=timeline.selected ?: return
        if(busy!=null || clip.track!=Track.OVERLAY || clip.isCompound)return
        val v=com.videoeditor.core.Visual.parse(clip.style)
        fun applyMask(id:String){
            val updated=v.copy(matte=id)
            commitEdit(Timeline(timeline.clips.map { if(it.id==clip.id) it.copy(style=updated.encode()) else it }))
        }
        if(v.matte.isNotEmpty()){applyMask("");return}
        player.pause()
        if(!clip.contains(position))player.seekTo(clip.timelineStartMs)
        removingBg=true
        busy=Busy("Finding subject…",0f)
        cutJob=scope.launch {
            try{
                val id=com.videoeditor.app.media.SubjectMasks.build(app,clip){ fraction ->
                    if(removingBg)busy=Busy("Removing background…",fraction)
                }
                applyMask(id)
                message="Background removed. Tap Restore BG to bring it back."
            }catch(e:kotlinx.coroutines.CancellationException){
                message="Cancelled. Original kept."
                throw e
            }catch(e:Exception){
                android.util.Log.e("RemoveBG","Cutout failed",e)
                message=if(e is IllegalStateException)e.message else "Could not cut out this overlay. Check storage and try again."
            }catch(e:OutOfMemoryError){
                message="Not enough memory. Close other apps and try again."
            }finally{removingBg=false;busy=null;cutJob=null}
        }
    }

    fun mirrorSelected(){
        val c=timeline.selected ?: return
        if(c.isCompound){message="Uncompound this clip first.";return}
        val v=com.videoeditor.core.Visual.parse(c.style)
        commitEdit(Timeline(timeline.clips.map { if(it.id==c.id)c.copy(style=v.copy(mirror=!v.mirror).encode()) else it }))
    }

    fun openTool(name:String, target:Clip?=timeline.selected) {
        player.pause()
        if(name!="Voice"){
            var c=target ?: return
            if(name=="Transition"){
                val list=timeline.main
                if(list.size<2){message="Add another clip or split the video first.";return}
                if(list.last().id==c.id)c=list[list.lastIndex-1]
                if(c.isCompound || list.getOrNull(list.indexOf(c)+1)?.isCompound==true){
                    message="Uncompound the clips before adding a transition.";return
                }
                player.seekTo((c.timelineEndMs-650).coerceAtLeast(c.timelineStartMs))
            } else {
                if(c.isCompound){message="Uncompound this clip first.";return}
                if(!c.contains(position))player.seekTo(c.timelineStartMs)
            }
            draftId=c.id
            val saved=com.videoeditor.core.Visual.parse(c.style)
            draftVisual=if(name=="Green screen" && saved.key==0) saved.copy(key=android.graphics.Color.GREEN) else saved
            allCuts=false
        }
        tool=name
    }

    fun previewVisual(c:Clip):com.videoeditor.core.Visual {
        val v=com.videoeditor.core.Visual.parse(c.style)
        val draft=draftVisual ?: return v
        if(c.id==draftId)return draft
        return if(allCuts && c.track==Track.MAIN && tool=="Transition") v.copy(transition=draft.transition,ms=draft.ms) else v
    }

    fun closeTool(apply:Boolean=false){
        player.pause()
        if(apply && draftVisual!=null){
            val main=timeline.main
            val targets=if(allCuts) main.zipWithNext().filter { !it.first.isCompound && !it.second.isCompound }.map { it.first.id }.toSet() else setOf(draftId)
            val next=Timeline(timeline.clips.map { if(it.id in targets) it.copy(style=previewVisual(it).encode()) else it })
            if(next!=timeline)commitEdit(next)
        }
        tool=""
        draftVisual=null
        draftId=""
        allCuts=false
    }

    fun insertTake(file:java.io.File,start:Long){
        busy=Busy("Saving voice…")
        scope.launch {
            try {
                val item=app.library.importItems(LibraryKind.SOUND_FX,listOf(Uri.fromFile(file))).singleOrNull()
                if(item==null){message="Could not save this take. Check free space.";return@launch}
                val info=app.library.toMediaInfo(item)
                val length=minOf(info.durationMs,timeline.durationMs-start)
                if(length<50){message="Voice saved in Sound FX.";return@launch}
                val clip=clipFrom(info,Track.SFX,start,item.id).copy(sourceEndMs=length)
                commitEdit(TimelineOps.select(TimelineOps.addClip(timeline,clip),clip.id))
                player.seekTo(start)
                message="Voice added and saved in Sound FX."
            }catch(e:Exception){message="Recording could not be saved."}
            finally {file.delete();busy=null}
        }
    }

    fun addOverlay(uri: Uri, green:Boolean=false) {
        if (busy != null) return
        busy = Busy("Saving overlay…")
        scope.launch {
            try {
                val item = app.library.importItems(LibraryKind.OVERLAYS, listOf(uri)).singleOrNull()
                if (item == null) { message = "Choose a supported image or video and check free storage."; return@launch }
                val raw = clipFrom(app.library.toMediaInfo(item), Track.OVERLAY, timelineStartMs = insertAnchor ?: position, libraryItemId = item.id)
                val clip=if(green) raw.copy(scale=minOf(1f,raw.aspect/canvasAspect)) else raw
                commitEdit(TimelineOps.select(TimelineOps.addClip(timeline, clip), clip.id))
                if(green)openTool("Green screen",clip)
            } finally { busy = null }
        }
    }

    /** Deletes the selected clip (any track). The last main clip cannot be deleted. */
    fun deleteSelected() {
        val clip = timeline.selected ?: return
        if (clip.track == Track.MAIN && timeline.main.size <= 1) {
            message = "A project needs at least one clip on the main track."
            return
        }
        commitEdit(TimelineOps.remove(timeline, clip.id))
    }

    /** Zoom / move the main video inside the frame (two-finger pinch in the preview). */
    fun transformMain(id: String, x: Float, y: Float, zoom: Float, rotation: Float) =
        recordMotion(TimelineOps.transformMain(timeline, id, x, y, zoom, rotation),id)

    /** "+" on the timeline: adds more videos / images to the end of the main track. */
    fun appendMedia(uris: List<Uri>) {
        if (uris.isEmpty() || busy != null) return
        busy = Busy("Adding to the timeline…")
        scope.launch {
            try {
                val media = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        persistRead(app, uri)
                        MediaProbe.probe(app, uri)
                    }.filter { it.kind != MediaKind.AUDIO }
                }
                if (media.isEmpty()) {
                    message = "None of the selected files could be opened as a video or image."
                } else {
                    commitEdit(TimelineOps.appendMain(timeline, media.map { clipFrom(it, Track.MAIN) }))
                }
            } finally {
                busy = null
            }
        }
    }

    // ---- Gestures on the timeline ----------------------------------------------------------

    /** Timeline time the clip being dragged has locked onto (shown as a guide line), or null. */
    var snapGuideMs by mutableStateOf<Long?>(null)
        private set

    /** Main clip being trimmed: the preview shows its live frame at the moving edge. */
    var liveTrimClipId by mutableStateOf<String?>(null)
        private set
    private var trimEdgeTimelineMs: Long? = null

    /**
     * Alignment guides to draw over the preview while something is dragged in the frame (bit
     * mask, see core Align). Only on screen - never part of the exported video.
     */
    var alignGuides by mutableStateOf(0)

    /** The playable clip whose frame the preview shows while a trim handle is dragged. */
    var liveTrimPiece by mutableStateOf<Clip?>(null)
        private set

    private fun targets(excludeId: String) = Snap.targets(timeline, excludeId, position)

    fun applyTrim(id:String,start:Long,end:Long){
        val c=timeline.byId(id) ?: return
        if(c.track!=Track.MAIN || c.kind!=MediaKind.VIDEO || start<0 || end>c.sourceDurationMs || end-start<100)return
        player.pause()
        dismissKeyframeJoystick()
        commitEdit(TimelineOps.normalize(Timeline(timeline.clips.map {
            if(it.id==id) it.copy(sourceStartMs=start,sourceEndMs=end) else it
        })))
        player.seekTo(c.timelineStartMs)
    }
    fun setClipZoom(id:String,start:Int,end:Int){
        val c=timeline.byId(id)?:return
        if(c.kind!=MediaKind.IMAGE && c.kind!=MediaKind.VIDEO && !(c.isCompound && (c.track==Track.MAIN || c.track==Track.OVERLAY)))return
        player.pause()
        val style=Visual.parse(c.style).copy(zoomStart=start.coerceIn(1,400),zoomEnd=end.coerceIn(1,400)).encode()
        commitEdit(Timeline(timeline.clips.map{if(it.id==id) it.copy(style=style) else it}))
        player.seekTo(c.timelineStartMs)
    }

    /** Trim handles of a main-track clip. The preview follows the edge being dragged. */
    fun trimMain(id: String, sourceStartMs: Long? = null, sourceEndMs: Long? = null, snapMs: Long = 0) {
        var end = sourceEndMs
        val before = timeline.byId(id) ?: return
        snapGuideMs = null
        if (end != null && snapMs > 0 && before.kind != MediaKind.IMAGE) {
            // the right edge of a main clip moves on the timeline: let it lock onto the playhead etc.
            val rawEdge = before.timelineStartMs + (end - before.sourceStartMs)
            val snapped = Snap.edge(rawEdge, Snap.mainEdgeTargets(timeline, id, position), snapMs)
            if (snapped.guideMs != null) {
                end = before.sourceStartMs + (snapped.value - before.timelineStartMs)
                snapGuideMs = snapped.guideMs
            }
        }
        if(before.kind==MediaKind.VIDEO && before.sourceDurationMs<100)return
        val t = TimelineOps.trimMain(timeline, id, sourceStartMs, end)
        commitEdit(t, saveNow = false)
        val after = t.byId(id) ?: return
        val edge = if (sourceStartMs != null) after.timelineStartMs else (after.timelineEndMs - 40).coerceAtLeast(after.timelineStartMs)
        // inside a compound the frame comes from the piece at the edge
        val piece = if (after.isCompound) Compound.pieceAt(after, edge, canvasAspect) else after
        if (piece.kind == MediaKind.VIDEO) {
            liveTrimClipId = id
            liveTrimPiece = piece
            LiveFrames.request(app, piece.sourceUri, piece.timelineToSource(edge))
        }
        trimEdgeTimelineMs = edge
    }

    fun move(id: String, startMs: Long, snapMs: Long = 0) {
        val clip = timeline.byId(id) ?: return
        val snapped = if (snapMs > 0) Snap.move(startMs, clip.durationMs, targets(id), snapMs) else com.videoeditor.core.Snapped(startMs, null)
        snapGuideMs = snapped.guideMs
        commitEdit(TimelineOps.move(timeline, id, snapped.value), saveNow = false)
    }

    fun trimStart(id: String, startMs: Long, snapMs: Long = 0) {
        val snapped = if (snapMs > 0) Snap.edge(startMs, targets(id), snapMs) else com.videoeditor.core.Snapped(startMs, null)
        snapGuideMs = snapped.guideMs
        commitEdit(TimelineOps.trimStart(timeline, id, snapped.value), saveNow = false)
    }

    fun trimEnd(id: String, endMs: Long, snapMs: Long = 0) {
        val snapped = if (snapMs > 0) Snap.edge(endMs, targets(id), snapMs) else com.videoeditor.core.Snapped(endMs, null)
        snapGuideMs = snapped.guideMs
        commitEdit(TimelineOps.trimEnd(timeline, id, snapped.value), saveNow = false)
    }

    /** A drag on the timeline ended: apply it to the preview at once and save. */
    fun endGesture() {
        android.util.Log.d("NockNock", "endGesture edge=$trimEdgeTimelineMs live=$liveTrimClipId")
        snapGuideMs = null
        dragOpen=false
        val edge = trimEdgeTimelineMs
        trimEdgeTimelineMs = null
        player.flush()
        if (liveTrimClipId != null) {
            liveTrimClipId = null
            liveTrimPiece = null
            LiveFrames.clear()
            if (edge != null) player.seekTo(edge)
        }
        if (pendingSave != null) save()
    }

    /** Moves the selected main-track clip one place earlier (-1) or later (+1). */
    fun moveSelectedMain(delta: Int) {
        val clip = timeline.selected ?: return
        if (clip.track != Track.MAIN) return
        val moved = TimelineOps.moveMain(timeline, clip.id, delta)
        if (moved == timeline) {
            message = if (delta < 0) "This clip is already the first one." else "This clip is already the last one."
        } else {
            commitEdit(moved)
        }
    }

    /** Makes a clip wider / taller (W x H control). */
    fun stretch(id: String, stretchX: Float, stretchY: Float) =
        commitEdit(TimelineOps.stretch(timeline, id, stretchX, stretchY), saveNow = false)

    /** Size of the rendered frame in pixels (used for the position read-out). */
    val canvasPixels: Pair<Int, Int> get() = canvasSize(targetAspect)

    /** Duplicate: a main clip's copy goes right after it, other clips get a copy on top. */
    fun duplicateSelected() {
        val clip = timeline.selected ?: return
        if (clip.track == Track.MAIN) {
            commitEdit(TimelineOps.duplicateMain(timeline, clip.id, ::newClipId))
            message = "Duplicated - the copy is right after the clip."
        } else {
            commitEdit(TimelineOps.duplicate(timeline, clip.id, ::newClipId))
        }
    }

    // ---- Copy / paste --------------------------------------------------------------------

    fun copySelected() {
        val clip = timeline.selected ?: return
        clipboard = clip.copy(selected = false)
        message = "Copied. Move the playhead and tap Paste (also works in another project)."
    }

    /** Pastes the copied clip at the playhead (a main clip under the playhead is split there). */
    fun paste() {
        val clip = clipboard ?: return
        val missing = leaves(clip).firstOrNull { leaf ->
            val uri = Uri.parse(leaf.sourceUri)
            uri.scheme == "file" && uri.path?.let { !java.io.File(it).exists() } == true
        }
        if (missing != null) {
            message = "The copied clip's file no longer exists, so it cannot be pasted."
            return
        }
        commitEdit(TimelineOps.paste(timeline, clip, position, ::newClipId))
        message = if (clip.track == Track.MAIN) "Pasted at the playhead." else "Pasted at the playhead on its own track."
    }

    private fun leaves(c: Clip): List<Clip> = if (c.isCompound) c.children.flatMap { leaves(it) } else listOf(c)

    // ---- Auto captions and texts ---------------------------------------------------------

    /** The Auto Captions sheet is open. */
    var captionSheet by mutableStateOf(false)
    var captionLanguage by mutableStateOf(CaptionLanguage.BANGLA)
    var captionStyle by mutableStateOf("KARAOKE")

    /** Model download in progress: bytes so far / total (null = not downloading). */
    var modelDownload by mutableStateOf<Pair<Long, Long>?>(null)
        private set
    var modelReadyTick by mutableStateOf(0)
        private set
    private var captionJob: Job? = null

    /** Captions are being made (the progress dialog shows Cancel). */
    var captionsRunning by mutableStateOf(false)
        private set

    /** Which caption / text the edit dialog is open for. */
    var editingTextId by mutableStateOf<String?>(null)
    var textStyleSheet by mutableStateOf(false)

    val hasAutoCaptions: Boolean
        get() = timeline.clips.any { it.track == Track.TEXT && it.name == Captions.AUTO_NAME }

    fun modelReady(model: CaptionModel): Boolean {
        modelReadyTick // read so the UI updates after a download / delete
        return CaptionModels.isReady(app, model)
    }

    fun downloadModel(model: CaptionModel) {
        if (modelDownload != null) return
        modelDownload = 0L to model.approxBytes
        captionJob = scope.launch {
            try {
                CaptionModels.download(app, model) { done, total -> modelDownload = done to (if (total > 0) total else model.approxBytes) }
                message = "Speech model downloaded. It stays on the phone for next time."
            } catch (e: kotlinx.coroutines.CancellationException) {
                message = "Download stopped. It continues where it stopped next time."
            } catch (e: Exception) {
                message = "Download failed: ${e.message ?: e.javaClass.simpleName}. Check the internet and try again."
            } finally {
                modelDownload = null
                modelReadyTick++
            }
        }
    }

    fun deleteModel(model: CaptionModel) {
        CaptionModels.delete(app, model)
        modelReadyTick++
    }

    fun stopCaptionWork() {
        captionJob?.cancel()
    }

    /** Recognises the speech of the main track and puts captions on the text track. */
    fun createCaptions() {
        if (busy != null || timeline.main.isEmpty()) return
        val language = captionLanguage
        if (!modelReady(language.model)) {
            message = "Download the speech model first."
            return
        }
        player.pause()
        captionSheet = false
        busy = Busy("Reading the sound…", 0f)
        captionsRunning = true
        val project = timeline
        captionJob = scope.launch {
            try {
                val pieces = AutoCaptioner.recognise(app, flat.main, language) { text, p -> busy = Busy(text, p) }
                val captions = Captions.build(pieces, project.durationMs, ::newClipId, style = captionStyle)
                if (captions.isEmpty()) {
                    message = "No speech was found, so no captions were added."
                } else {
                    commitEdit(Captions.replaceAuto(timeline, captions))
                    message = "${captions.size} captions added. Tap one to edit its words or style."
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                message = "Captions stopped. Nothing was changed."
            } catch (e: AutoCaptioner.Failed) {
                message = e.message
            } catch (e: Exception) {
                message = "Captions failed: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                busy = null
                captionJob = null
                captionsRunning = false
            }
        }
    }

    /** Removes every auto caption (typed texts stay). */
    fun removeAutoCaptions() {
        if (!hasAutoCaptions) return
        commitEdit(Captions.replaceAuto(timeline, emptyList()))
        message = "Captions removed."
    }

    /** "Text": a new text at the playhead, 3 s long, and the editor for its words. */
    fun addText() {
        val start = position.coerceIn(0, (timeline.durationMs - 500).coerceAtLeast(0))
        val clip = Captions.textClip(newClipId(), start, 3_000, "Text", style = com.videoeditor.core.TextDesign().encode(), posY = 0.5f, size = 0.07f)
        commitEdit(TimelineOps.select(TimelineOps.addClip(timeline, clip), clip.id))
        editingTextId = clip.id
    }

    fun setText(id: String, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            commitEdit(TimelineOps.remove(timeline, id))
        } else {
            commitEdit(Captions.setText(timeline, id, clean))
        }
        editingTextId = null
    }

    /**
     * Style / size / height of captions. Auto captions change together (they are one set, like in
     * Edits); a typed text changes on its own.
     */
    fun restyleText(id: String, style: String? = null, posY: Float? = null, size: Float? = null, live: Boolean = false) {
        val clip = timeline.byId(id) ?: return
        val ids = if (clip.name == Captions.AUTO_NAME) {
            timeline.clips.filter { it.track == Track.TEXT && it.name == Captions.AUTO_NAME }.map { it.id }.toSet()
        } else setOf(id)
        if (style != null) captionStyle = style
        commitEdit(Captions.restyle(timeline, ids, style, posY, size), saveNow = !live)
    }

    /** Apply a designed style to typed texts only; auto-caption timing/styles are independent. */
    fun designText(id: String, style: String, all: Boolean = false) {
        val ids = if(all) timeline.clips.filter { it.kind == MediaKind.TEXT && it.name != Captions.AUTO_NAME && !it.isCompound }.map { it.id }.toSet() else setOf(id)
        commitEdit(Captions.restyle(timeline, ids, style, null, null))
    }

    /** Dragging a caption / text in the preview (auto captions move together). */
    fun moveText(id: String, x: Float, y: Float) {
        val clip = timeline.byId(id) ?: return
        val dx = x - clip.posX
        val dy = y - clip.posY
        val group = clip.name == Captions.AUTO_NAME
        commitEdit(
            Timeline(timeline.clips.map {
                if (it.id == id || (group && it.track == Track.TEXT && it.name == Captions.AUTO_NAME)) {
                    it.copy(posX = (it.posX + dx).coerceIn(0f, 1f), posY = (it.posY + dy).coerceIn(0f, 1f))
                } else it
            }),
            saveNow = false,
        )
    }

    // ---- Multi-select and compound clips --------------------------------------------------

    /**
     * Multi-select mode (like CapCut): the clips the user has picked, on any track (null = not
     * picking). Long-press a clip to start; then tap or long-press more clips (timeline or
     * preview) to add or remove them.
     */
    var multiPick by mutableStateOf<Set<String>?>(null)
        private set

    /** Main-track clips that join a compound because they lie between picked main clips. */
    val pickRange: IntRange?
        get() {
            val pick = multiPick ?: return null
            val idx = timeline.main.mapIndexedNotNull { i, c -> if (c.id in pick) i else null }
            return if (idx.isEmpty()) null else idx.min()..idx.max()
        }

    /** How many clips a compound made now would hold (picked + main clips in between). */
    val pickCount: Int
        get() {
            val pick = multiPick ?: return 0
            val mainIds = timeline.main.map { it.id }.toSet()
            val range = pickRange
            return (if (range == null) 0 else range.last - range.first + 1) +
                pick.count { it !in mainIds && timeline.byId(it) != null }
        }

    private fun startPicking(first: String?) {
        if (busy != null) return
        player.pause()
        multiPick = setOfNotNull(first)
        if (timeline.selected != null) commitEdit(TimelineOps.select(timeline, null), undoable = false)
    }

    /** Long-press on a clip (timeline or preview): start picking, or add / remove it. */
    fun longPress(id: String) {
        val owner = Compound.ownerId(id)
        if (timeline.byId(owner) == null) return
        if (multiPick == null) startPicking(owner) else togglePick(owner)
    }

    /** "Compound" button: start picking with the selected clip already picked. */
    fun startCompound() {
        startPicking(timeline.selected?.id)
    }

    fun togglePick(id: String) {
        val pick = multiPick ?: return
        multiPick = if (id in pick) pick - id else pick + id
    }

    fun pickAll() {
        if (multiPick == null) return
        val all = timeline.clips.map { it.id }.toSet()
        multiPick = if (multiPick == all) emptySet() else all
    }

    fun cancelPicking() {
        multiPick = null
    }

    fun acceptReview(target:String, info:com.videoeditor.app.media.MediaInfo, start:Long=0, end:Long=info.durationMs, cuts:LongArray?=null):Boolean {
        val old=timeline.byId(target) ?: return false
        if(!loaded || busy!=null || old.track!=Track.MAIN || old.kind!=MediaKind.VIDEO ||
            info.kind!=MediaKind.VIDEO || info.durationMs<200 || !info.hasAudio) return false
        if(start<0 || end>info.durationMs || end-start<100)return false
        val fresh=clipFrom(info,Track.MAIN,old.timelineStartMs).copy(name="My Review",sourceStartMs=start,sourceEndMs=end)
        var edited=TimelineOps.normalize(Timeline(timeline.clips.map { if(it.id==target) fresh else it }))
        if(cuts!=null){
            if(cuts.isEmpty() || cuts.size%2!=0)return false
            val keep=cuts.asList().chunked(2).map{com.videoeditor.core.MsRange(it[0],it[1])}
            val result=TimelineOps.applyKeepRanges(edited,fresh.id,keep,::newClipId)
            if(!result.changed && keep!=listOf(com.videoeditor.core.MsRange(start,end)))return false
            edited=groupKept(result.timeline,fresh.id,keep.size)
        }else edited=TimelineOps.select(edited,fresh.id)
        player.pause()
        cancelPicking()
        commitEdit(edited)
        player.seekTo(old.timelineStartMs)
        message="Review replaced one clip · Undo to restore"
        return true
    }

    fun faster(id:String){
        val clip=timeline.byId(id) ?: return
        if(busy!=null || clip.track!=Track.MAIN || clip.kind!=MediaKind.VIDEO)return
        if(clip.sourceUri.contains("/speed15/")){message="Already at 1.5× · Undo to restore";return}
        val before=timeline
        player.pause()
        busy=Busy("Preparing 1.5×…")
        scope.launch{
            try{
                val ready=com.videoeditor.app.media.fasterClip(app,clip){busy=Busy("Preparing 1.5×…",it)}
                if(before!=timeline){message="Timeline changed. Speed unchanged.";return@launch}
                val updated=TimelineOps.normalize(Timeline(before.clips.map{if(it.id==id)ready else it}))
                cancelPicking()
                commitEdit(TimelineOps.select(updated,id))
                player.seekTo(clip.timelineStartMs)
                message="1.5× · Original pitch · Undo to restore"
            }catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){
                android.util.Log.e("Speed15","Unable to speed clip",e)
                message="Could not apply 1.5×. Original clip kept."
            }finally{busy=null}
        }
    }

    fun makeCompound() {
        val pick = multiPick ?: return
        val addingToOne = pick.any { timeline.byId(it)?.isCompound == true }
        val result = Compound.create(timeline, pick, ::newClipId, canvasAspect)
        if (!result.changed) {
            message = result.reason
            return
        }
        multiPick = null
        commitEdit(result.timeline)
        val count = result.timeline.selected?.let { Compound.leafCount(it) } ?: pick.size
        val text = if (addingToOne) "Added to the compound clip - it now holds $count clips."
        else "Compound clip made from $count clips. Tap Uncompound to take them apart again."
        message = text + (result.reason?.let { " $it" } ?: "")
    }

    /** Deletes every picked clip (one undo step). The main track keeps at least one clip. */
    fun deletePicked() {
        val pick = multiPick ?: return
        if (pick.isEmpty()) return
        if (timeline.main.all { it.id in pick }) {
            message = "A project needs at least one clip on the main track."
            return
        }
        multiPick = null
        commitEdit(TimelineOps.normalize(Timeline(timeline.clips.filter { it.id !in pick })))
        message = "Deleted ${pick.size} clip(s)."
    }

    fun uncompoundSelected() {
        val clip = timeline.selected ?: return
        val result = Compound.uncompound(timeline, clip.id, ::newClipId, canvasAspect)
        if (result.changed) {
            commitEdit(result.timeline)
            message = "Compound clip taken apart into ${clip.children.size} clips (back on their tracks)."
        } else {
            message = result.reason
        }
    }

    // ---- Voice enhance (like Edits: Auto / Volume / Enhance / Fade) ----------------------------

    enum class VoiceTab(val label: String) { AUTO("Auto"), VOLUME("Volume"), ENHANCE("Enhance"), FADE("Fade") }

    /** The Voice enhance panel is open; it works on the selected clip. */
    var voiceOpen by mutableStateOf(false)
        private set
    var voiceTab by mutableStateOf(VoiceTab.ENHANCE)
    /** "Apply enhancement to all clips". */
    var voiceApplyAll by mutableStateOf(false)
        private set
    /** Sound analysis of the clips (noise floor, loudness), by clip id; null while it runs. */
    var voiceLevels by mutableStateOf<Map<String, AudioLevel>?>(null)
        private set
    private var analysis: Deferred<Map<String, AudioLevel>>? = null

    /** The clip the panel works on (null: panel closed, or the selection has no sound). */
    val voiceClip: Clip? get() = if (voiceOpen) timeline.selected?.takeIf { it.isAudible } else null

    fun openVoice() {
        val c = timeline.selected?.takeIf { it.isAudible } ?: return
        voiceOpen = true
        voiceApplyAll = VoiceEdits.allEnhancedLike(timeline, c.audio) && c.audio.hasEnhancement
        startAnalysis()
    }

    fun closeVoice() {
        voiceDone()
        voiceOpen = false
    }

    /** Live change of the panel's clip (or of all clips for noise / voice with "apply to all"). */
    private fun voiceChange(all: Boolean, live: Boolean, edit: (AudioFx) -> AudioFx) {
        val c = voiceClip ?: return
        val ids = if (all) VoiceEdits.audible(timeline).map { it.id }.toSet() else setOf(c.id)
        commitEdit(VoiceEdits.change(timeline, ids, edit), saveNow = !live)
    }

    fun setVoiceVolume(v: Float, live: Boolean = true) = voiceChange(false, live) { it.copy(volume = v) }
    fun setVoiceDenoise(v: Float, live: Boolean = true) {
        voiceChange(voiceApplyAll, live) { it.copy(denoise = v) }
        if (v > 0f) askToShowProcessing()
    }
    fun setVoiceEnhance(v: Float, live: Boolean = true) = voiceChange(voiceApplyAll, live) { it.copy(enhance = v) }
    fun setVoiceFadeIn(ms: Long, live: Boolean = true) = voiceChange(false, live) { it.copy(fadeInMs = ms) }
    fun setVoiceFadeOut(ms: Long, live: Boolean = true) = voiceChange(false, live) { it.copy(fadeOutMs = ms) }

    /** A slider was let go: the drag is one undo step, saved now. */
    fun voiceDone() {
        if (!dragOpen) return
        dragOpen = false
        player.flush()
        save()
    }

    fun toggleVoiceApplyAll() {
        val c = voiceClip ?: return
        voiceApplyAll = !voiceApplyAll
        if (voiceApplyAll) {
            commitEdit(VoiceEdits.enhanceAll(timeline, c.audio))
            message = "Enhancement applies to all clips"
            if (c.audio.denoise > 0f || c.audio.isolate) askToShowProcessing()
        }
    }

    private fun startAnalysis() {
        val list = VoiceEdits.audible(timeline)
        val known = levelCache
        if (list.all { known.containsKey(levelKey(it)) }) {
            voiceLevels = list.associate { it.id to known.getValue(levelKey(it)) }
            return
        }
        if (analysis?.isActive == true) return
        voiceLevels = null
        analysis = scope.async {
            val out = HashMap<String, AudioLevel>()
            for (c in list) {
                val key = levelKey(c)
                val level = known[key] ?: AudioAnalysis.measure(SpeechAudio.clip(app, c), SpeechAudio.RATE).also { known[key] = it }
                out[c.id] = level
            }
            voiceLevels = out
            out
        }
    }

    /** Clips the analysis found noisy (null while the analysis runs). */
    val noisyClipCount: Int? get() = voiceLevels?.let { VoiceEdits.noisy(timeline, it).size }
    val noiseRemoved: Boolean get() = voiceLevels?.let { VoiceEdits.noiseRemoved(timeline, it) } == true

    fun toggleRemoveNoise() {
        val levels = voiceLevels ?: return
        val wasOn = VoiceEdits.noiseRemoved(timeline, levels)
        val (t, n) = VoiceEdits.toggleRemoveNoise(timeline, levels)
        if (n == 0) {
            message = "No noisy clips found"
            return
        }
        commitEdit(t)
        message = if (wasOn) "Noise reduction off on $n ${clips(n)}" else "Noise removed on $n ${clips(n)}"
        if (!wasOn) askToShowProcessing()
    }

    fun autoAdjustAudio() {
        scope.launch {
            startAnalysis()
            val levels = voiceLevels ?: analysis?.await() ?: return@launch
            val (t, n) = VoiceEdits.autoAdjust(timeline, levels)
            if (n == 0) {
                message = "No clips with sound to adjust"
                return@launch
            }
            commitEdit(t)
            message = "Audio adjusted on $n ${clips(n)}"
        }
    }

    private fun clips(n: Int) = if (n == 1) "clip" else "clips"

    // ---- One-time processing (like Edits: "This only needs to happen once") -----------------

    /** Files being processed now -> progress (all files, from [VoiceProcessing]). */
    var voiceDecoding by mutableStateOf<Map<String, Float>>(emptyMap())
        private set

    /** The user turned noise reduction on: show the Processing popup while it runs. */
    var processingWanted by mutableStateOf(false)
        private set

    /** Sound files of this project (compounds included) with sound. */
    private val projectSources: Set<String>
        get() = flat.clips.filter { it.isAudible }.map { it.sourceUri }.toSet()

    /** Progress of the processing of this project's files (null: nothing being processed). */
    val processingProgress: Float?
        get() {
            val mine = voiceDecoding.filterKeys { it in projectSources }
            return if (mine.isEmpty()) null else mine.values.average().toFloat()
        }

    /** Whether the clip's file is being processed now. */
    fun isProcessing(c: Clip): Boolean = c.sourceUri in voiceDecoding

    val processingDialogShown: Boolean get() = processingWanted && processingProgress != null

    fun minimizeProcessing() {
        processingWanted = false
    }

    fun showProcessing() {
        if (processingProgress != null) processingWanted = true
    }

    private fun askToShowProcessing() {
        if (voiceSourcesNeeding().isNotEmpty() || isolationSourcesNeeding().isNotEmpty()) processingWanted = true
    }

    /** Files with Isolate voice on whose voice is not worked out yet. */
    private fun isolationSourcesNeeding(): List<String> =
        flat.clips.filter { it.isAudible && it.audio.isolate }.map { it.sourceUri }.distinct()
            .filter { VoiceProcessing.needsIsolation(it) }

    // ---- Isolate voice (whole main timeline, like the iPhone's) -----------------------------

    /** Every voice of the main timeline is isolated. */
    val isolateOn: Boolean get() = VoiceEdits.isolatedAll(timeline)

    /** The "Isolate voice" button: only your voice stays, on the whole main timeline (tap again: off). */
    fun toggleIsolateVoice() {
        if (busy != null) return
        if (!VoiceProcessing.isolationAvailable) {
            message = "Isolate voice is not available in this build."
            return
        }
        val voices = VoiceEdits.mainVoices(timeline)
        if (voices.isEmpty()) {
            message = "There is no sound on the main track."
            return
        }
        val on = !VoiceEdits.isolatedAll(timeline)
        commitEdit(VoiceEdits.isolateMain(timeline, on))
        message = if (on) "Isolate voice on: only the voice stays" else "Isolate voice off"
        if (on) askToShowProcessing()
    }

    /** Isolate voice for the clip in the Voice enhance panel (all clips with "apply to all"). */
    fun setVoiceIsolate(on: Boolean) {
        if (on && !VoiceProcessing.isolationAvailable) {
            message = "Isolate voice is not available in this build."
            return
        }
        voiceChange(voiceApplyAll, live = false) { it.copy(isolate = on) }
        if (on) askToShowProcessing()
    }

    /** Files with noise reduction on whose noise is not learned yet. */
    private fun voiceSourcesNeeding(): List<String> =
        flat.clips.filter { it.isAudible && it.audio.denoise > 0f }.map { it.sourceUri }.distinct()
            .filter { VoiceProcessing.needs(it) }

    /** Starts the processing of every file that needs it (in the background, never pausing). */
    private fun processVoices() {
        for (uri in voiceSourcesNeeding()) VoiceProcessing.request(app, uri)
        for (uri in isolationSourcesNeeding()) VoiceProcessing.requestIsolation(app, uri)
    }

    // (after the state above exists: these collectors run at once)
    init {
        scope.launch { VoiceProcessing.decoding.collect { voiceDecoding = it } }
        scope.launch {
            VoiceProcessing.version.collect {
                // a file finished: if nothing of this project is still being processed, the popup goes
                if (processingProgress == null) processingWanted = false
            }
        }
    }

    private fun levelKey(c: Clip) = "${c.sourceUri}|${c.sourceStartMs}|${c.sourceEndMs}"

    fun comingSoon(feature: String) {
        message = "$feature is not available yet. It is planned for a later version."
    }

    fun transform(id: String, x: Float, y: Float, scale: Float, rotation: Float) =
        recordMotion(TimelineOps.transform(timeline, id, x, y, scale, rotation),id)


    // ---- Rendering -----------------------------------------------------------------------

    var exporting by mutableStateOf(false)
        private set
    var resolution by mutableStateOf(ExportSize.values().firstOrNull {
        it.name==settings.getString("resolution_$projectId",null)
    } ?: ExportSize.FHD)
        private set
    fun chooseResolution(size:ExportSize){
        resolution=size
        settings.edit().putString("resolution_$projectId",size.name).apply()
    }
    fun outputPixels(size:ExportSize)=canvasSize(targetAspect,size)

    init {
        scope.launch {
            Exports.status.collect { state ->
                if(state!=null && state.project==projectId && state.running){
                    if(!exporting){
                        player.suspendForExport()
                        LiveFrames.clear()
                        exporting=true
                    }
                    busy=Busy(state.label,state.percent/100f)
                }else if(exporting){
                    exporting=false
                    busy=null
                    if(state?.project==projectId)message=state.label
                    player.resumeAfterExport(timeline)
                }
            }
        }
    }

    fun cancelExport(){
        Exports.status.value?.takeIf { it.project==projectId }?.let { Exports.cancel(it.id) }
    }

    fun export(speed:com.videoeditor.app.media.ExportSpeed=com.videoeditor.app.media.ExportSpeed.ORIGINAL) {
        if (busy!=null || timeline.main.isEmpty())return
        save()
        if(!Exports.start(app,projectId,timeline,targetAspect,resolution,speed)){
            message="Another video is already exporting."
        }
    }

    fun release() {
        cancelCutout()
        save()
        LiveFrames.clear()
        player.release()
        if (current === this) current = null
    }
}
