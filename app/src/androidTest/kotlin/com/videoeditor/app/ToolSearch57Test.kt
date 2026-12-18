package com.videoeditor.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.videoeditor.app.data.LibraryKind
import com.videoeditor.app.ui.EditorController
import com.videoeditor.app.ui.EditorScreen
import com.videoeditor.app.ui.AppTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ToolSearch57Test {
    @get:Rule val rule=createComposeRule()

    @Test fun misspelledSuggestionsOpenCorrectLibrariesAndUnavailableIsClear() {
        val app=Fixtures.target.applicationContext as App
        val id=runBlocking { app.projects.create(listOf(Fixtures.info("speech_test.mp4"))) }
        rule.setContent { AppTheme { EditorScreen(app,id,{}) } }
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        fun search(q:String) {
            rule.onNodeWithTag("toolSearchButton").assertIsDisplayed().performClick()
            rule.onNodeWithTag("toolSearchInput").performTextInput(q)
        }
        for((q,result,kind) in listOf(
            Triple("vidoe efect","VIDEO_FX",LibraryKind.VIDEO_FX),
            Triple("soud efect","SOUND_FX",LibraryKind.SOUND_FX),
            Triple("backgrond music","BG_MUSIC",LibraryKind.MUSIC),
        )) {
            search(q)
            rule.onNodeWithTag("toolResult_"+result).assertIsDisplayed().assertIsEnabled().performClick()
            rule.waitUntil(10000){ctl.library==kind}
            rule.onNodeWithContentDescription("Close").performClick()
        }
        search("remvoe bg")
        rule.onNodeWithTag("toolResult_REMOVE_BG").assertIsDisplayed().assertIsNotEnabled()
        rule.onNodeWithText("Select an overlay at the playhead first").assertIsDisplayed()
        Shots.take("search57")
        rule.onNodeWithContentDescription("Close tool search").performClick()
        search("insert video")
        rule.onNodeWithTag("toolResult_ADD_VIDEO").performClick()
        rule.waitUntil(10000){ctl.library==LibraryKind.VIDEO_FX && ctl.insertOnMain}
        rule.onNodeWithContentDescription("Close").performClick()
        rule.runOnIdle { assertFalse(ctl.insertOnMain) }
        search("video effects")
        rule.onNodeWithTag("toolResult_VIDEO_FX").performClick()
        rule.waitUntil(10000){ctl.library==LibraryKind.VIDEO_FX && !ctl.insertOnMain}
    }
}
