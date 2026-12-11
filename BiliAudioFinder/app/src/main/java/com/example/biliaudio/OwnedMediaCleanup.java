package com.example.biliaudio;
import android.content.Context;
import android.database.Cursor;
import java.io.*;
import java.nio.channels.*;
/** Only cleans DB-owned files of confirmed-exited sessions; unknown files are retained. */
public final class OwnedMediaCleanup {
 public static int clean(Context context,MediaSessionStore sessions){
  int removed=0;File root=context.getFilesDir();
  try(Cursor c=sessions.cleanupCandidates()){
   while(c.moveToNext()){
    for(int col=1;col<=2;col++){
     String path=c.getString(col);if(path==null)continue;
     try{
      File file=new File(path).getCanonicalFile();String base=root.getCanonicalPath()+File.separator;
      if(!file.getPath().startsWith(base)||!file.isFile())continue;
      File lockPath=new File(file.getAbsolutePath()+".cleanup.lock");
      try(RandomAccessFile raf=new RandomAccessFile(lockPath,"rw");FileChannel ch=raf.getChannel()){
       FileLock lock=null;try{lock=ch.tryLock();}catch(OverlappingFileLockException ignored){}
       if(lock==null)continue;
       try{if(file.delete())removed++;}finally{lock.release();}
      }
     }catch(Exception ignored){}
    }
   }
  }
  return removed;
 }
}
