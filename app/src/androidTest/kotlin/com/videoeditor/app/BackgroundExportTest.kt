package com.videoeditor.app

import android.app.NotificationManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import com.videoeditor.app.data.clipFrom
import com.videoeditor.app.media.*
import com.videoeditor.app.ui.EditorController
import com.videoeditor.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class BackgroundExportTest {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    private val ctx get()=Fixtures.target
    private val app get()=ctx.applicationContext as App
    private fun open():EditorController{
        val id=runBlocking { app.projects.create(listOf(Fixtures.info("portrait_test.mp4"))) }
        rule.waitUntil(30000){rule.onAllNodes(hasText("Edited",substring=true)).fetchSemanticsNodes().isNotEmpty()}
        rule.onAllNodes(hasText("Edited",substring=true))[0].performClick()
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        return EditorController.current!!
    }
    @Test fun exportContinuesAfterStop(){
        val ctl=open()
        rule.onNodeWithTag("exportSize").performClick()
        rule.onNodeWithTag("size_UHD").assertExists()
        rule.onNodeWithTag("size_QHD").assertExists()
        Shots.take("qualityMenu")
        rule.onNodeWithTag("size_FHD").performClick()
        rule.onNodeWithText("Export").performClick()
        rule.waitUntil(15000){requireNotNull(ctx.getSystemService(NotificationManager::class.java)).activeNotifications.any { it.id==331 }}
        val scenario=rule.activityRule.scenario
        scenario.moveToState(Lifecycle.State.CREATED)
        assertEquals(Lifecycle.State.CREATED,scenario.state)
        assertTrue(Exports.status.value!!.running)
        val result=runBlocking { withTimeout(240000){Exports.status.first { it?.project==ctl.projectId && !it.running }!!} }
        val out=result.output ?: error(result.label)
        try{
            assertEquals(Lifecycle.State.CREATED,scenario.state)
            val actual=readDimensions(ctx,out)
            assertEquals(1080 to 1920,actual)
            assertTrue(MediaProbe.probe(ctx,out)!!.durationMs>5000)
            Report.note("Background: saved $actual after editor stopped, foreground notification observed")
        }finally{ctx.contentResolver.delete(out,null,null)}
        scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitUntil(10000){!ctl.exporting && ctl.busy==null}
    }
    @Test fun cancelAndPreventDuplicate(){
        val ctl=open()
        rule.runOnIdle{
            ctl.chooseResolution(ExportSize.HD)
            ctl.export()
            assertFalse(Exports.start(app,ctl.projectId,ctl.timeline,1f,ExportSize.QHD))
        }
        rule.waitUntil(15000){requireNotNull(ctx.getSystemService(NotificationManager::class.java)).activeNotifications.any{it.id==331}}
        rule.runOnIdle{ctl.cancelExport()}
        rule.waitUntil(15000){Exports.status.value?.running==false && !ctl.exporting}
        assertNull(Exports.status.value?.output)
        assertTrue(Exports.status.value!!.label.contains("cancelled"))
        assertTrue(ctl.loaded)
    }
    @Test fun highResolutionFiles(){
        val c=clipFrom(Fixtures.info("image_test.png"),Track.MAIN).copy(sourceEndMs=400)
        for((q,expected) in listOf(ExportSize.HD to (1280 to 720),ExportSize.QHD to (2560 to 1440),ExportSize.UHD to (3840 to 2160))){
            assertEquals(expected,canvasSize(16f/9f,q))
            assertEquals(expected.second to expected.first,canvasSize(9f/16f,q))
            val mime=videoEncoderFor(expected.first,expected.second)
            val out=try{
                runBlocking {withTimeout(180000){Exporter(ctx,q).export(Timeline(listOf(c)),16f/9f){}}}
            }catch(e:IllegalStateException){
                if(q==ExportSize.HD || mime!=null || e.message?.startsWith("No encoder supports")!=true)throw e
                Report.note("Export ${q.label}: no compatible hardware/software encoder, unsupported-size error verified (no file)")
                continue
            }
            try{
                val actual=readDimensions(ctx,out)
                Report.note("Export ${q.label}: $actual ($mime)")
                assertEquals(expected,actual)
            }finally{ctx.contentResolver.delete(out,null,null)}
        }
    }
}
