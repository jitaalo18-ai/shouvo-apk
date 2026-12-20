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
        rule.waitForIdle();Thread.sleep(350);Shots.take("handles69")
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
        tag("zoomStart").performClick()
        tag("zoom50").performClick()
        tag("zoomEnd").performClick()
        tag("zoom150").performClick()
        rule.onNodeWithText("Scale   50% → 150%").assertIsDisplayed()
        rule.waitForIdle()
        Thread.sleep(400)
        Shots.take("zoom67")
        tag("zoomApply").performClick()
        val zoom=ctl.timeline.main.first()
        fun checkScale(clip:Clip,t:Long,f:Float)=assertEquals(f,ClipTools.rendered(clip,t).scale/c.scale,.001f)
        checkScale(zoom,0,.5f)
        checkScale(zoom,zoom.durationMs/2,1f)
        checkScale(zoom,zoom.durationMs-1,1.5f)
        assertFalse(Visual.parse(ctl.timeline.main.last().style).hasZoom)
        for(t in listOf(0L,zoom.durationMs/2,zoom.durationMs-1)){
            val rendered=ClipTools.rendered(zoom,t)
            assertEquals(c.posX,rendered.posX,0f)
            assertEquals(c.posY,rendered.posY,0f)
        }
        val legacy=zoom.style.substringBeforeLast("|0|50|150")
        checkScale(zoom.copy(style=legacy+"|50"),zoom.durationMs-1,1.5f)
        checkScale(zoom.copy(style=legacy+"|-125"),0,2.25f)
        tag("openZoom").performScrollTo().performClick()
        tag("zoomOut").performClick()
        rule.onNodeWithText("Scale   150% → 50%").assertIsDisplayed()
        tag("zoomIn").performClick()
        rule.onNodeWithText("Scale   50% → 150%").assertIsDisplayed()
        tag("zoomOut").performClick()
        tag("zoomApply").performClick()
        val out=ctl.timeline.main.first()
        checkScale(out,0,1.5f)
        checkScale(out,out.durationMs/2,1f)
        checkScale(out,out.durationMs-1,.5f)
        rule.runOnIdle{
            ctl.undo()
            assertEquals(zoom,ctl.timeline.main.first())
            ctl.redo()
            assertEquals(out,ctl.timeline.main.first())
        }
        Report.note("V0.67 centered 50 to 150 and reverse, legacy, both trim handles, ripple, undo, redo, Reset, zoom presets and start/middle/end scales")
    }
}
