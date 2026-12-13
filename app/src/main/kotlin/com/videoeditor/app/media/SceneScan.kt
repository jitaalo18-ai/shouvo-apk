package com.videoeditor.app.media

import android.content.Context
import android.media.*
import android.net.Uri
import android.os.SystemClock
import com.videoeditor.core.Clip
import com.videoeditor.core.SceneDetector
import kotlinx.coroutines.*

object SceneScan {
    // Sample Y, U and V in place. No full-size bitmap or video frames are kept.
    private fun sample(image: Image): IntArray {
        val rect=image.cropRect
        val result=IntArray(32*18*4)
        for ((channel,plane) in image.planes.withIndex()) {
            val buffer=plane.buffer
            val shift=if(channel==0)0 else 1
            for(y in 0 until 18) {
                val row=((rect.top+(2*y+1)*rect.height()/36) shr shift)*plane.rowStride
                for(x in 0 until 32) {
                    val col=((rect.left+(2*x+1)*rect.width()/64) shr shift)*plane.pixelStride
                    val value=buffer.get(buffer.position()+row+col).toInt() and 255
                    val offset=(32*y+x)*4
                    result[offset+channel]=value
                    if(channel==0) result[offset+3]=value
                }
            }
        }
        return result
    }

    suspend fun scan(ctx:Context,c:Clip,progress:suspend(Float)->Unit):List<Long> = withContext(Dispatchers.IO) {
        val extractor=MediaExtractor()
        val detector=SceneDetector()
        var codec:MediaCodec?=null
        try {
            extractor.setDataSource(ctx,Uri.parse(c.sourceUri),null)
            val track=(0 until extractor.trackCount).first { extractor.getTrackFormat(it)
                .getString(MediaFormat.KEY_MIME)?.startsWith("video/")==true }
            extractor.selectTrack(track)
            extractor.seekTo(c.sourceStartMs*1000,MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val format=extractor.getTrackFormat(track)
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            val decoder=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec=decoder
            decoder.configure(format,null,null,0)
            decoder.start()
            var eos=false
            var last=-1
            var seen=false
            var active=SystemClock.elapsedRealtime()
            val info=MediaCodec.BufferInfo()
            while(true) {
                ensureActive()
                check(SystemClock.elapsedRealtime()-active < 20000)
                if(!eos) {
                    val input=decoder.dequeueInputBuffer(5000)
                    if(input>=0) {
                        val size=extractor.readSampleData(decoder.getInputBuffer(input)!!,0)
                        if(size<0) {
                            decoder.queueInputBuffer(input,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            eos=true
                        } else {
                            decoder.queueInputBuffer(input,0,size,extractor.sampleTime,0)
                            extractor.advance()
                        }
                    }
                }
                val output=decoder.dequeueOutputBuffer(info,5000)
                if(output<0) continue
                active=SystemClock.elapsedRealtime()
                val ms=(info.presentationTimeUs+500)/1000
                try {
                    if(info.size>0 && ms in c.sourceStartMs until c.sourceEndMs) {
                        requireNotNull(decoder.getOutputImage(output)).use { detector.frame(ms,sample(it)) }
                        seen=true
                    }
                } finally { decoder.releaseOutputBuffer(output,false) }
                if(ms>=c.sourceEndMs || info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                val percent=((ms-c.sourceStartMs)*100/c.durationMs).toInt()
                if(percent>last) { last=percent; progress(percent/100f) }
            }
            check(seen)
            detector.cuts.toList()
        } finally {
            runCatching { codec?.release() }
            extractor.release()
        }
    }
}
