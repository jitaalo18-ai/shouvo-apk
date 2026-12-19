package com.videoeditor.core

import kotlin.math.abs

data class MotionPoint(val ms:Long,val x:Float,val y:Float,val scale:Float,val angle:Float) {
    fun encode()="$ms,$x,$y,$scale,$angle"
    companion object {
        fun read(raw:String?)=raw.orEmpty().split(';').mapNotNull { line ->
            val p=line.split(',')
            val ms=p.first().toLongOrNull() ?: return@mapNotNull null
            val a=p.drop(1).mapNotNull { it.toFloatOrNull()?.takeIf { n -> n.isFinite() } }
            if(a.size!=4 || a[2]<=0f) null else MotionPoint(ms,a[0],a[1],a[2],a[3])
        }.distinctBy { it.ms }.sortedBy { it.ms }
    }
}

object ClipTools {
    // Relative scale runs across the current cut. Pan and rotation remain independent.
    fun zoomFactor(c:Clip,time:Long,percent:Int):Float {
        val f=((time-c.timelineStartMs).toFloat()/(c.durationMs-1).coerceAtLeast(1)).coerceIn(0f,1f)
        return 1f+abs(percent)*.01f*(if(percent<0) 1f-f else f)
    }
    fun rendered(c:Clip,time:Long,v:Visual=Visual.parse(c.style)):Clip {
        val base=pose(c,time,v.points)
        return if(v.zoomPercent==0)base else base.copy(scale=base.scale*zoomFactor(c,time,v.zoomPercent))
    }

    fun pose(c:Clip,time:Long,points:List<MotionPoint> = Visual.parse(c.style).points):Clip {
        if(points.isEmpty()) return c
        val ms=c.timelineToSource(time)
        val i=points.indexOfFirst { it.ms>=ms }.let { if(it<0) points.lastIndex else it }
        val b=points[i]
        val a=points[maxOf(0,i-1)]
        val f=if(a.ms==b.ms) 1f else ((ms-a.ms).toFloat()/(b.ms-a.ms)).coerceIn(0f,1f)
        fun mix(x:Float,y:Float)=x+(y-x)*f
        val delta=((b.angle-a.angle+540f)%360f)-180f
        return c.copy(posX=mix(a.x,b.x),posY=mix(a.y,b.y),scale=mix(a.scale,b.scale),
            rotation=if(f==1f)b.angle else a.angle+delta*f)
    }

    fun near(c:Clip,time:Long)=Visual.parse(c.style).points.firstOrNull {
        it.ms in c.sourceStartMs until c.sourceEndMs && abs(it.ms-c.timelineToSource(time))<=25
    }

    fun record(c:Clip,time:Long,toggle:Boolean):Clip {
        val v=Visual.parse(c.style)
        if(!c.contains(time) || (!toggle && v.points.isEmpty()))return c
        val old=near(c,time)
        val p=if(toggle)pose(c,time,v.points) else c
        val points=v.points.filterNot { it==old }.toMutableList()
        if(!toggle || old==null)
            points.add(MotionPoint(old?.ms ?: c.timelineToSource(time),p.posX,p.posY,p.scale,p.rotation))
        return p.copy(style=v.copy(points=points.sortedBy { it.ms }).encode())
    }

    /** Edits exactly one existing source-relative keyframe, never another nearby point. */
    fun adjustKeyframe(c: Clip, sourceMs: Long, dx: Float, dy: Float): Clip {
        if (c.kind != MediaKind.VIDEO && c.kind != MediaKind.IMAGE) return c
        if (sourceMs !in c.sourceStartMs until c.sourceEndMs || !dx.isFinite() || !dy.isFinite()) return c
        val v = Visual.parse(c.style)
        val point = v.points.firstOrNull { it.ms == sourceMs } ?: return c
        val next = point.copy(x=(point.x+dx).coerceIn(0f,1f), y=(point.y+dy).coerceIn(0f,1f))
        if (next == point) return c
        return c.copy(posX=next.x, posY=next.y, scale=next.scale, rotation=next.angle,
            style=v.copy(points=v.points.map { if (it.ms==sourceMs) next else it }).encode())
    }

    fun mute(c:Clip):Clip {
        if(!c.isAudible)return c
        val a=c.audio
        return c.copy(audio=if(a.volume==0f)a.copy(volume=a.restoreVolume,restoreVolume=1f)
            else a.copy(volume=0f,restoreVolume=a.volume))
    }

    fun extract(t:Timeline,id:String):Timeline {
        val c=t.selected ?: return t
        if(!c.isAudible || c.kind!=MediaKind.VIDEO)return t
        val sound=if(c.audio.volume==0f)mute(c) else c
        val track=sound.copy(id=id,track=Track.SFX,kind=MediaKind.AUDIO,name="Audio • "+c.name,
            style="",audio=sound.audio.copy(duckMain=false),selected=false)
        val muted=if(c.audio.volume==0f)c else mute(c)
        return TimelineOps.addClip(Timeline(t.clips.map { if(it.id==c.id) muted else it }),track)
    }
}

// Virtual image sources are rebased to zero when trimmed. Carry their key times with them.
internal fun Clip.rebaseImage(offset:Long):Clip {
    if(kind!=MediaKind.IMAGE || offset==0L)return this
    val v=Visual.parse(style)
    if(v.points.isEmpty())return this
    return copy(style=v.copy(points=v.points.map { it.copy(ms=it.ms-offset) }).encode())
}
