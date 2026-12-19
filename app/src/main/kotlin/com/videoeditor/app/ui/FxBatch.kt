package com.videoeditor.app.ui

import android.net.Uri
import android.provider.DocumentsContract as Docs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.*
import androidx.media3.transformer.Composition
import androidx.media3.ui.PlayerView
import com.videoeditor.app.App
import com.videoeditor.app.data.*
import com.videoeditor.core.Clip
import kotlinx.coroutines.*
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// Only one temporary MP4 is prepared at a time. Preview and both copies use these exact bytes.
internal suspend fun prepareFx(app: App, clip: Clip, output: File) = withContext(Dispatchers.Main.immediate) {
    val input=MediaItem.Builder().setUri(Uri.parse(clip.sourceUri))
        .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(clip.sourceStartMs).setEndPositionMs(clip.sourceEndMs).build()).build()
    val result=CompletableDeferred<Unit>()
    val transformer=Transformer.Builder(app).setVideoMimeType(MimeTypes.VIDEO_H264)
        .setAudioMimeType(MimeTypes.AUDIO_AAC).addListener(object:Transformer.Listener {
            override fun onCompleted(composition:Composition,exportResult:ExportResult){result.complete(Unit)}
            override fun onError(composition:Composition,exportResult:ExportResult,exportException:ExportException){
                result.completeExceptionally(exportException)
            }
        }).build()
    try {
        output.delete()
        transformer.start(EditedMediaItem.Builder(input).build(),output.absolutePath)
        result.await()
    } finally { if(!result.isCompleted) transformer.cancel() }
}

@Composable
internal fun FxReview(app:App, clips:List<Clip>, picked:Int, close:(Boolean)->Unit) {
    var index by remember { mutableStateOf(-1) }
    var saved by remember { mutableStateOf(0) }
    if(index<0){
        AlertDialog(onDismissRequest={close(false)},title={Text("Add to Video FX")},
            text={Text("Review and name ${clips.size} video clips individually. Each trimmed source will be saved in Video FX and Recent. Other layers and edits are excluded."+
                if(picked>clips.size)"\n${picked-clips.size} non-video or compound selections will be skipped." else "")},
            confirmButton={TextButton({index=0},Modifier.testTag("fxConfirm")){Text("OK")}},
            dismissButton={TextButton({close(false)}){Text("Cancel")}})
        return
    }
    if(index>=clips.size){
        AlertDialog(onDismissRequest={close(saved>0)},title={Text("Review complete")},
            text={Text("$saved saved in both folders · ${clips.size-saved} skipped")},
            confirmButton={TextButton({close(saved>0)},Modifier.testTag("fxFinish")){Text(if(saved>0)"View Video FX" else "Done")}})
        return
    }
    key(index){
        val clip=clips[index]
        val scope=rememberCoroutineScope()
        val file=remember { File(app.cacheDir,"review-${java.util.UUID.randomUUID()}.mp4") }
        var label by remember { mutableStateOf("") }
        var ready by remember { mutableStateOf(false) }
        var saving by remember { mutableStateOf(false) }
        var attempt by remember { mutableStateOf(0) }
        var error by remember { mutableStateOf<String?>(null) }
        val exo=remember { ExoPlayer.Builder(app).build() }
        val life=LocalLifecycleOwner.current.lifecycle
        DisposableEffect(Unit){
            val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_STOP) exo.pause() }
            life.addObserver(observer)
            onDispose { life.removeObserver(observer);exo.release();file.delete() }
        }
        LaunchedEffect(attempt){
            error=null
            try {
                prepareFx(app,clip,file)
                exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                exo.prepare()
                ready=true
            } catch(e:CancellationException){throw e}
              catch(e:Exception){error="Could not prepare this cut. Check the source and free space."}
        }
        Dialog(onDismissRequest={if(!saving)close(false)}) {
            Surface(shape=RoundedCornerShape(18.dp),color=Panel){
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Text("Clip ${index+1} of ${clips.size}  ·  $saved saved",color=Accent,fontSize=17.sp)
                    Text("${clip.name}  ·  ${formatTime(clip.sourceStartMs)} – ${formatTime(clip.sourceEndMs)}",fontSize=12.sp,maxLines=2)
                    if(ready){
                        AndroidView(factory={ctx->PlayerView(ctx).apply {player=exo;controllerShowTimeoutMs=0}},
                            modifier=Modifier.fillMaxWidth().height(168.dp).testTag("fxPlayer"))
                        OutlinedTextField(label,{label=it.take(100)},label={Text("Clip name")},singleLine=true,
                            enabled=!saving,modifier=Modifier.fillMaxWidth().testTag("fxName"))
                    }else if(error==null){ LinearProgressIndicator(Modifier.fillMaxWidth());Text("Preparing preview…") }
                    error?.let { Text(it,color=Color(0xffffaaaa));if(!ready)TextButton({attempt++}){Text("Retry")} }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                        TextButton({close(false)},enabled=!saving){Text("Stop")}
                        TextButton({index++},enabled=!saving){Text("Skip")}
                        Button(onClick={
                            if(saving)return@Button
                            saving=true;exo.pause()
                            scope.launch {
                                try { app.library.saveFxPair(file,label);saved++;index++ }
                                catch(e:CancellationException){throw e}
                                catch(e:Exception){error="Could not save both copies. Check free space and retry.";saving=false}
                            }
                        },enabled=ready && label.isNotBlank() && !saving,modifier=Modifier.testTag("fxSave"),
                            contentPadding=PaddingValues(horizontal=10.dp)){
                            Text(if(saving)"Saving…" else if(index==clips.lastIndex)"Save" else "Save & next")
                        }
                    }
                }
            }
        }
    }
}

