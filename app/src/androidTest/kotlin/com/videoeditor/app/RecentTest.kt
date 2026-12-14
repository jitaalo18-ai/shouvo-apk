package com.videoeditor.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.videoeditor.app.data.*
import kotlinx.coroutines.flow.first
import com.videoeditor.app.ui.EditorController
import com.videoeditor.core.Track
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class RecentTest {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()

    @Test fun fourRecentTabs() {
        val app=Fixtures.target.applicationContext as App
        val kinds=listOf(LibraryKind.VIDEO_FX,LibraryKind.TRENDING,LibraryKind.SOUND_FX,LibraryKind.MUSIC)
        val picks=runBlocking {
            kinds.map { kind ->
                if(kind==LibraryKind.MUSIC || kind==LibraryKind.SOUND_FX) {
                val file=app.library.newFile(kind,"wav")
                val data=ByteBuffer.allocate(44+96000).order(ByteOrder.LITTLE_ENDIAN)
                data.put("RIFF".toByteArray()).putInt(96036).put("WAVEfmt ".toByteArray()).putInt(16)
                data.putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16)
                data.put("data".toByteArray()).putInt(96000)
                repeat(48000){data.putShort((3000*kotlin.math.sin(it*0.17)).toInt().toShort())}
                file.writeBytes(data.array())
                assertTrue(app.library.addFile(kind,"pick "+kind.name,file,"audio/wav"))
                } else {
                    val item=app.library.importItems(kind,listOf(Fixtures.uri("portrait_test.mp4")),kind==LibraryKind.TRENDING).single()
                    app.library.rename(item.id,"pick "+kind.name)
                }
                app.library.observe(kind).first().single { it.name=="pick "+kind.name }
            }
        }
        val id=runBlocking {app.projects.create(listOf(Fixtures.info("speech_test.mp4")))}
        rule.waitUntil(30000){rule.onAllNodes(hasText("Edited",substring=true)).fetchSemanticsNodes().isNotEmpty()}
        rule.onAllNodes(hasText("Edited",substring=true))[0].performClick()
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        fun open(){rule.onNodeWithText("Recent").performScrollTo().performClick()}
        fun waitFor(tag:String){rule.waitUntil(15000){rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}}
        for((i,item) in picks.withIndex()){
            val ms=1000L+i*4000L
            rule.runOnIdle {ctl.player.seekTo(ms)}
            open()
            rule.onNodeWithTag("libraryTab_"+item.kind).performScrollTo().performClick()
            if(!item.recent){
                rule.onNodeWithTag("browseRecent").performClick()
                waitFor("recent_"+item.id)
                rule.onNodeWithTag("recent_"+item.id).performScrollTo().performClick()
                rule.waitUntil(10000){rule.onAllNodesWithText("In Recent ✓").fetchSemanticsNodes().isNotEmpty()}
                rule.onNodeWithTag("browseRecent").performClick()
            }
            waitFor("removeRecent_"+item.id)
            rule.onNodeWithTag("favourite_"+item.id).performScrollTo().performClick()
            rule.onNodeWithTag("libraryTab_FAVOURITES").performClick()
            waitFor("removeRecent_"+item.id)
            rule.onNodeWithContentDescription("Play preview").performClick()
            rule.onNodeWithContentDescription("Stop preview").performClick()
            if(i==0 || i==2) Shots.take("recent"+i)
            rule.onNodeWithContentDescription("Insert "+item.name).performClick()
            rule.runOnIdle {
                val clip=ctl.timeline.selected!!
                assertEquals(ms,clip.timelineStartMs)
                assertEquals(item.id,clip.libraryItemId!!)
                assertEquals(listOf(Track.OVERLAY,Track.OVERLAY,Track.SFX,Track.MUSIC)[i],clip.track)
            }
        }
        open()
        val last=picks.last()
        waitFor("removeRecent_"+last.id)
        rule.onNodeWithTag("removeRecent_"+last.id).performClick()
        rule.waitUntil(10000){rule.onAllNodesWithTag("removeRecent_"+last.id).fetchSemanticsNodes().isEmpty()}
        val original=runBlocking{app.library.observe(LibraryKind.MUSIC).first().single {it.id==last.id}}
        assertFalse(original.recent)
        assertTrue(original.favourite && app.library.file(original).exists())
        Report.note("Recent: four tabs, manual picks, direct import, favourites, previews, playhead placement, remove keeps original")
    }
}
