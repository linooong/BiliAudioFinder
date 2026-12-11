package com.example.biliaudio;

import android.database.Cursor;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
/** Foreground-service owned scheduler. One active task at a time to avoid duplicate segment writers. */
public final class DownloadScheduler implements AutoCloseable {
 private final DownloadRepository repo;
 private final TaskLeaseManager leases;
 private final DownloadDatabaseHelper database;private final android.content.Context context;
 private final String owner=java.util.UUID.randomUUID().toString();
 private final ExecutorService executor=Executors.newSingleThreadExecutor();
 private final AtomicBoolean started=new AtomicBoolean();
 private volatile SegmentDownloadWorker worker;
 public DownloadScheduler(DownloadRepository repo,DownloadDatabaseHelper helper,android.content.Context context){this.repo=repo;this.leases=new TaskLeaseManager(helper);this.database=helper;this.context=context.getApplicationContext();}
 public void start(){if(started.compareAndSet(false,true))executor.execute(this::loop);}
 private void loop(){
  while(started.get()&&!Thread.currentThread().isInterrupted()){
   try{boolean processed=false;
    new MediaRetryCoordinator(database).requeueDue(System.currentTimeMillis());
    try(Cursor tasks=repo.tasks()){
     while(started.get()&&tasks.moveToNext()){
      String taskId=tasks.getString(tasks.getColumnIndexOrThrow("task_id"));
      String state=tasks.getString(tasks.getColumnIndexOrThrow("status"));
      String desired=tasks.getString(tasks.getColumnIndexOrThrow("desired_state"));
      if(!"RUN".equals(desired)||!("QUEUED".equals(state)||"DOWNLOADING".equals(state)||"MERGING".equals(state)||"CONVERTING".equals(state)||"VERIFYING".equals(state)||"RECOVERING".equals(state)))continue;
      long token=leases.acquireToken(taskId,owner,System.currentTimeMillis(),60000);
      if(token<0)continue;
      try {
      if("RECOVERING".equals(state)){repo.transitionTask(taskId,"RECOVERING","VERIFYING","媒体任务重新调度",System.currentTimeMillis());state="VERIFYING";}
      if("QUEUED".equals(state))repo.transitionTask(taskId,"QUEUED","DOWNLOADING","调度开始",System.currentTimeMillis());
      try(Cursor segments=repo.segments(taskId)){
       while(started.get()&&segments.moveToNext()){
        String segState=segments.getString(segments.getColumnIndexOrThrow("status"));
        if(!"PENDING".equals(segState)&&!"RETRY_WAIT".equals(segState))continue;
        if("RETRY_WAIT".equals(segState)){
         int retries=segments.getInt(segments.getColumnIndexOrThrow("retry_count"));
         int retryCol=segments.getColumnIndexOrThrow("next_retry_at");
         if(retries>=5||(!segments.isNull(retryCol)&&segments.getLong(retryCol)>System.currentTimeMillis()))continue;
        }
        long segmentId=segments.getLong(segments.getColumnIndexOrThrow("segment_id"));
        if(!leases.renew(taskId,owner,token,System.currentTimeMillis(),60000))break;
        worker=new SegmentDownloadWorker(repo,leases,owner,token,context);boolean ok=worker.execute(taskId,segmentId);worker=null;processed=true;
        if(ok){
         try{new SegmentVerifier(repo).verify(taskId,segmentId);}catch(Exception ignored){}
        }else{Thread.sleep(2000);break;} // Bounded wait before retry.
       }
      }
      // After the last segment is verified, attempt media processing.
      try { new MediaJobDispatcher(repo,database,context).dispatch(taskId,leases,owner,token); } catch(Exception ignored) { /* failure recorded by pipeline */ }
      } finally {leases.release(taskId,owner,token);}
      break;
     }
    }
    if(!processed)Thread.sleep(1500);else Thread.sleep(1000);
   }catch(InterruptedException e){Thread.currentThread().interrupt();break;}
    catch(Exception e){try{Thread.sleep(2000);}catch(InterruptedException interrupted){Thread.currentThread().interrupt();break;}}
  }
 }
 public void stop(){started.set(false);SegmentDownloadWorker w=worker;if(w!=null)w.requestStop();executor.shutdownNow();}
 @Override public void close(){stop();}
}
