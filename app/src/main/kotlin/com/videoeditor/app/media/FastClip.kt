package com.videoeditor.app.media

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.*
import com.videoeditor.core.Clip
import com.videoeditor.core.Visual
import kotlinx.coroutines.*
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Bake only the selected source window. Normal player, export, trim and undo
 * then all use the same timebase, without changing the original recording. */
internal suspend fun fasterClip(context:Context,clip:Clip,progress:(Float)->Unit):Clip=withContext(Dispatchers.Main.immediate){
    require(clip.durationMs>=300){"Select at least 0.3 seconds"}
    val folder=File(context.filesDir,"speed15").apply{mkdirs()}
    val file=File(folder,java.util.UUID.randomUUID().toString()+".mp4")
    val media=MediaItem.Builder().setUri(clip.sourceUri).setClippingConfiguration(
        MediaItem.ClippingConfiguration.Builder().setStartPositionMs(clip.sourceStartMs)
            .setEndPositionMs(clip.sourceEndMs).build()).build()
    val sonic=SonicAudioProcessor().apply{setSpeed(1.5f);setPitch(1f)}
    val item=EditedMediaItem.Builder(media).setEffects(Effects(
        if(clip.hasAudio)listOf(sonic) else emptyList(),listOf(SpeedChangeEffect(1.5f)))).build()
    val transformer=Transformer.Builder(context).setAudioMimeType(MimeTypes.AUDIO_AAC).build()
    val watcher=launch{
        val p=ProgressHolder()
        while(isActive){
            delay(200)
            if(transformer.getProgress(p)==Transformer.PROGRESS_STATE_AVAILABLE)progress(p.progress/100f)
        }
    }
    try{
        suspendCancellableCoroutine<Unit>{cont->
            transformer.addListener(object:Transformer.Listener{
                override fun onCompleted(composition:Composition,exportResult:ExportResult){
                    if(cont.isActive)cont.resume(Unit)
                }
                override fun onError(composition:Composition,exportResult:ExportResult,exportException:ExportException){
                    if(cont.isActive)cont.resumeWithException(exportException)
                }
            })
            cont.invokeOnCancellation{Handler(Looper.getMainLooper()).post{transformer.cancel()}}
            transformer.start(item,file.absolutePath)
        }
        val uri=Uri.fromFile(file)
        val expected=(clip.durationMs*2+1)/3
        val info=withContext(Dispatchers.IO){
            verifyExportClock(file,expected,clip.hasAudio)
            MediaProbe.probe(context,uri) ?: error("Cannot read the faster clip")
        }
        val v=Visual.parse(clip.style)
        val mapped=v.points.map{it.copy(ms=(it.ms-clip.sourceStartMs)*2/3)}
        clip.copy(sourceUri=uri.toString(),sourceStartMs=0,sourceEndMs=minOf(expected,info.durationMs),
            sourceDurationMs=info.durationMs,libraryItemId=null,mimeType="video/mp4",name=clip.name+" · 1.5×",
            style=v.copy(points=mapped).encode(),hasAudio=info.hasAudio)
    }catch(t:Throwable){
        transformer.cancel()
        file.delete()
        throw t
    }finally{watcher.cancel()}
}
