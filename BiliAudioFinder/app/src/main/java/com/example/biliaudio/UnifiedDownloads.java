package com.example.biliaudio;
import android.content.Context;
import android.content.ContentValues;
import android.database.Cursor;
import android.os.Environment;
import java.io.File;
import java.util.UUID;
/** Single entry point for new downloads using the V14 schema. */
public final class UnifiedDownloads {
 private final DownloadDatabaseHelper db;
 private final DownloadRepository repo;
 private final File dir;
 public UnifiedDownloads(Context context,DownloadDatabaseHelper helper){db=helper;repo=new DownloadRepository(helper);dir=context.getExternalFilesDir(Environment.DIRECTORY_MUSIC);if(dir==null)throw new IllegalStateException("Storage unavailable");}
 public File directory(){return dir;}
 public String enqueue(String url){
  if(url==null||!url.startsWith("https://"))throw new IllegalArgumentException("HTTPS required");
  long now=System.currentTimeMillis();String task=repo.createTask("音频直链",null,null,now);
  String name=task+AudioFileTypes.extensionFromUrl(url);
  File output=new File(dir,name);
  repo.addSegment(task,0,"INIT","direct",url,new File(dir,name+".part").getAbsolutePath(),output.getAbsolutePath(),now);
  // Direct-file downloads have one independent object, not DASH init+media; mark output format RAW.
  ContentValues v=new ContentValues();v.put("output_path",output.getAbsolutePath());v.put("output_format","raw");
  db.getWritableDatabase().update(DownloadDatabaseHelper.TASKS,v,"task_id=?",new String[]{task});
  repo.transitionTask(task,"CREATED","QUEUED","已提交直链任务",now);
  return task;
 }
 public Cursor all(){return repo.tasks();}
 public void pause(String id){setIntent(id,"PAUSE");}
 public void resume(String id){setIntent(id,"RUN");}
 public void cancel(String id){setIntent(id,"CANCEL");}
 private void setIntent(String id,String intent){
  ContentValues v=new ContentValues();v.put("desired_state",intent);
  db.getWritableDatabase().update(DownloadDatabaseHelper.TASKS,v,"task_id=?",new String[]{id});
  try(Cursor c=db.getReadableDatabase().query(DownloadDatabaseHelper.TASKS,null,"task_id=?",new String[]{id},null,null,null)){if(c.moveToFirst()){
   String state=c.getString(c.getColumnIndexOrThrow("status"));String next=null;
   if("PAUSE".equals(intent)&&"QUEUED".equals(state))next="PAUSED";
   if("RUN".equals(intent)&&("PAUSED".equals(state)||"FAILED".equals(state)))next="QUEUED";
   if("CANCEL".equals(intent)&&DownloadStateMachine.canTask(state,"CANCELLED"))next="CANCELLED";
   if(next!=null)repo.transitionTask(id,state,next,"用户操作",System.currentTimeMillis());
  }}
 }
}
