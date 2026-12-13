package com.videoeditor.app

import android.graphics.*
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.videoeditor.app.data.*
import com.videoeditor.app.media.*
import com.videoeditor.app.ui.EditorController
import com.videoeditor.core.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class RemoveBgTest {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    private val ctx get()=Fixtures.target
    @Test fun photoAndVideoCutRestoreAndPlay(){
        val app=ctx.applicationContext as App
        val id=runBlocking { app.projects.create(listOf(Fixtures.info("speech_test.mp4"))) }
        rule.waitUntil(30000){rule.onAllNodes(hasText("Edited",substring=true)).fetchSemanticsNodes().isNotEmpty()}
        rule.onAllNodes(hasText("Edited",substring=true))[0].performClick()
        rule.waitUntil(30000){ EditorController.current?.projectId==id && EditorController.current?.loaded==true }
        val ctl=EditorController.current!!
        for(name in listOf("subject_test.jpg","subject_motion.mp4")){
            val uri=Fixtures.uri(name)
            rule.runOnIdle {ctl.player.seekTo(0);ctl.addOverlay(uri)}
            rule.waitUntil(30000){ctl.busy==null && ctl.timeline.selected?.name?.contains(name.substringBefore('.'))==true}
            val before=ctl.timeline.selected!!
            rule.onNodeWithText("Remove BG").performClick()
            rule.waitUntil(120000){ctl.busy==null}
            val clip=ctl.timeline.selected!!
            val token=Visual.parse(clip.style).matte
            assertTrue("Missing mask: ${ctl.message}",token.isNotEmpty())
            assertEquals(before.sourceUri,clip.sourceUri)
            assertEquals(clip.style,clip.toEntity(id).toClip().style)
            rule.onNodeWithText("Restore BG").assertIsDisplayed()
            rule.waitForIdle()
            android.os.SystemClock.sleep(400)
            Shots.take("removed_"+name.substringBefore('.'))
            rule.onNodeWithText("Restore BG").performClick()
            rule.runOnIdle {assertEquals(before.style,ctl.timeline.selected!!.style)}
            rule.onNodeWithText("Remove BG").performClick()
            rule.waitUntil(30000){ctl.busy==null && ctl.timeline.selected!!.style==clip.style}
            assertEquals(token,Visual.parse(ctl.timeline.selected!!.style).matte)
        }
        repeat(2){
            rule.runOnIdle { ctl.player.scrubTo(100);ctl.player.endScrub();ctl.player.play() }
            rule.waitUntil(12000){ctl.player.positionMs.value>1600}
            rule.runOnIdle {ctl.player.pause();assertEquals(0,ctl.player.errors)}
        }
    }

    @Test fun movingMaskAndEncodedTransparency()=runBlocking {
        val video=clipFrom(Fixtures.info("subject_motion.mp4"),Track.OVERLAY).copy(scale=1f)
        val token=SubjectMasks.build(ctx,video){}
        val mask=MatteReader(ctx,token).use { reader ->
            val a=reader.at(0)
            val b=reader.at(640)
            assertFalse("video needs distinct masks",a.sameAs(b))
            a
        }
        val file=File(ctx.cacheDir,"magenta.png")
        val background=Bitmap.createBitmap(320,288,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.MAGENTA)}
        file.outputStream().use {background.compress(Bitmap.CompressFormat.PNG,100,it)}
        val base=clipFrom(MediaProbe.probe(ctx,Uri.fromFile(file))!!,Track.MAIN).copy(sourceEndMs=800)
        val uri=Exporter(ctx).export(Timeline(listOf(base,video.copy(style=Visual(matte=token).encode()))),320f/288f){}
        val r=MediaMetadataRetriever()
        try{
            r.setDataSource(ctx,uri)
            val b=r.getFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST)!!
            var clear=0;var solid=0
            for(y in 4..315 step 4)for(x in 4..315 step 4){
                val a=Color.alpha(mask.getPixel(x,y))
                val p=b.getPixel(x*b.width/320,y*b.height/320)
                val magenta=Color.red(p)>175 && Color.blue(p)>175 && Color.green(p)<80
                if(a<10 && magenta)clear++
                if(a>245 && !magenta)solid++
            }
            Report.note("Remove BG: moving masks, export background=$clear subject=$solid")
            assertTrue("background=$clear subject=$solid",clear>100 && solid>100)
        }finally{r.release();ctx.contentResolver.delete(uri,null,null)}
        Unit
    }
}
