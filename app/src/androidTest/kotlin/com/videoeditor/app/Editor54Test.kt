package com.videoeditor.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.videoeditor.app.data.*
import com.videoeditor.app.ui.EditorController
import com.videoeditor.core.*
import kotlinx.coroutines.*
import com.videoeditor.app.media.*
import android.net.Uri
import android.media.MediaMetadataRetriever
import android.graphics.Color
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class Editor54Test {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()

    @Test fun recentAndClipTools(){
        val app=Fixtures.target.applicationContext as App
        val item=runBlocking { app.library.importItems(LibraryKind.RECENT_VIDEO,listOf(Fixtures.uri("portrait_test.mp4"))).single() }
        val id=runBlocking { app.projects.create(listOf(Fixtures.info("speech_test.mp4"))) }
        val title=runBlocking { app.projects.get(id)!!.name }
        rule.waitUntil(30000){rule.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty()}
        rule.onNodeWithText(title).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        fun tool(name:String){rule.onNodeWithText(name).performScrollTo().performClick()}
        tool("Recent")
        for(tab in listOf("SOUND","MUSIC","VIDEO")){
            rule.onNodeWithTag("libraryTab_RECENT_$tab").performClick()
        }
        val tag="favourite_${item.id}"
        rule.waitUntil(15000){rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
        rule.onNodeWithTag(tag).performClick()
        rule.onNodeWithTag("libraryTab_FAVOURITES").assertIsDisplayed().performTouchInput {click()}
        rule.waitUntil(15000){rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
        Shots.take("recent54")
        rule.onNodeWithContentDescription("Insert "+item.name).performClick()
        rule.waitUntil(10000){ctl.timeline.selected?.track==Track.OVERLAY}
        tool("Keyframe")
        rule.runOnIdle {
            val c=ctl.timeline.selected!!
            assertEquals(1,Visual.parse(c.style).points.size)
            ctl.player.seekTo(400)
            ctl.transform(c.id,.25f,.6f,.5f,25f)
            ctl.endGesture()
            assertEquals(2,Visual.parse(ctl.timeline.selected!!.style).points.size)
        }
        tool("Mute")
        rule.runOnIdle {assertEquals(0f,ctl.timeline.selected!!.audio.volume)}
        tool("Unmute")
        tool("Extract Audio")
        rule.runOnIdle {
            assertEquals(0f,ctl.timeline.selected!!.audio.volume)
            assertEquals(1,ctl.timeline.track(Track.SFX).size)
        }
        Shots.take("tools54")
    }

    @Test fun restartOnlyStoppedOverlay()=runBlocking {
        val main=clipFrom(Fixtures.info("speech_test.mp4"),Track.MAIN)
        val top=clipFrom(Fixtures.info("portrait_test.mp4"),Track.OVERLAY)
        withContext(Dispatchers.Main) {
            val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
            val p=PlaybackController(Fixtures.target,scope)
            try{
                p.setTimeline(Timeline(listOf(main,top)))
                p.play()
                withTimeout(12000){while(!p.auxiliaryIsPlaying(top.id))delay(40)}
                val field=PlaybackController::class.java.getDeclaredField("aux").apply { isAccessible=true }
                val aux=(field.get(p) as Map<*,*>)[top.id] as androidx.media3.exoplayer.ExoPlayer
                aux.stop()
                assertFalse(aux.isPlaying)
                withTimeout(5000){while(!aux.isPlaying)delay(40)}
                assertEquals(0,p.stallRecoveries)
                p.pause()
                p.scrubTo(3000)
                p.scrubTo(600)
                p.endScrub()
                delay(800)
                assertTrue(kotlin.math.abs(aux.currentPosition-600)<100)
            }finally{ p.release();scope.cancel() }
        }
    }

    @Test fun encodedMotionAndDetachedAudio()=runBlocking {
        val ctx=Fixtures.target
        fun info(name:String)=MediaProbe.probe(ctx,Uri.fromFile(Pushed.file(name)!!))!!
        val main=clipFrom(info("scenes.mp4"),Track.MAIN).copy(sourceEndMs=1000,audio=AudioFx(volume=0f))
        val top=clipFrom(info("tone.mp4"),Track.OVERLAY).copy(posX=.2f,scale=.25f,selected=true)
        val first=ClipTools.record(top,0,true)
        val last=ClipTools.record(first.copy(posX=.8f),800,false)
        val t=ClipTools.extract(Timeline(listOf(main,last)),"detached")
        val out=Exporter(ctx,ExportSize.HD).export(t,16f/9f){}
        val r=MediaMetadataRetriever()
        try {
            r.setDataSource(ctx,out)
            fun center(us:Long):Float {
                val frame=r.getFrameAtTime(us,MediaMetadataRetriever.OPTION_CLOSEST)!!
                val xs=(0 until frame.width step 4).filter {
                    val pixel=frame.getPixel(it,frame.height/2)
                    Color.green(pixel)>Color.red(pixel)+40
                }
                assertTrue(xs.isNotEmpty())
                return xs.average().toFloat()/frame.width
            }
            assertTrue(center(0)<.3f)
            assertTrue(center(400000) in 0.4f..0.6f)
            assertTrue(center(850000)>.7f)
            var peak=0f
            VoiceProcessing.decodeAudio(ctx,out,{_,_->true},{pcm,n,_->
                for(i in 0 until n)peak=maxOf(peak,kotlin.math.abs(pcm[i]))
            },{})
            assertTrue("detached track missing",peak>.01f)
        }finally{r.release();ctx.contentResolver.delete(out,null,null)}
        Unit
    }
}
