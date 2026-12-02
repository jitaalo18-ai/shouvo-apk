package com.videoeditor.app

import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.content.ContentProvider
import android.content.ContentValues
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.videoeditor.app.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class FolderImportTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun tree(id:String="root") = DocumentsContract.buildTreeDocumentUri("com.videoeditor.app.test.folders",id)
    @Test fun allLibraryKindsFilterNestedTreesAndKeepIndependentCopies() = runBlocking {
        context.contentResolver.call(tree(),"reset",null,null)
        val db=Room.inMemoryDatabaseBuilder(context,AppDatabase::class.java).build()
        val repo=LibraryRepository(context,db)
        try {
            for(kind in LibraryKind.entries) {
                val progress=FolderImport.run(context,repo,kind,tree())
                val expected=if(kind==LibraryKind.OVERLAYS) 5 else 1
                assertEquals(expected,progress.imported);assertEquals(8-expected,progress.skipped);assertEquals(1,progress.unreadableFolders)
                val items=repo.observe(kind).first();assertEquals(expected,items.size)
                assertTrue(items.all {repo.file(it).length()>0})
            }
            context.contentResolver.call(tree(),"remove_sources",null,null)
            for(kind in LibraryKind.entries) assertTrue(repo.observe(kind).first().all {repo.file(it).exists()})
            assertEquals(0,FolderImport.run(context,repo,LibraryKind.VIDEO_FX,tree("empty")).imported)
        } finally {for(kind in LibraryKind.entries) repo.observe(kind).first().forEach {repo.remove(it.id)};db.close()}
    }
    @Test fun importsMoreThanFiftyFilesAndCancellationKeepsCompletedCopies() = runBlocking {
        context.contentResolver.call(tree(),"reset",null,null)
        val db=Room.inMemoryDatabaseBuilder(context,AppDatabase::class.java).build();val repo=LibraryRepository(context,db)
        try {
            assertEquals(55,FolderImport.run(context,repo,LibraryKind.OVERLAYS,tree("bulk")).imported)
            repo.observe(LibraryKind.OVERLAYS).first().forEach {repo.remove(it.id)}
            try {
                FolderImport.run(context,repo,LibraryKind.OVERLAYS,tree("bulk")) { if(it.imported==1) throw CancellationException("test stop") }
                fail("Expected cancellation")
            } catch (_:CancellationException) {}
            val kept=repo.observe(LibraryKind.OVERLAYS).first();assertEquals(1,kept.size);assertTrue(repo.file(kept.single()).exists())
        } finally {repo.observe(LibraryKind.OVERLAYS).first().forEach {repo.remove(it.id)};db.close()}
    }
}
