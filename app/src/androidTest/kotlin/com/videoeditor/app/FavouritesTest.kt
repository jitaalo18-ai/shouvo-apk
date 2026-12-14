package com.videoeditor.app

import androidx.room.Room
import com.videoeditor.app.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class FavouritesTest {
    @Test fun favouritesPersistWithoutCopyingAndRemovalKeepsSource() = runBlocking {
        val ctx=Fixtures.target
        val name="favourites_test.db"
        ctx.deleteDatabase(name)
        var db=Room.databaseBuilder(ctx,AppDatabase::class.java,name).build()
        var repo=LibraryRepository(ctx,db)
        val video=repo.importItems(LibraryKind.VIDEO_FX,listOf(Fixtures.uri("portrait_test.mp4"))).single()
        val trending=repo.importItems(LibraryKind.TRENDING,listOf(Fixtures.uri("portrait_test.mp4"))).single()
        try {
            repo.toggleFavourite(video.id);repo.toggleFavourite(trending.id)
            repo.setRecent(video.id,true)
            assertEquals(setOf(video.id,trending.id),repo.observeVideoFavourites().first().map{it.id}.toSet())
            db.close()
            db=Room.databaseBuilder(ctx,AppDatabase::class.java,name).build()
            repo=LibraryRepository(ctx,db)
            assertTrue(repo.observe(LibraryKind.VIDEO_FX).first().single().recent)
            assertFalse(repo.observe(LibraryKind.TRENDING).first().single().recent)
            Report.note("Recent persists after database reopen; no duplicate video")
            assertEquals(2,repo.observeVideoFavourites().first().size)
            assertEquals(1,repo.observe(LibraryKind.VIDEO_FX).first().size)
            repo.rename(video.id,"Renamed favourite")
            assertEquals("Renamed favourite",repo.observeVideoFavourites().first().first{it.id==video.id}.name)
            repo.toggleFavourite(video.id)
            assertTrue(repo.file(video).exists())
            assertEquals(listOf(trending.id),repo.observeVideoFavourites().first().map{it.id})
            repo.remove(trending.id)
            assertTrue(repo.observeVideoFavourites().first().isEmpty())
        } finally {repo.remove(video.id);repo.remove(trending.id);db.close();ctx.deleteDatabase(name)}
    }
}
