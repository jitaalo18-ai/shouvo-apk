package com.videoeditor.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.videoeditor.app.ui.EditorController
import com.videoeditor.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class TextDesignUiTest {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    @Test fun bengaliPresetTextureTransitionsAndUndo() {
        val app=Fixtures.target.applicationContext as App
        val id=runBlocking { app.projects.create(listOf(Fixtures.info("portrait_test.mp4"))) }
        rule.waitUntil(30000){rule.onAllNodes(hasText("Edited",substring=true)).fetchSemanticsNodes().isNotEmpty()}
        rule.onAllNodes(hasText("Edited",substring=true))[0].performClick()
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        var textId=""
        rule.runOnUiThread {ctl.addText();textId=ctl.timeline.selected!!.id;ctl.setText(textId,"বাংলা লেখা");ctl.textStyleSheet=true}
        rule.onNodeWithTag("textPreset_BOLD").performScrollTo().performClick()
        rule.onNodeWithTag("textTab_Texture").performClick()
        rule.onNodeWithTag("textTexture_GOLD").performScrollTo().performClick()
        rule.onNodeWithTag("textTab_In").performClick()
        rule.onNodeWithTag("textMotion_In_ZOOM_IN").performScrollTo().performClick()
        rule.onNodeWithTag("textTab_Out").performClick()
        rule.onNodeWithTag("textMotion_Out_ZOOM_OUT").performScrollTo().performClick()
        rule.onNodeWithTag("designEditText").performClick()
        rule.onNodeWithTag("designTextInput").performTextReplacement("স্বাগতম বাংলাদেশ")
        rule.onNodeWithTag("designTextSave").performClick()
        rule.onNodeWithTag("textTab_Styles").performClick()
        Shots.take("dynamic_text_panel")
        rule.onNodeWithTag("textStyleDone").performClick()
        rule.runOnUiThread {
            val c=ctl.timeline.byId(textId)!!
            assertEquals("স্বাগতম বাংলাদেশ",c.text)
            val d=TextDesign.parse(c.style)!!
            assertEquals("GOLD",d.texture);assertEquals("ZOOM_IN",d.entrance);assertEquals("ZOOM_OUT",d.exit)
            ctl.undo();assertEquals("বাংলা লেখা",ctl.timeline.byId(textId)!!.text)
            ctl.redo();assertEquals(c.text,ctl.timeline.byId(textId)!!.text)
        }
    }
}
