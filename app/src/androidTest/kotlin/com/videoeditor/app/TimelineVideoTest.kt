package com.videoeditor.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.videoeditor.app.data.LibraryKind
import com.videoeditor.app.ui.EditorController
import com.videoeditor.core.Track
import com.videoeditor.core.TimelineOps
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class TimelineVideoTest {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()

    @Test fun pinnedVideoAndAudio() {
        val app=Fixtures.target.applicationContext as App
        val id=runBlocking {
            for(kind in listOf(LibraryKind.VIDEO_FX,LibraryKind.TRENDING)) {
                val file=app.library.newFile(kind,"mp4")
                Fixtures.file("portrait_test.mp4").copyTo(file,overwrite=true)
                assertTrue(app.library.addFile(kind,kind.name,file,"video/mp4"))
            }
            app.projects.create(listOf(Fixtures.info("speech_test.mp4")))
        }
        val projectName=runBlocking{app.projects.get(id)!!.name}
        rule.waitUntil(30000){rule.onAllNodesWithText(projectName).fetchSemanticsNodes().isNotEmpty()}
        rule.onNodeWithText(projectName).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        val original=ctl.timeline
        val video=rule.onNodeWithTag("addVideo")
        val audio=rule.onNodeWithTag("addAudio")
        fun checkButtons(){
            val v=video.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val a=audio.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertEquals(v.left,a.left,1f)
            assertTrue(v.bottom<=a.top)
        }
        fun insert(time:Long,kind:LibraryKind){
            val before=ctl.timeline
            rule.runOnIdle{ctl.player.seekTo(time)}
            checkButtons()
            video.performTouchInput{click()}
            rule.onNodeWithTag("libraryTab_VIDEO_FX").assertIsSelected()
            if(kind==LibraryKind.TRENDING)rule.onNodeWithTag("libraryTab_TRENDING").performClick()
            val desc="Insert "+kind.name
            rule.waitUntil(15000){rule.onAllNodesWithContentDescription(desc).fetchSemanticsNodes().isNotEmpty()}
            rule.onNodeWithContentDescription(desc).performClick()
            rule.runOnIdle{
                val c=ctl.timeline.selected!!
                assertEquals(Track.MAIN,c.track)
                assertEquals(kind.name,c.name)
                val expected=TimelineOps.insertMainAt(before,time,c) { "test-right" }
                assertEquals(expected.main.map { Triple(it.sourceUri,it.sourceStartMs,it.sourceEndMs) },
                    ctl.timeline.main.map { Triple(it.sourceUri,it.sourceStartMs,it.sourceEndMs) })
                assertEquals(before.durationMs+c.durationMs,ctl.timeline.durationMs)
                assertEquals(expected.main.first { it.id==c.id }.timelineStartMs,c.timelineStartMs)
                assertTrue(ctl.timeline.track(Track.OVERLAY).isEmpty())
            }
            checkButtons()
        }
        insert(11900L,LibraryKind.VIDEO_FX)
        android.os.SystemClock.sleep(650)
        Shots.take("videoAt119")
        insert(17500L,LibraryKind.TRENDING)
        insert(4200L,LibraryKind.VIDEO_FX)
        val inserted=ctl.timeline
        rule.runOnIdle { ctl.undo();ctl.undo();ctl.undo() }
        rule.runOnIdle { assertEquals(original,ctl.timeline) }
        rule.runOnIdle { ctl.redo();ctl.redo();ctl.redo() }
        rule.runOnIdle { assertEquals(inserted,ctl.timeline) }
        audio.performTouchInput{click()}
        rule.onNodeWithTag("libraryTab_MUSIC").assertExists()
        rule.onNodeWithContentDescription("Close").performClick()
        rule.runOnIdle{ctl.player.seekTo(ctl.timeline.durationMs-100)}
        checkButtons()
        video.performTouchInput{click()}
        rule.onNodeWithContentDescription("Close").performClick()
        rule.runOnIdle{
            assertEquals(inserted,ctl.timeline)
            assertTrue(ctl.timeline.track(Track.OVERLAY).isEmpty())
            Report.note("Main track video insertion at playhead, undo/redo, audio opens and end cancel passed")
        }
    }
}
