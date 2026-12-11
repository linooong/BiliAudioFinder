package com.example.biliaudio;

import android.database.Cursor;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
/** On launch, reconcile persisted segment state against files without auto-starting network work. */
public final class SegmentRecoveryManager {
 public static final class Report {
  public int tasksScanned,segmentsScanned,segmentsReset,segmentsReady,tasksQueued,tasksPaused;
  public final List<String> warnings=new ArrayList<>();
 }
 private final DownloadRepository repo;
 public SegmentRecoveryManager(DownloadRepository repository){repo=repository;}
 private static boolean hasFile(String path){return path!=null&&!path.isEmpty()&&new File(path).isFile();}
 /** Must run on background thread after all old download workers have stopped. */
 public Report recover(long now){
  Report report=new Report();
  try(Cursor tasks=repo.tasks()){
   while(tasks.moveToNext()){
    report.tasksScanned++;
    String taskId=tasks.getString(tasks.getColumnIndexOrThrow("task_id"));
    String status=tasks.getString(tasks.getColumnIndexOrThrow("status"));
    String desired=tasks.getString(tasks.getColumnIndexOrThrow("desired_state"));
    if("COMPLETED".equals(status)||"CANCELLED".equals(status))continue;
    // Reconcile segments first. VERIFIED requires a durable file with the recorded length.
    try(Cursor segments=repo.segments(taskId)){
     while(segments.moveToNext()){
      report.segmentsScanned++;
      long id=segments.getLong(segments.getColumnIndexOrThrow("segment_id"));
      String state=segments.getString(segments.getColumnIndexOrThrow("status"));
      String tmp=segments.getString(segments.getColumnIndexOrThrow("temp_path"));
      String fin=segments.getString(segments.getColumnIndexOrThrow("final_path"));
      long expected=segments.isNull(segments.getColumnIndexOrThrow("expected_bytes"))?-1:segments.getLong(segments.getColumnIndexOrThrow("expected_bytes"));
      File finalFile=hasFile(fin)?new File(fin):null;
      File part=hasFile(tmp)?new File(tmp):null;
      boolean validFinal=finalFile!=null&&finalFile.length()>0&&(expected<0||finalFile.length()==expected);
      if("VERIFIED".equals(state)){
       if(validFinal){report.segmentsReady++;continue;}
       repo.transitionSegment(id,"VERIFIED","PENDING",part==null?0:part.length(),expected<0?null:expected,null,null,"恢复时发现已验证文件缺失或大小变化",now);
       report.segmentsReset++;continue;
      }
      if("DOWNLOADING".equals(state)||"DOWNLOADED".equals(state)){
       long bytes=part==null?0:part.length();
       if("DOWNLOADED".equals(state)&&validFinal){
        // Do not promote to VERIFIED without checksum/media validation.
        report.warnings.add("Segment "+id+" downloaded; verification required");continue;
       }
       repo.transitionSegment(id,state,"PENDING",bytes,expected<0?null:expected,null,null,"恢复中断分段，等待重新验证资源",now);
       report.segmentsReset++;
      }
     }
    }
    if("PAUSED".equals(status)&&"PAUSE".equals(desired)){report.tasksPaused++;continue;}
    if("FAILED".equals(status)&&"RUN".equals(desired)){repo.transitionTask(taskId,"FAILED","RECOVERING","重新检查失败任务",now);status="RECOVERING";}
    else if(!"RECOVERING".equals(status)&&DownloadStateMachine.canTask(status,"RECOVERING")){
     repo.transitionTask(taskId,status,"RECOVERING","应用重启后恢复",now);status="RECOVERING";
    }
    if("RECOVERING".equals(status)){
     String target="RUN".equals(desired)?"QUEUED":"PAUSED";
     repo.transitionTask(taskId,"RECOVERING",target,"恢复完成，等待调度",now);
     if("QUEUED".equals(target))report.tasksQueued++;else report.tasksPaused++;
    }
   }
  }
  return report;
 }
}
