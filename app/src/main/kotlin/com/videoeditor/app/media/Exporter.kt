package com.videoeditor.app.media

import com.videoeditor.core.DuckPlan
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import com.videoeditor.core.ClipTools
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.MimeTypes
import com.videoeditor.core.ExportPolicy
import com.videoeditor.core.Visual
import com.videoeditor.core.CutMotion
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import androidx.media3.common.util.Clock
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Executors
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import com.videoeditor.core.Clip
import com.videoeditor.core.Compound
import com.videoeditor.core.MediaKind
import com.videoeditor.core.Timeline
import com.videoeditor.core.TimelineOps
import com.videoeditor.core.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

/** Output format of a project. ORIGINAL follows the first clip of the main track. */
enum class CanvasFormat(val label: String, val ratio: Float?) {
    ORIGINAL("Original", null),
    WIDE("16:9", 16f / 9f),
    TALL("9:16", 9f / 16f),
    SQUARE("1:1", 1f),
    PORTRAIT("4:5", 4f / 5f),
}

enum class ExportSize(val label:String, val shortSide:Int, val longSide:Int) {
    HD("720p",720,1280), FHD("1080p",1080,1920), QHD("2K",1440,2560), UHD("4K",2160,3840)
}

/** Preserve aspect, orientation and encoder-compatible even pixel dimensions. */
fun canvasSize(aspect: Float, size:ExportSize=ExportSize.FHD): Pair<Int, Int> {
    val a = if (aspect.isFinite() && aspect > 0f) aspect else 16f / 9f
    var w: Float
    var h: Float
    if (a >= 1f) {
        h = size.shortSide.toFloat()
        w = h * a
    } else {
        w = size.shortSide.toFloat()
        h = w / a
    }
    val long = maxOf(w, h)
    if (long > size.longSide) {
        val k = size.longSide / long
        w *= k
        h *= k
    }
    fun even(v: Float) = ((v / 2f).roundToInt() * 2).coerceAtLeast(2)
    return even(w) to even(h)
}

/**
 * Media Rendering Engine: renders the timeline to an MP4 with Media3 Transformer and saves it to
 * Movies/VideoEditor. Sources are only read; the edit decisions are applied while rendering.
 */
internal fun readDimensions(context:Context, uri:Uri):Pair<Int,Int> {
    val r=MediaMetadataRetriever()
    try {
        r.setDataSource(context,uri)
        fun meta(key:Int)=r.extractMetadata(key)?.toIntOrNull() ?: 0
        val w=meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
        val h=meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
        return if(meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)%180!=0) h to w else w to h
    }finally{ r.release() }
}

/** Most hardware encoders take landscape buffers, even for portrait output. */
internal fun videoEncoderFor(w:Int,h:Int):String? {
    val encoders=android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS)
        .codecInfos.filter { it.isEncoder }
    return listOf(MimeTypes.VIDEO_H264,MimeTypes.VIDEO_H265).firstOrNull { mime ->
        encoders.any { info ->
            info.supportedTypes.any { it.equals(mime,true) } && runCatching {
                val caps=info.getCapabilitiesForType(mime)
                caps.colorFormats.contains(android.media.MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface) &&
                    caps.videoCapabilities?.isSizeSupported(maxOf(w,h),minOf(w,h))==true
            }.getOrDefault(false)
        }
    }
}

// An explicit preset always takes priority over the lossless isolated-audio shortcut.
enum class ExportSpeed(val label:String,val factor:Float){
    ORIGINAL("1×",1f),QUARTER("1.25×",1.25f),HALF("1.50×",1.5f),DOUBLE("2×",2f);
    fun duration(ms:Long)=kotlin.math.round(ms.toDouble()/factor).toLong()
}

