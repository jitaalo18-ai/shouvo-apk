package com.videoeditor.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.videoeditor.app.data.*
import com.videoeditor.app.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class FavouritesUiTest {
    @get:Rule val rule=createComposeRule()
    @Test fun starSwitchSearchInsertAndUnstar() {
        val app=Fixtures.target.applicationContext as App
        val a=runBlocking{app.library.importItems(LibraryKind.VIDEO_FX,listOf(Fixtures.uri("portrait_test.mp4"))).single().also{app.library.rename(it.id,"Favourite UI alpha")}}
        val b=runBlocking{app.library.importItems(LibraryKind.TRENDING,listOf(Fixtures.uri("portrait_test.mp4"))).single().also{app.library.rename(it.id,"Favourite UI beta")}}
        var inserted:Long?=null
        try {
            rule.setContent{AppTheme{
                var kind by remember{mutableStateOf(LibraryKind.VIDEO_FX)}
                LibraryDialog(app,kind,{}, {}, {inserted=it.id},onKindChange={kind=it})
            }}
            rule.onNodeWithText("Search by name").performTextInput("Favourite UI alpha")
            rule.waitUntil(10000){rule.onAllNodesWithTag("favourite_${a.id}").fetchSemanticsNodes().isNotEmpty()}
            rule.onNodeWithTag("favourite_${a.id}").performClick()
            rule.onNodeWithTag("libraryTab_TRENDING").performClick()
            rule.onNodeWithText("Search by name").performTextInput("Favourite UI beta")
            rule.waitUntil(10000){rule.onAllNodesWithTag("favourite_${b.id}").fetchSemanticsNodes().isNotEmpty()}
            rule.onNodeWithTag("favourite_${b.id}").performClick()
            rule.onNodeWithTag("libraryTab_FAVOURITES").performClick()
            rule.waitUntil(10000){rule.onAllNodesWithText("Favourite UI alpha").fetchSemanticsNodes().isNotEmpty()&&rule.onAllNodesWithText("Favourite UI beta").fetchSemanticsNodes().isNotEmpty()}
            Shots.take("video_fx_favourites")
            rule.onNodeWithText("Search by name").performTextInput("Favourite UI alpha")
            rule.onNodeWithContentDescription("Play preview").performClick()
            rule.onNodeWithContentDescription("Stop preview").performClick()
            rule.onNodeWithContentDescription("Insert Favourite UI alpha").performClick()
            assertEquals(a.id,inserted)
            rule.onNodeWithTag("favourite_${a.id}").performClick()
            rule.waitUntil(10000){rule.onAllNodesWithTag("favourite_${a.id}").fetchSemanticsNodes().isEmpty()}
            assertTrue(app.library.file(a).exists())
            rule.onNodeWithTag("libraryTab_VIDEO_FX").performClick()
            rule.onNodeWithText("Search by name").performTextInput("Favourite UI alpha")
            rule.waitUntil(10000){rule.onAllNodesWithTag("favourite_${a.id}").fetchSemanticsNodes().isNotEmpty()}
            rule.onNodeWithContentDescription("Add to favourites").assertExists()
        } finally {runBlocking{app.library.remove(a.id);app.library.remove(b.id)}}
    }
}
