package com.videoeditor.app.captions

import android.content.Context
import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.videoeditor.core.TextDesign
import kotlin.math.ceil

/** Full strings go through Android shaping; no character-by-character slicing of Bengali. */
object DesignedTextRenderer {
    private var bengali: Typeface = Typeface.DEFAULT
    private var bubble: Typeface = Typeface.DEFAULT_BOLD
    fun initialize(context: Context) {
        bengali = Typeface.Builder(context.assets,"fonts/NotoSansBengali.ttf").build()
        bubble = Typeface.createFromAsset(context.assets,"fonts/LilitaOne-Regular.ttf")
    }
    fun draw(text: String, d: TextDesign, size: Float, frameW: Int, frameH: Int): Bitmap {
        val px = ((size.takeIf { it.isFinite() } ?: .07f) * frameH).coerceIn(6f, (frameH*.14f).coerceAtLeast(6f))
        val bn = text.any { it in '\u0980'..'\u09ff' }
        val normal = d.preset in listOf("LIGHT","MONO","SIGNATURE")
        val face = if(bn || d.preset=="BENGALI") bengali else when(d.preset) {
            "SERIF","POSTER" -> Typeface.SERIF
            "MONO" -> Typeface.MONOSPACE
            "SIGNATURE" -> Typeface.create("cursive",Typeface.NORMAL)
            "BUBBLE" -> bubble
            "BOLD" -> Typeface.create("sans-serif-condensed",Typeface.BOLD)
            "LIGHT" -> Typeface.create("sans-serif-light",Typeface.NORMAL)
            else -> Typeface.SANS_SERIF
        }
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize=px; typeface=Typeface.create(face,if(normal) Typeface.NORMAL else Typeface.BOLD); color=d.color
        }
        val maxW = (frameW*.84f).toInt().coerceAtLeast(10)
        val width = ceil(StaticLayout.getDesiredWidth(text,paint).toDouble()).toInt().coerceIn(1,maxW)
        val layout = StaticLayout.Builder.obtain(text,0,text.length,paint,width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(true).setLineSpacing(0f,1.08f)
            .setMaxLines(12).setEllipsize(TextUtils.TruncateAt.END).build()
        val pad=px*.5f
        val w=(width+2*pad).toInt().coerceAtLeast(2)
        val h=(layout.height+2*pad).toInt().coerceAtLeast(2)
        val bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        val c=Canvas(bmp)
        if(d.preset in listOf("BOX","PILL","NEWS")) {
            val bg=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=if(d.preset=="NEWS") Color.rgb(170,20,35) else 0xDD101114.toInt() }
            val radius=if(d.preset=="PILL") px else px*.15f
            c.drawRoundRect(0f,0f,w.toFloat(),h.toFloat(),radius,radius,bg)
        }
        c.translate(pad,pad)
        if(d.preset in listOf("OUTLINE","POSTER","BUBBLE","NEWS")) {
            paint.style=Paint.Style.STROKE;paint.strokeJoin=Paint.Join.ROUND;paint.strokeWidth=px*.10f;paint.color=Color.BLACK
            layout.draw(c);paint.style=Paint.Style.FILL;paint.color=d.color
        }
        if(d.preset=="NEON") paint.setShadowLayer(px*.22f,0f,0f,Color.CYAN)
        if(d.preset=="SHADOW") paint.setShadowLayer(px*.08f,px*.07f,px*.09f,Color.BLACK)
        val texture=d.texture
        paint.shader=when(texture) {
            "GOLD" -> LinearGradient(0f,0f,0f,px*1.4f,intArrayOf(0xFFFFF2A6.toInt(),0xFFB67813.toInt(),0xFFFFD865.toInt()),null,Shader.TileMode.MIRROR)
            "SUNSET" -> LinearGradient(0f,0f,width.toFloat(),px,intArrayOf(0xFFFFCB55.toInt(),0xFFFF4D85.toInt(),0xFF9367FF.toInt()),null,Shader.TileMode.CLAMP)
            "OCEAN" -> LinearGradient(0f,0f,width.toFloat(),px,0xFF50F4DF.toInt(),0xFF4477FF.toInt(),Shader.TileMode.CLAMP)
            "STRIPES","DOTS" -> {
                val tileSize=(px*.35f).toInt().coerceAtLeast(4)
                val edge=tileSize.toFloat()
                val tile=Bitmap.createBitmap(tileSize,tileSize,Bitmap.Config.ARGB_8888)
                val tc=Canvas(tile);tc.drawColor(d.color)
                val p=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=0x99000000.toInt();strokeWidth=edge*.25f }
                if(texture=="DOTS") tc.drawCircle(edge*.5f,edge*.5f,edge/6f,p) else tc.drawLine(0f,edge,edge,0f,p)
                BitmapShader(tile,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT)
            }
            else -> null
        }
        layout.draw(c)
        return bmp
    }
}
