package com.example.biliaudio;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.database.Cursor;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.work.ForegroundInfo;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import java.util.UUID;

/** Persisted, bounded recovery pass. Never starts a foreground service from background. */
public final class DownloadRecoveryWorker extends Worker {
 private static final String CHANNEL="bili_recovery";
 private volatile SegmentDownloadWorker active;
 public DownloadRecoveryWorker(@NonNull Context context,@NonNull WorkerParameters params){super(context,params);}
 @NonNull @Override public Result doWork(){
  if(!NetworkPolicy.allowed(getApplicationContext(),DownloadPreferences.mode(getApplicationContext())))return Result.retry();
  try(DownloadDatabaseHelper db=new DownloadDatabaseHelper(getApplicationContext())){
   DownloadRepository repo=new DownloadRepository(db);
   // Do not reset RUNNING segments while another foreground scheduler may own a live lease.
   // Full recovery is performed by the dedicated recovery job before scheduling.
   new MediaJobDispatcher(repo,db,getApplicationContext()).recover(System.currentTimeMillis());
   new MediaRetryCoordinator(db).requeueDue(System.currentTimeMillis());
   setForegroundAsync(foreground()).get();
   TaskLeaseManager leases=new TaskLeaseManager(db);
   String owner="wm-"+UUID.randomUUID();
   try(Cursor tasks=repo.tasks()){
    while(!isStopped()&&tasks.moveToNext()){
     String task=tasks.getString(tasks.getColumnIndexOrThrow("task_id"));
     String state=tasks.getString(tasks.getColumnIndexOrThrow("status"));
     String desired=tasks.getString(tasks.getColumnIndexOrThrow("desired_state"));
     if(!"RUN".equals(desired)||!("QUEUED".equals(state)||"DOWNLOADING".equals(state)||"RECOVERING".equals(state)||"VERIFYING".equals(state)||"MERGING".equals(state)||"CONVERTING".equals(state)))continue;
     long token=leases.acquireToken(task,owner,System.currentTimeMillis(),60000);
     if(token<0)continue;
     try{
      if("QUEUED".equals(state))repo.transitionTask(task,"QUEUED","DOWNLOADING","WorkManager resumed",System.currentTimeMillis());
      else if("RECOVERING".equals(state))repo.transitionTask(task,"RECOVERING","VERIFYING","WorkManager media recovery",System.currentTimeMillis());
      boolean more=false;
      try(Cursor segments=repo.segments(task)){
       while(!isStopped()&&segments.moveToNext()){
        String segState=segments.getString(segments.getColumnIndexOrThrow("status"));
        if(!"PENDING".equals(segState)&&!"RETRY_WAIT".equals(segState))continue;
        long segment=segments.getLong(segments.getColumnIndexOrThrow("segment_id"));
        active=new SegmentDownloadWorker(repo,leases,owner,token,getApplicationContext());
        boolean downloaded=active.execute(task,segment);active=null;
        if(downloaded)new SegmentVerifier(repo).verify(task,segment);
        if(!downloaded)return Result.retry();
        more=true;break; // one segment per WorkManager invocation
       }
      }
      if(!isStopped())new MediaJobDispatcher(repo,db,getApplicationContext()).dispatch(task,leases,owner,token);
      return isStopped()||more?Result.retry():Result.success();
     }finally{leases.release(task,owner,token);}
    }
   }
   return isStopped()?Result.retry():Result.success();
  }catch(Exception e){return Result.retry();}
 }
 private ForegroundInfo foreground(){
  Context c=getApplicationContext();
  NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
  if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(new NotificationChannel(CHANNEL,"下载恢复",NotificationManager.IMPORTANCE_LOW));
  Notification note=new Notification.Builder(c,CHANNEL).setContentTitle("B站音频助手").setContentText("正在恢复已授权的下载任务").setSmallIcon(android.R.drawable.stat_sys_download).setOngoing(true).build();
  return new ForegroundInfo(4001,note,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
 }
 @Override public void onStopped(){SegmentDownloadWorker w=active;if(w!=null)w.requestStop();super.onStopped();}
}
