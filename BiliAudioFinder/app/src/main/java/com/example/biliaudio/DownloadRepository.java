package com.example.biliaudio;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.UUID;

/** Transactional V14 task, segment and event repository. Call off the UI thread. */
public final class DownloadRepository {
 private final DownloadDatabaseHelper helper;
 public DownloadRepository(DownloadDatabaseHelper helper){this.helper=helper;}
 private static String status(SQLiteDatabase db,String table,String idColumn,String id){
  try(Cursor c=db.query(table,new String[]{"status"},idColumn+"=?",new String[]{id},null,null,null)){
   if(!c.moveToFirst())throw new IllegalArgumentException("Record not found: "+id);
   return c.getString(0);
  }
 }
 private static void event(SQLiteDatabase db,String taskId,Long segmentId,String kind,String before,String after,String message,long now){
  ContentValues v=new ContentValues();v.put("task_id",taskId);if(segmentId!=null)v.put("segment_id",segmentId);
  v.put("event_type",kind);v.put("from_state",before);v.put("to_state",after);v.put("message",message);v.put("created_at",now);
  db.insertOrThrow(DownloadDatabaseHelper.EVENTS,null,v);
 }
 public String createTask(String title,String bvid,String audioId,long now){
  String id=UUID.randomUUID().toString();SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();
  try{ContentValues v=new ContentValues();v.put("task_id",id);v.put("title",title==null?"":title);v.put("bvid",bvid);v.put("audio_id",audioId);v.put("created_at",now);v.put("updated_at",now);
   db.insertOrThrow(DownloadDatabaseHelper.TASKS,null,v);event(db,id,null,"TASK_CREATED",null,"CREATED",null,now);db.setTransactionSuccessful();return id;
  }finally{db.endTransaction();}
 }
 public void transitionTask(String id,String expected,String next,String message,long now){
  DownloadStateMachine.requireTask(expected,next);SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();
  try{String current=status(db,DownloadDatabaseHelper.TASKS,"task_id",id);if(!expected.equals(current))throw new IllegalStateException("Stale task state: "+current);
   ContentValues v=new ContentValues();v.put("status",next);v.put("updated_at",now);
   int n=db.update(DownloadDatabaseHelper.TASKS,v,"task_id=? AND status=?",new String[]{id,expected});if(n!=1)throw new IllegalStateException("Concurrent task update");
   event(db,id,null,"TASK_STATE",expected,next,message,now);db.setTransactionSuccessful();
  }finally{db.endTransaction();}
 }
 public long addSegment(String taskId,int index,String kind,String representation,String url,String temp,String output,long now){
  if(index<0||!((index==0&&"INIT".equals(kind))||(index>0&&"MEDIA".equals(kind))))throw new IllegalArgumentException("Invalid segment index/kind");
  SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();
  try{ContentValues v=new ContentValues();v.put("task_id",taskId);v.put("segment_index",index);v.put("segment_kind",kind);v.put("representation_id",representation);v.put("url",url);v.put("temp_path",temp);v.put("final_path",output);v.put("created_at",now);v.put("updated_at",now);
   long id=db.insertOrThrow(DownloadDatabaseHelper.SEGMENTS,null,v);
   event(db,taskId,id,"SEGMENT_CREATED",null,"PENDING",null,now);
   db.setTransactionSuccessful();return id;
  }finally{db.endTransaction();}
 }
 public void transitionSegment(long segmentId,String expected,String next,long actualBytes,Long total,String etag,String modified,String message,long now){
  DownloadStateMachine.requireSegment(expected,next);if(actualBytes<0||total!=null&&(total<0||actualBytes>total))throw new IllegalArgumentException("Invalid bytes");
  SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();
  try{String taskId;String current;
   try(Cursor c=db.query(DownloadDatabaseHelper.SEGMENTS,new String[]{"task_id","status"},"segment_id=?",new String[]{""+segmentId},null,null,null)){
    if(!c.moveToFirst())throw new IllegalArgumentException("Missing segment");taskId=c.getString(0);current=c.getString(1);
   }
   if(!expected.equals(current))throw new IllegalStateException("Stale segment state: "+current);
   ContentValues v=new ContentValues();v.put("status",next);v.put("downloaded_bytes",actualBytes);if(total==null)v.putNull("expected_bytes");else v.put("expected_bytes",total);
   v.put("etag",etag);v.put("last_modified",modified);v.put("updated_at",now);if("VERIFIED".equals(next))v.put("verified_at",now);
   int n=db.update(DownloadDatabaseHelper.SEGMENTS,v,"segment_id=? AND status=?",new String[]{""+segmentId,expected});if(n!=1)throw new IllegalStateException("Concurrent segment update");
   event(db,taskId,segmentId,"SEGMENT_STATE",expected,next,message,now);
   // Recompute summary from persisted segments within the same transaction.
   try(Cursor c=db.rawQuery("SELECT COUNT(*), SUM(CASE WHEN status='VERIFIED' THEN 1 ELSE 0 END), COALESCE(SUM(downloaded_bytes),0) FROM download_segments WHERE task_id=?",new String[]{taskId})){
    c.moveToFirst();ContentValues summary=new ContentValues();summary.put("total_segments",c.getInt(0));summary.put("verified_segments",c.getInt(1));summary.put("downloaded_bytes",c.getLong(2));summary.put("updated_at",now);db.update(DownloadDatabaseHelper.TASKS,summary,"task_id=?",new String[]{taskId});
   }
   db.setTransactionSuccessful();
  }finally{db.endTransaction();}
 }
 /** Exponential retry capped at 5 attempts, with bounded delay. */
 public void scheduleRetry(long segmentId,int attempts,long now){
  SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();
  try{ContentValues v=new ContentValues();v.put("retry_count",attempts);
   if(attempts>=5){v.put("status","FAILED");v.putNull("next_retry_at");}
   else {long delay=Math.min(60000L,1000L*(1L<<Math.min(10,attempts)));v.put("next_retry_at",now+delay);}
   v.put("updated_at",now);db.update(DownloadDatabaseHelper.SEGMENTS,v,"segment_id=? AND status='RETRY_WAIT'",new String[]{""+segmentId});db.setTransactionSuccessful();
  }finally{db.endTransaction();}
 }
 /** Fenced segment transition: lease check, segment update, summary and event in ONE transaction. */
 public boolean transitionSegmentFenced(String taskId,long segmentId,String owner,long generation,
       String expected,String next,long bytes,Long total,String etag,String modified,String message,long now){
  DownloadStateMachine.requireSegment(expected,next);
  if(bytes<0||(total!=null&&(total<0||bytes>total)))throw new IllegalArgumentException("Invalid bytes");
  SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();
  try{
   try(Cursor lease=db.rawQuery("SELECT 1 FROM download_tasks WHERE task_id=? AND lease_owner=? AND lease_generation=? AND lease_expires_at>? AND desired_state='RUN'",new String[]{taskId,owner,""+generation,""+now})){
    if(!lease.moveToFirst())return false;
   }
   ContentValues v=new ContentValues();v.put("status",next);v.put("downloaded_bytes",bytes);
   if(total==null)v.putNull("expected_bytes");else v.put("expected_bytes",total);
   v.put("etag",etag);v.put("last_modified",modified);v.put("updated_at",now);
   if("VERIFIED".equals(next))v.put("verified_at",now);
   int changed=db.update(DownloadDatabaseHelper.SEGMENTS,v,"segment_id=? AND task_id=? AND status=?",new String[]{""+segmentId,taskId,expected});
   if(changed!=1)return false;
   event(db,taskId,segmentId,"SEGMENT_STATE",expected,next,message,now);
   try(Cursor c=db.rawQuery("SELECT COUNT(*),COALESCE(SUM(CASE WHEN status='VERIFIED' THEN 1 ELSE 0 END),0),COALESCE(SUM(downloaded_bytes),0) FROM download_segments WHERE task_id=?",new String[]{taskId})){
    if(c.moveToFirst()){ContentValues summary=new ContentValues();summary.put("total_segments",c.getInt(0));summary.put("verified_segments",c.getInt(1));summary.put("downloaded_bytes",c.getLong(2));summary.put("updated_at",now);db.update(DownloadDatabaseHelper.TASKS,summary,"task_id=?",new String[]{taskId});}
   }
   db.setTransactionSuccessful();return true;
  }finally{db.endTransaction();}
 }
 public Cursor tasks(){return helper.getReadableDatabase().query(DownloadDatabaseHelper.TASKS,null,null,null,null,null,"created_at DESC");}
 public Cursor segments(String taskId){return helper.querySegments(taskId);}
 public Cursor events(String taskId){return helper.getReadableDatabase().query(DownloadDatabaseHelper.EVENTS,null,"task_id=?",new String[]{taskId},null,null,"event_id DESC");}
}
