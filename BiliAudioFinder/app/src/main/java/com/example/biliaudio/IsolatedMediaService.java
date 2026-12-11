package com.example.biliaudio;
import android.app.Service;
import android.content.Intent;
import android.os.*;
import java.io.File;
import java.util.concurrent.*;
/** Runs codec operations in a separate app process (:media), never publishes final output. */
public final class IsolatedMediaService extends Service {
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Handler main=new Handler(Looper.getMainLooper());
 private volatile Future<?> active;
 private volatile boolean processing;
 private final ScheduledExecutorService pulse=Executors.newSingleThreadScheduledExecutor();
 private final Messenger messenger=new Messenger(new Handler(Looper.getMainLooper(),msg->{
  if(msg.what==MediaWorkerProtocol.ABORT){
   Future<?> f=active;if(f!=null)f.cancel(true);
   // Hard termination is confined to the :media process, never the UI process.
   android.os.Process.killProcess(android.os.Process.myPid());return true;
  }
  if(msg.what!=MediaWorkerProtocol.RUN||active!=null)return true;
  Bundle b=msg.getData();Messenger reply=msg.replyTo;
  String job=b.getString(MediaWorkerProtocol.JOB),mode=b.getString(MediaWorkerProtocol.MODE);
  String input=b.getString(MediaWorkerProtocol.INPUT),output=b.getString(MediaWorkerProtocol.OUTPUT);
  if(reply==null||job==null||input==null||output==null)return true;
  try{MediaPathPolicy.validate(this,new File(input),new File(output),mode);}catch(Exception e){send(reply,MediaWorkerProtocol.FAILED,job,e.getMessage());return true;}
  send(reply,MediaWorkerProtocol.STARTED,job,null);
  processing=true;
  pulse.scheduleAtFixedRate(()->{if(processing)send(reply,MediaWorkerProtocol.HEARTBEAT,job,null);},0,2,TimeUnit.SECONDS);
  active=worker.submit(()->{
   try{
    send(reply,MediaWorkerProtocol.HEARTBEAT,job,null);
    if("mp3".equals(mode))Mp3Transcoder.convert(new File(input),new File(output));
    else if("m4a".equals(mode))DashAudio.remuxToM4a(new File(input),new File(output));
    else throw new IllegalArgumentException("Unsupported media mode");
    send(reply,MediaWorkerProtocol.FINISHED,job,null);
   }catch(Throwable ex){send(reply,MediaWorkerProtocol.FAILED,job,ex.getMessage());}
   finally{processing=false;main.post(()->{active=null;stopSelf();});}
  });
  return true;
 }));
 private void send(Messenger reply,int code,String job,String error){
  try{Message m=Message.obtain(null,code);Bundle b=new Bundle();b.putString(MediaWorkerProtocol.JOB,job);b.putString(MediaWorkerProtocol.ERROR,error);b.putInt(MediaWorkerProtocol.PID,android.os.Process.myPid());m.setData(b);reply.send(m);}catch(RemoteException ignored){}
 }
 @Override public IBinder onBind(Intent intent){return messenger.getBinder();}
 @Override public void onDestroy(){processing=false;pulse.shutdownNow();worker.shutdownNow();super.onDestroy();}
}
