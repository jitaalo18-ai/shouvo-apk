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

/** Test APK only: real ContentResolver tree URIs, nested/cyclic folders and unreadable entries. */
class FolderTestProvider : ContentProvider() {
    // Simulates document-tree rows in the test APK without the system-only MANAGE_DOCUMENTS permission.
    override fun query(uri:Uri, projection:Array<out String>?, selection:String?, selectionArgs:Array<out String>?, sortOrder:String?):Cursor {
        val id=DocumentsContract.getDocumentId(uri)
        return if(uri.lastPathSegment=="children") queryChildDocuments(id,projection,sortOrder) else queryDocument(id,projection)
    }
    override fun getType(uri:Uri):String = mime(DocumentsContract.getDocumentId(uri))
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor = openDocument(DocumentsContract.getDocumentId(uri),mode,null)
    override fun insert(uri:Uri,values:ContentValues?):Uri? = throw UnsupportedOperationException()
    override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?):Int = throw UnsupportedOperationException()
    override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?):Int = throw UnsupportedOperationException()
    private val root get() = File(context!!.filesDir, "folder_fixture")
    override fun onCreate(): Boolean { reset(); return true }
    private fun reset() {
        root.mkdirs()
        for (name in listOf("image_test.png", "portrait_test.mp4")) context!!.assets.open(name).use { input -> File(root,name).outputStream().use { input.copyTo(it) } }
        val samples=8000
        val b=ByteBuffer.allocate(44+samples*2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()); b.putInt(36+samples*2); b.put("WAVEfmt ".toByteArray()); b.putInt(16)
        b.putShort(1.toShort()); b.putShort(1.toShort()); b.putInt(8000); b.putInt(16000); b.putShort(2.toShort()); b.putShort(16.toShort())
        b.put("data".toByteArray()); b.putInt(samples*2)
        repeat(samples) { b.putShort((kotlin.math.sin(it*0.3)*5000).toInt().toShort()) }
        File(root,"sound.wav").writeBytes(b.array()); File(root,"bad.mp4").writeText("invalid")
    }
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method=="reset") {reset();return Bundle()}
        if (method=="remove_sources") {root.deleteRecursively();return Bundle()}
        return super.call(method,arg,extras)
    }
    private fun mime(id:String) = when {
        id in listOf("root","nested","denied","empty","bulk") -> DocumentsContract.Document.MIME_TYPE_DIR
        id.startsWith("image") -> "image/png"
        id=="sound" -> "audio/wav"
        id=="text" -> "text/plain"
        else -> "video/mp4"
    }
    private fun name(id:String) = when { id.startsWith("image") -> "$id.png"; id=="sound" -> "sound.wav"; id=="text" -> "notes.txt"; else -> "$id.mp4" }
    private fun rows(ids:List<String>, projection:Array<out String>?): Cursor {
        val cols=projection ?: arrayOf("document_id","_display_name","mime_type","_size","flags")
        return MatrixCursor(cols).apply { for(id in ids) addRow(cols.map { c -> when(c) {
            "document_id" -> id; "_display_name" -> name(id); "mime_type" -> mime(id); "flags" -> 0; "_size" -> 0L; else -> null
        } }.toTypedArray()) }
    }
    fun queryRoots(projection:Array<out String>?):Cursor = MatrixCursor(projection ?: arrayOf("root_id","document_id","title","flags"))
    fun queryDocument(documentId:String, projection:Array<out String>?):Cursor = rows(listOf(documentId),projection)
    fun queryChildDocuments(parentDocumentId:String, projection:Array<out String>?, sortOrder:String?):Cursor {
        if(parentDocumentId=="denied") throw SecurityException("Fixture denied")
        return rows(when(parentDocumentId) {
            "root" -> listOf("image1","image2","image3","video","sound","text","bad","nested","denied","image1")
            "nested" -> listOf("image4","root")
            "bulk" -> (1..55).map { "image$it" }
            else -> emptyList()
        },projection)
    }
    fun isChildDocument(parentDocumentId:String, documentId:String) = true
    fun openDocument(documentId:String, mode:String, signal:CancellationSignal?):ParcelFileDescriptor {
        val file=File(root,when {documentId.startsWith("image") -> "image_test.png";documentId=="video" -> "portrait_test.mp4";documentId=="sound" -> "sound.wav";else -> "bad.mp4"})
        return ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)
    }
}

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
