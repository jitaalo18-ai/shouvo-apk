package com.videoeditor.core

import org.junit.Assert.*
import org.junit.Test

class ClipToolsTests {
    private val c=Clip("v",Track.OVERLAY,MediaKind.VIDEO,"test",sourceDurationMs=9000,sourceStartMs=1000,
        sourceEndMs=5000,timelineStartMs=500,hasAudio=true,selected=true,audio=AudioFx(volume=.65f))
    @Test fun muteAndPersist(){
        val m=ClipTools.mute(c)
        assertEquals(0f,m.audio.volume)
        assertEquals(c,ClipTools.mute(m.copy(audio=AudioFx.decode(m.audio.encode()))))
        assertEquals(AudioFx.NONE,AudioFx.decode(""))
    }
    @Test fun detach(){
        val t=ClipTools.extract(Timeline(listOf(c)),"a")
        val a=t.track(Track.SFX).single()
        assertEquals(0f,t.selected!!.audio.volume)
        assertEquals(c.audio,a.audio)
        assertEquals(c.timelineStartMs,a.timelineStartMs)
        assertEquals(c.sourceStartMs,a.sourceStartMs)
        assertEquals(c.sourceEndMs,a.sourceEndMs)
        assertEquals(c.sourceUri,a.sourceUri)
        assertEquals(MediaKind.AUDIO,a.kind)
        val silent=Timeline(listOf(c.copy(hasAudio=false)))
        assertEquals(silent,ClipTools.extract(silent,"a"))
    }
    @Test fun interpolateSplitAndDelete(){
        val a=ClipTools.record(c.copy(rotation=170f),500,true)
        val b=ClipTools.record(a.copy(posX=1f,scale=.8f,rotation=-170f),2500,false)
        assertEquals(b.style,Visual.parse(b.style).encode())
        val mid=ClipTools.pose(b,1500)
        assertEquals(.75f,mid.posX,.001f)
        assertEquals(.6f,mid.scale,.001f)
        assertEquals(180f,mid.rotation,.001f)
        val right=TimelineOps.split(Timeline(listOf(b)),b.id,1500){"right"}.timeline.byId("right")!!
        assertEquals(mid.posX,ClipTools.pose(right,1500).posX)
        assertEquals(1,Visual.parse(ClipTools.record(b,2500,true).style).points.size)
    }
}
