package com.videoeditor.app

import android.app.Activity
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import com.videoeditor.app.data.*
import com.videoeditor.app.ui.*
import com.videoeditor.core.Track
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class VideoImport56Test {
    @get:Rule val rule=createComposeRule()
    @Test fun addFromBothSourcesAndInsert(){
        val app=Fixtures.target.applicationContext as App
        val tree=DocumentsContract.buildTreeDocumentUri("com.videoeditor.app.test.folders","root")
        app.contentResolver.call(tree,"reset",null,null)
        val id=runBlocking {app.projects.create(listOf(Fixtures.info("speech_test.mp4")))}
        val launches=mutableListOf<String>()
        var document="video"
        val registry=object:ActivityResultRegistry(){
            override fun <I,O> onLaunch(requestCode:Int,contract:ActivityResultContract<I,O>,input:I,options:ActivityOptionsCompat?) {
                val intent=contract.createIntent(app,input)
                launches.add(contract.javaClass.simpleName)
                if(intent.action==Intent.ACTION_OPEN_DOCUMENT)assertTrue(intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE,false))
                val uri=DocumentsContract.buildDocumentUriUsingTree(tree,document)
                Handler(Looper.getMainLooper()).post { dispatchResult(requestCode,Activity.RESULT_OK,Intent().setData(uri)) }
            }
        }
        val owner=object:ActivityResultRegistryOwner {override val activityResultRegistry=registry}
        rule.setContent { CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner){
            AppTheme { EditorScreen(app,id,{}) }
        } }
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        fun tap(text:String)=rule.onNodeWithText(text).assertIsDisplayed().performTouchInput {click()}
        fun add(recent:Boolean){
            val kind=if(recent)LibraryKind.RECENT_VIDEO else LibraryKind.VIDEO_FX
            val ms=if(recent)1200L else 3500L
            rule.runOnIdle { ctl.select(null);ctl.player.seekTo(ms) }
            if(recent)rule.onNodeWithText("Recent").performScrollTo().performTouchInput {click()}
            else rule.onNodeWithTag("addVideo").performTouchInput {click()}
            rule.waitUntil(15000){ctl.library==kind}
            tap("Add Video")
            rule.onNodeWithText("Gallery").assertIsDisplayed()
            rule.onNodeWithText("Files & Google Drive").assertIsDisplayed()
            if(recent)Shots.take("video56_picker")
            tap(if(recent)"Gallery" else "Files & Google Drive")
            rule.waitUntil(30000){rule.onAllNodesWithContentDescription("Insert video").fetchSemanticsNodes().isNotEmpty()}
            val item=runBlocking {app.library.observe(kind).first().first {it.name=="video"}}
            assertTrue(app.library.file(item).length()>0)
            if(recent){
                rule.onNodeWithContentDescription("Play preview").performTouchInput {click()}
                rule.onNodeWithContentDescription("Stop preview").assertIsDisplayed()
                Shots.take("video56_preview")
                rule.onNodeWithContentDescription("Stop preview").performClick()
            }
            rule.onNodeWithContentDescription("Insert video").performTouchInput {click()}
            rule.runOnIdle {
                val added=ctl.timeline.selected!!
                assertEquals(if(recent) Track.OVERLAY else Track.MAIN,added.track)
                assertEquals(ms,added.timelineStartMs)
                assertEquals(item.id,added.libraryItemId!!)
                assertEquals(if(recent) 1 else 3,ctl.timeline.main.size)
                if(!recent) {
                    val main=ctl.timeline.main
                    assertEquals(ms,main[0].sourceEndMs)
                    assertEquals(added.id,main[1].id)
                    assertEquals(ms,main[2].sourceStartMs)
                    assertEquals(added.timelineEndMs,main[2].timelineStartMs)
                    assertEquals(1,ctl.timeline.track(Track.OVERLAY).size)
                }
            }
        }
        add(true)
        add(false)
        assertEquals(listOf("PickMultipleVisualMedia","OpenMultipleDocuments"),launches)
        document="sound"
        for(target in listOf(LibraryKind.RECENT_SOUND,LibraryKind.RECENT_MUSIC)) {
            rule.runOnIdle {ctl.select(null);ctl.player.seekTo(2500)}
            rule.onNodeWithText("Recent").performScrollTo().performTouchInput {click()}
            rule.waitUntil(15000){ctl.library==LibraryKind.RECENT_VIDEO}
            rule.onNodeWithTag("libraryTab_${target.name}").performTouchInput {click()}
            rule.waitUntil(10000){ctl.library==target}
            tap(target.addLabel)
            rule.waitUntil(30000){rule.onAllNodesWithContentDescription("Insert sound").fetchSemanticsNodes().isNotEmpty()}
            rule.onNodeWithContentDescription("Insert sound").performTouchInput {click()}
            rule.runOnIdle {
                val added=ctl.timeline.selected!!
                assertEquals(if(target==LibraryKind.RECENT_SOUND)Track.SFX else Track.MUSIC,added.track)
                assertEquals(2500L,added.timelineStartMs)
            }
        }
        assertEquals(4,launches.size)
        Report.note("Recent Add Sound and Add Music: document import and both audio tracks passed")
        Report.note("Recent Gallery and timeline Files: both video contracts, provider copy, preview and insertion passed")
    }
}
