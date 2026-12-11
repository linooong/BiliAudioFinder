package com.example.biliaudio;
import android.content.*;
import android.os.*;
import java.io.File;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
/** One-shot remote codec supervisor, including process-death confirmation. */
public final class MediaProcessSupervisor {
 public interface Callback {void finished(File staged);void failed(String reason);default void started(int pid){} default void exitConfirmed(String reason){} default void exitUnconfirmed(String reason){}}
 private final Context context;
 private final Handler main=new Handler(Looper.getMainLooper());
 private final long timeoutMs,heartbeatTimeoutMs;
 private final AtomicBoolean ended=new AtomicBoolean();
 private boolean bound;
 private Messenger remote;
 private IBinder remoteBinder;
 private IBinder.DeathRecipient deathRecipient;
 private ServiceConnection connection;
 private Runnable watchdog;
 private long startAt,lastHeartbeat;
 private int remotePid=-1;
 private boolean aborting;
 private String abortReason;
 private File staged;
 private Callback callback;
 public MediaProcessSupervisor(Context context,long timeoutMs,long heartbeatTimeoutMs){
  if(timeoutMs<1000||heartbeatTimeoutMs<1000||heartbeatTimeoutMs>=timeoutMs)throw new IllegalArgumentException("Invalid timeouts");
  this.context=context.getApplicationContext();this.timeoutMs=timeoutMs;this.heartbeatTimeoutMs=heartbeatTimeoutMs;
 }
 public void run(String mode,File input,File staged,Callback cb){
  if(Looper.myLooper()!=Looper.getMainLooper())throw new IllegalStateException("Call run on main thread");
  if(callback!=null)throw new IllegalStateException("Supervisor is single-use");
  callback=cb;this.staged=staged;
  try{MediaPathPolicy.validate(context,input,staged,mode);}catch(IOException e){finish(false,e.getMessage());return;}
  final String job=UUID.randomUUID().toString();startAt=lastHeartbeat=SystemClock.elapsedRealtime();
  Messenger replies=new Messenger(new Handler(Looper.getMainLooper(),m->{
   if(ended.get()||m.getData()==null||!job.equals(m.getData().getString(MediaWorkerProtocol.JOB)))return true;
   if(m.what==MediaWorkerProtocol.STARTED){int pid=m.getData().getInt(MediaWorkerProtocol.PID,-1);if(pid>0&&pid!=Process.myPid()&&Process.getUidForPid(pid)==Process.myUid()){remotePid=pid;callback.started(pid);}lastHeartbeat=SystemClock.elapsedRealtime();}
   else if(m.what==MediaWorkerProtocol.HEARTBEAT)lastHeartbeat=SystemClock.elapsedRealtime();
   else if(m.what==MediaWorkerProtocol.FINISHED){if(!aborting)finish(true,null);}
   else if(m.what==MediaWorkerProtocol.FAILED)beginAbort("Remote failed: "+m.getData().getString(MediaWorkerProtocol.ERROR));
   return true;
  }));
  connection=new ServiceConnection(){
   @Override public void onServiceConnected(ComponentName name,IBinder binder){
    if(ended.get())return;remoteBinder=binder;remote=new Messenger(binder);
    deathRecipient=()->main.post(()->onDeath("Binder death confirmed"));
    try{binder.linkToDeath(deathRecipient,0);}catch(RemoteException e){onDeath("Binder already dead");return;}
    Message m=Message.obtain(null,MediaWorkerProtocol.RUN);m.replyTo=replies;
    Bundle b=new Bundle();b.putString(MediaWorkerProtocol.JOB,job);b.putString(MediaWorkerProtocol.MODE,mode);
    b.putString(MediaWorkerProtocol.INPUT,input.getAbsolutePath());b.putString(MediaWorkerProtocol.OUTPUT,staged.getAbsolutePath());m.setData(b);
    try{remote.send(m);}catch(RemoteException e){beginAbort("IPC send failed");}
   }
   @Override public void onServiceDisconnected(ComponentName name){onDeath("Remote disconnected");}
   @Override public void onBindingDied(ComponentName name){onDeath("Remote binding died");}
  };
  watchdog=new Runnable(){@Override public void run(){
   if(ended.get())return;long now=SystemClock.elapsedRealtime();
   if(now-startAt>=timeoutMs)beginAbort("Total media timeout");
   else if(now-lastHeartbeat>=heartbeatTimeoutMs)beginAbort("Media heartbeat timeout");
   else main.postDelayed(this,1000);
  }};
  try{bound=context.bindService(new Intent(context,IsolatedMediaService.class),connection,Context.BIND_AUTO_CREATE);}
  catch(RuntimeException ex){finish(false,"Bind error: "+ex.getMessage());return;}
  if(!bound){finish(false,"Cannot bind remote service");return;}
  main.postDelayed(watchdog,1000);
 }
 public void cancel(File ignored){main.post(()->beginAbort("Cancelled"));}
 private void beginAbort(String reason){
  if(ended.get()||aborting)return;aborting=true;abortReason=reason;
  if(remote!=null)try{remote.send(Message.obtain(null,MediaWorkerProtocol.ABORT));}catch(RemoteException ignored){}
  // Only terminate the PID reported by our private service and verified to share our UID.
  if(remotePid>0&&remotePid!=Process.myPid()&&Process.getUidForPid(remotePid)==Process.myUid())Process.killProcess(remotePid);
  main.postDelayed(()->{if(!ended.get()){callback.exitUnconfirmed(reason);finish(false,reason+"; process exit unconfirmed");};},3000);
 }
 private void onDeath(String reason){if(ended.get())return;callback.exitConfirmed(reason);finish(false,aborting?abortReason+"; "+reason:reason);}
 private void finish(boolean success,String reason){
  if(!ended.compareAndSet(false,true))return;
  if(watchdog!=null)main.removeCallbacks(watchdog);
  if(remoteBinder!=null&&deathRecipient!=null){try{remoteBinder.unlinkToDeath(deathRecipient,0);}catch(Exception ignored){}}
  if(bound){try{context.unbindService(connection);}catch(IllegalArgumentException ignored){}bound=false;}
  if(success)callback.finished(staged);else callback.failed(reason);
 }
}
