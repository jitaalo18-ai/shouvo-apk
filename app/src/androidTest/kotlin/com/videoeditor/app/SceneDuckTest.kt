package com.videoeditor.app

import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.videoeditor.app.ui.EditorController
import com.videoeditor.app.media.*
import com.videoeditor.app.data.clipFrom
import com.videoeditor.core.*
import kotlinx.coroutines.*
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class SceneDuckTest {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    private val ctx get()=Fixtures.target
    private fun info(name:String)=MediaProbe.probe(ctx,Uri.fromFile(Pushed.file(name)!!))!!

    @Test fun editorAndUndo(){
        val app=ctx.applicationContext as App
        val main=info("scenes.mp4")
        val top=clipFrom(info("tone.mp4"),Track.OVERLAY,1000)
        val id=runBlocking {
            val id=app.projects.create(listOf(main))
            app.projects.save(id,Timeline(app.projects.load(id).main+top))
            id
        }
        rule.waitUntil(30000){rule.onAllNodes(hasText("Edited",substring=true)).fetchSemanticsNodes().isNotEmpty()}
        rule.onAllNodes(hasText("Edited",substring=true))[0].performClick()
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        rule.runOnIdle {ctl.select(top.id)}
        rule.onNodeWithText("Auto Ducking").performClick()
        rule.runOnIdle {
            assertTrue(ctl.timeline.byId(top.id)!!.audio.duckMain)
            assertEquals(0.2f,ctl.player.mainFx.plan.first().duck.gain(1500000),0.001f)
        }
        Shots.take("duck")
        rule.runOnIdle {ctl.select(ctl.timeline.main.first().id)}
        rule.onNodeWithText("Split Scenes").performClick()
        rule.waitUntil(30000){ctl.busy==null}
        rule.runOnIdle {
            val starts=ctl.timeline.main.map{it.sourceStartMs}
            Report.note("Detected scene starts: $starts")
            assertEquals(listOf(0L,1000L,2000L),starts)
            assertEquals(main.durationMs,ctl.timeline.durationMs)
        }
        Shots.take("scenes")
        rule.runOnIdle {
            ctl.undo()
            assertEquals(1,ctl.timeline.main.size)
            assertTrue(ctl.timeline.byId(top.id)!!.audio.duckMain)
        }
    }

    @Test fun exportedFrequencies() = runBlocking {
        val main=clipFrom(info("scenes.mp4"),Track.MAIN)
        val top=clipFrom(info("tone.mp4"),Track.OVERLAY,1000).copy(audio=AudioFx(duckMain=true))
        val out=Exporter(ctx,ExportSize.HD).export(Timeline(listOf(main,top)),16f/9f){}
        try {
            val samples=ArrayList<Float>()
            var rate=0
            var channels=0
            VoiceProcessing.decodeAudio(ctx,out,{r,ch->rate=r;channels=ch;true},
                {pcm,n,_->for(i in 0 until n)samples.add(pcm[i*channels])},{})
            fun tone(ms:Int,f:Int):Double {
                var x=0.0
                var y=0.0
                for(i in rate*ms/1000 until rate*(ms+300)/1000){
                    val a=2*PI*i*f/rate
                    x+=samples[i]*cos(a)
                    y+=samples[i]*sin(a)
                }
                return hypot(x,y)
            }
            val before=tone(300,440)
            val during=tone(1300,440)/before
            val after=tone(2500,440)/before
            val over=tone(1300,1200)/before
            Report.note("Export: main during=$during after=$after overlay=$over")
            assertTrue(during in 0.12..0.30 && after in 0.85..1.15 && over>0.65)
        } finally {ctx.contentResolver.delete(out,null,null)}
        Unit
    }
}
