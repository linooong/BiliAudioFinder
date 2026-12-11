package com.example.biliaudio;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
/** Joins one unencrypted fMP4 representation's init segment and ordered moof/mdat fragments. */
public final class FragmentedMp4 {
 private static long u32(byte[] b,int i){return ((b[i]&255L)<<24)|((b[i+1]&255L)<<16)|((b[i+2]&255L)<<8)|(b[i+3]&255L);}
 private static void read(InputStream in,byte[] b,int n)throws IOException{int p=0;while(p<n){int k=in.read(b,p,n-p);if(k<0)throw new EOFException("box header truncated");p+=k;}}
 private static void skip(InputStream in,long count)throws IOException{byte[] b=new byte[65536];while(count>0){int n=in.read(b,0,(int)Math.min(count,b.length));if(n<0)throw new EOFException("box body truncated");count-=n;}}
 private static void validate(File f,boolean init)throws IOException{
  if(!f.isFile()||f.length()<16)throw new IOException("Invalid file: "+f);
  boolean ftyp=false,moov=false,moof=false,mdat=false;
  try(InputStream in=new FileInputStream(f)){long remain=f.length();while(remain>0){if(remain<8)throw new IOException("Truncated box");byte[] h=new byte[8];read(in,h,8);long size=u32(h,0);int header=8;String type=new String(h,4,4,StandardCharsets.US_ASCII);if(size==1){byte[] ext=new byte[8];if(remain<16)throw new IOException("Invalid extended header");read(in,ext,8);size=(u32(ext,0)<<32)|u32(ext,4);header=16;}if(size==0)size=remain;if(size<header||size>remain)throw new IOException("Invalid box length: "+type);if("ftyp".equals(type))ftyp=true;if("moov".equals(type))moov=true;if("moof".equals(type))moof=true;if("mdat".equals(type))mdat=true;if("pssh".equals(type)||"senc".equals(type))throw new IOException("Protected media not supported");skip(in,size-header);remain-=size;}}
  if(init?(!ftyp||!moov||moof):(!moof||!mdat||moov))throw new IOException("Unexpected init/media boxes: "+f.getName());
 }
 private static void copy(File f,OutputStream out)throws IOException{try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}}
 public static void assemble(File init,List<File> media,File output)throws IOException{assemble(init,media,output,MediaCancellation.NONE);}
 public static void assemble(File init,List<File> media,File output,MediaCancellation cancellation)throws IOException{
  if(media==null||media.isEmpty())throw new IOException("Missing media segments");if(output.exists())throw new IOException("Output exists");validate(init,true);for(File f:media)validate(f,false);
  File temp=new File(output.getAbsolutePath()+".part");if(temp.exists())throw new IOException("Temp exists");boolean success=false;
  try(FileOutputStream out=new FileOutputStream(temp)){cancellation.checkpoint();copy(init,out);for(File f:media){cancellation.checkpoint();copy(f,out);}out.getFD().sync();success=true;}finally{if(!success)temp.delete();}
  cancellation.checkpoint();if(!temp.renameTo(output)){temp.delete();throw new IOException("Cannot finalize output");}
 }
}
