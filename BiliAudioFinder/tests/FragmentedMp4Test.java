package com.example.biliaudio;
import java.io.File;
import java.util.Arrays;
public class FragmentedMp4Test {
 public static void main(String[] args)throws Exception{
  File d=new File(args[0]);File out=new File(d,"assembled_test.mp4");
  if(out.exists())out.delete();
  FragmentedMp4.assemble(new File(d,"init.mp4"),Arrays.asList(new File(d,"seg_001.m4s"),new File(d,"seg_002.m4s"),new File(d,"seg_003.m4s")),out);
  if(out.length()<1000)throw new AssertionError("Empty result");
  System.out.println("PASS fMP4 assembled bytes="+out.length());
 }
}
