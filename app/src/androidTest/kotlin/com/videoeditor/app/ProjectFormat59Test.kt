package com.videoeditor.app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.videoeditor.app.media.CanvasFormat
import com.videoeditor.app.ui.AppTheme
import com.videoeditor.app.ui.EditorController
import com.videoeditor.app.ui.EditorScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

class ProjectFormat59Test {
    @get:Rule val rule = createComposeRule()

    @Test fun projectHeaderAspectRatioChangesPreviewExportAndPersists() {
        val app = Fixtures.target.applicationContext as App
        val id = runBlocking { app.projects.create(listOf(Fixtures.info("speech_test.mp4"))) }
        val shown = mutableStateOf<Long?>(id)
        rule.setContent { AppTheme { shown.value?.let { EditorScreen(app,it,{}) } } }
        rule.waitUntil(30000) { EditorController.current?.projectId == id && EditorController.current?.loaded == true }
        val ctl = EditorController.current!!
        val original = ctl.timeline
        val ratios = listOf(16f/9f, 9f/16f, 1f)
        for (ratio in ratios) {
            val option = CanvasFormat.values().first { it.ratio != null && abs(it.ratio!! - ratio) < 0.01f }
            rule.onNodeWithTag("projectFormatButton").assertIsDisplayed().performClick()
            rule.waitUntil(10000) { rule.onAllNodesWithTag("projectFormat_${option.name}").fetchSemanticsNodes().isNotEmpty() }
            if (ratio == ratios.first()) Shots.take("project59_ratios")
            rule.onNodeWithTag("projectFormat_${option.name}").performClick()
            rule.waitUntil(10000) { ctl.format == option }
            rule.runOnIdle {
                assertEquals(ratio,ctl.canvasAspect,0.01f)
                val (w,h) = ctl.outputPixels(ctl.resolution)
                assertEquals(ratio,w.toFloat()/h,0.01f)
                assertEquals(original,ctl.timeline)
            }
            rule.onNodeWithTag("formatButton").assertTextContains(option.label)
            rule.mainClock.advanceTimeBy(300)
        }
        // Close and reopen this editor: read the preference from a fresh controller.
        rule.runOnIdle { shown.value = null }
        rule.waitForIdle()
        rule.runOnIdle { shown.value = id }
        rule.waitUntil(30000) { EditorController.current != null && EditorController.current !== ctl && EditorController.current?.loaded == true }
        val fresh = EditorController.current!!
        rule.runOnIdle { assertEquals(1f,fresh.canvasAspect,0.01f) }
        rule.onNodeWithTag("projectFormatButton").performClick()
        rule.onNodeWithTag("projectFormat_${CanvasFormat.ORIGINAL.name}").performClick()
        rule.waitUntil(10000) { fresh.format == CanvasFormat.ORIGINAL }
        Report.note("V0.59 project title: 16:9, 9:16, 1:1, export pixels, existing format button sync, preference persists and Original restored")
    }
}
