package com.videoeditor.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.runtime.*
import androidx.media3.common.audio.AudioProcessor
import com.videoeditor.app.data.clipFrom
import com.videoeditor.app.media.*
import com.videoeditor.app.ui.*
import com.videoeditor.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.nio.ByteBuffer
import android.net.Uri
import java.io.File

class Sync69Test{
    @get:Rule val rule=createComposeRule()

    @Test fun groupedReviewZoom(){
        val app=Fixtures.target.applicationContext as App
        val src=Pushed.file("scenes.mp4")!!
        val info=MediaProbe.probe(app,Uri.fromFile(src))!!
        val id=runBlocking{app.projects.create(listOf(info,info))}
        rule.setContent{AppTheme{EditorScreen(app,id,{})}}
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        val before=ctl.timeline
        rule.runOnIdle{
            assertTrue(ctl.acceptReview(before.main.first().id,info,cuts=longArrayOf(0,600,800,1400,1600,2200,2400,3000)))
            assertEquals(2,ctl.timeline.main.size)
            assertEquals(4,ctl.timeline.selected!!.children.size)
            assertEquals(2400L,ctl.timeline.main.last().timelineStartMs)
            assertEquals(before.main.last().id,ctl.timeline.main.last().id)
            ctl.undo()
            assertEquals(before,ctl.timeline)
            ctl.redo()
        }
        rule.waitForIdle()
        Thread.sleep(600)
        Shots.take("compound71")
        fun press(tag:String)=rule.onNodeWithTag(tag).performClick()
        rule.onNodeWithTag("openZoom").assertIsDisplayed().performClick()
        press("zoomStart");press("zoom50");press("zoomEnd");press("zoom100");press("zoomApply")
        rule.waitForIdle()
        val group=ctl.timeline.main.first()
        val flat=ctl.flat.main.take(4)
        assertEquals(listOf(0L,800L,1600L,2400L),flat.map{it.sourceStartMs})
        for(piece in flat)for(time in listOf(piece.timelineStartMs,piece.timelineEndMs-1)){
            assertEquals(.5f+.5f*time/2399f, TimelineOps.mainZoom(ClipTools.rendered(piece,time)),.002f)
        }
        val uri=runBlocking{Exporter(app,ExportSize.HD).export(Timeline(listOf(group)),16f/9){}}
        try{
            val saved=File(app.filesDir,"shots/group71.mp4")
            app.contentResolver.openInputStream(uri)!!.use{input->saved.outputStream().use{input.copyTo(it)}}
            verifyExportClock(saved,2400L,true)
            val reader=android.media.MediaMetadataRetriever()
            try{
                reader.setDataSource(saved.absolutePath)
                val widths=(0..3).map{i->
                    val pic=reader.getFrameAtTime(300000L+600000L*i,android.media.MediaMetadataRetriever.OPTION_CLOSEST)!!
                    val w=(0 until pic.width).count{x->android.graphics.Color.red(pic.getPixel(x,pic.height/2))+android.graphics.Color.blue(pic.getPixel(x,pic.height/2))>100}.toFloat()/pic.width
                    pic.recycle()
                    w
                }
                Report.note("Group71 widths "+widths)
                widths.forEachIndexed{i,w->assertEquals(.5625f+.125f*i,w,.055f)}
            }finally{reader.release()}
        }finally{app.contentResolver.delete(uri,null,null)}
        rule.runOnIdle{
            ctl.setClipZoom(group.id,150,50)
            assertEquals(1.5f,TimelineOps.mainZoom(ClipTools.rendered(ctl.flat.main.first(),0L)),.002f)
            assertEquals(.5f,TimelineOps.mainZoom(ClipTools.rendered(ctl.flat.main[3],2399L)),.002f)
            ctl.uncompoundSelected()
            assertEquals(5,ctl.timeline.main.size)
        }
    }

