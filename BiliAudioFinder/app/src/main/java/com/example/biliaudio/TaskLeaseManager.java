package com.example.biliaudio;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
/** Fenced lease. Generation increments atomically on each new acquisition. */
public final class TaskLeaseManager {
 private final DownloadDatabaseHelper helper;
 public TaskLeaseManager(DownloadDatabaseHelper helper){this.helper=helper;}
 public long acquireToken(String id,String owner,long now,long ttl){
  if(owner==null||owner.isEmpty()||ttl<1000||ttl>300000)throw new IllegalArgumentException("Bad lease");
  SQLiteDatabase db=helper.getWritableDatabase();db.beginTransaction();
  try{
   db.execSQL("UPDATE download_tasks SET lease_owner=?,lease_expires_at=?,lease_generation=lease_generation+1 WHERE task_id=? AND desired_state='RUN' AND (lease_owner IS NULL OR lease_expires_at<=?)",new Object[]{owner,Math.addExact(now,ttl),id,now});
   long token=-1;
   try(Cursor c=db.rawQuery("SELECT lease_generation FROM download_tasks WHERE task_id=? AND lease_owner=? AND lease_expires_at=?",new String[]{id,owner,""+Math.addExact(now,ttl)})){
    if(c.moveToFirst())token=c.getLong(0);
   }
   db.setTransactionSuccessful();return token;
  }finally{db.endTransaction();}
 }
 public boolean valid(String id,String owner,long token,long now){
  try(Cursor c=helper.getReadableDatabase().rawQuery("SELECT 1 FROM download_tasks WHERE task_id=? AND lease_owner=? AND lease_generation=? AND lease_expires_at>? AND desired_state='RUN'",new String[]{id,owner,""+token,""+now})){return c.moveToFirst();}
 }
 public boolean renew(String id,String owner,long token,long now,long ttl){
  ContentValues v=new ContentValues();v.put("lease_expires_at",Math.addExact(now,ttl));
  return helper.getWritableDatabase().update("download_tasks",v,"task_id=? AND lease_owner=? AND lease_generation=? AND lease_expires_at>? AND desired_state='RUN'",new String[]{id,owner,""+token,""+now})==1;
 }
 public void release(String id,String owner,long token){ContentValues v=new ContentValues();v.putNull("lease_owner");v.putNull("lease_expires_at");helper.getWritableDatabase().update("download_tasks",v,"task_id=? AND lease_owner=? AND lease_generation=?",new String[]{id,owner,""+token});}
}
