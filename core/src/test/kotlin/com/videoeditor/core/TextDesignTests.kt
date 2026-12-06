package com.videoeditor.core
import org.junit.Assert.*
import org.junit.Test

class TextDesignTests {
    @Test fun settingsRoundTripAndLegacyStyleSurvives() {
        val d=TextDesign("BENGALI",-256,"DOTS","ZOOM_IN","SLIDE_LEFT",1000)
        assertEquals(d,TextDesign.parse(d.encode()))
        assertNull(TextDesign.parse("KARAOKE"))
        assertEquals(TextDesign(),TextDesign.parse("TXT1|bad|oops|bad|bad|bad|oops"))
    }
    @Test fun motionsAreDeterministicBoundedAndShortClipsDoNotOverlap() {
        for(m in TextDesign.motions) {
            val style=TextDesign(entrance=m,exit=m,durationMs=2000).encode()
            for(t in 0L..500L) {
                val p=TextMotion.at(style,t,500)
                assertTrue(p.alpha in 0f..1f);assertTrue(p.scale in .1f..2f)
                assertEquals(p,TextMotion.at(style,t,500))
            }
            assertEquals(TextPose(),TextMotion.at(style,250,500))
            assertEquals(0f,TextMotion.at(style,500,500).alpha,0f)
        }
    }
    @Test fun zoomDirectionsAndStaticMiddle() {
        val s=TextDesign(entrance="ZOOM_IN",exit="ZOOM_OUT").encode()
        assertTrue(TextMotion.at(s,100,3000).scale<1)
        assertEquals(TextPose(),TextMotion.at(s,1500,3000))
        assertTrue(TextMotion.at(s,2900,3000).scale<1)
    }
}
