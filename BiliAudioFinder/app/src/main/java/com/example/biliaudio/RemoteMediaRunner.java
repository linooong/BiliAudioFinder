package com.example.biliaudio;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.io.*;
import java.nio.file.*;
import java.util.UUID;
import java.util.concurrent.*;
/** Blocking adapter for scheduler threads; the codec itself runs in :media. */
public final class RemoteMediaRunner {
 private final Context context;private final MediaSessionStore sessions;private final String jobId;private final long generation;
 public RemoteMediaRunner(Context context,MediaSessionStore sessions,String jobId,long generation){this.context=context.getApplicationContext();this.sessions=sessions;this.jobId=jobId;this.generation=generation;}
 public void convert(String mode,File source,File staged,MediaCancellation cancellation)throws Exception{
  File privateDir=new File(context.getFilesDir(),"media-ipc");
  if(!privateDir.isDirectory()&&!privateDir.mkdirs())throw new IOException("Cannot create IPC directory");
  String id=UUID.randomUUID().toString();File input=new File(privateDir,id+".input");
  File remoteOut=new File(new File(context.getFilesDir(),".staging"),id+".generation-1.tmp");
  if(!remoteOut.getParentFile().isDirectory()&&!remoteOut.getParentFile().mkdirs())throw new IOException("Cannot create staging");
  String session=sessions.create(jobId,generation,input.getAbsolutePath(),remoteOut.getAbsolutePath(),System.currentTimeMillis());
  boolean complete=false;
  try{
   Files.copy(source.toPath(),input.toPath());
   CountDownLatch done=new CountDownLatch(1);String[] error=new String[1];
   MediaProcessSupervisor supervisor=new MediaProcessSupervisor(context,600000,15000);
   new Handler(Looper.getMainLooper()).post(()->supervisor.run(mode,input,remoteOut,new MediaProcessSupervisor.Callback(){
    @Override public void started(int pid){sessions.started(session,pid,System.currentTimeMillis());}
    @Override public void exitConfirmed(String reason){sessions.exit(session,true,reason,System.currentTimeMillis());}
    @Override public void exitUnconfirmed(String reason){sessions.exit(session,false,reason,System.currentTimeMillis());}
    @Override public void finished(File f){sessions.finished(session,System.currentTimeMillis());done.countDown();}
    @Override public void failed(String reason){error[0]=reason;done.countDown();}
   }));
   try {
    while(!done.await(500,TimeUnit.MILLISECONDS))cancellation.checkpoint();
   } catch(Exception cancelled) {
    new Handler(Looper.getMainLooper()).post(()->supervisor.cancel(remoteOut));
    throw cancelled;
   }
   cancellation.checkpoint();
   if(error[0]!=null)throw new IOException(error[0]);
   if(!remoteOut.isFile()||remoteOut.length()==0)throw new IOException("Remote output missing");
   Files.copy(remoteOut.toPath(),staged.toPath());
   complete=true;
  }finally{
   // On uncertain remote termination do not delete a file another process may still write.
   // The age-based orphan sweeper will remove it after a safety delay.
   if(complete){input.delete();remoteOut.delete();}
  }
 }
}
