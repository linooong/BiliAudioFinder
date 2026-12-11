package com.example.biliaudio;
import android.content.Context;
import java.io.*;
import java.nio.channels.*;
/** Conservative recovery of abandoned private IPC/staging files. Never touches recent files. */
public final class MediaOrphanRecovery {
 private static final long MIN_AGE_MS=24L*60*60*1000;
 public static final class Report {public int removed,retained,errors,quarantined;}
 public static Report recover(Context context,long now){
  Report result=new Report();
  scan(new File(context.getFilesDir(),"media-ipc"),now,result);
  scan(new File(context.getFilesDir(),".staging"),now,result);
  return result;
 }
 private static void scan(File dir,long now,Report result){
  File[] files=dir.listFiles();if(files==null)return;
  for(File f:files){
   if(!f.isFile()||!(f.getName().endsWith(".input")||f.getName().endsWith(".tmp"))){result.retained++;continue;}
   if(f.lastModified()<=0||now-f.lastModified()<MIN_AGE_MS){result.retained++;continue;}
   // No durable file-to-job ownership mapping exists yet. Never delete on age alone.
   result.quarantined++;continue;
   /* File lock cleanup is reserved for a future owner-aware reconciliation implementation.
   File lockFile=new File(f.getAbsolutePath()+".cleanup.lock");
   try(RandomAccessFile raf=new RandomAccessFile(lockFile,"rw");FileChannel ch=raf.getChannel()){
    FileLock lock=null;
    try{lock=ch.tryLock();}catch(OverlappingFileLockException ignored){}
    if(lock==null){result.retained++;continue;}
    try{
     if(now-f.lastModified()>=MIN_AGE_MS&&f.delete())result.removed++;else result.errors++;
    }finally{lock.release();}
   }catch(IOException ex){result.errors++;}
   */
   // Lock files are retained to avoid deleting an inode while another process may lock it.
  }
 }
}
