package com.videoeditor.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.videoeditor.app.data.*
import com.videoeditor.app.ui.EditorController
import com.videoeditor.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class Motion54Test {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    @Test fun muteExtractAndAnimate(){
        val app=Fixtures.target.applicationContext as App
        val info=Fixtures.info("speech_test.mp4")
        val video=clipFrom(info,Track.OVERLAY,1000).copy(sourceStartMs=500,sourceEndMs=4500,audio=AudioFx(volume=.65f))
        val project=runBlocking {
            val id=app.projects.create(listOf(info))
            app.projects.save(id,Timeline(app.projects.load(id).main+video))
            id
        }
        rule.waitUntil(30000){rule.onAllNodes(hasText("Edited",substring=true)).fetchSemanticsNodes().isNotEmpty()}
        rule.onAllNodes(hasText("Edited",substring=true))[0].performClick()
        rule.waitUntil(30000){EditorController.current?.projectId==project && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        fun click(label:String){rule.onNodeWithText(label).performScrollTo().performClick()}
        rule.runOnIdle {ctl.select(video.id);ctl.player.seekTo(1000)}
        click("Mute")
        rule.runOnIdle {assertEquals(0f,ctl.timeline.selected!!.audio.volume,0f)}
        click("Unmute")
        rule.runOnIdle {assertEquals(.65f,ctl.timeline.selected!!.audio.volume,.001f)}
        click("Keyframe")
        rule.runOnIdle {
            ctl.player.seekTo(3000)
            ctl.transform(video.id,.8f,.7f,.8f,60f)
            ctl.endGesture()
            val restored=ctl.timeline.selected!!.toEntity(project).toClip()
            val keys=Visual.parse(restored.style).frames
            assertEquals(2,keys.size)
            val mid=restored.poseAt((keys.first().ms+keys.last().ms)/2+500)
            assertEquals(.65f,mid.posX,.01f)
            assertEquals(.6f,mid.scale,.01f)
            assertEquals(30f,mid.rotation,.1f)
        }
        Shots.take("motion54")
        click("Extract Audio")
        rule.runOnIdle {
            val audio=ctl.timeline.selected!!
            assertEquals(Track.SFX,audio.track)
            assertEquals(MediaKind.AUDIO,audio.kind)
            assertEquals(video.timelineStartMs,audio.timelineStartMs)
            assertEquals(video.sourceStartMs,audio.sourceStartMs)
            assertEquals(video.durationMs,audio.durationMs)
            assertEquals(.65f,audio.audio.volume,.001f)
            assertEquals(0f,ctl.timeline.byId(video.id)!!.audio.volume,0f)
            ctl.undo()
            assertTrue(ctl.timeline.track(Track.SFX).isEmpty())
            assertEquals(.65f,ctl.timeline.byId(video.id)!!.audio.volume,.001f)
            Report.note("Mute restores 65%; keyframe storage + interpolation; trimmed audio extraction, source muted and undo passed")
        }
    }
}
