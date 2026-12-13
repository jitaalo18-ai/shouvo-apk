package com.videoeditor.app.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.videoeditor.app.media.*
import com.videoeditor.core.Clip
import com.videoeditor.core.MediaKind
import com.videoeditor.core.Visual
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@Composable
fun KeyPreview(ctl:EditorController,clip:Clip,v:Visual){
    val ctx=LocalContext.current
    var bmp by remember(clip.sourceUri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(clip.sourceUri,clip.sourceStartMs,clip.timelineStartMs,v){
        val renderer=OverlayRenderer(v)
        ctl.player.positionMs.map { if(clip.kind==MediaKind.IMAGE) 0L else clip.timelineToSource(it)/40 }
            .distinctUntilChanged().conflate().collect { tick ->
                val frame=withContext(Dispatchers.IO){
                    runCatching {
                        val src=if(clip.kind==MediaKind.IMAGE)Thumbnails.decodeImage(ctx,Uri.parse(clip.sourceUri),720)
                            else Retrievers.frame(ctx,clip.sourceUri,tick*40,640,true)
                        src?.let { renderer.render(it,(it.width*v.width).toInt().coerceAtLeast(1),
                            (it.height*v.height).toInt().coerceAtLeast(1)).copy(Bitmap.Config.ARGB_8888,false) }
                    }.getOrNull()
                }
                if(frame!=null)bmp=frame
            }
    }
    bmp?.let { Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.FillBounds) }
}

@Composable
private fun ColourSample(ctl:EditorController,c:Clip){
    val ctx=LocalContext.current
    val source=produceState<Bitmap?>(null,c.id){
        val ms=c.timelineToSource(ctl.player.positionMs.value)
        value=withContext(Dispatchers.IO){
            runCatching {
                if(c.kind==MediaKind.IMAGE)Thumbnails.decodeImage(ctx,Uri.parse(c.sourceUri),640)
                else Retrievers.frame(ctx,c.sourceUri,ms,640,true)
            }.getOrNull()
        }
    }.value
    Row(verticalAlignment=Alignment.CenterVertically){
        if(source!=null)Image(source.asImageBitmap(),"Pick background colour",
            Modifier.size(124.dp,84.dp).pointerInput(source){
                detectTapGestures { point ->
                    val col=source.getPixel((point.x*source.width/size.width).toInt().coerceIn(0,source.width-1),
                        (point.y*source.height/size.height).toInt().coerceIn(0,source.height-1))
                    ctl.draftVisual=ctl.draftVisual?.copy(key=col)
                }
            },contentScale=ContentScale.FillBounds)
        Spacer(Modifier.width(10.dp))
        Column{
            Text("Tap the background to sample",style=MaterialTheme.typography.bodySmall)
            Box(Modifier.size(28.dp).background(Color(ctl.draftVisual?.key ?: 0)))
        }
    }
}

@Composable
private fun Choices(items:List<String>,selected:String,choose:(String)->Unit){
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        items.forEach { s->FilterChip(selected==s,{choose(s)},label={Text(s)},modifier=Modifier.testTag("choice_$s")) }
    }
}

@Composable
private fun Control(label:String,n:Float,min:Float=0f,change:(Float)->Unit){
    Row(verticalAlignment=Alignment.CenterVertically){
        Text(label,Modifier.width(86.dp),style=MaterialTheme.typography.bodySmall)
        Slider(n,change,Modifier.weight(1f),valueRange=min..1f)
        Text("${(n*100+.5f).toInt()}%",Modifier.width(48.dp))
    }
}

