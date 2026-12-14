package com.videoeditor.app.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import com.videoeditor.app.media.MatteReader
import com.videoeditor.app.media.SubjectMasks
import com.videoeditor.core.Clip
import com.videoeditor.core.MediaKind
import com.videoeditor.core.Visual
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@Composable
fun Modifier.subjectMask(ctl:EditorController,c:Clip,v:Visual):Modifier {
    if(v.matte.isEmpty())return this
    val context=LocalContext.current.applicationContext
    val mask=remember(v.matte,c.id){mutableStateOf<Bitmap?>(null)}
    val paint=remember { Paint(Paint.FILTER_BITMAP_FLAG).apply {xfermode=PorterDuffXfermode(PorterDuff.Mode.DST_IN)} }
    LaunchedEffect(v.matte,c.timelineStartMs,c.sourceStartMs,c.sourceEndMs){
        try{
            withContext(Dispatchers.IO) {
                MatteReader(context,v.matte).use { reader ->
                    ctl.player.positionMs.map { if(c.kind==MediaKind.IMAGE)0L else
                        (c.timelineToSource(it)+SubjectMasks.STEP/2)/SubjectMasks.STEP
                    }.distinctUntilChanged().conflate().collect {
                        mask.value=reader.at(it*SubjectMasks.STEP)
                    }
                }
            }
        }catch(e:CancellationException){throw e}
        catch(e:Exception){ctl.message="Mask unavailable. Restore BG and try again."}
    }
    return graphicsLayer { compositingStrategy=CompositingStrategy.Offscreen }.drawWithContent {
        mask.value?.let {
            drawContent()
            val canvas=drawContext.canvas.nativeCanvas
            canvas.save()
            if(v.mirror)canvas.scale(-1f,1f,size.width/2,size.height/2)
            canvas.drawBitmap(it,null,RectF(-size.width*v.left/v.width,-size.height*v.top/v.height,
                size.width*(1-v.left)/v.width,size.height*(1-v.top)/v.height),paint)
            canvas.restore()
        }
    }
}
