package com.videoeditor.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.videoeditor.app.data.LibraryItemEntity
import com.videoeditor.app.data.LibraryKind
import com.videoeditor.app.ui.AppTheme
import com.videoeditor.app.ui.EditorController
import com.videoeditor.app.ui.EditorScreen
import com.videoeditor.core.Track
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MediaSearch58Test {
    @get:Rule val rule = createComposeRule()
    private val fixtureIds = mutableListOf<Long>()

    // Each suite shares the emulator database. Remove only this test’s imported media,
    // even on assertion failure, so subsequent library tests see their own inventory.
    @After fun removeFixtures() = runBlocking {
        val app = Fixtures.target.applicationContext as App
        fixtureIds.forEach { app.library.remove(it) }
    }

    private fun addAudio(app: App, kind: LibraryKind, name: String): LibraryItemEntity = runBlocking {
        val file = app.library.newFile(kind, "wav")
        val samples = 80000 // 5 seconds, enough to test Play/Stop
        val data = ByteBuffer.allocate(44+samples*2).order(ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(36+samples*2).put("WAVEfmt ".toByteArray()).putInt(16)
        data.putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16)
        data.put("data".toByteArray()).putInt(samples*2)
        repeat(samples) { data.putShort((2500*kotlin.math.sin(it*0.11)).toInt().toShort()) }
        file.writeBytes(data.array())
        assertTrue(app.library.addFile(kind,name,file,"audio/wav"))
        app.library.observe(kind).first().first { it.name == name }.also { fixtureIds.add(it.id) }
    }

    private fun addVideo(app: App, kind: LibraryKind, name: String): LibraryItemEntity = runBlocking {
        val file=app.library.newFile(kind,"mp4")
        Fixtures.file("portrait_test.mp4").copyTo(file,overwrite=true)
        assertTrue(app.library.addFile(kind,name,file,"video/mp4"))
        app.library.observe(kind).first().first { it.name == name }.also { fixtureIds.add(it.id) }
    }

    @Test fun searchActualFilesPreviewHoldInsertAndLiveInventory() {
        val app = Fixtures.target.applicationContext as App
        val wash = addAudio(app,LibraryKind.SOUND_FX,"Wash 58")
        val fa = addAudio(app,LibraryKind.RECENT_SOUND,"FA Impact 58")
        val song = addAudio(app,LibraryKind.MUSIC,"Moonlight Chill 58")
        val video = addVideo(app,LibraryKind.VIDEO_FX,"Falcon B-roll 58")
        val trending = addVideo(app,LibraryKind.TRENDING,"Falcon B-roll 58")
        val deleted = addAudio(app,LibraryKind.SOUND_FX,"ZebraGone58")
        val id = runBlocking { app.projects.create(listOf(Fixtures.info("speech_test.mp4"))) }
        rule.setContent { AppTheme { EditorScreen(app,id,{}) } }
        rule.waitUntil(30000) { EditorController.current?.projectId == id && EditorController.current?.loaded == true }
        val ctl = EditorController.current!!
        val original = ctl.timeline.main.map { it.copy(selected=false) }
        fun search(text: String, time: Long) {
            rule.runOnIdle { ctl.player.seekTo(time) }
            rule.onNodeWithTag("toolSearchButton").performClick()
            rule.onNodeWithTag("toolSearchInput").performTextInput(text)
        }
        fun result(item: LibraryItemEntity): SemanticsNodeInteraction {
            val tag = "mediaResult_${item.id}"
            rule.waitUntil(15000) { rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
            return rule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
        }
        fun assertInsert(item: LibraryItemEntity, track: Track, time: Long, count: Int) {
            rule.runOnIdle {
                val c = ctl.timeline.selected!!
                assertEquals(item.id,c.libraryItemId!!)
                assertEquals(track,c.track)
                assertEquals(time,c.timelineStartMs)
                assertEquals(count,ctl.timeline.clips.count { it.libraryItemId==item.id })
                assertEquals(original,ctl.timeline.main.map { it.copy(selected=false) })
            }
            rule.onNodeWithTag("toolSearchInput").assertDoesNotExist()
        }
        search("wash",2400)
        result(wash).performClick()
        rule.waitUntil(10000) { rule.onAllNodesWithContentDescription("Stop preview").fetchSemanticsNodes().isNotEmpty() }
        result(wash).performClick()
        Shots.take("search58_wash")
        result(wash).performTouchInput { longClick() }
        assertInsert(wash,Track.SFX,2400,1)
        rule.runOnIdle { ctl.undo() }
        rule.runOnIdle { assertFalse(ctl.timeline.clips.any { it.libraryItemId==wash.id });ctl.redo() }
        assertInsert(wash,Track.SFX,2400,1)

        search("fa",3400)
        // Prefix query is intentionally short. Scroll only if other media matches are ahead.
        result(fa).performTouchInput { longClick() }
        assertInsert(fa,Track.SFX,3400,1)

        search("moonlit chill",4200)
        result(song)
        rule.onNodeWithTag("mediaInsert_${song.id}").performClick()
        assertInsert(song,Track.MUSIC,4200,1)

        // Global search video is always an overlay, not V0.57's separate Main Insert mode.
        rule.runOnIdle { ctl.openTimelineVideo() }
        rule.waitUntil(10000) { ctl.insertOnMain }
        rule.onNodeWithContentDescription("Close").performClick()
        search("falcon b-roll",5600)
        result(video)
        result(trending)
        Shots.take("search58_video")
        result(video).performTouchInput { longClick() }
        assertInsert(video,Track.OVERLAY,5600,1)

        search("ZebraGone58",6800)
        result(deleted)
        runBlocking { app.library.remove(deleted.id) }
        rule.waitUntil(15000) { rule.onAllNodesWithTag("mediaResult_${deleted.id}").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithTag("toolSearchInput").performTextClearance()
        rule.onNodeWithTag("toolSearchInput").performTextInput("Moonlight Chill 58")
        result(song)
        runBlocking { app.library.rename(song.id,"New Melody 58") }
        rule.waitUntil(15000) { rule.onAllNodesWithTag("mediaResult_${song.id}").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithTag("toolSearchInput").performTextClearance()
        rule.onNodeWithTag("toolSearchInput").performTextInput("new melody")
        result(song)
        rule.onNodeWithContentDescription("Close tool search").performClick()
        rule.runOnIdle { assertEquals(5,ctl.timeline.clips.size) }
        Report.note("Global media search: actual saved names, duplicate category results, preview, long-press Sound FX/Recent/Overlay, plus BG Music, undo/redo, live rename/delete passed")
    }
}
