package com.videoeditor.app.media

import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs

// AAC packet edges need not coincide with video edits. Use the absolute
// timeline endpoints for rounding so frame fractions cannot accumulate.
internal class ExportClock(private val startMs:Long,private val endMs:Long):BaseAudioProcessor(){
    private var frameBytes=0
    private var outstanding=0L
    override fun onConfigure(inputAudioFormat:AudioProcessor.AudioFormat):AudioProcessor.AudioFormat {
        require(inputAudioFormat.bytesPerFrame>0)
        return inputAudioFormat
    }
    override fun onFlush(){
        frameBytes=inputAudioFormat.bytesPerFrame
        val rate=inputAudioFormat.sampleRate
        fun at(t:Long)=(t*rate+500)/1000
        outstanding=(at(endMs)-at(startMs))*frameBytes
    }
    override fun queueInput(inputBuffer:ByteBuffer){
        val bytes=minOf(inputBuffer.remaining().toLong(),outstanding).toInt()
        val limit=inputBuffer.limit()
        if(bytes>0){
            inputBuffer.limit(inputBuffer.position()+bytes)
            replaceOutputBuffer(bytes).put(inputBuffer).flip()
            outstanding-=bytes
        }
        inputBuffer.limit(limit)
        inputBuffer.position(limit)
    }
    override fun onQueueEndOfStream(){
        if(outstanding<=0)return
        // Only repair small decoder rounding gaps, never allocate a clip-sized buffer.
        check(outstanding<=inputAudioFormat.sampleRate.toLong()*frameBytes/4){"Audio ended too early at ${startMs} ms"}
        val output=replaceOutputBuffer(outstanding.toInt())
        output.limit(outstanding.toInt()) // A recycled buffer may be much larger than this edit.
        while(output.hasRemaining())output.put(0.toByte())
        output.flip()
        outstanding=0
    }
}

internal fun verifyExportClock(file:File,expectedMs:Long,requireSound:Boolean):Long {
    val reader=MediaExtractor()
    try{
        reader.setDataSource(file.absolutePath)
        fun duration(prefix:String):Long?{
            val format=(0 until reader.trackCount).map{reader.getTrackFormat(it)}
                .firstOrNull{it.getString(MediaFormat.KEY_MIME)?.startsWith(prefix)==true} ?: return null
            return if(format.containsKey(MediaFormat.KEY_DURATION))format.getLong(MediaFormat.KEY_DURATION)/1000 else null
        }
        val video=duration("video/") ?: error("No video track in export")
        val audio=duration("audio/")
        check(abs(video-expectedMs)<=150){"Video timing mismatch. Export stopped."}
        check(!requireSound || audio!=null){"Missing audio in export"}
        if(audio==null)return 0L
        val drift=abs(video-audio)
        check(drift<=100){"Audio and video differ by ${drift} ms. Export stopped."}
        return drift
    }finally{reader.release()}
}
