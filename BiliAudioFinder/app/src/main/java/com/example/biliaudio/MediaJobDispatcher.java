package com.example.biliaudio;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
/** One durable media job per task. Recovery retries only when outputs are absent. */
public final class MediaJobDispatcher {
 private final DownloadRepository repo;private final DownloadDatabaseHelper helper;private final android.content.Context context;
 public MediaJobDispatcher(DownloadRepository repo,DownloadDatabaseHelper helper,android.content.Context context){this.repo=repo;this.helper=helper;this.context=context.getApplicationContext();}
 public boolean dispatch(String taskId,TaskLeaseManager leases,String owner,long generation)throws Exception{
  if(!leases.valid(taskId,owner,generation,System.currentTimeMillis()))return false;
  SQLiteDatabase db=helper.getWritableDatabase();String jobId="media-"+taskId;
  String type="REMUX_M4A",output="",state=null;
  try(Cursor c=db.query("download_tasks",new String[]{"output_format","output_path"},"task_id=?",new String[]{taskId},null,null,null)){
   if(!c.moveToFirst())return false;
   type="mp3".equalsIgnoreCase(c.getString(0))?"TRANSCODE_MP3":"REMUX_M4A";output=c.getString(1);
  }
  if(output==null||output.isEmpty())return false;
  MediaSessionStore sessions=new MediaSessionStore(helper);
  if(!sessions.canRetry(jobId,3))return false;
  long now=System.currentTimeMillis();
  db.beginTransaction();try{
   try(Cursor c=db.query("media_jobs",new String[]{"status"},"job_id=?",new String[]{jobId},null,null,null)){
    if(c.moveToFirst())state=c.getString(0);
   }
   if(state==null){ContentValues v=new ContentValues();v.put("job_id",jobId);v.put("task_id",taskId);v.put("job_type",type);v.put("output_path",output);v.put("created_at",now);v.put("updated_at",now);v.put("status","PENDING");db.insertOrThrow("media_jobs",null,v);state="PENDING";}
   if(!"PENDING".equals(state)&&!"RETRY_WAIT".equals(state))return false;
   ContentValues running=new ContentValues();running.put("status","RUNNING");running.put("updated_at",now);
   if(db.update("media_jobs",running,"job_id=? AND status=?",new String[]{jobId,state})!=1)return false;
   db.setTransactionSuccessful();
  }finally{db.endTransaction();}
  try(MediaLeaseHeartbeat heartbeat=new MediaLeaseHeartbeat(leases,taskId,owner,generation)){
   boolean ok=new MediaPipeline(repo).process(taskId,heartbeat,generation,()->leases.valid(taskId,owner,generation,System.currentTimeMillis()),new RemoteMediaRunner(context,sessions,jobId,generation));
   if(heartbeat.lost()||!leases.valid(taskId,owner,generation,System.currentTimeMillis())){
    ContentValues paused=new ContentValues();paused.put("status","PAUSED");paused.put("error_message","Lease expired during media processing; inspect output");
    db.update("media_jobs",paused,"job_id=? AND status='RUNNING'",new String[]{jobId});return false;
   }
   ContentValues result=new ContentValues();result.put("status",ok?"COMPLETED":"PAUSED");result.put("updated_at",System.currentTimeMillis());
   if(ok)result.put("completed_at",System.currentTimeMillis());
   db.update("media_jobs",result,"job_id=? AND status='RUNNING'",new String[]{jobId});return ok;
  }catch(Exception ex){ContentValues failure=new ContentValues();boolean eligible=sessions.canRetry(jobId,3);
   failure.put("status",eligible?"RETRY_WAIT":"FAILED");
   failure.put("error_message",ex.getMessage());
   if(eligible){
    int attempt=0;
    try(Cursor r=db.query("media_jobs",new String[]{"retry_count"},"job_id=?",new String[]{jobId},null,null,null)){if(r.moveToFirst())attempt=r.getInt(0);}
    failure.put("retry_count",attempt+1);
    failure.put("next_retry_at",System.currentTimeMillis()+MediaRetryCoordinator.delayMs(attempt));
   }failure.put("updated_at",System.currentTimeMillis());db.update("media_jobs",failure,"job_id=? AND status='RUNNING'",new String[]{jobId});throw ex;}
 }
 public int recover(long now){
  // MediaPipeline rebuilds incomplete outputs from verified segments when resumed.
  ContentValues v=new ContentValues();v.put("status","RETRY_WAIT");v.put("error_message","Interrupted; scheduled for safe reconstruction");v.put("updated_at",now);
  return helper.getWritableDatabase().update("media_jobs",v,"status='RUNNING'",null);
 }
}
