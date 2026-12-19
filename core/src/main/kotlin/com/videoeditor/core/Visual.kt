package com.videoeditor.core

import kotlin.math.*

/** Non-text clips use the existing persisted style slot, including in compound snapshots. */
data class Visual(
    val width:Float=1f, val height:Float=1f, val x:Float=.5f, val y:Float=.5f,
    val mirror:Boolean=false, val key:Int=0, val strength:Float=.48f,
    val feather:Float=.18f, val spill:Float=.8f, val transition:String="None", val ms:Int=600, val matte:String="", val points:List<MotionPoint> = emptyList(), 
    val zoomStart:Int=100, val zoomEnd:Int=100
) {
    val hasZoom get()=zoomStart!=100 || zoomEnd!=100
    val left get()=(1-width)*x
    val top get()=(1-height)*y
    val cropped get()=width<1f || height<1f
    fun encode()=if(this==Visual()) "" else "V1|$width|$height|$x|$y|$mirror|$key|$strength|$feather|$spill|$transition|$ms|$matte" + (if(points.isEmpty() && !hasZoom) "" else "|" + points.joinToString(";"){ it.encode() }) + (if(!hasZoom) "" else "|0|$zoomStart|$zoomEnd")
    companion object {
        val names=listOf("None","Fade black","Flash","Zoom in","Zoom out","Punch","Shake","Spin left","Spin right","Slide left","Slide right","Slide up","Slide down","Whip left","Whip right","Shutter","Blinds","Iris","Glitch","Warm flash")
        fun parse(s:String):Visual {
            if(!s.startsWith("V1|")) return Visual()

            val a=s.split('|')
            // Older projects stored the increase as a signed percentage in field 14.
            val delta=a.getOrNull(14)?.toIntOrNull()?.coerceIn(-300,300) ?: 0
            fun scale(i:Int,fallback:Int)=a.getOrNull(i)?.toIntOrNull()?.coerceIn(1,400) ?: fallback
            fun num(i:Int,def:Float,min:Float=0f)=a.getOrNull(i)?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(min,1f) ?: def
            return Visual(num(1,1f,.1f),num(2,1f,.1f),num(3,.5f),num(4,.5f),a.getOrNull(5)=="true",
                a.getOrNull(6)?.toIntOrNull() ?: 0,num(7,.48f),num(8,.18f),num(9,.8f),
                a.getOrNull(10)?.takeIf { it in names } ?: "None",a.getOrNull(11)?.toIntOrNull()?.coerceIn(100,2000) ?: 600, a.getOrNull(12)?.takeIf { it.matches(Regex("[a-f0-9]{64}")) } ?: "", if(a.size>13)MotionPoint.read(a[13]) else emptyList(),
                scale(15,100-minOf(0,delta)),scale(16,100+maxOf(0,delta)))
        }
    }
}

data class CutPose(val scale:Float=1f,val dx:Float=0f,val dy:Float=0f,val angle:Float=0f,
                   val cover:String="",val amount:Float=0f)

class CutMotion(main:List<Clip>) {
    private data class Join(val time:Long,val half:Long,val name:String)
    private val joins=main.zipWithNext().mapNotNull { (a,b) ->
        val v=Visual.parse(a.style)
        if(v.transition=="None") null else Join(b.timelineStartMs,minOf(v.ms.toLong(),a.durationMs,b.durationMs)/2,v.transition)
    }.filter { it.half>0 }
    val enabled get()=joins.isNotEmpty()
    fun at(ms:Long):CutPose {
        val j=joins.firstOrNull{abs(ms-it.time)<it.half} ?: return CutPose()
        val t=(ms-j.time).toFloat()/j.half
        val f=1f-abs(t)
        val k=f*f*(3-2*f)
        val shift=if(t<0) k else -k
        return when(j.name) {
            "Zoom in" -> CutPose(1+.8f*k)
            "Zoom out" -> CutPose(1-.7f*k,cover="Fade black",amount=k)
            "Punch" -> CutPose(1+.45f*k,cover="Flash",amount=k*k*.65f)
            "Shake" -> CutPose(1+.22f*k,.07f*k*sin(t*19),.05f*k*cos(t*23))
            "Spin left","Spin right" -> CutPose(1+.65f*k,angle=shift*(if(j.name=="Spin left") -90 else 90))
            "Slide left" -> CutPose(dx=-shift)
            "Slide right" -> CutPose(dx=shift)
            "Slide up" -> CutPose(dy=-shift)
            "Slide down" -> CutPose(dy=shift)
            "Whip left","Whip right" -> CutPose(1+.7f*k,shift*(if(j.name=="Whip left") -.29f else .29f),angle=shift*8)
            "Glitch" -> CutPose(1+.22f*k,.09f*k*sin(42*t),cover=j.name,amount=k)
            else -> CutPose(cover=j.name,amount=k)
        }
    }
}