class Exporter(private val context: Context, private val preset:ExportSize?=null,
               private val speed:ExportSpeed=ExportSpeed.ORIGINAL) {

    suspend fun export(project: Timeline, aspect: Float, onProgress: (Float) -> Unit): Uri = withContext(Dispatchers.Main) {
        // compound clips are rendered as the pieces inside them, placed through their framing
        val timeline = Compound.flatten(project, aspect)
        val main = timeline.main
        require(main.isNotEmpty()) { "Nothing to export" }
        val (canvasW, canvasH) = canvasSize(aspect,preset ?: ExportSize.FHD)
        // noise reduction needs each file's noise learned once (usually done already in the editor)
        for (uri in timeline.clips.filter { it.isAudible && it.audio.denoise > 0f }.map { it.sourceUri }.distinct()) {
            VoiceProcessing.ensure(context, uri)
        }
        // Isolate voice: the voice of every such file worked out (usually done already in the editor)
        val isolating = timeline.clips.filter { it.isAudible && it.audio.isolate }.map { it.sourceUri }.distinct()
        for (uri in isolating) {
            check(VoiceProcessing.ensureIsolation(context, uri)?.isFile == true) {
                "Voice isolation failed. Turn it off and on again, or free storage and restart the app. Export stopped to protect your audio."
            }
        }
        if (speed==ExportSpeed.ORIGINAL && ExportPolicy.canCopyVideo(timeline, aspect) && (preset==null || withContext(Dispatchers.IO) {
            readDimensions(context,Uri.parse(main.single().sourceUri)) == (canvasW to canvasH)
        })) {
            return@withContext exportIsolatedVideo(main.single(), onProgress)
        }
        val videoMime=if(preset==ExportSize.QHD || preset==ExportSize.UHD){
            withContext(Dispatchers.IO){videoEncoderFor(canvasW,canvasH)}
                ?: error("No encoder supports ${canvasW}×${canvasH}. Select a lower resolution.")
        }else MimeTypes.VIDEO_H264
        // pictures / videos first, captions and texts on top of everything
        val overlays: List<TextureOverlay> = timeline.track(Track.OVERLAY).sortedBy { it.layer }
            .map { TimedOverlay(context, it, canvasW, canvasH) } +
            timeline.track(Track.TEXT).filter { it.kind == MediaKind.TEXT && it.text.isNotBlank() }
                .takeIf { it.isNotEmpty() }?.let { listOf(TimedTextLayer(it, canvasW, canvasH)) }.orEmpty()
        val composition = buildComposition(timeline, canvasW, canvasH, overlays)
        val outFile = File(context.cacheDir, "export_${System.currentTimeMillis()}.mp4")
        val imageExecutor = Executors.newSingleThreadExecutor()
        val transformer = Transformer.Builder(context)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setVideoMimeType(videoMime).apply {
            if(preset==ExportSize.UHD){
                val settings=androidx.media3.transformer.VideoEncoderSettings.Builder()
                    .setBitrate(if(videoMime==MimeTypes.VIDEO_H265)24_000_000 else 38_000_000).build()
                setEncoderFactory(androidx.media3.transformer.DefaultEncoderFactory.Builder(context)
                    .setEnableFallback(false).setRequestedVideoEncoderSettings(settings).build())
            }
            // isolated voices: the picture of the file with the voice file as its sound
            if (timeline.clips.any { voiceOf(it) != null }) setAssetLoaderFactory(voiceAssetLoader(imageExecutor))
        }.build()
        val progressJob = launch {
            val holder = ProgressHolder()
            while (isActive) {
                if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress(holder.progress / 100f * if(speed==ExportSpeed.ORIGINAL)1f else .80f)
                }
                delay(300)
            }
        }
        try {
            suspendCancellableCoroutine<Unit> { cont ->
                transformer.addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        if (cont.isActive) cont.resumeWithException(exportException)
                    }
                })
                cont.invokeOnCancellation {
                    Handler(Looper.getMainLooper()).post { transformer.cancel() }
                }
                transformer.start(composition, outFile.absolutePath)
            }
            progressJob.cancel()
            val finished=if(speed==ExportSpeed.ORIGINAL)outFile else File(context.cacheDir,"rate_"+outFile.name)
            try {
                if(finished!=outFile) adjustRate(outFile,finished,timeline.durationMs,onProgress)

            val uri=withContext(Dispatchers.IO) {
                if(preset!=null){
                    val actual=readDimensions(context,Uri.fromFile(finished))
                    check(actual==(canvasW to canvasH)){
                        "Encoder returned ${actual.first}×${actual.second} instead of ${canvasW}×${canvasH}. Try a lower resolution."
                    }
                }
                if(preset==ExportSize.UHD || speed!=ExportSpeed.ORIGINAL){
                    verifyExportClock(finished,speed.duration(timeline.durationMs),main.any{it.isAudible})
                }
                saveToMovies(finished)
            }
            onProgress(1f)
            uri
            }finally{if(finished!=outFile)finished.delete()}
        } finally {
            progressJob.cancel()
            transformer.cancel()
            imageExecutor.shutdownNow()
            outFile.delete()
        }
    }

    // Retain every encoded frame, including animated transforms. Speed only
    // changes its presentation timestamp. Stretch the complete audio mix once.
    internal suspend fun adjustRate(input:File,output:File,ms:Long,progress:(Float)->Unit){
        val source=Uri.fromFile(input)
        // Read both tracks, since container duration may follow the longer track.
        val (pictureMs,soundMs)=withContext(Dispatchers.IO){
            val reader=android.media.MediaExtractor()
            try{
                reader.setDataSource(input.absolutePath)
                fun length(prefix:String):Long? {
                    val f=(0 until reader.trackCount).map{reader.getTrackFormat(it)}
                        .firstOrNull{it.getString("mime")?.startsWith(prefix)==true} ?: return null
                    return f.getLong(android.media.MediaFormat.KEY_DURATION)/1000L
                }
                (length("video/") ?: error("Missing rendered video")) to length("audio/")
            }finally{reader.release()}
        }
        val targetMs=speed.duration(pictureMs)
        val hasAudio=soundMs!=null
        check(targetMs>0 && kotlin.math.abs(targetMs-speed.duration(ms))<=150){"Rendered video length mismatch"}
        val audio=File(context.cacheDir,input.name+".m4a")
        try{
            if(hasAudio){
            // Compensate small accumulated rate errors across long mixes.
            // Bound the correction so missing media cannot be hidden by stretching.
            val mixMs=requireNotNull(soundMs)
            val delta=kotlin.math.abs(speed.duration(mixMs)-targetMs)
            check(delta<=250){"Audio mix differs from video by $delta ms before speed adjustment"}
            val factor=if(delta>35 && delta*200<=targetMs) mixMs.toFloat()/targetMs else speed.factor
            val sonic=androidx.media3.common.audio.SonicAudioProcessor().apply{
                setSpeed(factor)
                setPitch(1f)
            }
            val item=EditedMediaItem.Builder(MediaItem.fromUri(source)).setRemoveVideo(true)
                .setEffects(Effects(listOf(sonic,ExportClock(0L,targetMs)),emptyList())).build()
            val encoder = Transformer.Builder(context).setAudioMimeType(MimeTypes.AUDIO_AAC).build()
            val polling = kotlinx.coroutines.CoroutineScope(kotlin.coroutines.coroutineContext).launch {
                val holder = ProgressHolder()
                while (isActive) {
                    if (encoder.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) progress(.80f + holder.progress / 100f * .10f)
                    delay(300)
                }
            }
            try {
                suspendCancellableCoroutine<Unit> { cont ->
                    encoder.addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, result: ExportResult) {
                            if (cont.isActive) cont.resume(Unit)
                        }
                        override fun onError(composition: Composition, result: ExportResult, error: ExportException) {
                            if (cont.isActive) cont.resumeWithException(error)
                        }
                    })
                    cont.invokeOnCancellation { Handler(Looper.getMainLooper()).post { encoder.cancel() } }
                    encoder.start(item, audio.absolutePath)
                }
            } finally {
                polling.cancel()
                encoder.cancel()
            }
            }
            StreamingMux.copy(context,source,if(hasAudio)audio else input,output,speed.duration(ms),speed){
                progress(.90f+it*.09f)
            }
        }finally{audio.delete()}
    }

    /** Isolated-only full clips preserve encoded picture quality and avoid a second video decoder. */
    private suspend fun exportIsolatedVideo(c: Clip, progress: (Float) -> Unit): Uri {
        val source = Uri.parse(c.sourceUri)
        val isolatedFile = VoiceProcessing.isolatedVoice(c.sourceUri) ?: error("Isolated voice file is missing")
        val bytes = withContext(Dispatchers.IO) {
            context.contentResolver.openAssetFileDescriptor(source, "r")?.use { it.length } ?: -1L
        }
        if (bytes >= 0) {
            val need = ExportPolicy.requiredSpace(bytes, c.durationMs)
            check(context.cacheDir.usableSpace >= need) {
                "Not enough storage. Free at least ${((need - context.cacheDir.usableSpace).coerceAtLeast(0) / (1024 * 1024)) + 1} MB more and retry. Your project is saved."
            }
        }
        val audio = File.createTempFile("voice_export_", ".m4a", context.cacheDir).apply { delete() }
        val output = File.createTempFile("video_export_", ".mp4", context.cacheDir).apply { delete() }
        try {
            val item = EditedMediaItem.Builder(MediaItem.Builder().setUri(Uri.fromFile(isolatedFile))
                .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
                    .setEndPositionMs(c.durationMs).build()).build())
                .setRemoveVideo(true).setEffects(Effects(voice(c), emptyList())).build()
            val encoder = Transformer.Builder(context).setAudioMimeType(MimeTypes.AUDIO_AAC).build()
            val polling = kotlinx.coroutines.CoroutineScope(kotlin.coroutines.coroutineContext).launch {
                val holder = ProgressHolder()
                while (isActive) {
                    if (encoder.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) progress(holder.progress / 100f * 0.4f)
                    delay(300)
                }
            }
            try {
                suspendCancellableCoroutine<Unit> { cont ->
                    encoder.addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, result: ExportResult) {
                            if (cont.isActive) cont.resume(Unit)
                        }
                        override fun onError(composition: Composition, result: ExportResult, error: ExportException) {
                            if (cont.isActive) cont.resumeWithException(error)
                        }
                    })
                    cont.invokeOnCancellation { Handler(Looper.getMainLooper()).post { encoder.cancel() } }
                    encoder.start(item, audio.absolutePath)
                }
            } finally {
                polling.cancel()
                encoder.cancel()
            }
            StreamingMux.copy(context, source, audio, output, c.durationMs) { progress(0.4f + it * 0.5f) }
            val uri = withContext(Dispatchers.IO) { saveToMovies(output) }
            progress(1f)
            return uri
        } finally {
            audio.delete()
            output.delete()
        }
    }

    private fun buildComposition(
        timeline: Timeline,
        canvasW: Int,
        canvasH: Int,
        overlays: List<TextureOverlay>,
    ): Composition {
        val main = timeline.main
        val durationMs = timeline.durationMs
        val noAudio = emptyList<AudioProcessor>()

        val windows = DuckPlan.windows(timeline.clips)
        val mainSequence = EditedMediaItemSequence.Builder()
        for (c in main) {
            val fit: Effect = Presentation.createForWidthAndHeight(canvasW, canvasH, Presentation.LAYOUT_SCALE_TO_FIT)
            val videoEffects = ArrayList<Effect>()
            val visual=Visual.parse(c.style)
            if (visual.cropped) videoEffects.add(androidx.media3.effect.Crop(
                visual.left*2-1,(visual.left+visual.width)*2-1,
                1-(visual.top+visual.height)*2,1-visual.top*2))
            videoEffects.add(fit)
            // Zoom / position chosen in the preview: scale around the centre, then move.
            val zoom = TimelineOps.mainZoom(c)
            if (visual.hasZoom || visual.points.isNotEmpty() || visual.mirror || zoom != 1f || c.posX != 0.5f || c.posY != 0.5f || c.rotation != 0f || c.stretchX != 1f || c.stretchY != 1f) {
                // The matrix works in frame coordinates that run -1..1 on both axes (y up), so the
                // rotation is done in an aspect-corrected space to avoid skewing the picture.
                val frameAspect = canvasW.toFloat() / canvasH
                // Decoder timestamps can include the stream offset and earlier items.
                // Each item's animation starts at its own first displayed frame.
                var originUs = Long.MAX_VALUE
                videoEffects.add(MatrixTransformation { us ->
                originUs = minOf(originUs, us)
                val pose=ClipTools.rendered(c,c.timelineStartMs+(us-originUs)/1000,visual)
                val z=TimelineOps.mainZoom(pose)
                val matrix = Matrix()
                matrix.postScale(z * c.stretchX * (if(visual.mirror) -1f else 1f), z * c.stretchY)
                matrix.postScale(frameAspect, 1f)
                matrix.postRotate(-pose.rotation)
                matrix.postScale(1f / frameAspect, 1f)
                matrix.postTranslate((pose.posX - 0.5f) * 2f, -(pose.posY - 0.5f) * 2f)
                matrix
                })
            }
            val processors=voice(c,DuckPlan.forClip(c,windows)).toMutableList()
            if(c.hasAudio && c.kind==MediaKind.VIDEO && (main.size>1 || preset==ExportSize.UHD)){
                processors.add(ExportClock(c.timelineStartMs,c.timelineEndMs))
            }
            val item = EditedMediaItem.Builder(mediaItem(c, c.sourceStartMs, c.sourceEndMs))
                .setEffects(Effects(processors, videoEffects))
            if (c.kind == MediaKind.IMAGE) {
                item.setDurationUs(c.durationMs * 1000).setFrameRate(30)
            }
            mainSequence.addItem(item.build())
        }
        val sequences = ArrayList<EditedMediaItemSequence>()
        sequences.add(mainSequence.build())

        // Sound effects, music and the audio of video overlays: one audio-only sequence each,
        // with a silent gap in front so it starts at its timeline position.
        val audioClips = timeline.clips.filter {
            it.track != Track.MAIN && it.kind != MediaKind.IMAGE && it.hasAudio && it.timelineStartMs < durationMs
        }
        for (c in audioClips) {
            val end = minOf(c.sourceEndMs, c.sourceStartMs + (durationMs - c.timelineStartMs))
            if (end - c.sourceStartMs < 50) continue
            val item = EditedMediaItem.Builder(mediaItem(c, c.sourceStartMs, end))
                .setRemoveVideo(true)
                .setEffects(Effects(voice(c), emptyList()))
                .build()
            val seq = EditedMediaItemSequence.Builder()
            if (c.timelineStartMs > 0) seq.addGap(c.timelineStartMs * 1000)
            seq.addItem(item)
            sequences.add(seq.build())
        }

        val builder = Composition.Builder(sequences)
        val motion=CutMotion(main)
        val chain=mutableListOf<Effect>()
        if(motion.enabled){
            val aspect=canvasW.toFloat()/canvasH
            chain.add(MatrixTransformation { us ->
                val pose=motion.at(us/1000)
                Matrix().apply {
                    postScale(pose.scale*aspect,pose.scale)
                    postRotate(-pose.angle)
                    postScale(1f/aspect,1f)
                    postTranslate(pose.dx*2,-pose.dy*2)
                }
            })
        }
        val layers=if(motion.enabled) listOf<TextureOverlay>(CutLayer(motion,canvasW,canvasH))+overlays else overlays
        chain.addAll(layers.chunked(15).map { OverlayEffect(ImmutableList.copyOf(it)) })
        if(chain.isNotEmpty()) builder.setEffects(Effects(noAudio,chain))
        // A main track that starts with a silent item but has sound later needs a silent audio
        // track generated from the start.
        if (main.any { it.hasAudio } && !main.first().hasAudio) {
            builder.experimentalSetForceAudioTrack(true)
        }
        return builder.build()
    }

    /** The clip's Voice enhance settings as an audio processor (none when they change nothing). */
    private fun voice(c: Clip, duck: DuckPlan = DuckPlan.NONE): List<AudioProcessor> =
        if ((!c.audio.needsProcessing && duck === DuckPlan.NONE) || !c.isAudible) emptyList()
        else listOf(VoiceFxProcessor(c.audio, c.durationMs * 1000, VoiceProcessing.profile(c.sourceUri), duck))

    private fun voiceOf(c: Clip): String? =
        if (c.audio.isolate && c.isAudible) VoiceProcessing.isolatedVoice(c.sourceUri)?.absolutePath else null

    /** Transformer's standard loader, with sources that know isolated voices. */
    private fun voiceAssetLoader(executor: java.util.concurrent.ExecutorService): DefaultAssetLoaderFactory {
        val options = BitmapFactory.Options().apply { inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB) }
        val bitmaps = DataSourceBitmapLoader(
            MoreExecutors.listeningDecorator(executor),
            DefaultDataSource.Factory(context),
            options,
            4096,
        )
        return DefaultAssetLoaderFactory(
            context, DefaultDecoderFactory.Builder(context).build(), Clock.DEFAULT, VoiceMediaSourceFactory(context, forExport = true), bitmaps,
        )
    }

    private fun mediaItem(c: Clip, startMs: Long, endMs: Long): MediaItem {
        val b = MediaItem.Builder().setUri(c.sourceUri)
        voiceOf(c)?.let { b.setTag(IsolatedAudio(it)).setCustomCacheKey(IsolatedAudio.key(it)) }
        if (c.kind == MediaKind.IMAGE) {
            b.setMimeType(c.mimeType ?: "image/jpeg").setImageDurationMs(endMs - startMs)
        } else {
            b.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .setEndPositionMs(endMs)
                    .build(),
            )
        }
        return b.build()
    }

    private suspend fun saveToMovies(file: File): Uri {
        val resolver = context.contentResolver
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "VideoEditor_$stamp.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/VideoEditor")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: error("Could not create the output file")
        try {
            resolver.openOutputStream(uri)!!.use { out ->
                file.inputStream().use { input ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        kotlin.coroutines.coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        out.write(buffer, 0, count)
                    }
                }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            kotlin.coroutines.coroutineContext.ensureActive()
            check(resolver.update(uri, values, null, null)>0){"Gallery save failed."}
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return uri
    }
}

