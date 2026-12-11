package com.example.biliaudio;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
/** Schedule recovery on boot, without directly starting a restricted foreground service. */
public final class DownloadBootReceiver extends BroadcastReceiver {
 @Override public void onReceive(Context context,Intent intent){
  if(intent==null||!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()))return;
  JobScheduler js=(JobScheduler)context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
  JobInfo job=new JobInfo.Builder(4501,new ComponentName(context,DownloadRecoveryJobService.class))
    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build();
  if(js!=null)js.schedule(job);
 }
}
