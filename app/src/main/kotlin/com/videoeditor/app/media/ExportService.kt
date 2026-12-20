package com.videoeditor.app.media

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.videoeditor.app.MainActivity
import com.videoeditor.core.Timeline
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Main-thread ownership. Never parcel a possibly large timeline or retain the Activity. */
object Exports {
    data class Request(val id:Long,val project:Long,val snapshot:Timeline,val aspect:Float,val size:ExportSize,val speed:ExportSpeed=ExportSpeed.ORIGINAL)
    data class Status(val id:Long,val project:Long,val running:Boolean,val label:String,val percent:Int=0,val output:Uri?=null)
    private val current=MutableStateFlow<Status?>(null)
    val status=current.asStateFlow()
    private var pending:Request?=null
    private var worker:Job?=null

    fun start(context:Context,project:Long,timeline:Timeline,aspect:Float,size:ExportSize,speed:ExportSpeed=ExportSpeed.ORIGINAL):Boolean {
        if(current.value?.running==true)return false
        val req=Request(android.os.SystemClock.elapsedRealtimeNanos(),project,timeline,aspect,size,speed)
        pending=req
        current.value=Status(req.id,project,true,"Preparing ${size.label}…")
        try{
            ContextCompat.startForegroundService(context,Intent(context,ExportService::class.java).putExtra("id",req.id))
        }catch(e:Exception){
            finish(req.id,"Could not start export. Reopen the editor and retry.")
        }
        return true
    }
    fun claim(id:Long):Request?=pending?.takeIf{it.id==id}?.also{pending=null}
    fun attach(job:Job){worker=job}
    fun cancel(id:Long){
        val s=current.value ?: return
        if(s.id!=id || !s.running)return
        worker?.cancel() ?: finish(id,"Export cancelled.")
    }
    fun progress(id:Long,value:Int,label:String){
        val s=current.value ?: return
        if(s.id==id && s.running)current.value=s.copy(percent=value,label=label)
    }
    fun finish(id:Long,message:String,uri:Uri?=null){
        val s=current.value ?: return
        if(s.id!=id || !s.running)return
        pending=null
        worker=null
        current.value=s.copy(running=false,label=message,output=uri,percent=if(uri==null)s.percent else 100)
    }
}

class ExportService:Service(){
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val manager by lazy { requireNotNull(getSystemService(NotificationManager::class.java)) }
    private var activeId=0L
    private var lock:PowerManager.WakeLock?=null
    private val channel="nock_exports"
    override fun onBind(intent:Intent?)=null

    override fun onCreate(){
        super.onCreate()
        manager.createNotificationChannel(NotificationChannel(channel,"Video exports",NotificationManager.IMPORTANCE_LOW))
    }
    private fun notice(id:Long,text:String,progress:Int?,done:Boolean=false):Notification {
        val flags=PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open=Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val n=NotificationCompat.Builder(this,channel)
            .setSmallIcon(if(done)android.R.drawable.stat_sys_download_done else android.R.drawable.stat_sys_download)
            .setContentTitle("Nock Nock • Export")
            .setContentText(text).setOnlyAlertOnce(true).setOngoing(!done).setAutoCancel(done)
            .setContentIntent(PendingIntent.getActivity(this,0,open,flags))
        if(!done){
            val cancel=Intent(this,ExportService::class.java).setAction("cancel").putExtra("id",id)
            n.setProgress(100,progress ?: 0,progress==null)
            n.addAction(android.R.drawable.ic_delete,"Cancel",PendingIntent.getService(this,id.toInt(),cancel,flags))
            n.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return n.build()
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        val id=intent?.getLongExtra("id",0L) ?: 0L
        if(intent?.action=="cancel"){
            Exports.cancel(id)
            if(activeId==0L)stopSelf()
            return START_NOT_STICKY
        }
        val req=Exports.claim(id)
        if(req==null){
            if(activeId==0L)stopSelf()
            return START_NOT_STICKY
        }
        activeId=id
        try{
            val type=if(Build.VERSION.SDK_INT>=35)ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
                else ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            startForeground(331,notice(id,"Preparing ${req.size.label}…",null),type)
            manager.cancel(332)
            lock=requireNotNull(getSystemService(PowerManager::class.java)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"NockNock:Export")
            lock?.acquire(6*60*60*1000L)
        }catch(e:Exception){
            finish(id,"Cannot start background export. Please retry.",null)
            return START_NOT_STICKY
        }
        val job=scope.launch(start=CoroutineStart.LAZY){
            var output:Uri?=null
            var result="Export cancelled."
            try {
                var last=-1
                output=Exporter(applicationContext,req.size,req.speed).export(req.snapshot,req.aspect){ p ->
                    val pct=(p*99).toInt().coerceIn(0,99)
                    if(pct!=last){
                        last=pct
                        val msg=if(pct==99)"Saving to Gallery…" else "Exporting ${req.size.label} · ${req.speed.label}"
                        scope.launch {
                            if(activeId==id){
                                Exports.progress(id,pct,msg)
                                runCatching {manager.notify(331,notice(id,"$msg • $pct%",pct))}
                            }
                        }
                    }
                }
                result="${req.size.label} · ${req.speed.label} saved to Movies/VideoEditor."
            }catch(e:CancellationException){
                result="Export cancelled. Project saved."
            }catch(e:OutOfMemoryError){
                result="Not enough memory. Choose a lower resolution."
            }catch(e:Exception){
                android.util.Log.e("NockExport","Render failed",e)
                result=if(e is IllegalStateException && !e.message.isNullOrBlank())e.message!!.take(145)
                    else "Could not export ${req.size.label}. Check storage or choose a lower resolution."
            }finally{finish(id,result,output)}
        }
        Exports.attach(job)
        job.start()
        return START_NOT_STICKY
    }

    private fun finish(id:Long,text:String,uri:Uri?){
        if(activeId!=id)return
        activeId=0
        if(lock?.isHeld==true)lock?.release()
        lock=null
        stopForeground(STOP_FOREGROUND_REMOVE)
        runCatching{manager.notify(332,notice(id,text,null,true))}
        Exports.finish(id,text,uri)
        stopSelf()
    }
    override fun onTimeout(startId:Int,fgsType:Int){
        Exports.cancel(activeId)
        stopSelf()
    }
    override fun onDestroy(){
        scope.cancel()
        if(activeId!=0L)finish(activeId,"Export interrupted. Reopen the project to retry.",null)
        super.onDestroy()
    }
}
