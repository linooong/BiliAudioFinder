package com.example.biliaudio;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import java.io.File;
import java.io.FileInputStream;
import java.security.MessageDigest;
/** Format, duration and optional expected SHA-256 validation before publishing output. */
public final class OutputVerifier {
 public static final class Result {
  public final String mime, sha256; public final long durationUs, bytes;
  Result(String mime,long durationUs,long bytes,String sha256){this.mime=mime;this.durationUs=durationUs;this.bytes=bytes;this.sha256=sha256;}
 }
 private static String hex(byte[] bytes){StringBuilder b=new StringBuilder();for(byte v:bytes)b.append(String.format(java.util.Locale.ROOT,"%02x",v&255));return b.toString();}
 public static Result verify(File file,long minDurationUs,long maxDurationUs,String expectedSha256)throws Exception{
  if(!file.isFile()||file.length()<128)throw new IllegalStateException("Output missing or too short");
  MediaExtractor ex=new MediaExtractor();String mime=null;long duration=-1;
  try{ex.setDataSource(file.getAbsolutePath());
   for(int i=0;i<ex.getTrackCount();i++){MediaFormat f=ex.getTrackFormat(i);String m=f.getString(MediaFormat.KEY_MIME);
    if(m!=null&&m.startsWith("audio/")){mime=m;if(f.containsKey(MediaFormat.KEY_DURATION))duration=f.getLong(MediaFormat.KEY_DURATION);break;}}
  }finally{ex.release();}
  if(mime==null||duration<=0)throw new IllegalStateException("Output has no decodable audio track/duration");
  if(minDurationUs>0&&duration<minDurationUs||maxDurationUs>0&&duration>maxDurationUs)throw new IllegalStateException("Output duration out of expected range");
  MessageDigest md=MessageDigest.getInstance("SHA-256");try(FileInputStream in=new FileInputStream(file)){byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)md.update(buf,0,n);}
  String sha=hex(md.digest());if(expectedSha256!=null&&!expectedSha256.isEmpty()&&!sha.equalsIgnoreCase(expectedSha256))throw new IllegalStateException("Output SHA-256 mismatch");
  return new Result(mime,duration,file.length(),sha);
 }
}
