package com.videoeditor.app.ui

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.videoeditor.app.media.Waveforms
import com.videoeditor.core.MsRange
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
private fun EditBox(title:String,cancel:()->Unit,body:@Composable ColumnScope.()->Unit){
    Dialog(onDismissRequest=cancel){
        Surface(shape=MaterialTheme.shapes.extraLarge,color=Panel,contentColor=Color.White){
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(title,fontSize=20.sp,color=Accent)
                body()
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun CutRange(uri:String,length:Long,initialStart:Long,initialEnd:Long,cancel:()->Unit,apply:(Long,Long)->Unit){
    val total=maxOf(length,initialEnd,100L)
    var a by remember{mutableLongStateOf(initialStart)}
    var b by remember{mutableLongStateOf(initialEnd)}
    val ctx=LocalContext.current
    val view=remember(uri){ExoPlayer.Builder(ctx.applicationContext).build().apply{
        setMediaItem(MediaItem.fromUri(Uri.parse(uri)))
        prepare()
        seekTo(a)
    }}
    var cursor by remember{mutableLongStateOf(a)}
    var playing by remember{mutableStateOf(false)}
    fun seek(ms:Long){
        playing=false
        view.pause()
        cursor=ms.coerceIn(0,total-1)
        view.seekTo(cursor)
    }
    DisposableEffect(view){onDispose{view.release()}}
    LaunchedEffect(playing){
        while(playing){
            delay(32)
            cursor=view.currentPosition
            if(view.currentPosition>=b || view.playbackState==androidx.media3.common.Player.STATE_ENDED)seek(a)
        }
    }
    EditBox("Trim",cancel){
        AndroidView(factory={context->PlayerView(context).apply{useController=false;player=view}},
            modifier=Modifier.height(188.dp).fillMaxWidth())
        Text("Start  ${formatTime(a)}     End  ${formatTime(b)}",fontSize=14.sp)
        SoundBars(uri,total,listOf(MsRange(a,b)),cursor,"trimWave"){seek(it.coerceIn(a,b-1))}
        RangeSlider(value=a.toFloat()..b.toFloat(),valueRange=0f..total.toFloat(),modifier=Modifier.testTag("cutRange"),
            onValueChange={r->
                if(abs(r.start-a.toFloat())>abs(r.endInclusive-b.toFloat())){
                    a=r.start.toLong().coerceIn(0,(b-100).coerceAtLeast(0));seek(a)
                }else{
                    b=r.endInclusive.toLong().coerceIn((a+100).coerceAtMost(total),total);seek(b-35)
                }
            })
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            TextButton({if(playing){view.pause();cursor=view.currentPosition;playing=false} else {if(cursor !in a until (b-50))view.seekTo(a);view.play();playing=true}}){
                Text(if(playing)"Pause" else "Play cut")
            }
            Text(formatTime(b-a),color=Accent)
            TextButton({a=0;b=total;seek(0)}){Text("Reset")}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            TextButton(cancel){Text("Cancel")}
            Button({apply(a,b)},enabled=b-a>=100,modifier=Modifier.testTag("cutApply")){Text("Apply")}
        }
    }
}
@Composable internal fun ClipZoom(current:Int,cancel:()->Unit,apply:(Int)->Unit){
    var inward by remember{mutableStateOf(current>=0)}
    var amount by remember{mutableIntStateOf(if(current==0)50 else abs(current))}
    EditBox("Zoom",cancel){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            FilterChip(inward,{inward=true},{Text("Zoom In")},Modifier.testTag("zoomIn"))
            FilterChip(!inward,{inward=false},{Text("Zoom Out")},Modifier.testTag("zoomOut"))
        }
        Text(if(inward)"Scale   100% → ${100+amount}%" else "Scale   ${100+amount}% → 100%",fontSize=18.sp,color=Accent)
        Text("Gradually over the entire clip",fontSize=13.sp)
        Slider(amount.toFloat(),{amount=it.roundToInt()},valueRange=0f..300f,modifier=Modifier.testTag("zoomSlider"))
        for(group in listOf(listOf(50,75,100),listOf(125,150))){
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                for(p in group) FilterChip(amount==p,{amount=p},{Text("$p%",fontSize=12.sp)},Modifier.testTag("zoom$p"))
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            TextButton(cancel){Text("Cancel")}
            TextButton({amount=0}){Text("Reset")}
            Button({apply(if(inward)amount else -amount)},Modifier.testTag("zoomApply")){Text("Apply")}
        }
    }
}

@Composable internal fun SoundBars(uri:String,total:Long,ranges:List<MsRange>,cursor:Long,tag:String,seek:(Long)->Unit){
    val context=LocalContext.current.applicationContext
    val peaks by produceState<ByteArray?>(null,uri){value=Waveforms.load(context,uri) ?: byteArrayOf()}
    val latestSeek by rememberUpdatedState(seek)
    val data=peaks
    if(data==null || data.isEmpty()){
        Box(Modifier.fillMaxWidth().height(48.dp),contentAlignment=Alignment.Center){
            Text(if(data==null)"Reading audio…" else "Audio unavailable",fontSize=12.sp)
        }
        return
    }
    Row(Modifier.fillMaxWidth().height(48.dp),verticalAlignment=Alignment.CenterVertically){
        Canvas(Modifier.width(6.dp).fillMaxHeight().background(Color(0xff382036))){
            val bucket=(cursor/Waveforms.BUCKET_MS).toInt()
            val h=size.height*((data.getOrNull(bucket)?.toInt()?:0) and 255)/255f
            drawRect(Accent,Offset(0f,size.height-h),Size(size.width,h))
        }
        Canvas(Modifier.weight(1f).padding(horizontal=5.dp).fillMaxHeight().testTag(tag)
            .background(Color(0xff201622)).pointerInput(uri,total){
                detectTapGestures{ latestSeek((it.x/size.width*total).toLong().coerceIn(0,total-1)) }
            }){
            val step=3.dp.toPx()
            var x=0f
            var i=0
            while(x<size.width){
                val ms=(total*x/size.width).toLong()
                while(i<ranges.size && ms>=ranges[i].endMs)i++
                val keep=i<ranges.size && ms>=ranges[i].startMs
                val start=(ms/Waveforms.BUCKET_MS).toInt()
                val end=((total*(x+step)/size.width).toLong()/Waveforms.BUCKET_MS).toInt()
                var peak=0
                for(j in start..minOf(end,data.lastIndex))peak=maxOf(peak,data[j].toInt() and 255)
                val h=maxOf(2f,peak/255f*size.height)
                drawRect(if(keep)Color(0xffed47be) else Color(0xff625369),Offset(x,(size.height-h)/2),Size(step*.68f,h))
                x+=step
            }
            val px=(cursor.toFloat()/total*size.width).coerceIn(0f,size.width)
            drawLine(Color.White,Offset(px,0f),Offset(px,size.height),2.dp.toPx())
        }
    }
}