    @Test fun exportDialogAndFourSpeeds(){
        val app=Fixtures.target.applicationContext as App
        val file=Pushed.file("scenes.mp4") ?: error("Missing scenes")
        val info=MediaProbe.probe(app,Uri.fromFile(file))!!
        val id=runBlocking{app.projects.create(listOf(info))}
        rule.setContent{AppTheme{EditorScreen(app,id,{})}}
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        val before=ctl.timeline
        rule.onNodeWithTag("openExport").performClick()
        for(speed in ExportSpeed.values())rule.onNodeWithTag("rate"+speed.name).performClick()
        rule.onNodeWithTag("rateHALF").performClick()
        rule.onNodeWithTag("rateExport").assertIsEnabled()
        Thread.sleep(400)
        Shots.take("rates69")
        rule.onNodeWithTag("rateCancel").performClick()
        rule.runOnIdle{assertFalse(ctl.exporting);assertEquals(before,ctl.timeline)}
        val c=before.main.first()
        val timeline=Timeline(listOf(c.copy(sourceEndMs=1200,style=Visual(zoomStart=50,zoomEnd=100).encode()),
            c.copy(id="second",sourceStartMs=1200,timelineStartMs=1200,style=Visual(zoomStart=100,zoomEnd=50).encode())))
        for(rate in ExportSpeed.values()){
            val output=runBlocking{Exporter(app,ExportSize.HD,rate).export(timeline,16f/9){}}
            try{
                val saved=File(app.filesDir,"shots/rate_"+rate.name+".mp4")
                app.contentResolver.openInputStream(output)!!.use{input->saved.outputStream().use{input.copyTo(it)}}
                val frames=android.media.MediaMetadataRetriever()
                try{
                    frames.setDataSource(saved.absolutePath)
                    val widths=listOf(100L,1050L,1350L,2800L).map{ ms ->
                        val pic=frames.getFrameAtTime(rate.duration(ms)*1000L,android.media.MediaMetadataRetriever.OPTION_CLOSEST)!!
                        val width=(0 until pic.width).count{ x ->
                            val color=pic.getPixel(x,pic.height/2)
                            android.graphics.Color.red(color)+android.graphics.Color.blue(color)>100
                        }.toFloat()/pic.width
                        pic.recycle()
                        width
                    }
                    Report.note("V0.69 zoom "+rate.label+" "+widths)
                    assertTrue(widths.toString(), widths[0] in .44f.. .68f && widths[1]>.80f && widths[2]>.80f && widths[3] in .44f.. .70f)
                }finally{frames.release()}
                val drift=verifyExportClock(saved,rate.duration(timeline.durationMs),true)
                Report.note("V0.69 export "+rate.label+" duration delta "+drift+" ms")
            }finally{app.contentResolver.delete(output,null,null)}
        }
        assertEquals(before,ctl.timeline)
    }
    @Test fun pitchAndDuration(){
        val app=Fixtures.target.applicationContext as App
        val file=Pushed.file("scenes.mp4") ?: error("Missing tone fixture")
        val info=MediaProbe.probe(app,Uri.fromFile(file))!!
        val id=runBlocking{app.projects.create(listOf(info,info))}
        rule.setContent{AppTheme{EditorScreen(app,id,{})}}
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        val before=ctl.timeline
        val clip=before.main.first()
        rule.runOnIdle{ctl.longPress(clip.id)}
        rule.onNodeWithTag("speed15").assertIsEnabled()
        Thread.sleep(500)
        Shots.take("speed69")
        rule.onNodeWithTag("speed15").performClick()
        rule.waitUntil(60000){ctl.busy==null}
        val changed=ctl.timeline.main.first()
        assertNotEquals(clip.sourceUri,changed.sourceUri)
        assertTrue(kotlin.math.abs(changed.durationMs-2000L)<55)
        assertEquals(changed.durationMs,ctl.timeline.main.last().timelineStartMs)
        val sample=File(app.filesDir,"shots/speed69.mp4")
        File(Uri.parse(changed.sourceUri).path!!).copyTo(sample,true)
        rule.runOnIdle{
            ctl.undo()
            assertEquals(before,ctl.timeline)
            ctl.redo()
            assertEquals(changed,ctl.timeline.main.first())
        }
    }

