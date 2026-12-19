package com.videoeditor.app

import android.content.*
import android.os.*
import android.database.MatrixCursor
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract as Docs
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.videoeditor.app.data.*
import com.videoeditor.app.ui.*
import com.videoeditor.app.media.MediaProbe
import com.videoeditor.core.Timeline
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class ExportTestProvider:ContentProvider(){
    private val dir get()=File(context!!.cacheDir,"exports").apply{mkdirs()}
    override fun onCreate()=true
    override fun call(method:String,arg:String?,extras:Bundle?):Bundle {
        if(method=="reset"){dir.deleteRecursively();return Bundle()}
        require(method=="android:createDocument")
        val name=extras!!.getString(Docs.Document.COLUMN_DISPLAY_NAME)!!
        require(File(name).name==name && File(dir,name).createNewFile())
        return Bundle().apply{putParcelable("uri",Docs.buildDocumentUri("com.videoeditor.app.test.exports",name))}
    }
    override fun query(uri:Uri,p:Array<out String>?,s:String?,a:Array<out String>?,o:String?)=
        MatrixCursor(arrayOf(Docs.Document.COLUMN_DISPLAY_NAME)).apply{dir.list()?.forEach{addRow(arrayOf(it))}}
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor {
        val name=Docs.getDocumentId(uri)
        require(File(name).name==name && name!=".." && name!=".")
        return ParcelFileDescriptor.open(File(dir,name),ParcelFileDescriptor.parseMode(mode))
    }
    override fun getType(uri:Uri)="video/mp4"
    override fun insert(uri:Uri,v:ContentValues?):Uri?=null
    override fun update(uri:Uri,v:ContentValues?,s:String?,a:Array<out String>?)=0
    override fun delete(uri:Uri,s:String?,a:Array<out String>?)=0
}

class Fx62Test {
    @get:Rule val rule=createComposeRule()
    private fun awaitTag(tag:String)=rule.waitUntil(60000){rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
    @Test fun reviewSeparateCutsAndExport(){
        val app=Fixtures.target.applicationContext as App
        val info=MediaProbe.probe(app,Uri.fromFile(Pushed.file("scenes.mp4")!!))!!
        val id=runBlocking{app.projects.create(listOf(info))}
        val src=runBlocking{app.projects.load(id).main.single()}
        val clips=(0L..2L).map{src.copy(id=newClipId(),sourceStartMs=it*1000,sourceEndMs=(it+1)*1000,timelineStartMs=it*1000)}
        runBlocking{app.projects.save(id,Timeline(clips))}
        rule.setContent { AppTheme { EditorScreen(app,id,{}) } }
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        val original=ctl.timeline
        rule.runOnIdle{ctl.longPress(clips.first().id);ctl.togglePick(clips.last().id)}
        rule.onNodeWithTag("pickFx").performClick()
        rule.onNodeWithTag("fxConfirm").performClick()
        val names=listOf("V62Red","V62Yellow")
        for((i,name) in names.withIndex()){
            rule.waitUntil(60000){rule.onAllNodesWithText("Clip ${i+1} of 2",substring=true).fetchSemanticsNodes().isNotEmpty()}
            awaitTag("fxName")
            rule.onNodeWithTag("fxPlayer").assertExists()
            rule.onNodeWithTag("fxSave").assertIsNotEnabled()
            if(i==0) Shots.take("fx62_review")
            rule.onNodeWithTag("fxName").performTextInput(name)
            rule.onNodeWithTag("fxSave").performScrollTo().performClick()
        }
        awaitTag("fxFinish")
        rule.runOnIdle{assertEquals(original,ctl.timeline)}
        rule.onNodeWithTag("fxFinish").performClick()
        awaitTag("exportLibrary")
        rule.onNodeWithTag("exportLibrary").performClick()
        rule.onNodeWithTag("chooseExportFolder").assertIsNotEnabled()
        rule.onNodeWithTag("exportAll").performClick()
        rule.onNodeWithTag("chooseExportFolder").assertIsEnabled()
        rule.waitForIdle()
        Shots.take("fx62_export")
        runBlocking {
            val lib=app.library
            val rows=listOf(LibraryKind.VIDEO_FX,LibraryKind.RECENT_VIDEO).flatMap{lib.observe(it).first().filter{r->r.name in names}}
            try {
                assertEquals(4,rows.size)
                for((i,name) in names.withIndex()){
                    val copies=rows.filter{it.name==name}
                    assertEquals(2,copies.map{it.kind}.distinct().size)
                    val file=lib.file(copies.first())
                    assertArrayEquals(file.readBytes(),lib.file(copies.last()).readBytes())
                    assertTrue(copies.all{it.durationMs in 850L..1150L && it.hasAudio})
                    val mmr=MediaMetadataRetriever()
                    try {
                        mmr.setDataSource(file.path)
                        val c=mmr.getFrameAtTime(300000L,MediaMetadataRetriever.OPTION_CLOSEST)!!.getPixel(50,50)
                        assertTrue(Color.red(c)>160 && Color.blue(c)<90)
                        assertEquals(i==1,Color.green(c)>130)
                    } finally {mmr.release()}
                }
                val tree=Docs.buildTreeDocumentUri("com.videoeditor.app.test.exports","root")
                app.contentResolver.call(tree,"reset",null,null)
                val first=rows.first()
                assertEquals(30,backupMedia(app,tree,List(30){first}){})
                assertEquals(1,backupMedia(app,tree,listOf(first)){})
                for(n in 1..31){
                    val label=first.name+(if(n==1)"" else " ($n)")+".mp4"
                    val uri=Docs.buildDocumentUriUsingTree(tree,label)
                    assertArrayEquals(lib.file(first).readBytes(),app.contentResolver.openInputStream(uri)!!.use{it.readBytes()})
                }
                Report.note("V0.62: separate red and yellow cuts, audio, paired copies, unchanged timeline, select all and 31 collision-safe document exports checked")
            } finally {rows.forEach{lib.remove(it.id)}}
        }
    }
}
