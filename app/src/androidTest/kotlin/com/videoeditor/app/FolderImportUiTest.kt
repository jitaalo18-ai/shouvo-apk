package com.videoeditor.app

import android.app.Activity
import android.content.Intent
import android.provider.DocumentsContract
import android.os.Handler
import android.os.Looper
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.core.app.ActivityOptionsCompat
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.videoeditor.app.data.*
import com.videoeditor.app.ui.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class FolderImportUiTest {
    @get:Rule val rule=createComposeRule()
    @Test fun folderButtonImportsIntoEveryLibraryThroughTreeContract() {
        val app=Fixtures.target.applicationContext as App
        val tree=DocumentsContract.buildTreeDocumentUri("com.videoeditor.app.test.folders","root")
        app.contentResolver.call(tree,"reset",null,null)
        var launches=0
        val registry=object:ActivityResultRegistry() {
            override fun <I,O> onLaunch(requestCode:Int,contract:ActivityResultContract<I,O>,input:I,options:ActivityOptionsCompat?) {
                assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE,contract.createIntent(app,input).action)
                launches++
                Handler(Looper.getMainLooper()).post { dispatchResult(requestCode,Activity.RESULT_OK,Intent().setData(tree)) }
            }
        }
        val owner=object:ActivityResultRegistryOwner { override val activityResultRegistry=registry }
        var kind by mutableStateOf(LibraryKind.entries.first())
        val before=runBlocking {LibraryKind.entries.flatMap {app.library.observe(it).first()}.map {it.id}.toSet()}
        try {
            rule.setContent {CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {AppTheme {
                key(kind) { LibraryDialog(app,kind,{}, {}, {},onKindChange={kind=it}) }
            }}}
            for(target in LibraryKind.entries) {
                rule.runOnIdle {kind=target}
                rule.waitUntil(15000) {rule.onAllNodesWithText(target.addLabel).fetchSemanticsNodes().size==1}
                rule.onNodeWithText(target.addLabel).assertExists()
                rule.onNodeWithTag("addLibraryFolder").assertIsDisplayed().performClick()
                rule.waitUntil(30000) {rule.onAllNodesWithText("Done").fetchSemanticsNodes().isNotEmpty()}
                val expected=if(target==LibraryKind.OVERLAYS) 5 else 1
                rule.onNodeWithText("${target.title}: $expected imported · ${8-expected} skipped · 1 folders unreadable.").assertExists()
                rule.onNodeWithText("Done").performClick()
                rule.waitUntil(15000) {rule.onAllNodesWithText("Done").fetchSemanticsNodes().isEmpty()}
                if(target==LibraryKind.VIDEO_FX) {rule.waitForIdle();android.os.SystemClock.sleep(700);Shots.take("folder_import_video_fx")}
            }
            assertEquals(LibraryKind.entries.size,launches)
        } finally {runBlocking {LibraryKind.entries.forEach {k -> app.library.observe(k).first().filter {it.id !in before}.forEach {app.library.remove(it.id)}}}}
    }
}
