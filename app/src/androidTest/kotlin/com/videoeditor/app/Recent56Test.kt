package com.videoeditor.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.videoeditor.app.data.LibraryKind
import com.videoeditor.app.ui.EditorController
import com.videoeditor.core.Track
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Recent56Test {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()

    @Test fun tapBothRecentAudioFoldersPreviewFavouriteAndInsert() {
        val app=Fixtures.target.applicationContext as App
        val sound=LibraryKind.RECENT_SOUND
        val music=LibraryKind.RECENT_MUSIC
        val id=runBlocking { app.projects.create(listOf(Fixtures.info("speech_test.mp4"))) }
        val title=runBlocking { app.projects.get(id)!!.name }
        rule.waitUntil(30000){rule.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty()}
        rule.onNodeWithText(title).performClick()
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        fun open(ms:Long){
            rule.runOnIdle {ctl.select(null);ctl.player.seekTo(ms)}
            rule.onNodeWithText("Recent").performScrollTo().performTouchInput {click()}
            rule.waitUntil(10000){ctl.library==LibraryKind.RECENT_VIDEO}
            rule.onNodeWithText("Add Video").assertIsDisplayed()
        }
        fun tap(kind:LibraryKind) {
            val tab=rule.onNodeWithTag("libraryTab_${kind.name}")
            tab.assertIsDisplayed().performTouchInput {click()}
            rule.waitUntil(10000){ctl.library==kind}
            tab.assertIsSelected()
            rule.onNodeWithText(kind.addLabel).assertIsDisplayed()
            rule.onNodeWithText("Add Video").assertDoesNotExist()
        }
        open(1000)
        tap(sound)
        tap(music)
        for(kind in listOf(sound,music)){
            if(kind==music)open(4000)
            tap(kind)
            val file=app.library.newFile(kind,"wav")
            val data=ByteBuffer.allocate(44+192000).order(ByteOrder.LITTLE_ENDIAN)
            data.put("RIFF".toByteArray()).putInt(192036).put("WAVEfmt ".toByteArray()).putInt(16)
            data.putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16)
            data.put("data".toByteArray()).putInt(192000)
            repeat(96000){data.putShort((3000*kotlin.math.sin(it*0.17)).toInt().toShort())}
            file.writeBytes(data.array())
            val item=runBlocking {
                assertTrue(app.library.addFile(kind,kind.name,file,"audio/wav"))
                app.library.observe(kind).first().first { it.name==kind.name }
            }
            val desc="Insert "+kind.name
            rule.waitUntil(15000){rule.onAllNodesWithContentDescription(desc).fetchSemanticsNodes().isNotEmpty()}
            if(kind==music)rule.onNodeWithContentDescription("Insert "+sound.name).assertDoesNotExist()
            rule.onNodeWithContentDescription("Play preview").performTouchInput {click()}
            rule.onNodeWithContentDescription("Stop preview").assertIsDisplayed()
            Shots.take(kind.name)
            rule.onNodeWithContentDescription("Stop preview").performClick()
            rule.onNodeWithTag("favourite_${item.id}").performClick()
            rule.onNodeWithTag("libraryTab_FAVOURITES").performClick()
            rule.waitUntil(15000){rule.onAllNodesWithContentDescription(desc).fetchSemanticsNodes().isNotEmpty()}
            rule.onNodeWithContentDescription(desc).performClick()
            rule.runOnIdle {
                val clip=ctl.timeline.selected!!
                assertEquals(item.id,clip.libraryItemId!!)
                assertEquals(if(kind==music)Track.MUSIC else Track.SFX,clip.track)
                assertEquals(if(kind==music)4000L else 1000L,clip.timelineStartMs)
            }
        }
    }
}
