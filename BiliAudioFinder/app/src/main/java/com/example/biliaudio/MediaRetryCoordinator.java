package com.example.biliaudio;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
/** Atomically requeues eligible media jobs and their parent tasks. */
public final class MediaRetryCoordinator {
 private final DownloadDatabaseHelper helper;
 private final MediaSessionStore sessions;
 public MediaRetryCoordinator(DownloadDatabaseHelper helper){this.helper=helper;this.sessions=new MediaSessionStore(helper);}
 /** Called by the scheduler on its background thread. Returns tasks requeued. */
 public int requeueDue(long now){
  SQLiteDatabase db=helper.getWritableDatabase();int count=0;
  try(Cursor c=db.rawQuery("SELECT j.job_id,j.task_id,j.status,j.retry_count,j.next_retry_at,t.status,t.desired_state FROM media_jobs j JOIN download_tasks t ON j.task_id=t.task_id WHERE j.status IN ('RETRY_WAIT','FAILED','PAUSED')",null)){
   while(c.moveToNext()){
    String job=c.getString(0),task=c.getString(1),jobState=c.getString(2),taskState=c.getString(5),desired=c.getString(6);
    int retries=c.getInt(3);long due=c.isNull(4)?0:c.getLong(4);
    if(!"RUN".equals(desired)||retries>=3||due>now||!sessions.canRetry(job,3))continue;
    if(!("FAILED".equals(taskState)||"MERGING".equals(taskState)||"CONVERTING".equals(taskState)||"VERIFYING".equals(taskState)||"DOWNLOADING".equals(taskState)))continue;
    db.beginTransaction();
    try{
     ContentValues j=new ContentValues();j.put("status","PENDING");j.put("updated_at",now);
     int updated=db.update("media_jobs",j,"job_id=? AND status=? AND retry_count=?",new String[]{job,jobState,""+retries});
     if(updated!=1)continue;
     if("FAILED".equals(taskState)){
      ContentValues t=new ContentValues();t.put("status","RECOVERING");t.put("updated_at",now);
      if(db.update("download_tasks",t,"task_id=? AND status='FAILED' AND desired_state='RUN'",new String[]{task})!=1)continue;
     }
     ContentValues e=new ContentValues();e.put("task_id",task);e.put("event_type","MEDIA_REQUEUED");e.put("message","Eligible media retry");e.put("created_at",now);db.insertOrThrow("download_events",null,e);
     db.setTransactionSuccessful();count++;
    }finally{db.endTransaction();}
   }
  }
  return count;
 }
 public static long delayMs(int attempt){long delay=2000L << Math.min(6,Math.max(0,attempt));return Math.min(120000L,delay);}
}
