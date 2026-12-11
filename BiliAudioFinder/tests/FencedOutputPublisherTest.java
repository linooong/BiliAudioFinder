package com.example.biliaudio;
import java.io.*;
import java.nio.file.*;
public class FencedOutputPublisherTest {
 public static void main(String[] args)throws Exception{
  File dir=Files.createTempDirectory("fenced-test").toFile();File target=new File(dir,"output.mp4");File staged=FencedOutputPublisher.stage(target,42);
  try(FileOutputStream out=new FileOutputStream(staged)){out.write(new byte[]{1,2,3});}
  boolean denied=false;try{FencedOutputPublisher.publish(staged,target,()->false);}catch(IOException e){denied=true;}
  if(!denied||target.exists())throw new AssertionError("stale lease published output");
  FencedOutputPublisher.publish(staged,target,()->true);
  if(!target.isFile()||target.length()!=3)throw new AssertionError("publication failed");
  System.out.println("PASS: revoked lease rejected, valid lease published");
 }
}
