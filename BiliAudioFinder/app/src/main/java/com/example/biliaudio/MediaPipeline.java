package com.example.biliaudio;

import android.database.Cursor;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
/** Advances verified audio fragments through assembly and optional MP3 conversion. */
public final class MediaPipeline {
 private final DownloadRepository repo;
 public MediaPipeline(DownloadRepository repo){this.repo=repo;}
 /** Only runs after every segment has been VERIFIED; caller must serialize task processing. */
 public boolean process(String taskId)throws Exception {return process(taskId,MediaCancellation.NONE);}
 public boolean process(String taskId,MediaCancellation cancellation)throws Exception {
  return process(taskId,cancellation,-1,()->true);
 }
 public boolean process(String taskId,MediaCancellation cancellation,long generation,FencedOutputPublisher.LeaseCheck lease)throws Exception {
  return process(taskId,cancellation,generation,lease,null);
 }
 public boolean process(String taskId,MediaCancellation cancellation,long generation,FencedOutputPublisher.LeaseCheck lease,RemoteMediaRunner remote)throws Exception {
  List<File> media=new ArrayList<>();File init=null;String taskStatus=null,outputPath=null,format=null;
  try(Cursor tasks=repo.tasks()){
   while(tasks.moveToNext())if(taskId.equals(tasks.getString(tasks.getColumnIndexOrThrow("task_id")))){
    taskStatus=tasks.getString(tasks.getColumnIndexOrThrow("status"));
    outputPath=tasks.getString(tasks.getColumnIndexOrThrow("output_path"));
    format=tasks.getString(tasks.getColumnIndexOrThrow("output_format"));break;
   }
  }
  if(!("DOWNLOADING".equals(taskStatus)||"VERIFYING".equals(taskStatus)||"MERGING".equals(taskStatus)||"CONVERTING".equals(taskStatus))||outputPath==null||outputPath.isEmpty())return false;
  try(Cursor segments=repo.segments(taskId)){
   while(segments.moveToNext()){
    if(!"VERIFIED".equals(segments.getString(segments.getColumnIndexOrThrow("status"))))return false;
    File f=new File(segments.getString(segments.getColumnIndexOrThrow("final_path")));
    if(!f.isFile()||f.length()==0)return false;
    if("INIT".equals(segments.getString(segments.getColumnIndexOrThrow("segment_kind"))))init=f;else media.add(f);
   }
  }
  if("raw".equalsIgnoreCase(format)) {
   if(init==null||!media.isEmpty())return false;
   repo.transitionTask(taskId,"DOWNLOADING","VERIFYING","直链文件校验完成",System.currentTimeMillis());
   repo.transitionTask(taskId,"VERIFYING","COMPLETED","原始文件已保存",System.currentTimeMillis());
   return true;
  }
  if(init==null||media.isEmpty())return false;
  File output=new File(outputPath);File parent=output.getParentFile();if(parent==null||(!parent.isDirectory()&&!parent.mkdirs()))throw new IllegalStateException("Invalid output directory");
  File merged=new File(parent,taskId+".assembled.mp4");
  File staged=FencedOutputPublisher.stage(output,generation);
  if(staged.exists()&&!staged.delete())throw new IllegalStateException("Cannot clear stale staged output");
  if("DOWNLOADING".equals(taskStatus)){repo.transitionTask(taskId,"DOWNLOADING","VERIFYING","所有分段已验证",System.currentTimeMillis());taskStatus="VERIFYING";}
  if("VERIFYING".equals(taskStatus)){repo.transitionTask(taskId,"VERIFYING","MERGING","开始合并",System.currentTimeMillis());taskStatus="MERGING";}
  try{
   // A leftover output is not proof of success. Rebuild merge from verified segments.
   if("MERGING".equals(taskStatus)){
    if(merged.exists()&&!merged.delete())throw new IllegalStateException("Cannot clear interrupted merge");
    FragmentedMp4.assemble(init,media,merged,cancellation);
   }
   if(!merged.isFile()||merged.length()==0)throw new IllegalStateException("Merged media unavailable");
   if("mp3".equalsIgnoreCase(format)){
    if("MERGING".equals(taskStatus))repo.transitionTask(taskId,"MERGING","CONVERTING","开始 MP3 转码",System.currentTimeMillis());
    if(staged.exists()&&!staged.delete())throw new IllegalStateException("Cannot clear staged output");
    if(remote!=null)remote.convert("mp3",merged,staged,cancellation);else Mp3Transcoder.convert(merged,staged,cancellation);

   }else{
    if(staged.exists()&&!staged.delete())throw new IllegalStateException("Cannot clear staged output");
    if(remote!=null)remote.convert("m4a",merged,staged,cancellation);else DashAudio.remuxToM4a(merged,staged,cancellation);

   }
   cancellation.checkpoint();
   OutputVerifier.verify(staged,1,-1,null);
   cancellation.checkpoint();
   FencedOutputPublisher.publish(staged,output,lease);
   cancellation.checkpoint();
   repo.transitionTask(taskId,"mp3".equalsIgnoreCase(format)?"CONVERTING":"MERGING","COMPLETED","输出验证完成",System.currentTimeMillis());
   return true;
  }catch(Exception ex){
   String state="mp3".equalsIgnoreCase(format)?"CONVERTING":"MERGING";
   repo.transitionTask(taskId,state,"FAILED",ex.getMessage(),System.currentTimeMillis());
   throw ex;
  }
 }
}