/**
 * One overlay clip drawn on top of the composited main video while rendering. Visible only
 * between the clip's timeline start and end; positioned and sized like in the preview.
 * Video overlays pull the matching source frame for every output frame.
 */
private class TimedOverlay(
    private val context: Context,
    private val clip: Clip,
    canvasW: Int,
    canvasH: Int,
) : BitmapOverlay() {
    private val visual=Visual.parse(clip.style)
    private val renderer=OverlayRenderer(visual)
    private val refScale=visual.points.maxOfOrNull { it.scale } ?: clip.scale
    private val baseW = refScale * canvasW
    private val displayW = (baseW * clip.stretchX * visual.width).roundToInt().coerceAtLeast(2)
    private val displayH = (baseW / clip.aspect.coerceAtLeast(0.01f) * clip.stretchY * visual.height).roundToInt().coerceAtLeast(2)
    // Keep a magnified overlay from allocating a screen-sized multiple per axis.
    private val sample=maxOf(1f,displayW/2048f,displayH/2048f,
        kotlin.math.sqrt(displayW.toFloat()*displayH/2200000f))
    private val targetW=(displayW/sample).roundToInt().coerceAtLeast(2)
    private val targetH=(displayH/sample).roundToInt().coerceAtLeast(2)
    private val decodeW=(targetW/visual.width).roundToInt().coerceAtMost(4096)
    private val decodeH=(targetH/visual.height).roundToInt().coerceAtMost(4096)
    private fun settings(c:Clip): OverlaySettings = OverlaySettings.Builder()
        .setScale(displayW.toFloat()/targetW*c.scale/refScale,displayH.toFloat()/targetH*c.scale/refScale)
        .setBackgroundFrameAnchor(c.posX * 2f - 1f, 1f - c.posY * 2f)
        .setRotationDegrees(-c.rotation)       // overlay settings rotate counter-clockwise
        .build()
    private val visible=settings(clip)
    private val hidden: OverlaySettings = OverlaySettings.Builder().setAlphaScale(0f).build()
    private val blank=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888)
    private var bitmap: Bitmap? = null
    private var lastFrame = -1L
    private var retriever: MediaMetadataRetriever? = null

    private fun active(timeMs: Long) = timeMs >= clip.timelineStartMs && timeMs < clip.timelineEndMs

    private var reader:MatteReader?=null
    private fun fitted(src: Bitmap,ms:Long=0L): Bitmap =
        if(visual.matte.isNotEmpty()){
            val mask=reader ?: MatteReader(context,visual.matte).also { reader=it }
            renderer.render(src,targetW,targetH,mask.at(ms))
        } else
        if (visual.cropped || visual.mirror || visual.key!=0) renderer.render(src,targetW,targetH)
        else if (src.width == targetW && src.height == targetH) src
        else Bitmap.createScaledBitmap(src, targetW, targetH, true)

    private fun placeholder(): Bitmap =
        Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val timeMs = presentationTimeUs / 1000
        if (!active(timeMs)) return blank
        if (clip.kind == MediaKind.IMAGE) {
            bitmap?.let { return it }
            val loaded = try {
                Thumbnails.decodeImage(context, Uri.parse(clip.sourceUri), maxOf(decodeW, decodeH))
            } catch (e: Exception) {
                null
            }
            return (loaded?.let { fitted(it) } ?: placeholder()).also { bitmap = it }
        }

        val sourceMs = clip.sourceStartMs + (timeMs - clip.timelineStartMs)
        val frame = sourceMs / 33
        if (frame != lastFrame || bitmap == null) {
            lastFrame = frame
            val grabbed = try {
                val r = retriever ?: MediaMetadataRetriever().also {
                    it.setDataSource(context, Uri.parse(clip.sourceUri))
                    retriever = it
                }
                r.getScaledFrameAtTime(sourceMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST, decodeW, decodeH)
            } catch (e: Exception) {
                null
            }
            if (grabbed != null) bitmap = fitted(grabbed,sourceMs)
        }
        return bitmap ?: placeholder().also { bitmap = it }
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings =
        if (!active(presentationTimeUs / 1000)) hidden else if(visual.points.isEmpty() && !visual.hasZoom) visible
        else settings(ClipTools.rendered(clip,presentationTimeUs/1000,visual))

    override fun release() {
        try {
            retriever?.release()
        } catch (e: Exception) {
            // ignore
        }
        retriever = null
        reader?.close()
        reader=null
        super.release()
    }
}

