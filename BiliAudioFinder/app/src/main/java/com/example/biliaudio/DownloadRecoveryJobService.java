package com.example.biliaudio;
import android.app.job.JobParameters;
import android.app.job.JobService;
/** Reconciles database after reboot. Android restrictions may prohibit immediate long downloads. */
public final class DownloadRecoveryJobService extends JobService {
 @Override public boolean onStartJob(JobParameters params){
  new Thread(()->{
   try(DownloadDatabaseHelper helper=new DownloadDatabaseHelper(this)){
    DownloadRepository repo=new DownloadRepository(helper);
    new SegmentRecoveryManager(repo).recover(System.currentTimeMillis());
    new MediaJobDispatcher(repo,helper,this).recover(System.currentTimeMillis());
    OwnedMediaCleanup.clean(this,new MediaSessionStore(helper));
    WorkRetryScheduler.install(this);WorkRetryScheduler.wake(this);
   }catch(Exception ignored){}finally{jobFinished(params,false);}
  },"bili-recovery").start();return true;
 }
 @Override public boolean onStopJob(JobParameters params){return true;}
}