internal fun backupName(label:String,extension:String,used:MutableSet<String>):String {
    val ext=extension.filter {it.isLetterOrDigit()}.take(10).ifBlank {"bin"}
    val raw=label.map {if(it.code<32 || it in "/\\:*?\"<>|") '_' else it}.joinToString("").trim(' ','.')
    val stem=(if(raw.endsWith(".$ext",true)) raw.dropLast(ext.length+1) else raw).take(55).ifBlank {"Clip"}
    var name="$stem.$ext"
    var n=2
    while(!used.add(name.lowercase())) name="$stem (${n++}).$ext"
    return name
}

internal suspend fun backupMedia(app:App,tree:Uri,rows:List<LibraryItemEntity>,progress:(Int)->Unit):Int=withContext(Dispatchers.IO){
    val resolver=app.contentResolver
    val id=Docs.getTreeDocumentId(tree)
    val parent=Docs.buildDocumentUriUsingTree(tree,id)
    val used=mutableSetOf<String>()
    resolver.query(Docs.buildChildDocumentsUriUsingTree(tree,id),arrayOf(Docs.Document.COLUMN_DISPLAY_NAME),null,null,null)?.use {
        while(it.moveToNext()) used.add(it.getString(0).orEmpty().lowercase())
    }
    var count=0
    for((i,row) in rows.withIndex()){
        ensureActive()
        var out:Uri?=null
        var done=false
        try{
            val source=app.library.file(row)
            check(source.isFile && source.length()>0)
            val name=backupName(row.name,source.extension,used)
            val target=checkNotNull(Docs.createDocument(resolver,parent,row.mimeType?:"application/octet-stream",name))
            out=target
            checkNotNull(resolver.openOutputStream(target,"w")).use { stream ->
                source.inputStream().use { input -> check(input.copyTo(stream)==source.length()) }
            }
            done=true;count++
        }catch(e:CancellationException){throw e}
         catch(e:Exception){android.util.Log.w("FxBackup","Failed item ${row.id}",e)}
        finally { if(!done)out?.let { runCatching { Docs.deleteDocument(resolver,it) } } }
        withContext(Dispatchers.Main){progress(i+1)}
    }
    count
}

@Composable
internal fun LibraryBackup(app:App,kind:LibraryKind,rows:List<LibraryItemEntity>,stop:()->Unit){
    var list by remember { mutableStateOf<List<LibraryItemEntity>>(emptyList()) }
    var ids by remember { mutableStateOf(emptySet<Long>()) }
    var busy by remember { mutableStateOf(false) }
    var completed by remember { mutableStateOf(0) }
    var report by remember { mutableStateOf<String?>(null) }
    val scope=rememberCoroutineScope()
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->
        if(uri!=null){
            val chosen=list.filter {it.id in ids}
            busy=true;completed=0
            scope.launch{
                try{
                    val count=backupMedia(app,uri,chosen){completed=it}
                    report="$count exported · ${chosen.size-count} failed"
                }catch(e:CancellationException){throw e}
                 catch(e:Exception){report="Could not open folder. Choose a writable folder."}
                finally{busy=false}
            }
        }
    }
    TextButton({stop();list=rows;ids=emptySet();report=null},enabled=rows.isNotEmpty(),modifier=Modifier.testTag("exportLibrary")){Text("Export")}
    if(list.isEmpty())return
    Dialog(onDismissRequest={if(!busy)list=emptyList()}){
        Surface(color=Panel,shape=RoundedCornerShape(16.dp)){
            Column(Modifier.fillMaxWidth().fillMaxHeight(.8f).padding(16.dp)){
                Text("Export ${kind.title}",fontSize=19.sp)
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("${ids.size} of ${list.size}",Modifier.weight(1f),color=Accent)
                    TextButton({ids=if(ids.size==list.size)emptySet() else list.map{it.id}.toSet();report=null},
                        Modifier.testTag("exportAll"),enabled=!busy){Text(if(ids.size==list.size)"Clear all" else "Select all")}
                }
                LazyColumn(Modifier.weight(1f)){
                    items(list,key={it.id}){ item ->
                        val checked=item.id in ids
                        Row(Modifier.fillMaxWidth().clickable(enabled=!busy){ids=if(checked)ids-item.id else ids+item.id;report=null}
                            .padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                            Checkbox(checked,null)
                            Text(item.name,Modifier.padding(start=10.dp),maxLines=2)
                        }
                    }
                }
                if(busy){LinearProgressIndicator(Modifier.fillMaxWidth());Text("Exporting $completed / ${ids.size}")}
                report?.let {Text(it,color=Accent)}
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    TextButton({list=emptyList()},enabled=!busy){Text("Close")}
                    Button({picker.launch(null)},enabled=!busy && ids.isNotEmpty(),modifier=Modifier.testTag("chooseExportFolder")){Text("Choose folder")}
                }
            }
        }
    }
}
