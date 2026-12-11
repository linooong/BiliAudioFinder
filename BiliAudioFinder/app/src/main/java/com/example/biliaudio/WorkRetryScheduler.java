package com.example.biliaudio;
import android.content.Context;
import androidx.work.*;
import java.util.concurrent.TimeUnit;
/** Unique durable work requests survive normal app process death and reboot. */
public final class WorkRetryScheduler {
 private static final String PERIODIC="bili-recovery-periodic";
 private static final String IMMEDIATE="bili-recovery-once";
 private WorkRetryScheduler(){}
 private static Constraints network(Context context){
  NetworkPolicy.Mode mode=DownloadPreferences.mode(context);
  NetworkType type=mode==NetworkPolicy.Mode.WIFI_ONLY?NetworkType.UNMETERED:NetworkType.CONNECTED;
  return new Constraints.Builder().setRequiredNetworkType(type).build();
 }
 public static void install(Context context){
  PeriodicWorkRequest request=new PeriodicWorkRequest.Builder(DownloadRecoveryWorker.class,15,TimeUnit.MINUTES)
   .setConstraints(network(context)).setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build();
  WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC,ExistingPeriodicWorkPolicy.UPDATE,request);
 }
 public static void wake(Context context){
  OneTimeWorkRequest request=new OneTimeWorkRequest.Builder(DownloadRecoveryWorker.class)
   .setConstraints(network(context)).setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build();
  WorkManager.getInstance(context).enqueueUniqueWork(IMMEDIATE,ExistingWorkPolicy.KEEP,request);
 }
}
