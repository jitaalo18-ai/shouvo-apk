package com.videoeditor.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.videoeditor.core.MsRange
import com.videoeditor.core.AutoCutStrength
import com.videoeditor.core.Track
import com.videoeditor.core.MediaKind
import com.videoeditor.app.media.AutoCutEngine
import com.videoeditor.app.media.AutoCutOutcome
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.videoeditor.app.App
import com.videoeditor.app.media.MediaProbe
import com.videoeditor.core.Clip
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

@Composable
internal fun rememberReviewLauncher(ctl:EditorController,app:App):(Clip)->Unit {
    var cutStart by rememberSaveable { mutableLongStateOf(0) }
    var cutEnd by rememberSaveable { mutableLongStateOf(0) }
    var cuts by rememberSaveable { mutableStateOf<LongArray?>(null) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val launch=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){result->
        cutStart=result.data?.getLongExtra("cutStart",0)?:0
        cutEnd=result.data?.getLongExtra("cutEnd",0)?:0
        cuts=result.data?.getLongArrayExtra("cuts")
        pending=if(result.resultCode==Activity.RESULT_OK)result.data?.getStringExtra("file") else null
    }
    LaunchedEffect(pending,ctl.loaded){
        val path=pending ?: return@LaunchedEffect
        if(!ctl.loaded)return@LaunchedEffect
        val file=File(path)
        val target=file.nameWithoutExtension.substringBeforeLast('_')
        val info=withContext(Dispatchers.IO){runCatching{MediaProbe.probe(app,Uri.fromFile(file))}.getOrNull()}
        withContext(Dispatchers.Main.immediate) {
            if(info==null || !ctl.acceptReview(target,info,cutStart,if(cutEnd>0)cutEnd else info.durationMs,cuts)) ctl.message="Clip unavailable. Timeline unchanged."
            pending=null
        }
    }
    return {clip->
        ctl.player.pause()
        launch.launch(Intent(app,ReviewActivity::class.java).putExtra("clip",clip.id).putExtra("label",clip.name).putExtra("uhd",ctl.resolution==com.videoeditor.app.media.ExportSize.UHD))
    }
}

private enum class Stage { OPENING, READY, STARTING, LIVE, PAUSED, SAVING, REVIEW, ERROR }
internal enum class Remote { TOGGLE, STOP }

internal class ReviewRemote {
    var toggle=0
    var stop=0
    private var held=false
    fun axis(x:Float,y:Float):Int? {
        val a=kotlin.math.abs(x)
        val b=kotlin.math.abs(y)
        if(maxOf(a,b)<.35f)held=false
        if(held || maxOf(a,b)<.78f)return null
        held=true
        return if(a>b) { if(x>0) -1 else -2 } else if(y<0) -3 else -4
    }
    fun action(k:Int):Remote? {
        if(k==0)return null
        if(k==toggle)return Remote.TOGGLE
        if(k==stop)return Remote.STOP
        return when(k){
            KeyEvent.KEYCODE_BUTTON_A,KeyEvent.KEYCODE_BUTTON_X,KeyEvent.KEYCODE_A,KeyEvent.KEYCODE_X,
            KeyEvent.KEYCODE_VOLUME_UP,KeyEvent.KEYCODE_HEADSETHOOK,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY,KeyEvent.KEYCODE_MEDIA_PAUSE,KeyEvent.KEYCODE_CAMERA,
            KeyEvent.KEYCODE_SPACE,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_NUMPAD_5,KeyEvent.KEYCODE_PAGE_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP,-1,-3 -> if(toggle==0)Remote.TOGGLE else null
            KeyEvent.KEYCODE_BUTTON_B,KeyEvent.KEYCODE_BUTTON_Y,KeyEvent.KEYCODE_B,KeyEvent.KEYCODE_Y,
            KeyEvent.KEYCODE_VOLUME_DOWN,KeyEvent.KEYCODE_MEDIA_STOP,KeyEvent.KEYCODE_PAGE_UP,
            KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_DPAD_DOWN,-2,-4 -> if(stop==0)Remote.STOP else null
            else -> null
        }
    }
}

