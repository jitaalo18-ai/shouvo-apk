package com.videoeditor.app.ui

import android.Manifest
import android.media.MediaRecorder
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import kotlinx.coroutines.delay

@Suppress("DEPRECATION")
internal class Take(val file:File) {
    private var mic:MediaRecorder?=null
    fun begin(){
        val r=MediaRecorder()
        mic=r
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioSamplingRate(44100)
        r.setAudioEncodingBitRate(128000)
        r.setOutputFile(file.absolutePath)
        r.prepare()
        r.start()
    }
    fun pause(value:Boolean){ if(value)mic?.pause() else mic?.resume() }
    fun level()=runCatching { (mic?.maxAmplitude ?: 0)/32767f }.getOrDefault(0f)
    fun finish():Boolean {
        val r=mic ?: return false
        mic=null
        return try{ r.stop(); file.length()>0 } catch(e:Exception){false}
        finally {runCatching { r.release() }}
    }
    fun discard(){finish();file.delete()}
}

@Composable
fun VoiceTakePanel(ctl:EditorController){
    val ctx=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val start=remember { ctl.player.positionMs.value }
    val limit=ctl.timeline.durationMs-start
    var take by remember { mutableStateOf<Take?>(null) }
    var phase by remember { mutableStateOf("Ready") }
    var count by remember { mutableIntStateOf(3) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var peaks by remember { mutableStateOf(listOf<Float>()) }
    var error by remember { mutableStateOf("") }
    fun stop(){
        ctl.player.pause()
        ctl.player.muteForTake(false)
        if(take?.finish()==true)phase="Recorded"
        else {phase="Ready";error="No audio captured. Check microphone access and try again."}
        ctl.player.seekTo(start)
    }
    fun record(){
        error="";count=3;elapsed=0;peaks=emptyList()
        take?.discard(); take=null
        ctl.player.seekTo(start)
        phase="Countdown"
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){
        if(it)record() else error="Allow microphone access in Settings to record."
    }
    DisposableEffect(lifecycle){
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_STOP){
                when(phase){
                    "Recording","Paused"->stop()
                    "Countdown"->phase="Ready"
                }
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            take?.discard()
            ctl.player.muteForTake(false)
        }
    }
    LaunchedEffect(phase){
        if(phase=="Countdown"){
            for(n in 3 downTo 1){ count=n;delay(1000) }
            try{
                val t=Take(File(ctx.cacheDir,"Voice_${System.currentTimeMillis()}.m4a"))
                take=t
                ctl.player.muteForTake(true)
                t.begin()
                phase="Recording"
                ctl.player.play()
            }catch(e:Exception){
                take?.discard();take=null
                ctl.player.muteForTake(false)
                phase="Ready";error="Microphone unavailable. Close other recording apps and retry."
            }
        }else if(phase=="Recording"){
            val from=SystemClock.elapsedRealtime()-elapsed
            while(elapsed<limit){
                delay(65)
                elapsed=SystemClock.elapsedRealtime()-from
                peaks=peaks.takeLast(53)+(take?.level() ?: 0f)
            }
            stop()
        }
    }
    Text(if(phase=="Countdown") "Starting in $count" else "$phase  •  ${elapsed/1000}.${elapsed%1000/100} s")
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(50.dp)){
        val step=size.width/54
        peaks.forEachIndexed { i,a ->
            val h=size.height*(.025f+.46f*kotlin.math.sqrt(a))
            drawLine(androidx.compose.ui.graphics.Color(0xffff5474),
                androidx.compose.ui.geometry.Offset(i*step,size.height/2-h),
                androidx.compose.ui.geometry.Offset(i*step,size.height/2+h),step*.6f)
        }
    }
    if(error.isNotEmpty())Text(error,color=androidx.compose.ui.graphics.Color(0xffff8999))
    if(limit<500)Text("Move the playhead at least half a second before the end.")
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        when(phase){
            "Recording","Paused"->{
                OutlinedButton(onClick={
                    val pause=phase=="Recording"
                    try{
                        take?.pause(pause)
                        if(pause)ctl.player.pause() else ctl.player.play()
                        phase=if(pause)"Paused" else "Recording"
                    }catch(e:Exception){stop()}
                }) {Text(if(phase=="Paused")"Resume" else "Pause")}
                Button(onClick={stop()},modifier=Modifier.testTag("takeStop")){Text("Stop")}
            }
            "Countdown" -> TextButton(onClick={phase="Ready"}){Text("Stop countdown")}
            else->{
                OutlinedButton(onClick={permission.launch(Manifest.permission.RECORD_AUDIO)},enabled=limit>=500,modifier=Modifier.testTag("takeRecord")){
                    Text(if(phase=="Recorded")"Retake" else "Record")
                }
                if(phase=="Recorded") Button(onClick={
                    val saved=take ?: return@Button
                    take=null
                    ctl.closeTool()
                    ctl.insertTake(saved.file,start)
                },modifier=Modifier.testTag("takeSave")){Text("Use take")}
            }
        }
    }
    Text("Video plays muted. Saved takes also appear in Sound FX.",style=MaterialTheme.typography.bodySmall)
}
