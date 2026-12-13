package com.videoeditor.app.media

import android.graphics.*
import androidx.media3.effect.BitmapOverlay
import com.videoeditor.core.*
import kotlin.math.*

fun drawCover(c:Canvas,w:Float,h:Float,p:CutPose) {
    val f=p.amount
    if(f<=0f) return
    val brush=Paint(Paint.ANTI_ALIAS_FLAG)
    when(p.cover){
        "Shutter" -> {
            c.drawRect(0f,0f,w,h*f/2,brush)
            c.drawRect(0f,h-h*f/2,w,h,brush)
        }
        "Blinds" -> repeat(10) { c.drawRect(w*it/10,0f,w*(it+f)/10,h,brush) }
        "Iris" -> {
            brush.style=Paint.Style.STROKE
            val r=hypot(w,h)/2
            brush.strokeWidth=r*f
            c.drawCircle(w/2,h/2,r*(1-f/2),brush)
        }
        "Glitch" -> repeat(12) {
            brush.color=if(it%2==0) Color.CYAN else Color.MAGENTA
            brush.alpha=(f*145).toInt()
            c.drawRect(0f,h*it/12,w*f,h*(it+.42f)/12,brush)
        }
        else -> {
            brush.color=when(p.cover){"Flash"->Color.WHITE;"Warm flash"->0xffffb569.toInt();else->Color.BLACK}
            brush.alpha=(255*f).roundToInt()
            c.drawRect(0f,0f,w,h,brush)
        }
    }
}

class CutLayer(val motion:CutMotion,val w:Int,val h:Int):BitmapOverlay(){
    private val blank=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888)
    private val frame by lazy { Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888) }
    override fun getBitmap(presentationTimeUs:Long):Bitmap {
        val p=motion.at(presentationTimeUs/1000)
        if(p.amount<=0f)return blank
        frame.eraseColor(Color.TRANSPARENT)
        drawCover(Canvas(frame),w.toFloat(),h.toFloat(),p)
        return frame
    }
}

/** Apply crop before mirror. Keep original alpha, and despill only close to the matte. */
class OverlayRenderer(private val v:Visual) {
    private var pixels=IntArray(0)
    private var cached:Bitmap?=null
    fun render(src:Bitmap,w:Int,h:Int,mask:Bitmap?=null):Bitmap {
        val out=cached?.takeIf { it.width==w && it.height==h } ?: Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).also { cached=it }
        out.eraseColor(Color.TRANSPARENT)
        val canvas=Canvas(out)
        if(v.mirror) canvas.scale(-1f,1f,w/2f,h/2f)
        val rect=RectF(-w*v.left/v.width,-h*v.top/v.height,w*(1-v.left)/v.width,h*(1-v.top)/v.height)
        canvas.drawBitmap(src,null,rect,Paint(Paint.FILTER_BITMAP_FLAG))
        if(mask!=null)canvas.drawBitmap(mask,null,rect,Paint(Paint.FILTER_BITMAP_FLAG).apply {
            xfermode=PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        })
        if(v.key==0)return out
        if(pixels.size<w*h)pixels=IntArray(w*h)
        out.getPixels(pixels,0,w,0,0,w,h)
        val kr=Color.red(v.key);val kg=Color.green(v.key);val kb=Color.blue(v.key)
        val norm=maxOf(kr,kg,kb,32).toFloat()
        val red=kr/norm;val green=kg/norm;val blue=kb/norm
        val threshold=v.strength*.95f
        val soft=.02f+v.feather*.7f
        for(i in 0 until w*h){
            val col=pixels[i]
            var r=Color.red(col);var g=Color.green(col);var b=Color.blue(col)
            val d=maxOf(r,g,b,32).toFloat()
            val dr=r/d-red;val dg=g/d-green;val db=b/d-blue
            val distance=sqrt(dr*dr+dg*dg+db*db)
            val t=((distance-threshold)/soft).coerceIn(0f,1f)
            if(t==0f){pixels[i]=0;continue}
            val a=t*t*(3-2*t)
            val amount=v.spill*((threshold+soft+.35f-distance)/.35f).coerceIn(0f,1f)
            if(kg>max(kr,kb))g-=(max(0,g-max(r,b))*amount).toInt()
            if(kb>max(kr,kg))b-=(max(0,b-max(r,g))*amount).toInt()
            if(kr>max(kg,kb))r-=(max(0,r-max(g,b))*amount).toInt()
            pixels[i]=Color.argb((Color.alpha(col)*a).roundToInt(),r,g,b)
        }
        out.setPixels(pixels,0,w,0,0,w,h)
        return out
    }
}