class ReviewActivity:ComponentActivity(){
    private val prefs by lazy {getSharedPreferences("review_remote",MODE_PRIVATE)}
    private val remote=ReviewRemote()
    private var stage by mutableStateOf(Stage.OPENING)
    private var note by mutableStateOf("")
    private var cutStart by mutableLongStateOf(0)
    private var cutEnd by mutableLongStateOf(0)
    private var trimming by mutableStateOf(false)
    private var duration by mutableLongStateOf(0)
    private var settings by mutableStateOf(false)
    private var learn by mutableStateOf<Remote?>(null)
    private var keys by mutableStateOf("")
    private var provider:ProcessCameraProvider?=null
    private var capture:VideoCapture<Recorder>?=null
    private var recording:Recording?=null
    private lateinit var preview:PreviewView
    private var take:File?=null
    private var accepted=false
    private var video:ExoPlayer?=null
    private var kept by mutableStateOf<List<MsRange>>(emptyList())
    private var analyzing by mutableStateOf(false)
    private var pauseReview by mutableStateOf<AutoCutOutcome.Ready?>(null)
    private var level by mutableStateOf(AutoCutStrength.NORMAL)
    private fun cutSilence(){
        video?.pause()
        note=""
        if(kept.isNotEmpty()){kept=emptyList();return}
        val clip=Clip("review",Track.MAIN,MediaKind.VIDEO,Uri.fromFile(take!!).toString(),
            sourceDurationMs=duration,sourceStartMs=cutStart,sourceEndMs=cutEnd,timelineStartMs=0,hasAudio=true)
        analyzing=true
        lifecycleScope.launch{
            try{
                when(val result=AutoCutEngine.analyze(this@ReviewActivity,clip){}){
                    is AutoCutOutcome.Unchanged->note=result.message
                    is AutoCutOutcome.Ready->{
                        video?.pause()
                        pauseReview=result
                    }
                }
            }catch(e:CancellationException){throw e}
            catch(e:Exception){note="Could not analyze audio. Take unchanged."}
            finally{analyzing=false}
        }
    }
    private val executor by lazy {ContextCompat.getMainExecutor(this)}
    private val needed=arrayOf(Manifest.permission.CAMERA,Manifest.permission.RECORD_AUDIO)
    private val permissions=registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){
        if(granted())openCamera() else errorState("Allow camera and microphone in Android settings to record.")
    }
    private fun granted()=needed.all{checkSelfPermission(it)==PackageManager.PERMISSION_GRANTED}
    private fun request(){if(granted())openCamera() else permissions.launch(needed)}
    private fun errorState(msg:String){stage=Stage.ERROR;note=msg}
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        preview=PreviewView(this).apply{implementationMode=PreviewView.ImplementationMode.COMPATIBLE;scaleType=PreviewView.ScaleType.FIT_CENTER}
        remote.toggle=prefs.getInt("toggle",0);remote.stop=prefs.getInt("stop",0)
        updateKeys()
        setContent { AppTheme { Surface(color=Color(0xff101114),contentColor=Color.White){Screen()} } }
        request()
    }
    private fun openCamera(){
        stage=Stage.OPENING;note="";duration=0;cutStart=0;cutEnd=0;trimming=false
        val future=ProcessCameraProvider.getInstance(this)
        future.addListener({
            if(isFinishing || isDestroyed)return@addListener
            try{
                val cp=future.get()
                provider=cp
                cp.unbindAll()
                val live=Preview.Builder().build().apply{setSurfaceProvider(preview.surfaceProvider)}
                val preferred=if(intent.getBooleanExtra("uhd",false))listOf(Quality.UHD,Quality.FHD,Quality.HD,Quality.SD)
                    else listOf(Quality.FHD,Quality.HD,Quality.SD)
                val selector=QualitySelector.fromOrderedList(preferred,FallbackStrategy.higherQualityOrLowerThan(Quality.SD))
                val camera=VideoCapture.withOutput(Recorder.Builder().setQualitySelector(selector).build())
                cp.bindToLifecycle(this,CameraSelector.DEFAULT_FRONT_CAMERA,live,camera)
                capture=camera
                stage=Stage.READY
            }catch(e:Exception){android.util.Log.e("MyReview","Camera",e);errorState("Front camera unavailable. Close other camera apps and retry.")}
        },executor)
    }
    private fun record(){
        val camera=capture ?: return
        if(!granted()){request();return}
        val dir=File(filesDir,"reviews").apply{mkdirs()}
        val f=File(dir,intent.getStringExtra("clip")+"_"+UUID.randomUUID()+".mp4")
        take=f;stage=Stage.STARTING
        try{
            recording=camera.output.prepareRecording(this,FileOutputOptions.Builder(f).build()).withAudioEnabled().start(executor){event->
                if(isFinishing || isDestroyed){if(event is VideoRecordEvent.Finalize && !accepted)f.delete();return@start}
                if(take!=f)return@start
                duration=event.recordingStats.recordedDurationNanos/1000000L
                when(event){
                    is VideoRecordEvent.Start -> if(stage==Stage.STARTING)stage=Stage.LIVE
                    is VideoRecordEvent.Finalize -> {
                        recording=null
                        provider?.unbindAll()
                        if(event.hasError()){
                            android.util.Log.e("MyReview","Recording error "+event.error,event.cause)
                            errorState("Recording failed. Check permissions and free space.")
                        }else lifecycleScope.launch {
                            val info=withContext(Dispatchers.IO){runCatching{MediaProbe.probe(applicationContext,Uri.fromFile(f))}.getOrNull()}
                            if(info==null || info.durationMs<200 || !info.hasAudio)
                                errorState("No usable video with audio. Please retry.")
                            else {duration=info.durationMs;cutEnd=duration;stage=Stage.REVIEW}
                        }
                    }
                }
            }
        }catch(e:Exception){errorState("Unable to record. Check camera and microphone access.")}
    }
    private fun stopTake(){
        if(stage in listOf(Stage.LIVE,Stage.PAUSED,Stage.STARTING)){stage=Stage.SAVING;recording?.stop()}
    }
    private fun toggle(){
        if(analyzing || pauseReview!=null)return
        when(stage){
            Stage.READY->record()
            Stage.LIVE->{recording?.pause();stage=Stage.PAUSED}
            Stage.PAUSED->{recording?.resume();stage=Stage.LIVE}
            Stage.REVIEW->video?.let{
                if(it.playWhenReady && it.playbackState!=Player.STATE_ENDED)it.pause()
                else{
                    if(it.playbackState==Player.STATE_ENDED)it.seekTo(0,0L)
                    if(it.playbackState==Player.STATE_IDLE)it.prepare()
                    it.play()
                }
            }
            else->Unit
        }
    }
    private fun keyLabel(code:Int)=when(code){
        -1->"Right";-2->"Left";-3->"Up";-4->"Down"
        0->"Default"
        else->KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")
    }
    private fun updateKeys(){keys="Record / Pause  ·  "+keyLabel(remote.toggle)+"\nStop  ·  "+keyLabel(remote.stop)}
    private fun saveKeys(){
        prefs.edit().putInt("toggle",remote.toggle).putInt("stop",remote.stop).apply()
        updateKeys()
    }
    private fun signal(k:Int){
        val l=learn
        if(settings){
            if(l!=null){
                if((l==Remote.TOGGLE && remote.stop==k)||(l==Remote.STOP && remote.toggle==k)){
                    keys="Already assigned. Press another button.";return
                }
                if(l==Remote.TOGGLE)remote.toggle=k else remote.stop=k
                learn=null;saveKeys()
            }else keys="Received  ·  "+keyLabel(k)
            return
        }
        when(remote.action(k)){
            Remote.TOGGLE->toggle()
            Remote.STOP->stopTake()
            null->Unit
        }
    }
    override fun dispatchKeyEvent(event:KeyEvent):Boolean{
        val k=event.keyCode
        if(k !in listOf(KeyEvent.KEYCODE_UNKNOWN,KeyEvent.KEYCODE_BACK,KeyEvent.KEYCODE_POWER,KeyEvent.KEYCODE_HOME) &&
            (settings || remote.action(k)!=null)){
            if(event.action==KeyEvent.ACTION_DOWN && event.repeatCount==0) signal(k)
            return true
        }
        return super.dispatchKeyEvent(event)
    }
    override fun dispatchGenericMotionEvent(event:MotionEvent):Boolean{
        if(event.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK) && event.action==MotionEvent.ACTION_MOVE){
            fun axis(a:Int,b:Int)=event.getAxisValue(a).let{if(kotlin.math.abs(it)>.35f)it else event.getAxisValue(b)}
            remote.axis(axis(MotionEvent.AXIS_X,MotionEvent.AXIS_HAT_X),axis(MotionEvent.AXIS_Y,MotionEvent.AXIS_HAT_Y))?.let{signal(it)}
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }
    private var session:android.media.session.MediaSession?=null
    override fun onResume(){
        super.onResume()
        session=android.media.session.MediaSession(this,"MyReview").apply{
            setCallback(object:android.media.session.MediaSession.Callback(){
                override fun onMediaButtonEvent(mediaButtonIntent:Intent):Boolean{
                    val e=mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return false
                    return dispatchKeyEvent(e)
                }
            })
            setPlaybackState(android.media.session.PlaybackState.Builder().setActions(4L or 2L or 1L or 512L)
                .setState(android.media.session.PlaybackState.STATE_PAUSED,0L,0f).build())
            isActive=true
        }
    }
    override fun onPause(){
        session?.release();session=null
        video?.pause()
        stopTake()
        super.onPause()
    }
    override fun onDestroy(){
        recording?.close()
        provider?.unbindAll()
        if(!accepted)take?.delete()
        super.onDestroy()
    }
    @Composable private fun Screen(){
        pauseReview?.let{result->
            PauseDialog(result,level,{pauseReview=null}){choice->
                val plan=result.planFor(choice)
                level=choice
                kept=plan.keep
                note="Removed "+formatTime(plan.removedMs)+" · Play to review"
                pauseReview=null
            }
        }
        if(trimming) CutRange(Uri.fromFile(take!!).toString(),duration,cutStart,cutEnd,{trimming=false}){a,b->
            if(kept.isNotEmpty() && (a!=cutStart || b!=cutEnd)){
                val remaining=kept.mapNotNull{r->
                    val s=maxOf(a,r.startMs)
                    val e=minOf(b,r.endMs)
                    if(e-s>=100)MsRange(s,e) else null
                }
                if(remaining.isEmpty()){
                    note="Trim contains no kept speech. Undo Cut first to restore pauses."
                    trimming=false
                    return@CutRange
                }
                kept=remaining
                note="Trimmed · Cut Silence active"
            }
            cutStart=a;cutEnd=b;trimming=false
        }
        val ranges=remember(kept,cutStart,cutEnd){kept.ifEmpty{listOf(MsRange(cutStart,cutEnd))}}
        val reviewing=stage==Stage.REVIEW && !trimming
        val uri=if(reviewing)Uri.fromFile(take!!).toString() else ""
        val player=if(reviewing)remember(uri){ExoPlayer.Builder(applicationContext).build()} else null
        var cursor by remember(ranges,uri){mutableLongStateOf(ranges.first().startMs)}
        var playing by remember(uri){mutableStateOf(false)}
        var rendered by remember(uri){mutableStateOf(false)}
        var elapsed by remember(ranges,uri){mutableLongStateOf(0)}
        if(player!=null){
            DisposableEffect(player){
                video=player
                val listener=object:Player.Listener{
                    override fun onRenderedFirstFrame(){rendered=true}
                    override fun onPlayerError(error:androidx.media3.common.PlaybackException){
                        player.pause()
                        note="Preview unavailable · Tap Play to retry"
                    }
                }
                player.addListener(listener)
                onDispose{video=null;player.removeListener(listener);player.release()}
            }
            LaunchedEffect(player,ranges){
                withContext(Dispatchers.Main.immediate){
                    player.pause()
                    rendered=false
                    player.setMediaItems(ranges.map{r->
                        MediaItem.Builder().setUri(uri).setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder().setStartPositionMs(r.startMs)
                                .setEndPositionMs(r.endMs).build()).build()
                    })
                    player.prepare()
                    val offsets=ranges.runningFold(0L){sum,r->sum+r.endMs-r.startMs}
                    while(isActive){
                        val i=player.currentMediaItemIndex.coerceIn(ranges.indices)
                        val r=ranges[i]
                        cursor=(r.startMs+player.currentPosition).coerceIn(r.startMs,r.endMs)
                        elapsed=offsets[i]+cursor-r.startMs
                        playing=player.playWhenReady && player.playbackState!=Player.STATE_ENDED
                        delay(if(playing)40 else 120)
                    }
                }
            }
        }
        var discard by remember {mutableStateOf(false)}
        fun back(){
            if(settings){learn=null;settings=false}
            else if(stage==Stage.SAVING)return
            else if(take==null)finish()
            else { if(stage==Stage.LIVE)toggle();discard=true }
        }
        BackHandler{back()}
        if(discard)AlertDialog(onDismissRequest={discard=false},title={Text("Discard this take?")},
            text={Text("The selected clip will stay unchanged.")},
            confirmButton={TextButton({finish()}){Text("Discard")}},
            dismissButton={TextButton({discard=false}){Text("Keep")}})
        Column(Modifier.fillMaxSize().background(Color(0xff101114)).safeDrawingPadding().padding(horizontal=14.dp),
            horizontalAlignment=Alignment.CenterHorizontally){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                TextButton({back()}){Text("Cancel")}
                Text("My Review",Modifier.weight(1f),fontSize=19.sp)
                TextButton({settings=!settings;learn=null;updateKeys()},enabled=stage==Stage.READY || settings,
                    modifier=Modifier.testTag("reviewRemote")){Text(if(settings)"Done" else "Remote")}
            }
            Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black),contentAlignment=Alignment.Center){
                if(player!=null) AndroidView(factory={ctx->PlayerView(ctx).apply{useController=false}},
                    update={it.player=player},modifier=Modifier.fillMaxSize())
                else if(stage!=Stage.REVIEW) AndroidView(factory={preview},modifier=Modifier.fillMaxSize())
                if(stage==Stage.STARTING || stage==Stage.SAVING || stage==Stage.OPENING)CircularProgressIndicator()
            }
            if(settings){
                Text("Bluetooth remote",fontSize=18.sp,color=Accent)
                Text("Pair in Android settings. Tap an action, then press a remote button or move the stick.",fontSize=13.sp)
                Text(if(learn!=null && !keys.startsWith("Already"))"Waiting for a button…" else keys,color=Accent,modifier=Modifier.testTag("bindings"))
                Row{
                    TextButton({learn=Remote.TOGGLE},Modifier.testTag("bindToggle")){Text("Record / Pause")}
                    TextButton({learn=Remote.STOP}){Text("Stop")}
                    TextButton({remote.toggle=0;remote.stop=0;learn=null;saveKeys()}){Text("Reset")}
                }
            }else{
                if(player!=null){
                    SoundBars(uri,duration,ranges,cursor,"reviewWave"){ms->
                        val i=ranges.indexOfFirst{ms<it.endMs}.let{if(it<0)ranges.lastIndex else it}
                        val r=ranges[i]
                        player.seekTo(i,ms.coerceIn(r.startMs,r.endMs-1)-r.startMs)
                    }
                    Row(verticalAlignment=Alignment.CenterVertically){
                        TextButton({toggle()},Modifier.testTag("reviewPlay")){Text(if(playing)"Pause" else "Play")}
                        Text(formatTime(elapsed),Modifier.testTag(if(rendered && elapsed>=500)"reviewAdvanced" else "reviewTime"))
                        TextButton({cutSilence()},Modifier.testTag("reviewSilence"),enabled=!analyzing){
                            Text(if(analyzing)"Scanning…" else if(kept.isEmpty())"Cut Silence" else "Undo Cut",fontSize=13.sp)
                        }
                        TextButton({video?.pause();trimming=true},Modifier.testTag("reviewTrim"),enabled=!analyzing){Text("Trim")}
                    }
                }
                Text(stage.name+"  ·  "+formatTime(if(stage==Stage.REVIEW)ranges.sumOf{it.endMs-it.startMs} else duration),color=if(stage==Stage.LIVE)Color(0xffff6767) else Accent,
                    modifier=Modifier.padding(top=10.dp).testTag("reviewStatus"))
                Text(if(note.isNotBlank())note else "Replace  ·  "+intent.getStringExtra("label").orEmpty(),
                    fontSize=13.sp,maxLines=2,modifier=Modifier.padding(vertical=6.dp))
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp),modifier=Modifier.padding(bottom=12.dp)){
                    if(stage==Stage.REVIEW || stage==Stage.ERROR){
                        OutlinedButton({video?.stop();kept=emptyList();take?.delete();take=null;stage=Stage.OPENING;request()},enabled=!analyzing){
                            Text(if(stage==Stage.ERROR)"Retry" else "Retake")
                        }
                        if(stage==Stage.REVIEW)Button({
                            accepted=true
                            setResult(Activity.RESULT_OK,Intent().putExtra("file",take!!.absolutePath).putExtra("cutStart",cutStart).putExtra("cutEnd",cutEnd).apply{
                                if(kept.isNotEmpty())putExtra("cuts",kept.flatMap{listOf(it.startMs,it.endMs)}.toLongArray())
                            })
                            finish()
                        },Modifier.testTag("reviewOK"),enabled=!analyzing,contentPadding=PaddingValues(horizontal=10.dp)){Text("OK · Replace",fontSize=12.sp)}
                    }else{
                        Button({toggle()},Modifier.testTag("reviewToggle"),enabled=stage in listOf(Stage.READY,Stage.LIVE,Stage.PAUSED)){
                            Text(when(stage){Stage.LIVE->"Pause";Stage.PAUSED->"Resume";else->"Record"})
                        }
                        OutlinedButton({stopTake()},Modifier.testTag("reviewStop"),enabled=stage==Stage.LIVE || stage==Stage.PAUSED){Text("Stop")}
                    }
                }
            }
        }
    }
}
