package com.videoeditor.app

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.videoeditor.app.captions.CaptionRenderer
import com.videoeditor.app.data.*
import com.videoeditor.app.media.Exporter
import com.videoeditor.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TextDesignTest {
    @Test fun allPresetsRenderBengaliAndPersistWithoutBreakingOldStyles() {
        val words="বাংলাদেশের স্বাধীনতা — সুন্দর বাংলা লেখা"
        for(preset in TextDesign.presets) {
            val style=TextDesign(preset=preset,texture="GOLD",entrance="ZOOM_IN",exit="ZOOM_OUT").encode()
            val b=CaptionRenderer.render(words,style,.06f,720,1280)
            assertTrue(b.width>20 && b.height>20)
            assertTrue((0 until b.height step 3).any { y -> (0 until b.width step 3).any { x -> Color.alpha(b.getPixel(x,y))>0 } })
            val c=Captions.textClip("typed",0,3000,words,style=style)
            assertEquals(style,c.toEntity(1).toClip().style)
            assertEquals(words,ClipJson.decode(ClipJson.encode(listOf(c))).single().text)
            assertEquals(style,ClipJson.decode(ClipJson.encode(listOf(c))).single().style)
        }
        val folder=File(Fixtures.target.filesDir,"shots").apply{mkdirs()}
        val b=CaptionRenderer.render("বাংলা লেখা\nস্বাগতম বাংলাদেশ",TextDesign(preset="BENGALI").encode(),.07f,720,1280)
        File(folder,"text_bengali.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG,100,it) }
        assertNotNull(CaptionRenderer.render("Legacy","CLASSIC",.05f,720,1280))
        assertNotNull(CaptionRenderer.render("বাংলা",TextDesign().encode(),.07f,2,2))
    }
    @Test fun exportedTextZoomsInAndOut() = runBlocking {
        val black=File(Fixtures.target.cacheDir,"text_black.png")
        val image=Bitmap.createBitmap(360,640,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.BLACK)}
        black.outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)};image.recycle()
        val base=clipFrom(Fixtures.info("portrait_test.mp4"),Track.MAIN).copy(kind=MediaKind.IMAGE,
            sourceUri=android.net.Uri.fromFile(black).toString(),mimeType="image/png",hasAudio=false,
            sourceDurationMs=6000,sourceStartMs=0,sourceEndMs=6000)
        val main=Timeline(listOf(base))
        val style=TextDesign(color=0xFFFF00FF.toInt(),entrance="ZOOM_IN",exit="ZOOM_OUT",durationMs=1000).encode()
        val c=Captions.textClip("zoom",1000,4000,"বাংলা ZOOM",style=style,posY=.5f,size=.08f)
        val uri=Exporter(Fixtures.target).export(Timeline(main.clips+c),9f/16f){}
        val r=MediaMetadataRetriever()
        try {
            r.setDataSource(Fixtures.target,uri)
            fun width(ms:Long):Int {
                val b=r.getFrameAtTime(ms*1000,MediaMetadataRetriever.OPTION_CLOSEST)!!
                var lo=b.width;var hi=-1
                for(y in (b.height*.35f).toInt() until (b.height*.65f).toInt()) for(x in 0 until b.width) {
                    val p=b.getPixel(x,y)
                    if(Color.red(p)>30 && Color.blue(p)>30 && Color.green(p)<25) {lo=minOf(lo,x);hi=maxOf(hi,x)}
                }
                b.recycle();return if(hi<lo) 0 else hi-lo+1
            }
            val before=width(900);val enter=width(1200);val mid=width(3000);val exit=width(4800)
            assertEquals("no text before clip",0,before)
            assertTrue("entry text exists",enter>10)
            assertTrue("exit text exists",exit>10)
            assertTrue("middle text exists $mid",mid>40)
            assertTrue("entry smaller: $enter < $mid",enter<mid*.9)
            assertTrue("exit smaller: $exit < $mid",exit<mid*.9)
            Report.note("Text design: exported Bengali zoom widths before=$before entry=$enter middle=$mid exit=$exit")
        } finally {r.release();Fixtures.target.contentResolver.delete(uri,null,null)}
    }
}
