package com.videoeditor.core

import org.junit.Assert.*
import org.junit.Test

class SceneDuckTests {
    private val overlay = Clip("ov",Track.OVERLAY,MediaKind.VIDEO,"test",
        sourceDurationMs=5000,sourceStartMs=1200,sourceEndMs=3200,timelineStartMs=500,
        hasAudio=true,layer=2,selected=true,audio=AudioFx(fadeInMs=80,fadeOutMs=140,duckMain=true))

    @Test fun trimmedOverlayKeepsDurationAndEdges() {
        val before=Timeline(listOf(overlay))
        var n=0
        val after=TimelineOps.splitScenes(before,"ov",listOf(10L,1250L,1900L,1900L,2500L,3600L)){"new${n++}"}.timeline
        assertEquals(listOf(500L,1200L,1800L),after.clips.map{it.timelineStartMs})
        assertEquals(2500L,after.clips.last().timelineEndMs)
        assertTrue(after.clips.all{it.layer==2 && it.audio.duckMain})
        assertEquals(listOf(80L,0L,0L),after.clips.map{it.audio.fadeInMs})
        assertEquals(listOf(0L,0L,140L),after.clips.map{it.audio.fadeOutMs})
        assertEquals(1,after.clips.count{it.selected})
        assertEquals(DuckPlan.windows(before.clips),DuckPlan.windows(after.clips))
    }

    @Test fun flashAndSlowChangesAreNotCuts() {
        val detector=SceneDetector()
        val levels=listOf(40,42,43,245,43,44,45,48,49,52,145,146,144,142,140)
        levels.forEachIndexed { i,value->detector.frame(i*40L,intArrayOf(value)) }
        assertEquals(listOf(400L),detector.cuts)
    }

    @Test fun mutedAndOverlappingOverlaysAcrossMainCuts() {
        assertFalse(AudioFx.decode("1.0,0,0,0,0,1").duckMain)
        assertEquals(overlay.audio,AudioFx.decode(overlay.audio.encode()))
        val muted=overlay.copy(audio=overlay.audio.copy(volume=0f))
        assertTrue(DuckPlan.windows(listOf(muted,overlay.copy(hasAudio=false))).isEmpty())
        val main=overlay.copy(track=Track.MAIN,timelineStartMs=2000)
        val windows=DuckPlan.windows(listOf(overlay,overlay.copy(timelineStartMs=1300)))
        val plan=DuckPlan.forClip(main,windows)
        assertEquals(0.2f,plan.gain(0),0.001f)
        assertEquals(0.2f,plan.gain(1200000),0.001f)
        assertEquals(0.6f,plan.gain(1410000),0.001f)
        assertEquals(1f,plan.gain(1600000),0.001f)
    }
}
