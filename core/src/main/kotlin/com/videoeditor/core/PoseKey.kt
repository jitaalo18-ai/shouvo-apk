package com.videoeditor.core

/** Source time keeps animation aligned when a video is moved, trimmed or split. */
data class PoseKey(val ms:Long,val x:Float,val y:Float,val scale:Float,val rotation:Float) {
    companion object {
        fun decode(raw:String?) = raw.orEmpty().split(';').mapNotNull { entry ->
            val v=entry.split(',')
            if(v.size!=5) return@mapNotNull null
            val ms=v[0].toLongOrNull() ?: return@mapNotNull null
            val f=v.drop(1).map { it.toFloatOrNull()?.takeIf(Float::isFinite) ?: return@mapNotNull null }
            if(ms<0 || f[0] !in 0f..1f || f[1] !in 0f..1f || f[2]<=0f) null
            else PoseKey(ms,f[0],f[1],f[2],f[3])
        }.distinctBy { it.ms }.sortedBy { it.ms }
    }
}
fun Clip.poseAt(time:Long, keys:List<PoseKey> = Visual.parse(style).frames):Clip {
    if(keys.isEmpty()) return this
    val ms=timelineToSource(time)
    val right=keys.indexOfFirst { it.ms>=ms }.let { if(it<0) keys.lastIndex else it }
    val b=keys[right]
    val a=keys[maxOf(0,right-1)]
    val k=if(a==b) 0f else ((ms-a.ms).toFloat()/(b.ms-a.ms)).coerceIn(0f,1f)
    fun mix(x:Float,y:Float)=x+(y-x)*k
    return copy(posX=mix(a.x,b.x),posY=mix(a.y,b.y),scale=mix(a.scale,b.scale),
        rotation=a.rotation+((b.rotation-a.rotation+540f)%360f-180f)*k)
}

fun Clip.recordPose(time:Long, remove:Boolean=false):Clip {
    val v=Visual.parse(style)
    val ms=timelineToSource(time)
    val keys=v.frames.filterNot { it.ms==ms }.toMutableList()
    if(!remove) keys.add(PoseKey(ms,posX,posY,scale,rotation))
    return copy(style=v.copy(frames=keys.sortedBy { it.ms }).encode())
}