/** All captions share one texture: long videos must not exceed Media3's 15-overlay limit. */
private class TimedTextLayer(private val clips: List<Clip>, private val canvasW: Int, private val canvasH: Int) : BitmapOverlay() {
    private val empty = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    private var frame: Bitmap? = null
    private var last: List<Pair<Clip, Int>> = emptyList()
    private var lastPoses: List<com.videoeditor.core.TextPose> = emptyList()
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val ms = presentationTimeUs / 1000
        val active = clips.filter { it.contains(ms) }.map { it to com.videoeditor.core.CaptionTiming.active(it, ms) }
        if (active.isEmpty()) return empty
        val output = frame ?: Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888).also { frame = it }
        val poses = active.map { (clip, _) -> com.videoeditor.core.TextMotion.at(clip.style, ms - clip.timelineStartMs, clip.durationMs) }
        if (active != last || poses != lastPoses) {
            output.eraseColor(android.graphics.Color.TRANSPARENT)
            val canvas = android.graphics.Canvas(output)
            for ((index, pair) in active.withIndex()) {
                val (clip, word) = pair
                val text = com.videoeditor.app.captions.CaptionRenderer.render(clip.text, clip.style, clip.scale, canvasW, canvasH, word)
                canvas.save()
                val pose = poses[index]
                canvas.translate((clip.posX + pose.x) * canvasW, (clip.posY + pose.y) * canvasH)
                canvas.rotate(clip.rotation + pose.rotation)
                canvas.scale(pose.scale, pose.scale)
                paint.alpha = (pose.alpha * 255).toInt().coerceIn(0,255)
                canvas.drawBitmap(text, -text.width / 2f, -text.height / 2f, paint)
                canvas.restore()
            }
            last = active
            lastPoses = poses
        }
        // BitmapOverlay checks generationId, so this single reusable bitmap uploads only on changes.
        return output
    }

    override fun release() {
        try { super.release() } finally { frame?.recycle(); frame = null; empty.recycle(); last = emptyList(); lastPoses = emptyList() }
    }
}
