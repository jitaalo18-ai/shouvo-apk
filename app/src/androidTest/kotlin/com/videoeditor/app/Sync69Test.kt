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
