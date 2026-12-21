package com.videoeditor.app

import android.view.KeyEvent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.videoeditor.app.ui.*
import com.videoeditor.app.data.*
import com.videoeditor.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class Review63Test {
    @get:Rule val rule=createComposeRule()
    @Test fun shortTakeWithClickAndSoftEnding(){
        val detector=SpeechDetector(16000,VadConfig.narration)
        fun tone(ms:Int,amplitude:Int){
            detector.accept(ShortArray(ms*16){(amplitude*kotlin.math.sin(it*2.0*Math.PI*600/16000)).toInt().toShort()})
        }
        tone(900,100);tone(700,8000);tone(440,100);tone(20,5000)
        tone(540,100);tone(100,195);tone(800,100)
        val result=detector.finish()
        assertEquals(VadStatus.OK,result.status)
        assertEquals(2,result.speech.size)
        val plans=AutoCutStrength.values().map{ AutoCutPlanner.plan(result.speech,0,0,3500,it.config) }
        for(plan in plans){
            assertEquals(2,plan.keep.size)
            assertTrue(plan.keep.first().startMs<=900 && plan.keep.first().endMs>=1600)
            assertTrue(plan.keep.last().startMs<=2600 && plan.keep.last().endMs>=2700)
            assertTrue(plan.keep.none{2050 in it.startMs until it.endMs})
        }
        assertTrue(plans[0].removedMs<plans[1].removedMs && plans[1].removedMs<plans[2].removedMs)
        val silence=SpeechDetector(16000,VadConfig.narration)
        silence.accept(ShortArray(56000))
        assertEquals(VadStatus.NO_SPEECH,silence.finish().status)
        Report.note("V0.68 3.5 s click and quiet ending, removed ms "+plans.map{it.removedMs})
    }
    @Test fun varyingRoomNoise(){
        val detector=SpeechDetector(16000,VadConfig.narration)
        // One low noise patch must not make the surrounding room tone into speech.
        for(frame in 0 until 180){
            val level=when(frame){
                in 0..29,in 55..99,in 125..179 -> 6000
                in 36..41 -> 30
                else -> 120
            }
            detector.accept(ShortArray(320){(level*kotlin.math.sin(it*2.0*Math.PI*500/16000)).toInt().toShort()})
        }
        val result=detector.finish()
        assertEquals(listOf(MsRange(0,600),MsRange(1100,2000),MsRange(2500,3600)),result.speech)
    }
    @Test fun shortInternalPause(){
        val clip=com.videoeditor.app.data.clipFrom(Fixtures.info("speech_test.mp4"),Track.MAIN).copy(sourceStartMs=810,sourceEndMs=1930)
        val result=com.videoeditor.app.media.AutoCutOutcome.Ready(clip,
            listOf(MsRange(0,400),MsRange(640,1120)),810)
        assertEquals(190L,result.planFor(AutoCutStrength.NORMAL).removedMs)
        assertEquals(listOf(MsRange(810,1220),MsRange(1440,1930)),result.deepPlan().keep)
        assertEquals(220L,result.deepPlan().removedMs)
    }
    @Test fun pauseDialogPreviewAndCancel(){
        val clip=com.videoeditor.app.data.clipFrom(Fixtures.info("speech_test.mp4"),Track.MAIN)
        val result=runBlocking{com.videoeditor.app.media.AutoCutEngine.analyze(Fixtures.target,clip){}} as com.videoeditor.app.media.AutoCutOutcome.Ready
        var chosen:AutoCutStrength?=null
        var cancelled=false
        rule.setContent{AppTheme{PauseDialog(result,AutoCutStrength.NORMAL,{cancelled=true}){chosen=it}}}
        fun click(s:String)=rule.onNodeWithTag("autocut"+s).performClick()
        fun summary()=rule.onNodeWithTag("autocutSummary").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text
        val normal=summary()
        Thread.sleep(400)
        Shots.take("pause68")
        click("_GENTLE")
        assertNotEquals(normal,summary())
        click("_TIGHT")
        assertNotEquals(normal,summary())
        click("Cancel")
        rule.runOnIdle{assertTrue(cancelled);assertNull(chosen)}
        click("_NORMAL")
        assertEquals(normal,summary())
        click("_TIGHT")
        click("Apply")
        rule.runOnIdle{assertEquals(AutoCutStrength.TIGHT,chosen)}
    }
    @Test fun speechAndPauses(){
        val app=Fixtures.target.applicationContext as App
        val info=Fixtures.info("speech_test.mp4")
        val id=runBlocking{app.projects.create(listOf(info,info))}
        rule.setContent{AppTheme{EditorScreen(app,id,{})}}
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        val before=ctl.timeline
        val clip=before.main.first()
        val detected=runBlocking{com.videoeditor.app.media.AutoCutEngine.analyze(app,clip){}}
        assertTrue("Speech fixture: $detected",detected is com.videoeditor.app.media.AutoCutOutcome.Ready)
        val plan=(detected as com.videoeditor.app.media.AutoCutOutcome.Ready).planFor(AutoCutStrength.NORMAL)
        assertTrue(plan.removedMs>=100 && plan.keep.isNotEmpty())
        val trimmed=clip.copy(sourceStartMs=2257L,sourceEndMs=9503L)
        val partial=runBlocking{com.videoeditor.app.media.AutoCutEngine.analyze(app,trimmed){}}
        assertTrue("trimmed $partial",partial is com.videoeditor.app.media.AutoCutOutcome.Ready)
        val pieces=(partial as com.videoeditor.app.media.AutoCutOutcome.Ready).deepPlan().keep
        // Fixture has two gaps at 4.0–6.5 s and 9.0–9.3 s (verified from PCM).
        assertEquals(3,pieces.size)
        assertTrue(pieces.none{5000L in it.startMs until it.endMs || 9150L in it.startMs until it.endMs})
        assertTrue(pieces.any{9400L in it.startMs until it.endMs})
        assertEquals(2257L,pieces.first().startMs)
        assertEquals(9503L,pieces.last().endMs)
        rule.runOnIdle{
            assertFalse(ctl.acceptReview(clip.id,info,cuts=longArrayOf(0,300,200,500)))
            assertEquals(before,ctl.timeline)
            assertTrue(ctl.acceptReview(clip.id,info,cuts=plan.keep.flatMap{listOf(it.startMs,it.endMs)}.toLongArray()))
            assertEquals(2,ctl.timeline.main.size)
            assertEquals(plan.keep.size>1,ctl.timeline.main.first().isCompound)
            assertEquals(plan.keep,ctl.flat.main.dropLast(1).map{MsRange(it.sourceStartMs,it.sourceEndMs)})
            assertEquals(plan.keep.sumOf{it.lengthMs},ctl.timeline.main.last().timelineStartMs)
            ctl.undo()
            assertEquals(before,ctl.timeline)
        }
        Report.note("V0.66 speech keep ranges="+plan.keep.size+" removed ms="+plan.removedMs)
    }
    @Test fun stickAndKeys(){
        val r=ReviewRemote()
        assertEquals(Remote.TOGGLE,r.action(KeyEvent.KEYCODE_VOLUME_UP))
        assertEquals(Remote.STOP,r.action(KeyEvent.KEYCODE_BUTTON_B))
        assertEquals(Remote.TOGGLE,r.action(r.axis(.91f,0f)!!))
        assertNull(r.axis(1f,.1f))
        assertNull(r.axis(0f,0f))
        assertEquals(Remote.STOP,r.action(r.axis(0f,1f)!!))
        r.toggle=KeyEvent.KEYCODE_PAGE_UP
        assertEquals(Remote.TOGGLE,r.action(KeyEvent.KEYCODE_PAGE_UP))
        assertNull(r.action(KeyEvent.KEYCODE_VOLUME_UP))
    }
    private fun visible(matcher:SemanticsMatcher):Boolean = try {
        rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    } catch(e:IllegalStateException){
        if(e.message?.contains("No compose hierarchies")!=true)throw e
        false
    }
    private fun status(s:String){
        rule.waitUntil(40000){
            visible(hasTestTag("reviewStatus") and hasText(s,substring=true))
        }
    }
    @Test fun frontCameraRemoteAndReplace(){
        val app=Fixtures.target.applicationContext as App
        val info=Fixtures.info("portrait_test.mp4")
        val id=runBlocking{app.projects.create(listOf(info,info,info))}
        rule.setContent{AppTheme{EditorScreen(app,id,{})}}
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        val first=ctl.timeline.main.first()
        val middle=ctl.timeline.main[1]
        rule.runOnIdle{ctl.longPress(middle.id);ctl.togglePick(first.id)}
        rule.onNodeWithTag("myReview").assertIsNotEnabled()
        rule.runOnIdle{ctl.togglePick(first.id)}
        val before=ctl.timeline
        rule.onNodeWithTag("myReview").assertIsEnabled();Thread.sleep(800)
        Shots.take("review63_bar")
        rule.onNodeWithTag("myReview").performClick()
        status("READY")
        rule.onNodeWithText("Cancel").performClick()
        rule.waitUntil(10000){visible(hasTestTag("myReview"))}
        assertEquals(before,ctl.timeline)
        rule.onNodeWithTag("myReview").performClick()
        status("READY")
        val inst=InstrumentationRegistry.getInstrumentation()
        rule.onNodeWithTag("reviewRemote").performClick()
        rule.onNodeWithTag("bindToggle").performClick()
        inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_X)
        rule.onNodeWithTag("bindings").assertTextContains("BUTTON_X",substring=true)
        Thread.sleep(400)
        Shots.take("review63_remote")
        rule.onNodeWithTag("reviewRemote").performClick()
        inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_X)
        status("LIVE")
        Thread.sleep(1800)
        inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_X)
        status("PAUSED")
        Thread.sleep(600)
        Shots.take("review63_pause")
        inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_X)
        status("LIVE")
        Thread.sleep(1500)
        inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_B)
        status("REVIEW")
        assertEquals(before,ctl.timeline)
        rule.onNodeWithTag("reviewTrim").performClick()
        rule.onNodeWithTag("cutRange").performTouchInput{
            swipe(androidx.compose.ui.geometry.Offset(width*.04f,center.y),androidx.compose.ui.geometry.Offset(width*.31f,center.y),350)
        }
        rule.waitUntil(20000){visible(hasTestTag("trimWave"))}
        // A second left-to-right drag, directly on the audio strip.
        rule.onNodeWithTag("trimWave").performTouchInput{
            swipe(androidx.compose.ui.geometry.Offset(width*.30f,center.y),androidx.compose.ui.geometry.Offset(width*.43f,center.y),320)
        }
        Shots.take("trim68")
        rule.onNodeWithTag("cutApply").performClick()
        rule.waitUntil(20000){visible(hasTestTag("reviewWave"))}
        val silence=rule.onNodeWithTag("reviewSilence")
        assertTrue(silence.fetchSemanticsNode().boundsInRoot.right<=rule.onNodeWithTag("reviewTrim").fetchSemanticsNode().boundsInRoot.left)
        rule.onNodeWithTag("reviewPlay").performClick()
        rule.waitUntil(20000){visible(hasTestTag("reviewAdvanced"))}
        Shots.take("review68")
        silence.performClick()
        rule.waitUntil(30000){visible(hasTestTag("reviewOK") and isEnabled())}
        if(visible(hasTestTag("autocutSheet"))){
            rule.onNodeWithTag("autocut_TIGHT").performClick()
            rule.onNodeWithTag("autocutApply").performClick()
        }
        if(visible(hasText("Undo Cut")))silence.performClick()
        assertEquals(before,ctl.timeline)
        rule.onNodeWithTag("reviewOK").performClick()
        rule.waitUntil(30000){ctl.timeline.byId(middle.id)==null}
        rule.runOnIdle{
            val m=ctl.timeline.main
            assertEquals(3,m.size)
            assertEquals(first.id,m.first().id)
            assertEquals(before.main.last().id,m.last().id)
            assertEquals("My Review",m[1].name)
            assertTrue(m[1].hasAudio)
            assertTrue("Trim applied before replace",m[1].sourceStartMs>m[1].sourceDurationMs*.35)
            assertEquals(first.timelineEndMs,m[1].timelineStartMs)
            assertEquals(m[1].timelineEndMs,m.last().timelineStartMs)
            assertEquals(0,ctl.timeline.track(Track.OVERLAY).size)
            ctl.undo()
            assertEquals(before,ctl.timeline)
            ctl.redo()
            assertEquals(m,ctl.timeline.main)
        }
        Report.note("V0.63 front camera + mic, cancel, binding X, pause/resume, B stop, OK replacement, timing, undo and redo")
    }
}
