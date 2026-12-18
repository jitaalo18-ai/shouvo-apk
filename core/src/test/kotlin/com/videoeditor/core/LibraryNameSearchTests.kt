package com.videoeditor.core

import org.junit.Assert.*
import org.junit.Test

class LibraryNameSearchTests {
    private val names = listOf(
        LibrarySearchName(1, "Wash"),
        LibrarySearchName(2, "Whoosh - Fast Transition.wav"),
        LibrarySearchName(3, "FA Impact"),
        LibrarySearchName(4, "Far Away Chill Music"),
        LibrarySearchName(5, "Falcon_B-Roll 01.mp4"),
        LibrarySearchName(6, "নদীর দৃশ্য"),
        LibrarySearchName(7, "Wash"),
        LibrarySearchName(8, "Space ambience"),
    )

    @Test fun exactAndPartialAreRankedAheadOfFuzzy() {
        val result = LibraryNameSearch.rankedIds("wash", names)
        assertEquals(listOf(1L,7L), result.take(2))
        assertTrue(result.contains(2L))
        assertEquals(3L, LibraryNameSearch.rankedIds("FA impact", names).first())
        assertTrue(LibraryNameSearch.rankedIds("fa", names).containsAll(listOf(3L,4L,5L)))
        assertEquals(5L, LibraryNameSearch.rankedIds("b-roll", names).first())
    }

    @Test fun typoInFilenameWordAndExtension() {
        assertEquals(1L, LibraryNameSearch.rankedIds("wsh", names).first())
        assertEquals(5L, LibraryNameSearch.rankedIds("flacon", names).first())
        assertEquals(1L, LibraryNameSearch.rankedIds("wash.wav", names).first())
        assertEquals(5L, LibraryNameSearch.rankedIds("Falcon_B-Roll 01.mp4", names).first())
    }

    @Test fun unicodeAndCommonPhoneticQueries() {
        assertEquals(6L, LibraryNameSearch.rankedIds("নদীর", names).first())
        assertTrue(LibraryNameSearch.rankedIds("ওয়াশ", names).containsAll(listOf(1L,2L,7L)))
        assertTrue(LibraryNameSearch.rankedIds("ফা", names).contains(3L))
    }

    @Test fun duplicateNamesRemainSeparateAndNoIrrelevantResults() {
        assertEquals(listOf(1L,7L), LibraryNameSearch.rankedIds("wash", names).filter {it == 1L || it == 7L})
        assertTrue(LibraryNameSearch.rankedIds("zzzzzzzz", names).isEmpty())
        assertTrue(LibraryNameSearch.rankedIds("  ", names).isEmpty())
    }
}
