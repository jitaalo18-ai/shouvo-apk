package com.videoeditor.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.videoeditor.app.ui.EditorController
import com.videoeditor.app.data.clipFrom
import com.videoeditor.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class Layout50Test {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    private fun open(name:String): Pair<EditorController,Clip> {
        val app=Fixtures.target.applicationContext as App
        val overlay=clipFrom(Fixtures.info(name),Track.OVERLAY).copy(scale=2.6f)
        val id=runBlocking {
            val id=app.projects.create(listOf(Fixtures.info("speech_test.mp4")))
            app.projects.save(id,Timeline(app.projects.load(id).main+overlay))
            id
        }
        rule.waitUntil(30000){rule.onAllNodes(hasText("Edited",substring=true)).fetchSemanticsNodes().isNotEmpty()}
        rule.onNodeWithText(BuildConfig.VERSION_NAME).assertIsDisplayed()
        Shots.take("home50")
        rule.onAllNodes(hasText("Edited",substring=true))[0].performClick()
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        rule.onNodeWithText("Nock Nock ${BuildConfig.VERSION_NAME}").assertIsDisplayed()
        return EditorController.current!! to overlay
    }

    @Test fun zoomedImageAndToolbar(){
        val (ctl,clip)=open("image_test.png")
        Shots.take("editor50")
        rule.onNodeWithText("Audio").performClick()
        rule.onNodeWithText("Sound FX").assertIsDisplayed()
        rule.onNodeWithContentDescription("Back to tools").performClick()
        rule.onNodeWithText("Overlay").performClick()
        rule.onNodeWithText("Overlay Folder").assertIsDisplayed()
        rule.onNodeWithContentDescription("Back to tools").performClick()
        rule.onNodeWithTag("videoFrame").performTouchInput { click(Offset(width*0.88f,centerY)) }
        rule.runOnIdle {
            assertEquals(clip.id,ctl.timeline.selected?.id)
            ctl.transform(clip.id,0.45f,0.47f,2.8f,24f)
            ctl.endGesture()
            ctl.select(null)
        }
        rule.onNodeWithTag("videoFrame").performTouchInput { click(Offset(width*0.82f,height*0.7f)) }
        rule.runOnIdle {assertEquals(clip.id,ctl.timeline.selected?.id)}
        Report.note("Home, Audio, Overlay and zoomed image right-edge selection including rotation passed")
    }

    @Test fun zoomedVideoAndTimeline(){
        val (ctl,clip)=open("portrait_test.mp4")
        rule.onNodeWithTag("videoFrame").performTouchInput { click(Offset(width*0.9f,centerY)) }
        rule.runOnIdle {assertEquals(clip.id,ctl.timeline.selected?.id)}
        rule.onNodeWithText("Auto Ducking").assertIsDisplayed()
        Shots.take("overlay50")
        rule.runOnIdle {ctl.select(null)}
        val node=rule.onNodeWithTag("chip_OVERLAY_0")
        val before=node.fetchSemanticsNode().boundsInRoot.width
        rule.onNodeWithTag("timeline").performTouchInput {
            pinch(Offset(centerX-40,centerY),Offset(centerX-120,centerY),
                Offset(centerX+40,centerY),Offset(centerX+120,centerY),durationMillis=500)
        }
        rule.waitForIdle()
        val after=node.fetchSemanticsNode().boundsInRoot.width
        assertTrue(after>before*1.3f)
        node.performTouchInput { click() }
        rule.runOnIdle {assertEquals(clip.id,ctl.timeline.selected?.id)}
        Report.note("Video edge tap + timeline pinch/reselect: $before to $after px")
    }
}
