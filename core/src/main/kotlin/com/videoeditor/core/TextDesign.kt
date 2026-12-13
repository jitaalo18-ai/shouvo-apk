package com.videoeditor.core

import kotlin.math.*

/** Versioned text design stored in the existing style field; legacy caption styles remain valid. */
data class TextDesign(
    val preset: String = "MODERN", val color: Int = -1, val texture: String = "SOLID",
    val entrance: String = "NONE", val exit: String = "NONE", val durationMs: Int = 500,
) {
    fun encode() = "TXT1|$preset|$color|$texture|$entrance|$exit|${durationMs.coerceIn(100, 2000)}"
    companion object {
        val presets = listOf("LIGHT", "MODERN", "BOLD", "SERIF", "MONO", "SIGNATURE", "POSTER", "BUBBLE", "OUTLINE", "NEON", "BOX", "PILL", "SHADOW", "GOLD", "SUNSET", "OCEAN", "NEWS", "BENGALI")
        val textures = listOf("SOLID", "GOLD", "SUNSET", "OCEAN", "STRIPES", "DOTS")
        val motions = listOf("NONE", "FADE", "ZOOM_IN", "ZOOM_OUT", "SLIDE_UP", "SLIDE_DOWN", "SLIDE_LEFT", "SLIDE_RIGHT", "POP", "SPIN")
        fun parse(value: String): TextDesign? {
            if (!value.startsWith("TXT1|")) return null
            val p = value.split('|')
            fun item(i: Int, allowed: List<String>, fallback: String) = p.getOrNull(i)?.takeIf { it in allowed } ?: fallback
            return TextDesign(item(1,presets,"MODERN"), p.getOrNull(2)?.toIntOrNull() ?: -1,
                item(3,textures,"SOLID"),item(4,motions,"NONE"),item(5,motions,"NONE"),
                (p.getOrNull(6)?.toIntOrNull() ?: 500).coerceIn(100,2000))
        }
    }
}

data class TextPose(val alpha: Float = 1f, val scale: Float = 1f, val x: Float = 0f, val y: Float = 0f, val rotation: Float = 0f)

object TextMotion {
    /** Coordinates are fractions of the frame. Pure timestamp evaluation supports seeking/export. */
    fun at(style: String, elapsedMs: Long, clipDurationMs: Long): TextPose {
        val d = TextDesign.parse(style) ?: return TextPose()
        if (clipDurationMs <= 0 || elapsedMs < 0 || elapsedMs >= clipDurationMs) return TextPose(alpha=0f)
        val length = min(d.durationMs.toLong(), (clipDurationMs / 2).coerceAtLeast(1))
        if (d.entrance != "NONE" && elapsedMs < length) return transition(d.entrance, elapsedMs.toFloat()/length, false)
        val remaining = clipDurationMs - elapsedMs
        if (d.exit != "NONE" && remaining < length) return transition(d.exit, remaining.toFloat()/length, true)
        return TextPose()
    }
    private fun transition(name: String, visible: Float, exiting: Boolean): TextPose {
        val t = visible.coerceIn(0f,1f)
        val e = 1f-(1f-t).pow(3)
        val a = t
        return when(name) {
            "FADE" -> TextPose(alpha=a)
            // Keep zoom readable even when the encoder composites a translucent texture.
            "ZOOM_IN" -> TextPose(alpha=e, scale=if(exiting) 1f+(1f-e)*.7f else .3f+.7f*e)
            "ZOOM_OUT" -> TextPose(alpha=e, scale=if(exiting) .3f+.7f*e else 1f+(1f-e)*.7f)
            "SLIDE_UP" -> TextPose(alpha=a,y=(if(exiting) -.15f else .15f)*(1-e))
            "SLIDE_DOWN" -> TextPose(alpha=a,y=(if(exiting) .15f else -.15f)*(1-e))
            "SLIDE_LEFT" -> TextPose(alpha=a,x=(if(exiting) -.2f else .2f)*(1-e))
            "SLIDE_RIGHT" -> TextPose(alpha=a,x=(if(exiting) .2f else -.2f)*(1-e))
            "POP" -> TextPose(alpha=a,scale=(.35f+.65f*e+.16f*sin(t*PI).toFloat()).coerceAtLeast(.1f))
            "SPIN" -> TextPose(alpha=a,scale=.5f+.5f*e,rotation=(if(exiting) 30f else -30f)*(1-e))
            else -> TextPose()
        }
    }
}
