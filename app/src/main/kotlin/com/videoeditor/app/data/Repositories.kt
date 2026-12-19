package com.videoeditor.app.data

import android.content.Context
import android.net.Uri
import com.videoeditor.app.media.MediaInfo
import com.videoeditor.app.media.MediaProbe
import com.videoeditor.core.AudioFx
import com.videoeditor.core.Clip
import com.videoeditor.core.Compound
import com.videoeditor.core.MediaKind
import com.videoeditor.core.Timeline
import com.videoeditor.core.TimelineOps
import com.videoeditor.core.Track
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.NonCancellable
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

const val DEFAULT_IMAGE_MS = 3000L

fun newClipId(): String = UUID.randomUUID().toString()

fun ClipEntity.toClip() = Clip(
    children = ClipJson.decode(childrenJson),
    text = text,
    style = style,
    captionTiming = captionTiming,
    audio = AudioFx.decode(audioFx),
    id = id,
    track = Track.valueOf(track),
    kind = MediaKind.valueOf(kind),
    sourceUri = sourceUri,
    mimeType = mimeType,
    name = name,
    libraryItemId = libraryItemId,
    sourceDurationMs = sourceDurationMs,
    sourceStartMs = sourceStartMs,
    sourceEndMs = sourceEndMs,
    timelineStartMs = timelineStartMs,
    hasAudio = hasAudio,
    aspect = aspect,
    layer = layer,
    posX = posX,
    posY = posY,
    scale = scale,
    selected = selected,
    rotation = rotation,
    stretchX = stretchX,
    stretchY = stretchY,
)

fun Clip.toEntity(projectId: Long) = ClipEntity(
    id = id,
    projectId = projectId,
    track = track.name,
    kind = kind.name,
    sourceUri = sourceUri,
    mimeType = mimeType,
    name = name,
    libraryItemId = libraryItemId,
    sourceDurationMs = sourceDurationMs,
    sourceStartMs = sourceStartMs,
    sourceEndMs = sourceEndMs,
    timelineStartMs = timelineStartMs,
    hasAudio = hasAudio,
    aspect = aspect,
    layer = layer,
    posX = posX,
    posY = posY,
    scale = scale,
    selected = selected,
    rotation = rotation,
    stretchX = stretchX,
    stretchY = stretchY,
    childrenJson = if (children.isEmpty()) null else ClipJson.encode(children),
    childLibraryIds = Compound.libraryIds(this).takeIf { it.isNotEmpty() }?.joinToString(",", ",", ","),
    text = text,
    style = style,
    captionTiming = captionTiming,
    audioFx = audio.encode(),
)

/** Builds a clip that plays the whole of [info]. */
fun clipFrom(info: MediaInfo, track: Track, timelineStartMs: Long = 0, libraryItemId: Long? = null): Clip {
    val dur = if (info.kind == MediaKind.IMAGE) DEFAULT_IMAGE_MS else info.durationMs
    return Clip(
        id = newClipId(),
        track = track,
        kind = info.kind,
        sourceUri = info.uri.toString(),
        mimeType = info.mimeType,
        name = info.name,
        libraryItemId = libraryItemId,
        sourceDurationMs = if (info.kind == MediaKind.IMAGE) 0 else info.durationMs,
        sourceStartMs = 0,
        sourceEndMs = dur,
        timelineStartMs = timelineStartMs,
        hasAudio = info.hasAudio,
        aspect = info.aspect,
    )
}

/** Project Management: projects and their editing decisions (Room). */
class ProjectRepository(private val db: AppDatabase) {
    private val dao = db.projects()

    fun observeProjects(): Flow<List<ProjectEntity>> = dao.observeAll()

    suspend fun get(id: Long): ProjectEntity? = dao.get(id)

    /** The first playable clip (inside a compound if the project starts with one) - for the cover. */
    suspend fun firstMainClip(id: Long): Clip? = dao.firstMainClip(id)?.toClip()?.let { if (it.isCompound) Compound.pieces(it, 1f).firstOrNull() ?: Compound.firstLeaf(it) else it }

    /**
     * Deletes a project and its editing decisions. The original videos / photos are not
     * touched; library files that were only kept for this project are cleaned up by the caller.
     */
    suspend fun delete(id: Long) = dao.delete(id)

    /** Creates a project whose main track holds [media] in the order it was picked. */
    suspend fun create(media: List<MediaInfo>): Long {
        val now = System.currentTimeMillis()
        val stamp = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(now))
        val id = dao.insert(ProjectEntity(name = "Project ${dao.count() + 1} · $stamp", createdAt = now, updatedAt = now))
        val timeline = TimelineOps.appendMain(Timeline(), media.map { clipFrom(it, Track.MAIN) })
        save(id, timeline)
        return id
    }

    suspend fun load(id: Long): Timeline = Timeline(dao.clips(id).map { it.toClip() })

    suspend fun save(id: Long, timeline: Timeline) {
        dao.replaceClips(id, timeline.clips.map { it.toEntity(id) }, System.currentTimeMillis())
    }
}

