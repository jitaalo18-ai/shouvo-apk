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
        rule.runOnIdle{
            assertFalse(ctl.acceptReview(clip.id,info,cuts=longArrayOf(0,300,200,500)))
            assertEquals(before,ctl.timeline)
            assertTrue(ctl.acceptReview(clip.id,info,cuts=plan.keep.flatMap{listOf(it.startMs,it.endMs)}.toLongArray()))
            assertEquals(plan.keep,ctl.timeline.main.dropLast(1).map{MsRange(it.sourceStartMs,it.sourceEndMs)})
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
        Shots.take("trim66")
        rule.onNodeWithTag("cutApply").performClick()
        rule.waitUntil(20000){visible(hasTestTag("reviewWave"))}
        val silence=rule.onNodeWithTag("reviewSilence")
        assertTrue(silence.fetchSemanticsNode().boundsInRoot.right<=rule.onNodeWithTag("reviewTrim").fetchSemanticsNode().boundsInRoot.left)
        rule.onNodeWithTag("reviewPlay").performClick()
        rule.waitUntil(20000){visible(hasTestTag("reviewAdvanced"))}
        Shots.take("review66")
        silence.performClick()
        rule.waitUntil(30000){visible(hasTestTag("reviewOK") and isEnabled())}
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
            assertTrue("Trim applied before replace",m[1].sourceStartMs>0)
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
