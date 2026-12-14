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

class Editor54Test {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()

    @Test fun recentAndClipTools(){
        val app=Fixtures.target.applicationContext as App
        val item=runBlocking { app.library.importItems(LibraryKind.RECENT_VIDEO,listOf(Fixtures.uri("portrait_test.mp4"))).single() }
        val id=runBlocking { app.projects.create(listOf(Fixtures.info("speech_test.mp4"))) }
        rule.waitUntil(30000){ rule.onAllNodes(hasText("Edited",substring=true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(hasText("Edited",substring=true))[0].performClick()
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        fun tool(name:String){rule.onNodeWithText(name).performScrollTo().performClick()}
        tool("Recent")
        for(tab in listOf("SOUND","MUSIC","VIDEO")){
            rule.onNodeWithTag("libraryTab_RECENT_$tab").performClick()
        }
        val tag="favourite_${item.id}"
        rule.waitUntil(15000){rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
        rule.onNodeWithTag(tag).performClick()
        rule.onNodeWithTag("libraryTab_FAVOURITES").performScrollTo().performClick()
        rule.waitUntil(15000){rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
        Shots.take("recent54")
        rule.onNodeWithContentDescription("Insert "+item.name).performClick()
        rule.waitUntil(10000){ctl.timeline.selected?.track==Track.OVERLAY}
        tool("Keyframe")
        rule.runOnIdle {
            val c=ctl.timeline.selected!!
            assertEquals(1,Visual.parse(c.style).points.size)
            ctl.player.seekTo(400)
            ctl.transform(c.id,.25f,.6f,.5f,25f)
            ctl.endGesture()
            assertEquals(2,Visual.parse(ctl.timeline.selected!!.style).points.size)
        }
        tool("Mute")
        rule.runOnIdle {assertEquals(0f,ctl.timeline.selected!!.audio.volume)}
        tool("Unmute")
        tool("Extract Audio")
        rule.runOnIdle {
            assertEquals(0f,ctl.timeline.selected!!.audio.volume)
            assertEquals(1,ctl.timeline.track(Track.SFX).size)
        }
        Shots.take("tools54")
    }
}
