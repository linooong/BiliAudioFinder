package com.example.biliaudio;
import android.content.Context;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.io.File;
/** Idempotent best-effort import of old TaskStore history. Never deletes the old DB. */
public final class LegacyTaskMigration {
 public static int importOnce(Context context,DownloadDatabaseHelper helper) {
  File old=context.getDatabasePath("downloads.db");if(!old.isFile())return 0;
  int imported=0;
  try(SQLiteDatabase source=SQLiteDatabase.openDatabase(old.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY)){
   try(Cursor check=source.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='tasks'",null)){
    if(!check.moveToFirst())return 0;
   }
   try(Cursor rows=source.rawQuery("SELECT id,url,name,state,done,total,etag,modified,error FROM tasks ORDER BY id",null)){
    SQLiteDatabase target=helper.getWritableDatabase();
    while(rows.moveToNext()){
     long oldId=rows.getLong(0);String id="legacy-"+oldId;
     try(Cursor existing=target.rawQuery("SELECT 1 FROM download_tasks WHERE task_id=?",new String[]{id})){
      if(existing.moveToFirst())continue;
     }
     long now=System.currentTimeMillis();String state=rows.getString(3);
     String normalized="CANCELLED".equals(state)?"CANCELLED":"PAUSED";
     target.beginTransaction();try{
      ContentValues task=new ContentValues();task.put("task_id",id);task.put("title",rows.getString(2));task.put("status",normalized);
      task.put("desired_state","PAUSE");task.put("output_format","raw");task.put("created_at",now);task.put("updated_at",now);
      task.put("downloaded_bytes",Math.max(0,rows.getLong(4)));if(rows.getLong(5)>=0)task.put("expected_bytes",rows.getLong(5));
      target.insertOrThrow("download_tasks",null,task);
      ContentValues segment=new ContentValues();segment.put("task_id",id);segment.put("segment_index",0);segment.put("segment_kind","INIT");
      segment.put("representation_id","legacy");segment.put("url",rows.getString(1));segment.put("temp_path","");segment.put("final_path","");
      segment.put("status","PENDING");segment.put("downloaded_bytes",0);segment.put("created_at",now);segment.put("updated_at",now);
      target.insertOrThrow("download_segments",null,segment);
      ContentValues event=new ContentValues();event.put("task_id",id);event.put("event_type","LEGACY_IMPORTED");
      event.put("message","Imported metadata only; original files not validated. Old state: "+state);event.put("created_at",now);
      target.insertOrThrow("download_events",null,event);target.setTransactionSuccessful();imported++;
     }finally{target.endTransaction();}
    }
   }
  }
  return imported;
 }
}
