package com.videoeditor.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.videoeditor.app.data.LibraryKind
import com.videoeditor.app.ui.EditorController
import com.videoeditor.core.Track
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class TimelineAudioTest {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()

    @Test fun repeatedAudioAtPlayhead() {
        val app=Fixtures.target.applicationContext as App
        val id=runBlocking {
            for(kind in listOf(LibraryKind.MUSIC, LibraryKind.SOUND_FX)) {
                val file=app.library.newFile(kind,"wav")
                val data=ByteBuffer.allocate(44+96000).order(ByteOrder.LITTLE_ENDIAN)
                data.put("RIFF".toByteArray()).putInt(96036).put("WAVEfmt ".toByteArray()).putInt(16)
                data.putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16)
                data.put("data".toByteArray()).putInt(96000)
                repeat(48000){data.putShort((3000*kotlin.math.sin(it*0.17)).toInt().toShort())}
                file.writeBytes(data.array())
                assertTrue(app.library.addFile(kind,kind.name,file,"audio/wav"))
            }
            app.projects.create(listOf(Fixtures.info("speech_test.mp4")))
        }
        val title=runBlocking{app.projects.get(id)!!.name}
        rule.waitUntil(30000){rule.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty()}
        rule.onNodeWithText(title).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        val add=rule.onNodeWithTag("addAudio")
        val x=add.fetchSemanticsNode().boundsInRoot.left
        fun insert(ms:Long, kind:LibraryKind, switch:Boolean=false){
            rule.runOnIdle {ctl.player.seekTo(ms)}
            rule.waitForIdle()
            add.assertIsDisplayed()
            assertEquals(x,add.fetchSemanticsNode().boundsInRoot.left,1f)
            if(ms==15000L)Shots.take("at15")
            add.performTouchInput {click()}
            if(switch)rule.onNodeWithTag("libraryTab_SOUND_FX").performClick()
            val desc="Insert "+kind.name
            rule.waitUntil(15000){rule.onAllNodesWithContentDescription(desc).fetchSemanticsNodes().isNotEmpty()}
            rule.onNodeWithContentDescription(desc).performClick()
            rule.runOnIdle {
                val c=ctl.timeline.selected!!
                assertEquals(if(kind==LibraryKind.MUSIC)Track.MUSIC else Track.SFX,c.track)
                assertEquals(if(kind==LibraryKind.MUSIC)1f else 2f,c.audio.volume,0f)
                assertEquals(ms,c.timelineStartMs)
                assertEquals(3000L,c.durationMs)
            }
            add.assertIsDisplayed()
        }
        insert(5000,LibraryKind.MUSIC)
        insert(15000,LibraryKind.SOUND_FX,true)
        insert(8000,LibraryKind.SOUND_FX)
        insert(15500,LibraryKind.SOUND_FX)
        rule.runOnIdle {
            assertEquals(listOf(8000L,15000L,15500L),ctl.timeline.track(Track.SFX).map{it.timelineStartMs})
            assertEquals(5000L,ctl.timeline.track(Track.MUSIC).single().timelineStartMs)
            ctl.player.seekTo(ctl.timeline.durationMs-100)
        }
        add.assertIsDisplayed().performTouchInput{click()}
        rule.onNodeWithContentDescription("Close").performClick()
        add.assertIsDisplayed()
        Shots.take("audioEnd")
        Report.note("Pinned Add audio: 3s music at 5s, SFX at 15s, 8s, 15.5s; near-end tap passed")
    }
}
