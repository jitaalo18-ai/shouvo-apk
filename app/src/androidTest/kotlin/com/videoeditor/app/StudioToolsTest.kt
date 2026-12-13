package com.videoeditor.app

import android.graphics.*
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.videoeditor.app.data.*
import com.videoeditor.app.media.*
import com.videoeditor.app.ui.Take
import com.videoeditor.core.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class StudioToolsTest {
    private val ctx get()=Fixtures.target
    private fun source(f:String,colors:List<Int>,track:Track=Track.MAIN):Clip {
        val file=File(ctx.cacheDir,"studio_$f.png")
        val bmp=Bitmap.createBitmap(640,360,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(bmp)
        colors.forEachIndexed { i,c->
            canvas.drawRect(i*640f/colors.size,0f,(i+1)*640f/colors.size,360f,Paint().apply{color=c})
        }
        file.outputStream().use{bmp.compress(Bitmap.CompressFormat.PNG,100,it)}
        return clipFrom(MediaProbe.probe(ctx,Uri.fromFile(file))!!,track).copy(sourceEndMs=1200)
    }
    @Test fun keyEdgesAndMirror(){
        val bmp=Bitmap.createBitmap(4,1,Bitmap.Config.ARGB_8888)
        bmp.setPixels(intArrayOf(Color.GREEN,Color.rgb(100,255,100),Color.WHITE,Color.RED),0,4,0,0,4,1)
        val v=Visual(key=Color.GREEN,mirror=true)
        val out=OverlayRenderer(v).render(bmp,4,1)
        assertEquals(Color.RED,out.getPixel(0,0))
        assertEquals(Color.WHITE,out.getPixel(1,0))
        assertTrue(Color.alpha(out.getPixel(2,0)) in 1..254)
        assertEquals(0,Color.alpha(out.getPixel(3,0)))
        assertEquals(Color.GREEN,bmp.getPixel(0,0))
    }
    @Test fun joinsRespectShortClipsAndSave(){
        val a=source("a",listOf(Color.RED))
        val b=a.copy(id="b",timelineStartMs=1200,sourceEndMs=120)
        for(name in Visual.names.drop(1)){
            val v=Visual(transition=name,mirror=true,width=.65f,ms=2000)
            val edited=a.copy(style=v.encode())
            assertEquals(v,Visual.parse(edited.toEntity(1).toClip().style))
            val m=CutMotion(listOf(edited,b))
            val split=TimelineOps.split(Timeline(listOf(edited,b)),edited.id,600){"second"}.timeline.main
            assertEquals("None",Visual.parse(split.first().style).transition)
            assertEquals(v,Visual.parse(split[1].style))
            assertEquals(CutPose(),m.at(1139))
            assertNotEquals(name,CutPose(),m.at(1175))
            assertEquals(CutPose(),m.at(1261))
        }
    }
    @Test fun cropMirrorFlashAndKeySurviveExport()=runBlocking {
        val a=source("a",listOf(Color.RED,Color.BLUE,Color.GREEN,Color.GREEN))
            .copy(style=Visual(width=.5f,x=0f,mirror=true,transition="Flash").encode())
        val b=source("b",listOf(Color.BLUE)).copy(timelineStartMs=1200)
        val over=source("key",listOf(Color.GREEN,Color.RED),Track.OVERLAY)
            .copy(timelineStartMs=1350,scale=1f,style=Visual(key=Color.GREEN).encode())
        val uri=Exporter(ctx).export(Timeline(listOf(a,b,over)),16f/9f){}
        val r=MediaMetadataRetriever()
        try{
            r.setDataSource(ctx,uri)
            fun frame(ms:Long)=r.getFrameAtTime(ms*1000,MediaMetadataRetriever.OPTION_CLOSEST)!!
            fun checkHalves(bmp:Bitmap){
                val left=bmp.getPixel(bmp.width*3/8,bmp.height/2)
                val right=bmp.getPixel(bmp.width*5/8,bmp.height/2)
                assertTrue("left=${Integer.toHexString(left)}",Color.blue(left)>160 && Color.red(left)<100)
                assertTrue("right=${Integer.toHexString(right)}",Color.red(right)>160 && Color.blue(right)<100)
                bmp.recycle()
            }
            checkHalves(frame(400))
            val flash=frame(1200).getPixel(300,300)
            assertTrue("flash=${Integer.toHexString(flash)}",Color.green(flash)>165)
            checkHalves(frame(1900))
        }finally{r.release();ctx.contentResolver.delete(uri,null,null)}
        Unit
    }
    @Test fun microphonePauseResumeAndImport()=runBlocking {
        val t=Take(File(ctx.cacheDir,"test_voice.m4a"))
        try{
            t.begin();delay(650);t.pause(true);delay(200);t.pause(false);delay(700)
            assertTrue(t.finish())
            val info=MediaProbe.probe(ctx,Uri.fromFile(t.file))!!
            assertTrue(info.hasAudio && info.durationMs>500)
            val clip=clipFrom(info,Track.SFX,400)
            assertEquals(400L,clip.timelineStartMs)
            assertTrue(clip.isAudible)
        }finally{t.discard()}
        Unit
    }
}
