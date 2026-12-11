package com.example.biliaudio;
import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
/** Same-directory staging and guarded publication. Caller must hold a valid DB lease. */
public final class FencedOutputPublisher {
 public interface LeaseCheck { boolean valid(); }
 public static File stage(File output,long generation)throws IOException {
  File parent=output.getParentFile();if(parent==null||(!parent.isDirectory()&&!parent.mkdirs()))throw new IOException("Output directory missing");
  File dir=new File(parent,".staging");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create staging directory");
  return new File(dir,output.getName()+".generation-"+generation+".tmp");
 }
 public static void publish(File staged,File output,LeaseCheck lease)throws IOException {
  if(!staged.isFile()||staged.length()==0)throw new IOException("No verified staged output");
  File guard=new File(output.getAbsolutePath()+".publish.lock");
  try(RandomAccessFile raf=new RandomAccessFile(guard,"rw");FileChannel ch=raf.getChannel();FileLock lock=ch.lock()){
   if(!lease.valid())throw new IOException("Lease revoked before publish");
   if(output.exists())throw new IOException("Output already exists; reconcile before retry");
   try{Files.move(staged.toPath(),output.toPath(),StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException e){throw new IOException("Atomic filesystem move unsupported",e);}
  }
 }
}