enum class LibraryKind(val folder: String, val title: String, val addLabel: String, val mime: String) {
    OVERLAYS("overlays", "Overlay Folder", "Add Images / Videos", "*/*"),
    RECENT_VIDEO("recent_video","Video FX","Add Video","video/*"),
    RECENT_SOUND("recent_sound","Sound FX","Add Sound","audio/*"),
    RECENT_MUSIC("recent_music","BG Music","Add Music","audio/*"),
    TRENDING("trending", "Trending", "Add Video", "video/*"),
    VIDEO_FX("video_fx", "Video FX", "Add Video", "video/*"),
    SOUND_FX("sound_fx", "Sound FX", "Add Sound", "audio/*"),
    MUSIC("music", "BG MUSIC", "Add Music", "audio/*"),
}

data class RemoveCheck(val item: LibraryItemEntity, val usedInProjects: List<String>)

/**
 * Video FX / Sound FX / Background Music libraries.
 *
 * Every imported file is COPIED into filesDir/library/<kind>/ (app-private, persistent, not
 * cache). The Gallery original is never referenced again, so deleting it does not affect the
 * library. A library file is deleted only through [remove] (explicit user action).
 */
class LibraryRepository(private val context: Context, db: AppDatabase) {
    private val dao = db.library()

    private fun dir(kind: LibraryKind): File =
        File(context.filesDir, "library/${kind.folder}").apply { mkdirs() }

    fun file(item: LibraryItemEntity): File = File(dir(LibraryKind.valueOf(item.kind)), item.fileName)

    fun observe(kind: LibraryKind): Flow<List<LibraryItemEntity>> = dao.observe(kind.name)

    fun observeActive(): Flow<List<LibraryItemEntity>> = dao.observeActive()

    fun observeVideoFavourites() = dao.observeVideoFavourites()
    suspend fun toggleFavourite(id: Long) = dao.toggleFavourite(id)

    fun mediaKind(item: LibraryItemEntity): MediaKind = when {
        item.mimeType?.startsWith("image/") == true -> MediaKind.IMAGE
        item.kind == LibraryKind.RECENT_VIDEO.name || item.kind == LibraryKind.TRENDING.name || item.kind == LibraryKind.VIDEO_FX.name || item.kind == LibraryKind.OVERLAYS.name -> MediaKind.VIDEO
        else -> MediaKind.AUDIO
    }

    private fun accepts(kind: LibraryKind, media: MediaKind): Boolean = when (kind) {
        LibraryKind.OVERLAYS -> media == MediaKind.IMAGE || media == MediaKind.VIDEO
        LibraryKind.RECENT_VIDEO, LibraryKind.VIDEO_FX, LibraryKind.TRENDING -> media == MediaKind.VIDEO
        else -> media == MediaKind.AUDIO
    }

    /** Copies each picked file into private storage. Returns how many were imported. */
    suspend fun import(kind: LibraryKind, uris: List<Uri>): Int = importItems(kind, uris).size

