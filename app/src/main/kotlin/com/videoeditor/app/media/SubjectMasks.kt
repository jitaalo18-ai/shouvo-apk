package com.videoeditor.app.media

import ai.onnxruntime.*
import android.content.Context
import android.graphics.*
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.videoeditor.core.Clip
import com.videoeditor.core.MediaKind
import kotlinx.coroutines.*
import java.io.*
import java.nio.FloatBuffer
import java.security.MessageDigest
import java.util.zip.*

/** U²-NetP (Qin et al.), 320px saliency maps. Work is done once, never on the preview clock. */
object SubjectMasks {
    const val SIDE=320
    const val STEP=80L
    private const val N=SIDE*SIDE
    private val neighbors=intArrayOf(-1,1,-SIDE,SIDE)
    fun file(ctx:Context,id:String)=File(ctx.filesDir,"mattes/$id.zip")
    suspend fun build(ctx:Context,c:Clip,progress:(Float)->Unit):String=withContext(Dispatchers.Default) {
        val photo=c.kind==MediaKind.IMAGE
        val uri=Uri.parse(c.sourceUri)
        val src=uri.path?.let { File(it) }
        val fingerprint="u2p2|${c.sourceUri}|${src?.length()}|${src?.lastModified()}|${c.sourceDurationMs}"
        val id=MessageDigest.getInstance("SHA-256").digest(fingerprint.toByteArray()).joinToString(""){"%02x".format(it)}
        val out=file(ctx,id)
        if(out.isFile && runCatching { ZipFile(out).use { it.size()>0 } }.getOrDefault(false))return@withContext id
        out.parentFile!!.mkdirs()
        val part=File.createTempFile("building", ".tmp",out.parentFile)
        val count=if(photo)1 else ((maxOf(c.sourceDurationMs,c.sourceEndMs)+STEP-1)/STEP).toInt().coerceAtLeast(1)
        val r=if(photo)null else MediaMetadataRetriever()
        try{
            r?.setDataSource(ctx,uri)
            val env=OrtEnvironment.getEnvironment()
            val model=ctx.assets.open("u2netp.onnx").use { it.readBytes() }
            var detected=false
            OrtSession.SessionOptions().use { opts ->
                opts.setIntraOpNumThreads(2)
                opts.setInterOpNumThreads(1)
                env.createSession(model,opts).use { session ->
                    val input=FloatArray(N*3)
                    val pixels=IntArray(N)
                    val temp=Bitmap.createBitmap(SIDE,SIDE,Bitmap.Config.ARGB_8888)
                    val canvas=Canvas(temp)
                    val paint=Paint(Paint.FILTER_BITMAP_FLAG)
                    val rect=Rect(0,0,SIDE,SIDE)
                    val alpha=ByteArray(N)
                    val pred=FloatArray(N)
                    ZipOutputStream(part.outputStream().buffered()).use { zip ->
                        zip.setLevel(2)
                        for(i in 0 until count){
                            ensureActive()
                            if(i%50==0 && part.parentFile!!.usableSpace<32L*1024*1024)error("Free some storage and retry.")
                            val frame=if(r==null) Thumbnails.decodeImage(ctx,uri,1024)
                                else r.getScaledFrameAtTime(i*STEP*1000,MediaMetadataRetriever.OPTION_CLOSEST,512,512)
                            if(frame==null && i==0)error("Could not read this overlay.")
                            if(frame!=null){
                                canvas.drawColor(Color.BLACK)
                                canvas.drawBitmap(frame,null,rect,paint)
                                frame.recycle()
                                temp.getPixels(pixels,0,SIDE,0,0,SIDE,SIDE)
                                var high=1
                                for(p in pixels)high=maxOf(high,maxOf(Color.red(p),Color.green(p),Color.blue(p)))
                                val scale=1f/high
                                for(k in pixels.indices){
                                    val p=pixels[k]
                                    input[k]=(Color.red(p)*scale-.485f)/.229f
                                    input[N+k]=(Color.green(p)*scale-.456f)/.224f
                                    input[2*N+k]=(Color.blue(p)*scale-.406f)/.225f
                                }
                                OnnxTensor.createTensor(env,FloatBuffer.wrap(input),longArrayOf(1,3,320,320)).use { tensor ->
                                    session.run(mapOf(session.inputNames.first() to tensor)).use { result ->
                                        (result[0] as OnnxTensor).floatBuffer.get(pred)
                                    }
                                }
                                var solid=0
                                for(k in pred.indices){
                                    // Smooth only uncertain edges, keeping boundaries across colour changes.
                                    val raw=pred[k]
                                    var value=raw
                                    if(raw in 0.04f..0.96f && k>=SIDE && k<N-SIDE && k%SIDE in 1 until SIDE-1){
                                        val rgb=pixels[k]
                                        var sum=raw*4
                                        var weight=4f
                                        for(d in neighbors){
                                            val q=pixels[k+d]
                                            val delta=kotlin.math.abs(Color.red(rgb)-Color.red(q))+
                                                kotlin.math.abs(Color.green(rgb)-Color.green(q))+
                                                kotlin.math.abs(Color.blue(rgb)-Color.blue(q))
                                            val w=1f/(1f+delta*.04f)
                                            sum+=pred[k+d]*w
                                            weight+=w
                                        }
                                        value=sum/weight
                                    }
                                    val f=((value-.12f)/.76f).coerceIn(0f,1f)
                                    val a=(f*f*(3-2*f)*255+.5f).toInt()
                                    if(a>127)solid++
                                    alpha[k]=a.toByte()
                                }
                                if(solid in N/500 until N-N/500)detected=true
                            }
                            zip.putNextEntry(ZipEntry(i.toString()))
                            zip.write(alpha)
                            zip.closeEntry()
                            progress((i+1f)/count)
                        }
                    }
                }
            }
            ensureActive()
            if(!detected)error("No distinct subject found. Try a clearer overlay.")
            check(part.renameTo(out)){"Could not save the cutout."}
            id
        }finally{
            runCatching {r?.release()}
            part.delete()
        }
    }
}

/** One bounded, random-access reader per active overlay. */
class MatteReader(ctx:Context,id:String):Closeable {
    private val zip=ZipFile(SubjectMasks.file(ctx,id))
    private val bytes=ByteArray(320*320)
    private val colors=IntArray(bytes.size)
    private var last=-1
    private var bitmap:Bitmap?=null
    fun at(ms:Long):Bitmap {
        val n=((ms+SubjectMasks.STEP/2)/SubjectMasks.STEP).toInt().coerceIn(0,zip.size()-1)
        if(n==last)return bitmap!!
        DataInputStream(zip.getInputStream(zip.getEntry(n.toString()))).use { it.readFully(bytes) }
        for(i in bytes.indices)colors[i]=bytes[i].toInt() shl 24
        last=n
        return Bitmap.createBitmap(colors,320,320,Bitmap.Config.ARGB_8888).also { bitmap=it }
    }
    override fun close()=zip.close()
}
