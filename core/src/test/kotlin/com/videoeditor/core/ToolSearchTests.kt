package com.videoeditor.core

import org.junit.Assert.*
import org.junit.Test

class ToolSearchTests {
    @Test fun exactAndAliases() {
        assertEquals(EditorTool.REMOVE_BG, ToolSearch.suggestions("remove BG").first())
        assertEquals(EditorTool.VIDEO_FX, ToolSearch.suggestions("VIDEO effects").first())
        assertEquals(EditorTool.SOUND_FX, ToolSearch.suggestions("sound effect").first())
        assertEquals(EditorTool.BG_MUSIC, ToolSearch.suggestions("background music").first())
        assertEquals(EditorTool.BG_MUSIC, ToolSearch.suggestions("ব্যাকগ্রাউন্ড মিউজিক").first())
    }

    @Test fun typoSuggestions() {
        assertEquals(EditorTool.VIDEO_FX, ToolSearch.suggestions("vidoe efect").first())
        assertEquals(EditorTool.SOUND_FX, ToolSearch.suggestions("soud efect").first())
        assertEquals(EditorTool.BG_MUSIC, ToolSearch.suggestions("backgrond music").first())
        assertEquals(EditorTool.REMOVE_BG, ToolSearch.suggestions("remvoe bg").first())
    }

    @Test fun emptyPrefixAndUnrelated() {
        assertEquals(EditorTool.entries.size, ToolSearch.suggestions("  ").size)
        assertTrue(ToolSearch.suggestions("vid").contains(EditorTool.VIDEO_FX))
        assertTrue(ToolSearch.suggestions("zzzzzzzzzzzz").isEmpty())
        assertEquals(ToolSearch.suggestions("video").distinct().size, ToolSearch.suggestions("video").size)
    }

    @Test fun insertTrimmedSourceKeepsFadesAndOtherTracks() {
        val main=Clip("main",Track.MAIN,MediaKind.VIDEO,"a",sourceDurationMs=15000,
            sourceStartMs=1000,sourceEndMs=11000,timelineStartMs=0,hasAudio=true,
            audio=AudioFx(fadeInMs=400,fadeOutMs=600))
        val sound=main.copy(id="sound",track=Track.SFX,kind=MediaKind.AUDIO,timelineStartMs=500)
        val incoming=main.copy(id="inserted",sourceUri="b",sourceStartMs=0,sourceEndMs=3000,audio=AudioFx.NONE)
        val t=Timeline(listOf(main,sound))
        val out=TimelineOps.insertMainAt(t,4000,incoming){"right"}
        assertEquals(listOf("main","inserted","right"),out.main.map{it.id})
        assertEquals(listOf(0L,4000L,7000L),out.main.map{it.timelineStartMs})
        assertEquals(listOf(1000L,0L,5000L),out.main.map{it.sourceStartMs})
        assertEquals(listOf(5000L,3000L,11000L),out.main.map{it.sourceEndMs})
        assertEquals(13000L,out.durationMs)
        assertEquals(sound,out.byId("sound"))
        assertEquals(0L,out.main[0].audio.fadeOutMs)
        assertEquals(0L,out.main[2].audio.fadeInMs)
        assertEquals(400L,out.main[0].audio.fadeInMs)
        assertEquals(600L,out.main[2].audio.fadeOutMs)
    }

    @Test fun insertAtInternalBoundaryDoesNotMakeEmptyPieces() {
        val a=Clip("a",Track.MAIN,MediaKind.VIDEO,"a",sourceDurationMs=2000,sourceStartMs=0,sourceEndMs=2000,timelineStartMs=0,hasAudio=false)
        val b=a.copy(id="b",timelineStartMs=2000)
        val incoming=a.copy(id="c")
        val result=TimelineOps.insertMainAt(Timeline(listOf(a,b)),2000,incoming){"should-not-split"}
        assertEquals(listOf("a","c","b"),result.main.map{it.id})
        assertTrue(result.main.all{it.durationMs>0})
    }
}
