package com.videoeditor.app.ui

import android.net.Uri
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
    var playing by remember{mutableStateOf(false)}
    fun seek(ms:Long){
        playing=false
        view.pause()
        view.seekTo(ms.coerceIn(0,total-1))
    }
    DisposableEffect(view){onDispose{view.release()}}
    LaunchedEffect(playing){
        while(playing){
            delay(20)
            if(view.currentPosition>=b || view.playbackState==androidx.media3.common.Player.STATE_ENDED)seek(a)
        }
    }
    EditBox("Trim",cancel){
        AndroidView(factory={context->PlayerView(context).apply{useController=false;player=view}},
            modifier=Modifier.height(188.dp).fillMaxWidth())
        Text("Start  ${formatTime(a)}     End  ${formatTime(b)}",fontSize=14.sp)
        RangeSlider(value=a.toFloat()..b.toFloat(),valueRange=0f..total.toFloat(),modifier=Modifier.testTag("cutRange"),
            onValueChange={r->
                if(abs(r.start-a.toFloat())>abs(r.endInclusive-b.toFloat())){
                    a=r.start.toLong().coerceIn(0,(b-100).coerceAtLeast(0));seek(a)
                }else{
                    b=r.endInclusive.toLong().coerceIn((a+100).coerceAtMost(total),total);seek(b-35)
                }
            })
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            TextButton({if(playing){view.pause();playing=false} else {view.seekTo(a);view.play();playing=true}}){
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
