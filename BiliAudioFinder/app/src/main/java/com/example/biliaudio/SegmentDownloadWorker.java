package com.example.biliaudio;

import android.database.Cursor;
import java.io.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** One segment per invocation. Network work must run off the main thread. */
public final class SegmentDownloadWorker {
 private final DownloadRepository repo; private final android.content.Context context;
 private final TaskLeaseManager leases; private final String owner; private final long token;
 private boolean lostLease=false;
 private final AtomicBoolean stop = new AtomicBoolean();
 private volatile HttpURLConnection connection;
 public SegmentDownloadWorker(DownloadRepository repo,TaskLeaseManager leases,String owner,long token,android.content.Context context){this.context=context.getApplicationContext();this.repo=repo;this.leases=leases;this.owner=owner;this.token=token;}
 public void requestStop(){stop.set(true);HttpURLConnection c=connection;if(c!=null)c.disconnect();}
 public boolean execute(String taskId,long segmentId)throws Exception {
  String url,tmp,dest,state,etag,modified;long expected;int retries=0;
  try(Cursor c=repo.segments(taskId)){
   boolean found=false;url=tmp=dest=state=etag=modified=null;expected=-1;
   while(c.moveToNext())if(c.getLong(c.getColumnIndexOrThrow("segment_id"))==segmentId){
    found=true;url=c.getString(c.getColumnIndexOrThrow("url"));tmp=c.getString(c.getColumnIndexOrThrow("temp_path"));dest=c.getString(c.getColumnIndexOrThrow("final_path"));state=c.getString(c.getColumnIndexOrThrow("status"));etag=c.getString(c.getColumnIndexOrThrow("etag"));modified=c.getString(c.getColumnIndexOrThrow("last_modified"));int col=c.getColumnIndexOrThrow("expected_bytes");if(!c.isNull(col))expected=c.getLong(col);retries=c.getInt(c.getColumnIndexOrThrow("retry_count"));break;
   }
   if(!found)throw new IOException("Segment missing: "+segmentId);
  }
  if("VERIFIED".equals(state)||"DOWNLOADED".equals(state))return true;
  if(!"PENDING".equals(state)&&!"PAUSED".equals(state)&&!"RETRY_WAIT".equals(state))return false;
  File part=new File(tmp),target=new File(dest);File parent=part.getParentFile();if(parent==null||!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Cannot create segment directory");
  long offset=part.exists()?part.length():0;
  String validator=HttpRangeValidator.ifRange(etag,modified);
  if(offset>0&&validator==null)offset=0;
  if(!"https".equalsIgnoreCase(new URI(url).getScheme()))throw new IOException("HTTPS required");
  HttpURLConnection c=null;long done=offset,total=expected;String nextEtag=etag,nextModified=modified;
  try(SegmentFileLock ignored=new SegmentFileLock(part)) {
  if(!repo.transitionSegmentFenced(taskId,segmentId,owner,token,state,"DOWNLOADING",offset,expected<0?null:expected,etag,modified,"开始或恢复分段",System.currentTimeMillis()))return false;
  try {
   c=ProxySettings.connect(context,url);connection=c;c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(12000);c.setRequestProperty("Accept-Encoding","identity");
   if(offset>0){c.setRequestProperty("Range","bytes="+offset+"-");c.setRequestProperty("If-Range",validator);}
   int code=c.getResponseCode();
   HttpRangeValidator.Decision decision=HttpRangeValidator.decide(offset,expected,etag,modified,code,c.getHeaderField("Content-Range"),c.getContentLengthLong(),c.getHeaderField("ETag"),c.getHeaderField("Last-Modified"));
   if(decision.action==HttpRangeValidator.Action.FAIL||decision.action==HttpRangeValidator.Action.COMPLETE)throw new IOException(decision.reason);
   boolean append=decision.action==HttpRangeValidator.Action.APPEND;
   if(!append)done=0;
   total=decision.total;nextEtag=c.getHeaderField("ETag");nextModified=c.getHeaderField("Last-Modified");
   try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(part,append)){
    byte[] buf=new byte[65536];int n;
    long nextHeartbeat=System.currentTimeMillis()+15000;
    while((n=in.read(buf))!=-1){
     if(System.currentTimeMillis()>=nextHeartbeat){if(!leases.renew(taskId,owner,token,System.currentTimeMillis(),60000)){lostLease=true;throw new IOException("Lease lost");}nextHeartbeat=System.currentTimeMillis()+15000;}
     if(stop.get())throw new InterruptedIOException("Paused or cancelled");out.write(buf,0,n);done+=n;}
    out.getFD().sync();
   }
   if(!leases.renew(taskId,owner,token,System.currentTimeMillis(),60000)){lostLease=true;throw new IOException("Lease lost before finalize");}
   if(total>=0&&done!=total)throw new IOException("Incomplete segment");
   if(target.exists())throw new IOException("Target already exists");
   if(!part.renameTo(target))throw new IOException("Cannot finalize segment");
   if(!leases.valid(taskId,owner,token,System.currentTimeMillis())){lostLease=true;return false;}
   if(!repo.transitionSegmentFenced(taskId,segmentId,owner,token,"DOWNLOADING","DOWNLOADED",done,total<0?null:total,nextEtag,nextModified,"下载完毕，待校验",System.currentTimeMillis()))return false;
   return true;
  }catch(Exception e){
   if(lostLease)return false; // another worker owns this task; do not mutate its state.
   long actual=part.isFile()?part.length():0;
   String next=stop.get()?"PAUSED":"RETRY_WAIT";
   repo.transitionSegmentFenced(taskId,segmentId,owner,token,"DOWNLOADING",next,actual,total<0?null:Math.max(actual,total),nextEtag,nextModified,e.getMessage(),System.currentTimeMillis());
   if(!stop.get())repo.scheduleRetry(segmentId,retries+1,System.currentTimeMillis());
   return false;
  }finally{if(c!=null)c.disconnect();connection=null;}
  }
 }
}