    suspend fun importItems(kind: LibraryKind, uris: List<Uri>): List<LibraryItemEntity> = withContext(Dispatchers.IO) {
        val imported = ArrayList<LibraryItemEntity>()
        for (uri in uris) {
            coroutineContext.ensureActive()
            // Cloud and photo pickers can provide a non-seekable stream. Probe the private
            // copy instead of opening the provider twice for a video or an audio file.
            val name=MediaProbe.displayName(context,uri)
            val mime=runCatching { MediaProbe.mimeType(context,uri,name) }.getOrNull()
            if(kind.mime=="video/*" && (mime?.startsWith("audio/")==true || mime?.startsWith("image/")==true))continue
            if(kind.mime=="audio/*" && (mime?.startsWith("video/")==true || mime?.startsWith("image/")==true))continue
            val ext = name.substringAfterLast('.', "").lowercase().takeIf { it.matches(Regex("[a-z0-9]{1,5}")) }
                ?: android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                ?: if (mime?.startsWith("image/")==true) "png" else if (kind.mime=="audio/*") "m4a" else "mp4"
            val target = File(dir(kind), "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext")
            val copied = try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                        }
                    }
                    true
                } ?: false
            } catch (e: kotlinx.coroutines.CancellationException) { target.delete(); throw e } catch (e: Exception) {
                false
            }
            if (!copied || target.length() == 0L) {
                target.delete()
                continue
            }
            // Probe the private copy so durations describe the file the app will really use.
            val info = MediaProbe.probe(context, Uri.fromFile(target))
            if (info == null || !accepts(kind, info.kind)) { target.delete(); continue }
            val record = LibraryItemEntity(
                    kind = kind.name,
                    name = name.substringBeforeLast('.').ifEmpty { name },
                    fileName = target.name,
                    mimeType = info.mimeType ?: mime,
                    durationMs = info.durationMs,
                    hasAudio = info.hasAudio,
                    aspect = info.aspect,
                    addedAt = System.currentTimeMillis(),
                )
            var registered = false
            try {
                coroutineContext.ensureActive()
                withContext(NonCancellable) {
                    val id = dao.insert(record)
                    registered = true
                    imported += record.copy(id = id)
                }
            } catch (e: kotlinx.coroutines.CancellationException) { if (!registered) target.delete(); throw e }
            catch (_: Exception) { if (!registered) target.delete() }
        }
        imported
    }

    /** A new, empty file inside this library's private folder (for audio the app creates itself). */
    fun newFile(kind: LibraryKind, extension: String): File =
        File(dir(kind), "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$extension")

    /** Registers a file that already lies in the library folder (see [newFile]). */
    suspend fun addFile(kind: LibraryKind, name: String, file: File, mimeType: String?): Boolean =
        withContext(Dispatchers.IO) {
            val info = MediaProbe.probe(context, Uri.fromFile(file))
            // Still images intentionally have no media duration; clipFrom assigns their
            // virtual timeline length. Match the same kind validation as imported files.
            if (info == null || !accepts(kind, info.kind) || (info.kind != MediaKind.IMAGE && info.durationMs <= 0)) {
                file.delete()
                return@withContext false
            }
            dao.insert(
                LibraryItemEntity(
                    kind = kind.name,
                    name = name,
                    fileName = file.name,
                    mimeType = info.mimeType ?: mimeType,
                    durationMs = info.durationMs,
                    hasAudio = info.hasAudio,
                    aspect = info.aspect,
                    addedAt = System.currentTimeMillis(),
                ),
            )
            true
        }

    suspend fun saveFxPair(source: File, label: String): List<Long> = withContext(Dispatchers.IO) {
        val name=label.trim()
        require(name.isNotEmpty())
        val info=MediaProbe.probe(context,Uri.fromFile(source))
        require(info!=null && info.kind==MediaKind.VIDEO && info.durationMs>0) { "Invalid video" }
        val targets=listOf(LibraryKind.VIDEO_FX, LibraryKind.RECENT_VIDEO).associateWith { newFile(it,"mp4") }
        var committed=false
        try {
            val rows=targets.map { (kind,dest) ->
                coroutineContext.ensureActive()
                source.copyTo(dest)
                check(dest.length()==source.length())
                LibraryItemEntity(kind=kind.name,name=name,fileName=dest.name,mimeType="video/mp4",
                    durationMs=info.durationMs,hasAudio=info.hasAudio,aspect=info.aspect,addedAt=System.currentTimeMillis())
            }
            withContext(NonCancellable) { dao.insertFxPair(rows).also { committed=true } }
        } finally { if(!committed) targets.values.forEach { it.delete() } }
    }

    suspend fun rename(id: Long, name: String) {
        val clean = name.trim()
        if (clean.isNotEmpty()) dao.rename(id, clean)
    }

    /** Which projects still use this item - shown in the confirmation before removal. */
    suspend fun checkRemove(id: Long): RemoveCheck? {
        val item = dao.get(id) ?: return null
        return RemoveCheck(item, dao.projectsUsing(id))
    }

    /**
     * Explicit removal. If no project uses the item, the file and its record are deleted now.
     * If a project uses it, the item disappears from the library but the file is kept so the
     * project has no broken media reference; it is deleted once nothing references it.
     */
    suspend fun remove(id: Long) = withContext(Dispatchers.IO) {
        val item = dao.get(id) ?: return@withContext
        if (dao.usageCount(id) == 0) {
            file(item).delete()
            dao.delete(id)
        } else {
            dao.markRemoved(id)
        }
    }

    /** Deletes files of items the user already removed once no project references them. */
    suspend fun cleanUpRemoved() = withContext(Dispatchers.IO) {
        for (item in dao.removedItems()) {
            if (dao.usageCount(item.id) == 0) {
                file(item).delete()
                dao.delete(item.id)
            }
        }
    }

    fun toMediaInfo(item: LibraryItemEntity): MediaInfo = MediaInfo(
        uri = Uri.fromFile(file(item)),
        name = item.name,
        mimeType = item.mimeType,
        kind = mediaKind(item),
        durationMs = item.durationMs,
        hasAudio = item.hasAudio,
        aspect = item.aspect,
    )
}
