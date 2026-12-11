package com.example.biliaudio;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
/** Keeps a task lease alive while native media operations are blocking. */
public final class MediaLeaseHeartbeat implements AutoCloseable, MediaCancellation {
 private final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
 private final AtomicBoolean lost=new AtomicBoolean(false);
 public MediaLeaseHeartbeat(TaskLeaseManager leases,String taskId,String owner,long generation){
  timer.scheduleAtFixedRate(()->{
   try {if(!leases.renew(taskId,owner,generation,System.currentTimeMillis(),60000))lost.set(true);}
   catch(Exception ex){lost.set(true);}
  },0,10,TimeUnit.SECONDS);
 }
 public boolean lost(){return lost.get();}
 @Override public void checkpoint() throws java.io.InterruptedIOException {if(lost.get()||Thread.currentThread().isInterrupted())throw new java.io.InterruptedIOException("Media lease lost or interrupted");}
 @Override public void close(){timer.shutdownNow();}
}
