package com.example.biliaudio;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.UUID;
/** Durable identity and terminal evidence for each remote media-process attempt. */
public final class MediaSessionStore {
 private final DownloadDatabaseHelper helper;
 public MediaSessionStore(DownloadDatabaseHelper helper){this.helper=helper;}
 public String create(String jobId,long generation,String input,String staging,long now){
  String session=UUID.randomUUID().toString();SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();
  try{
   try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM media_process_sessions WHERE job_id=? AND state IN ('STARTING','RUNNING','STOP_REQUESTED','EXIT_UNCONFIRMED')",new String[]{jobId})){
    c.moveToFirst();if(c.getInt(0)!=0)throw new IllegalStateException("Prior session not confirmed terminated");
   }
   ContentValues v=new ContentValues();v.put("session_id",session);v.put("job_id",jobId);v.put("generation",generation);v.put("input_path",input);v.put("staging_path",staging);v.put("state","STARTING");v.put("created_at",now);v.put("updated_at",now);
   db.insertOrThrow("media_process_sessions",null,v);db.setTransactionSuccessful();return session;
  }finally{db.endTransaction();}
 }
 public boolean started(String session,int pid,long now){
  if(pid<=0)return false;ContentValues v=new ContentValues();v.put("pid",pid);v.put("state","RUNNING");v.put("updated_at",now);
  return helper.getWritableDatabase().update("media_process_sessions",v,"session_id=? AND state='STARTING'",new String[]{session})==1;
 }
 public void exit(String session,boolean confirmed,String reason,long now){
  ContentValues v=new ContentValues();v.put("state",confirmed?"EXIT_CONFIRMED":"EXIT_UNCONFIRMED");v.put("exit_confirmed",confirmed?1:0);v.put("exit_reason",reason);v.put("updated_at",now);
  helper.getWritableDatabase().update("media_process_sessions",v,"session_id=? AND state NOT IN ('EXIT_CONFIRMED','FINISHED')",new String[]{session});
 }
 public void finished(String session,long now){ContentValues v=new ContentValues();v.put("state","FINISHED");v.put("exit_confirmed",1);v.put("updated_at",now);helper.getWritableDatabase().update("media_process_sessions",v,"session_id=? AND state IN ('STARTING','RUNNING')",new String[]{session});}
 public boolean canRetry(String jobId,int maxAttempts){
  try(Cursor c=helper.getReadableDatabase().rawQuery("SELECT COUNT(*),SUM(CASE WHEN state IN ('STARTING','RUNNING','STOP_REQUESTED','EXIT_UNCONFIRMED') THEN 1 ELSE 0 END) FROM media_process_sessions WHERE job_id=?",new String[]{jobId})){
   c.moveToFirst();return c.getInt(0)<maxAttempts&&c.getInt(1)==0;
  }
 }
 public Cursor cleanupCandidates(){return helper.getReadableDatabase().rawQuery("SELECT session_id,staging_path,input_path FROM media_process_sessions WHERE state='EXIT_CONFIRMED' AND exit_confirmed=1",null);}
}
