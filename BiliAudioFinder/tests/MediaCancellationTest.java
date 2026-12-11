package com.example.biliaudio;
import java.io.*;
import java.util.*;
public class MediaCancellationTest {
 public static void main(String[] args)throws Exception {
  File d=new File(args[0]);File out=new File(d,"cancelled_test.mp4");if(out.exists())out.delete();
  MediaCancellation cancel=()->{throw new InterruptedIOException("lease revoked");};
  boolean stopped=false;
  try{FragmentedMp4.assemble(new File(d,"init.mp4"),Arrays.asList(new File(d,"seg_001.m4s")),out,cancel);}catch(InterruptedIOException e){stopped=true;}
  if(!stopped||out.exists())throw new AssertionError("Cancellation failed");
  System.out.println("PASS: revoked lease prevents fMP4 publication");
 }
}
