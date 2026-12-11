package com.example.biliaudio;
import java.io.*;
import java.nio.channels.*;
/** Exclusive OS file lock for a single segment. Do not delete lock files while active. */
public final class SegmentFileLock implements AutoCloseable {
 private final RandomAccessFile file;private final FileChannel channel;private final FileLock lock;
 public SegmentFileLock(File target)throws IOException{
  File lockPath=new File(target.getAbsolutePath()+".lock");File parent=lockPath.getParentFile();
  if(parent==null||(!parent.isDirectory()&&!parent.mkdirs()))throw new IOException("Lock directory unavailable");
  file=new RandomAccessFile(lockPath,"rw");channel=file.getChannel();FileLock acquired=null;
  try{acquired=channel.tryLock();}catch(OverlappingFileLockException ignored){}
  if(acquired==null){channel.close();file.close();throw new IOException("Segment already owned by another worker");}
  lock=acquired;
 }
 @Override public void close()throws IOException{try{lock.release();}finally{try{channel.close();}finally{file.close();}}}
}
