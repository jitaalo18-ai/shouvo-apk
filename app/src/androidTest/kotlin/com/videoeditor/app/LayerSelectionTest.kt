package com.videoeditor.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.videoeditor.app.data.clipFrom
import com.videoeditor.app.ui.EditorController
import com.videoeditor.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class LayerSelectionTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun tenRows() {
        val app = Fixtures.target.applicationContext as App
        val id = runBlocking {
            val speech = Fixtures.info("speech_test.mp4")
            val movie = Fixtures.info("portrait_test.mp4")
            val image = Fixtures.info("image_test.png")
            val project = app.projects.create(listOf(speech))
            var timeline = app.projects.load(project)
            fun add(c: Clip) { timeline = TimelineOps.addClip(timeline, c) }
            for (track in listOf(Track.MUSIC, Track.SFX, Track.SFX))
                add(clipFrom(speech, track, 1000L).copy(kind = MediaKind.AUDIO, sourceEndMs = 3000L))
            repeat(2) { add(Captions.textClip("text$it", 1000L, 3000L, "Title $it")) }
            repeat(4) {
                val info = if (it < 2) movie else image
                add(clipFrom(info, Track.OVERLAY, 1000L).copy(id = "overlay$it", sourceEndMs = 3000L))
            }
            app.projects.save(project, TimelineOps.select(timeline, null))
            project
        }
        rule.waitUntil(30000) { rule.onAllNodes(hasText("Edited", substring=true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(hasText("Edited", substring=true))[0].performClick()
        rule.waitUntil(30000) { EditorController.current?.projectId == id && EditorController.current?.loaded == true }
        val ctl = EditorController.current!!
        val timeline = ctl.timeline
        val rows = rule.onNodeWithTag("trackRows")
        val clips = listOf(Track.MUSIC, Track.SFX, Track.TEXT, Track.OVERLAY, Track.MAIN).flatMap { track ->
            val list = timeline.track(track)
            val lanes = TimelineOps.lanes(list)
            list.withIndex().sortedBy { lanes[it.value.id] }.map { (index,c) ->
                (if (track == Track.MAIN) "mainClip_0" else "chip_${track.name}_$index") to c.id
            }
        }
        assertEquals(10, clips.size)
        fun tap(i: Int) {
            rows.performScrollToIndex(i)
            val (tag, target) = clips[i]
            rule.onNodeWithTag(tag).assertIsDisplayed().performTouchInput { click() }
            rule.runOnIdle { assertEquals("row $i $tag", target, ctl.timeline.selected?.id) }
        }
        for (i in 9 downTo 0) tap(i)
        val node = rule.onNodeWithTag("chip_MUSIC_0")
        val before = node.fetchSemanticsNode().boundsInRoot.width
        rule.onNodeWithTag("timeline").performTouchInput {
            pinch(Offset(centerX-40,centerY),Offset(centerX-100,centerY),
                Offset(centerX+40,centerY),Offset(centerX+100,centerY),durationMillis=500)
        }
        rule.waitForIdle()
        assertTrue(node.fetchSemanticsNode().boundsInRoot.width > before * 1.2f)
        tap(7)
        Shots.take("thirdLayer")
        rule.onNodeWithTag("layers").performTouchInput { click() }
        rule.onNodeWithTag("layer_" + clips.first().second).performTouchInput { click() }
        rule.runOnIdle { assertEquals(clips.first().second, ctl.timeline.selected?.id) }
        rule.onNodeWithTag("addAudio").assertIsDisplayed()
        rule.onNodeWithTag("addVideo").assertIsDisplayed()
        Report.note("10 rows tapped by ID: main, two videos, two images, two texts, two SFX, music; third layer after pinch and Layers jump passed")
    }
}