    @Test fun savedDefaultAndTemporarySelection(){
        val context=Fixtures.target
        val prefs=context.getSharedPreferences("cut_silence",0)
        val clip=clipFrom(Fixtures.info("speech_test.mp4"),Track.MAIN)
        val scan=AutoCutOutcome.Ready(clip,listOf(MsRange(800,2700),MsRange(5000,6900)),0)
        var dialog by mutableIntStateOf(0)
        var choice:AutoCutStrength?=null
        fun press(name:String)=rule.onNodeWithTag("autocut_"+name).performTouchInput{longClick()}
        fun reopen(){rule.runOnIdle{choice=null;dialog++};rule.waitForIdle()}
        fun apply(){rule.onNodeWithTag("autocutApply").performClick();rule.waitForIdle()}
        try{
            rule.setContent{AppTheme{key(dialog){PauseDialog(scan,AutoCutStrength.NORMAL,{}){choice=it}}}}
            press("TIGHT")
            rule.waitForIdle()
            assertEquals("TIGHT",prefs.getString("default",null))
            rule.onNodeWithTag("autocut_GENTLE").performClick()
            apply()
            assertEquals(AutoCutStrength.GENTLE,choice)
            reopen()
            apply()
            assertEquals(AutoCutStrength.TIGHT,choice)
            press("NORMAL")
            reopen()
            apply()
            assertEquals(AutoCutStrength.NORMAL,choice)
            press("GENTLE")
            reopen()
            apply()
            assertEquals(AutoCutStrength.GENTLE,choice)
        }finally{prefs.edit().remove("default").commit()}
    }
    @Test fun terminalNoiseAndEveryMode(){
        val d=SpeechDetector(16000,VadConfig.narration)
        val random=java.util.Random(7)
        d.accept(ShortArray(16000))
        d.accept(ShortArray(32000){(8000*kotlin.math.sin(it*2.0*Math.PI*300/16000)).toInt().toShort()})
        d.accept(ShortArray(16000))
        d.accept(ShortArray(4480){(random.nextInt(5000)-2500).toShort()})
        val result=d.finish()
        assertEquals(listOf(MsRange(1000,3000)),result.speech)
        val clip=clipFrom(Fixtures.info("speech_test.mp4"),Track.MAIN).copy(sourceEndMs=6000)
        val ready=AutoCutOutcome.Ready(clip,result.speech+MsRange(4800,5500),0)
        for(mode in AutoCutStrength.values()){
            val plan=ready.planFor(mode)
            val edited=TimelineOps.applyKeepRanges(Timeline(listOf(clip)),clip.id,plan.keep){"second"}
            assertTrue(edited.changed)
            val main=edited.timeline.main
            assertEquals(plan.keep,main.map{MsRange(it.sourceStartMs,it.sourceEndMs)})
            assertEquals(main.first().timelineEndMs,main.last().timelineStartMs)
            assertTrue(main.none{4000L in it.sourceStartMs until it.sourceEndMs})
            assertEquals(6000L-plan.removedMs,edited.timeline.durationMs)
        }
    }
    @Test fun longQhdRateClock(){
        val app=Fixtures.target.applicationContext
        for(name in listOf("207.3975","207.8025")){
            val src=Pushed.file("clock$name.mp4") ?: error("Missing clock fixture")
            val output=File(app.filesDir,"shots/clock$name.mp4")
            output.parentFile!!.mkdirs()
            runBlocking(kotlinx.coroutines.Dispatchers.Main){Exporter(app,null,ExportSpeed.HALF).adjustRate(src,output,207600L){}}
            val drift=verifyExportClock(output,138400L,true)
            assertEquals(2560 to 1440,readDimensions(app,Uri.fromFile(output)))
            Report.note("V0.70 2K 1.5x audio $name video 207.6 final difference $drift ms")
            assertTrue(drift<60)
        }
    }
    @Test fun packetRounding(){
        var total=0
        for(i in 0L until 100){
            val p=ExportClock(i*137,(i+1)*137)
            p.configure(AudioProcessor.AudioFormat(44100,2,androidx.media3.common.C.ENCODING_PCM_16BIT))
            p.flush()
            p.queueInput(ByteBuffer.allocateDirect(if(i%2==0L)6000*4 else 6200*4))
            total+=p.getOutput().remaining()/4
            p.queueEndOfStream()
            total+=p.getOutput().remaining()/4
            p.reset()
        }
        assertEquals(604170,total)
    }
    @Test fun exportWithCuts(){
        runBlocking{
            val ctx=Fixtures.target
            val src=clipFrom(Fixtures.info("speech_test.mp4"),Track.MAIN)
            val clips=(0..3).map{i->src.copy(id="seg"+i,sourceStartMs=1200L+i*2000,sourceEndMs=1553L+i*2000,timelineStartMs=i*353L)}
            val t=Timeline(clips)
            assertEquals(3840 to 2160,canvasSize(16f/9,ExportSize.UHD))
            assertEquals(2160 to 3840,canvasSize(9f/16,ExportSize.UHD))
            val size=if(videoEncoderFor(3840,2160)!=null)ExportSize.UHD else ExportSize.HD
            val file=File(ctx.cacheDir,"check69.mp4")
            val out=Exporter(ctx,size).export(t,16f/9){}
            try{
                assertEquals(canvasSize(16f/9,size),readDimensions(ctx,out))
                ctx.contentResolver.openInputStream(out)!!.use{input->file.outputStream().use{input.copyTo(it)}}
                val drift=verifyExportClock(file,t.durationMs,true)
                Report.note("V0.69 four cuts "+size.label+" video/audio duration difference "+drift+" ms")
            }finally{file.delete();ctx.contentResolver.delete(out,null,null)}
        }
    }
}
