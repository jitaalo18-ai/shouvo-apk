package com.videoeditor.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.videoeditor.app.ui.EditorController
import com.videoeditor.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class StudioUiTest {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    @Test fun editAndUndo(){
        val app=Fixtures.target.applicationContext as App
        val id=runBlocking { app.projects.create(List(2){Fixtures.info("portrait_test.mp4")}) }
        rule.waitUntil(30000){rule.onAllNodes(hasText("Edited",substring=true)).fetchSemanticsNodes().isNotEmpty()}
        rule.onAllNodes(hasText("Edited",substring=true))[0].performClick()
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        rule.runOnIdle {ctl.select(ctl.timeline.main.first().id)}
        fun tap(label:String){rule.onNodeWithText(label).performScrollTo().performClick()}
        tap("Mirror")
        rule.runOnIdle {assertTrue(Visual.parse(ctl.timeline.main.first().style).mirror)}
        tap("Crop")
        rule.onNodeWithTag("choice_1:1").performClick()
        rule.onNodeWithTag("toolApply").performClick()
        rule.runOnIdle {assertTrue(Visual.parse(ctl.timeline.main.first().style).cropped)}
        tap("Transition")
        rule.onNodeWithTag("choice_Flash").performClick()
        Shots.take("studioTransition")
        rule.onNodeWithTag("toolApply").performClick()
        rule.runOnIdle {
            assertEquals("Flash",Visual.parse(ctl.timeline.main.first().style).transition)
            ctl.undo()
            assertEquals("None",Visual.parse(ctl.timeline.main.first().style).transition)
            ctl.select(null)
        }
        tap("Voice")
        rule.onNodeWithTag("takeRecord").assertExists()
        Shots.take("studioVoice")
    }
}
