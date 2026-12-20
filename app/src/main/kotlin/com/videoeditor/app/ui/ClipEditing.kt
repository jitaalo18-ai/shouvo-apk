package com.videoeditor.app.ui

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlin.math.roundToLong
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
        // Keep the same slider and accessible actions. Lock the touched edge
        // for a whole gesture, including drags beginning on the waveform.
        Column(Modifier.fillMaxWidth().pointerInput(uri,total){
            awaitEachGesture{
                val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
                val span=(size.width-20.dp.toPx()).coerceAtLeast(1f)
                val start=a
                val end=b
                val x=down.position.x
                val l=10.dp.toPx()+span*start/total
                val r=10.dp.toPx()+span*end/total
                val left=abs(x-l)<=abs(x-r)
                val edge=if(left)l else r
                if(abs(x-edge)<=26.dp.toPx()){
                    val wave=down.position.y<48.dp.toPx()
                    down.consume()
                    var dragged=false
                    while(true){
                        val event=awaitPointerEvent(PointerEventPass.Initial)
                        val move=event.changes.firstOrNull{it.id==down.id} ?: break
                        move.consume()
                        val dx=move.position.x-x
                        if(abs(dx)>2.dp.toPx())dragged=true
                        if(dragged){
                            val delta=(dx.toDouble()*total/span).roundToLong()
                            if(left){
                                a=(start+delta).coerceIn(0L,(end-100).coerceAtLeast(0L))
                                seek(a)
                            }else{
                                b=(end+delta).coerceIn((start+100).coerceAtMost(total),total)
                                seek(b-35)
                            }
                        }
                        if(!move.pressed){
                            if(!dragged && wave)seek(((x-10.dp.toPx())/span*total).toLong().coerceIn(a,b-1))
                            break
                        }
                    }
                }
            }
        }){
            SoundBars(uri,total,listOf(MsRange(a,b)),cursor,"trimWave"){seek(it.coerceIn(a,b-1))}
            RangeSlider(value=a.toFloat()..b.toFloat(),valueRange=0f..total.toFloat(),modifier=Modifier.testTag("cutRange"),
                onValueChange={r->
                    if(abs(r.start-a.toFloat())>abs(r.endInclusive-b.toFloat())){
                        a=r.start.toLong().coerceIn(0,(b-100).coerceAtLeast(0));seek(a)
                    }else{
                        b=r.endInclusive.toLong().coerceIn((a+100).coerceAtMost(total),total);seek(b-35)
                    }
                })
        }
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
@Composable internal fun ClipZoom(initialStart:Int,initialEnd:Int,cancel:()->Unit,apply:(Int,Int)->Unit){
    val context=LocalContext.current.applicationContext
    val prefs=remember(context){context.getSharedPreferences("zoom_presets",android.content.Context.MODE_PRIVATE)}
    fun saved(mode:String):Pair<Int,Int>?{
        val a=prefs.getInt(mode+"_start",0)
        val b=prefs.getInt(mode+"_end",0)
        if(a !in 1..400 || b !in 1..400)return null
        return a to b
    }
    val initial=remember(initialStart,initialEnd){
        val current=initialStart to initialEnd
        if(current==(100 to 100))saved(prefs.getString("last","in") ?: "in") ?: current
        else current
    }
    var start by remember(initial){mutableIntStateOf(initial.first)}
    var end by remember(initial){mutableIntStateOf(initial.second)}
    var editingStart by remember{mutableStateOf(true)}
    fun change(value:Int){if(editingStart)start=value else end=value}
    fun direction(inward:Boolean){
        if(start!=end && (start<end)==inward)return
        val pair=saved(if(inward)"in" else "out")
        if(pair!=null){
            start=pair.first
            end=pair.second
            return
        }
        if(start==end){
            if(start<=350)end=start+50 else start=end-50
        }
        if((start<end)!=inward){val tmp=start;start=end;end=tmp}
    }
    fun confirm(){
        val mode=when{start<end->"in";start>end->"out";else->"fixed"}
        prefs.edit().putInt(mode+"_start",start).putInt(mode+"_end",end)
            .putString("last",mode).apply()
        apply(start,end)
    }
    EditBox("Zoom",cancel){
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            FilterChip(start<end,{direction(true)},{Text("Zoom In")},Modifier.testTag("zoomIn"))
            FilterChip(start>end,{direction(false)},{Text("Zoom Out")},Modifier.testTag("zoomOut"))
        }
        Text("Scale   $start% → $end%",fontSize=18.sp,color=Accent)
        Text("Center · Gradual over the full clip",fontSize=13.sp)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            for(first in listOf(true,false)){
                FilterChip(editingStart==first,{editingStart=first},{
                    Column(Modifier.padding(vertical=6.dp)){
                        Text(if(first)"Start Point" else "End Point",fontSize=13.sp)
                        Text(if(first)"$start%" else "$end%",color=Accent,fontSize=18.sp)
                    }
                },Modifier.weight(1f).testTag(if(first)"zoomStart" else "zoomEnd"))
            }
        }
        val amount=if(editingStart)start else end
        Row(verticalAlignment=Alignment.CenterVertically){
            TextButton({change(amount-1)},enabled=amount>1){Text("−",fontSize=20.sp)}
            Slider(amount.toFloat(),{change(it.roundToInt())},valueRange=1f..400f,modifier=Modifier.weight(1f).testTag("zoomSlider"))
            TextButton({change(amount+1)},enabled=amount<400){Text("+",fontSize=20.sp)}
        }
        for(group in listOf(listOf(50,75,100),listOf(125,150))){
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                for(p in group) FilterChip(amount==p,{change(p)},{Text("$p%",fontSize=12.sp)},Modifier.testTag("zoom$p"))
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            TextButton(cancel){Text("Cancel")}
            TextButton({start=100;end=100;editingStart=true}){Text("Reset")}
            Button({confirm()},Modifier.testTag("zoomApply")){Text("Apply")}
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