@Composable
fun VisualTools(ctl:EditorController){
    val voice=ctl.tool=="Voice"
    val sheet=rememberModalBottomSheetState(skipPartiallyExpanded=true)
    ModalBottomSheet(onDismissRequest={ctl.closeTool()},sheetState=sheet,containerColor=Panel,
        contentColor=Color.White,dragHandle=null){
        Column(Modifier.fillMaxWidth().heightIn(max=360.dp).padding(horizontal=16.dp).padding(bottom=14.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                TextButton(onClick={ctl.closeTool()}){Text("Cancel")}
                Text(if(voice)"Voice recording" else ctl.tool,Modifier.weight(1f))
                if(!voice)TextButton(onClick={ctl.closeTool(true)},modifier=Modifier.testTag("toolApply")){Text("Apply")}
            }
            Column(Modifier.verticalScroll(rememberScrollState())){
                if(voice)VoiceTakePanel(ctl)
                val v=ctl.draftVisual
                val c=ctl.timeline.byId(ctl.draftId)
                if(v!=null && c!=null)when(ctl.tool){
                    "Crop"->{
                        Choices(listOf("Reset","1:1","9:16","16:9","4:5","3:4","4:3","2.35:1"),""){ s ->
                            val r=if(s=="Reset")c.aspect else s.substringBefore(':').toFloat()/s.substringAfter(':').toFloat()
                            ctl.draftVisual=v.copy(width=(r/c.aspect).coerceIn(.1f,1f),height=(c.aspect/r).coerceIn(.1f,1f),x=.5f,y=.5f)
                        }
                        Control("Width",v.width,.1f){ctl.draftVisual=v.copy(width=it)}
                        Control("Height",v.height,.1f){ctl.draftVisual=v.copy(height=it)}
                        if(v.width<1f)Control("Left / right",v.x){ctl.draftVisual=v.copy(x=it)}
                        if(v.height<1f)Control("Up / down",v.y){ctl.draftVisual=v.copy(y=it)}
                    }
                    "Green screen"->{
                        ColourSample(ctl,c)
                        Choices(listOf("Off","Green","Blue","Reset"),when(v.key){0->"Off";android.graphics.Color.GREEN->"Green";android.graphics.Color.BLUE->"Blue";else->""}){
                            ctl.draftVisual=when(it){
                                "Off"->v.copy(key=0)
                                "Reset"->v.copy(key=android.graphics.Color.GREEN,strength=.48f,feather=.18f,spill=.8f)
                                else->v.copy(key=if(it=="Blue")android.graphics.Color.BLUE else android.graphics.Color.GREEN)
                            }
                        }
                        Control("Intensity",v.strength){ctl.draftVisual=v.copy(strength=it)}
                        Control("Soft edge",v.feather){ctl.draftVisual=v.copy(feather=it)}
                        Control("Spill",v.spill){ctl.draftVisual=v.copy(spill=it)}
                    }
                    "Transition"->{
                        Text("Cut at ${c.timelineEndMs/1000f} s  •  ${v.ms} ms")
                        Choices(Visual.names.take(10),v.transition){ctl.draftVisual=v.copy(transition=it)}
                        Choices(Visual.names.drop(10),v.transition){ctl.draftVisual=v.copy(transition=it)}
                        Slider(v.ms.toFloat(),{ctl.draftVisual=v.copy(ms=it.toInt())},valueRange=100f..2000f,steps=18)
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Checkbox(ctl.allCuts,{ctl.allCuts=it})
                            Text("All cuts",Modifier.weight(1f))
                            var replay by remember { mutableIntStateOf(0) }
                            Button(onClick={replay++}){Text("Preview")}
                            LaunchedEffect(replay){
                                if(replay>0){
                                    val pad=v.ms/2+200L
                                    ctl.player.seekTo((c.timelineEndMs-pad).coerceAtLeast(c.timelineStartMs))
                                    ctl.player.play()
                                    withTimeoutOrNull(4500){ctl.player.positionMs.first { it>=c.timelineEndMs+pad }}
                                    ctl.player.pause()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun Modifier.sourceWindow(v:Visual):Modifier {
    if(!v.cropped && !v.mirror)return this
    return graphicsLayer { clip=true }.graphicsLayer {
        transformOrigin=TransformOrigin(0f,0f)
        scaleX=(if(v.mirror)-1f else 1f)/v.width
        scaleY=1f/v.height
        translationX=if(v.mirror)size.width*(1+v.left/v.width) else -size.width*v.left/v.width
        translationY=-size.height*v.top/v.height
    }
}
