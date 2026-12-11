package com.example.biliaudio;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Sequential authorized static-MPD fragment fetcher with bounded retries and progress. */
public final class MpdBatchDownloader {
 public interface Listener { void onProgress(int finished,int total,long bytes,String message); }
 private final AtomicBoolean cancelled=new AtomicBoolean();
 private final android.content.Context context;
 public MpdBatchDownloader(android.content.Context context){this.context=context.getApplicationContext();}
 public void cancel(){cancelled.set(true);}
 public void download(MpdTimeline.Plan plan,File directory,Listener listener)throws Exception {
  if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Cannot create output directory");
  List<String> urls=new ArrayList<>();urls.add(plan.init);urls.addAll(plan.media);
  int total=urls.size();long bytes=0;
  for(int i=0;i<total;i++){
   if(cancelled.get())throw new InterruptedIOException("Cancelled");
   File target=new File(directory,i==0?"init.mp4":String.format(Locale.ROOT,"seg_%05d.m4s",i));
   if(target.isFile()&&target.length()>0){bytes+=target.length();listener.onProgress(i+1,total,bytes,"Already downloaded");continue;}
   Exception last=null;
   for(int attempt=1;attempt<=3;attempt++){
    if(cancelled.get())throw new InterruptedIOException("Cancelled");
    try{downloadOne(urls.get(i),target);last=null;break;}
    catch(Exception e){last=e;listener.onProgress(i,total,bytes,"Fragment "+i+" retry "+attempt+": "+e.getMessage());if(attempt<3)Thread.sleep(500L*attempt);}
   }
   if(last!=null)throw new IOException("Fragment "+i+" failed after 3 attempts",last);
   bytes+=target.length();listener.onProgress(i+1,total,bytes,"Downloaded fragment "+i);
  }
 }
 private void downloadOne(String url,File dest)throws Exception {
  URI uri=new URI(url);if(!"https".equalsIgnoreCase(uri.getScheme()))throw new IOException("HTTPS only");
  File temp=new File(dest.getAbsolutePath()+".part");HttpURLConnection c=null;
  try{
   c=ProxySettings.connect(context,url);c.setConnectTimeout(12000);c.setReadTimeout(15000);
   c.setRequestProperty("Accept-Encoding","identity");
   if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());
   long expected=c.getContentLengthLong(),received=0;
   try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(temp,false)){
    byte[] buf=new byte[65536];int n;
    while((n=in.read(buf))!=-1){if(cancelled.get())throw new InterruptedIOException("Cancelled");out.write(buf,0,n);received+=n;}
    out.getFD().sync();
   }
   if(received==0||(expected>=0&&received!=expected))throw new IOException("Incomplete fragment");
   if(!temp.renameTo(dest))throw new IOException("Cannot finalize fragment");
  }finally{if(c!=null)c.disconnect();if(temp.exists())temp.delete();}
 }
}
