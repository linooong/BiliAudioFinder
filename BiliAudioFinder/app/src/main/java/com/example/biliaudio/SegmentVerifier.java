package com.example.biliaudio;
import android.database.Cursor;
import java.io.*;
import java.security.MessageDigest;
/** Verify file length and optional trusted SHA-256 before promoting DOWNLOADED to VERIFIED. */
public final class SegmentVerifier {
 private final DownloadRepository repo;
 public SegmentVerifier(DownloadRepository repo){this.repo=repo;}
 public boolean verify(String taskId,long segmentId)throws Exception{
  try(Cursor c=repo.segments(taskId)){
   while(c.moveToNext())if(c.getLong(c.getColumnIndexOrThrow("segment_id"))==segmentId){
    if(!"DOWNLOADED".equals(c.getString(c.getColumnIndexOrThrow("status"))))return false;
    File file=new File(c.getString(c.getColumnIndexOrThrow("final_path")));
    int col=c.getColumnIndexOrThrow("expected_bytes");Long expected=c.isNull(col)?null:c.getLong(col);
    String hash=c.getString(c.getColumnIndexOrThrow("sha256_expected"));
    if(!file.isFile()||file.length()==0||expected!=null&&file.length()!=expected)return false;
    if(hash!=null&&!hash.isEmpty()){
     MessageDigest md=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}
     StringBuilder hex=new StringBuilder();for(byte b:md.digest())hex.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
     if(!hash.equalsIgnoreCase(hex.toString()))return false;
    }
    repo.transitionSegment(segmentId,"DOWNLOADED","VERIFIED",file.length(),expected,c.getString(c.getColumnIndexOrThrow("etag")),c.getString(c.getColumnIndexOrThrow("last_modified")),"校验通过",System.currentTimeMillis());return true;
   }
  }
  return false;
 }
}
