package com.example.biliaudio;

import android.app.*;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.content.pm.ServiceInfo;
/** User-visible download service. Start from a user action while app is foreground. */
public final class DownloadForegroundService extends Service {
 public static final String ACTION_START="com.example.biliaudio.START_DOWNLOADS";
 public static final String ACTION_STOP="com.example.biliaudio.STOP_DOWNLOADS";
 private static final String CHANNEL="bili_audio_downloads";
 private DownloadDatabaseHelper db;
 private DownloadScheduler scheduler;
 @Override public void onCreate(){super.onCreate();db=new DownloadDatabaseHelper(this);scheduler=new DownloadScheduler(new DownloadRepository(db),db,this);
  if(Build.VERSION.SDK_INT>=26){NotificationChannel channel=new NotificationChannel(CHANNEL,"音频下载",NotificationManager.IMPORTANCE_LOW);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);}
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){
  if(intent!=null&&ACTION_STOP.equals(intent.getAction())){scheduler.stop();stopForeground(true);stopSelf();return START_NOT_STICKY;}
  Notification.Builder builder=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
  Notification note=builder.setContentTitle("B站音频助手").setContentText("正在管理音频下载任务").setSmallIcon(android.R.drawable.stat_sys_download).setOngoing(true).build();
  if(Build.VERSION.SDK_INT>=29)startForeground(3001,note,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);else startForeground(3001,note);
  scheduler.start();return START_STICKY;
 }
 @Override public void onDestroy(){scheduler.stop();db.close();super.onDestroy();}
 @Override public IBinder onBind(Intent intent){return null;}
}
