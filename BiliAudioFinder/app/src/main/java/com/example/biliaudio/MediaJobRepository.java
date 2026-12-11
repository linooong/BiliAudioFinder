package com.example.biliaudio;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.UUID;
/** Durable media-job state changes and restart reconciliation. */
public final class MediaJobRepository {
 private final DownloadDatabaseHelper helper;
 public MediaJobRepository(DownloadDatabaseHelper helper){this.helper=helper;}
 public String create(String taskId,String type,String output,long now){
  String id=UUID.randomUUID().toString();ContentValues v=new ContentValues();v.put("job_id",id);v.put("task_id",taskId);v.put("job_type",type);v.put("output_path",output);v.put("created_at",now);v.put("updated_at",now);
  helper.getWritableDatabase().insertOrThrow(DownloadDatabaseHelper.MEDIA_JOBS,null,v);return id;
 }
 public boolean transition(String id,String from,String to,long now,String error){
  ContentValues v=new ContentValues();v.put("status",to);v.put("updated_at",now);v.put("error_message",error);if("COMPLETED".equals(to))v.put("completed_at",now);
  return helper.getWritableDatabase().update(DownloadDatabaseHelper.MEDIA_JOBS,v,"job_id=? AND status=?",new String[]{id,from})==1;
 }
 public int recoverInterrupted(long now){
  ContentValues v=new ContentValues();v.put("status","PENDING");v.put("updated_at",now);v.put("error_message","Interrupted; validate temporary output before retry");
  return helper.getWritableDatabase().update(DownloadDatabaseHelper.MEDIA_JOBS,v,"status='RUNNING'",null);
 }
 public Cursor pending(){return helper.getReadableDatabase().query(DownloadDatabaseHelper.MEDIA_JOBS,null,"status IN ('PENDING','RETRY_WAIT')",null,null,null,"created_at ASC");}
}
