package com.videoeditor.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.videoeditor.app.ui.*
import com.videoeditor.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class Trim65Test {
    @get:Rule val rule=createComposeRule()
    @Test fun handlesZoomAndUndo(){
        val app=Fixtures.target.applicationContext as App
        val info=Fixtures.info("portrait_test.mp4")
        val id=runBlocking{app.projects.create(listOf(info,info))}
        rule.setContent{AppTheme{EditorScreen(app,id,{})}}
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        val c=ctl.timeline.main.first()
        rule.runOnIdle{if(ctl.timeline.selected?.id!=c.id)ctl.select(c.id)}
        fun tag(s:String)=rule.onNodeWithTag(s)
        fun drag(name:String,sign:Float){
            rule.waitForIdle()
            tag(name).assertIsDisplayed().performTouchInput{swipe(center,center+Offset(sign*width*.8f,0f),320)}
            rule.waitForIdle()
        }
        drag("trimStart",1f)
        val a=ctl.timeline.main.first().sourceStartMs
        assertTrue("Left handle: $a",a>0)
        assertEquals(c.sourceEndMs,ctl.timeline.main.first().sourceEndMs)
        assertEquals(c.durationMs-a,ctl.timeline.main.last().timelineStartMs)
        drag("trimEnd",-1f)
        val b=ctl.timeline.main.first().sourceEndMs
        assertTrue("Right handle: $b",b<c.sourceEndMs)
        assertEquals(a,ctl.timeline.main.first().sourceStartMs)
        rule.runOnIdle{
            ctl.undo()
            assertEquals(c.sourceEndMs,ctl.timeline.main.first().sourceEndMs)
            assertEquals(a,ctl.timeline.main.first().sourceStartMs)
            ctl.redo()
        }
        tag("openTrim").performClick()
        tag("cutRange").assertIsDisplayed()
        Thread.sleep(500)
        Shots.take("trim65")
        rule.onNodeWithText("Reset").performClick()
        tag("cutApply").performClick()
        assertEquals(c.durationMs,ctl.timeline.main.first().durationMs)
        tag("openZoom").performScrollTo().performClick()
        for(p in listOf(50,75,100,125,150))tag("zoom$p").performClick()
        tag("zoom50").performClick()
        rule.waitForIdle()
        Thread.sleep(400)
        Shots.take("zoom65")
        tag("zoomApply").performClick()
        val zoom=ctl.timeline.main.first()
        fun checkScale(clip:Clip,t:Long,f:Float)=assertEquals(f,ClipTools.rendered(clip,t).scale/c.scale,.001f)
        checkScale(zoom,0,1f)
        checkScale(zoom,zoom.durationMs/2,1.25f)
        checkScale(zoom,zoom.durationMs-1,1.5f)
        assertEquals(0,Visual.parse(ctl.timeline.main.last().style).zoomPercent)
        tag("openZoom").performScrollTo().performClick()
        tag("zoomOut").performClick()
        tag("zoom125").performClick()
        tag("zoomApply").performClick()
        val out=ctl.timeline.main.first()
        checkScale(out,0,2.25f)
        checkScale(out,out.durationMs-1,1f)
        rule.runOnIdle{
            ctl.undo()
            assertEquals(zoom,ctl.timeline.main.first())
            ctl.redo()
            assertEquals(out,ctl.timeline.main.first())
        }
        Report.note("V0.65 both trim handles, ripple, undo, redo, Reset, zoom presets and start/middle/end scales")
    }
}
