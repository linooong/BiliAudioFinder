package com.example.biliaudio;
import android.content.Context;
import java.io.*;
import java.net.URI;
import java.util.*;
/** Basic VOD HLS audio TS downloader; no encrypted segments, key fetches, or DRM. */
public final class HlsAudioDownloader {
 public interface Progress {void update(int done,int total);}
 private static String text(Context c,String url)throws Exception{
  java.net.HttpURLConnection conn=ProxySettings.connect(c,url);
  try{if(conn.getResponseCode()!=200)throw new IOException("HTTP "+conn.getResponseCode());ByteArrayOutputStream b=new ByteArrayOutputStream();try(InputStream in=conn.getInputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){b.write(buf,0,n);if(b.size()>1024*1024)throw new IOException("Playlist too large");}}return b.toString("UTF-8");}finally{conn.disconnect();}
 }
 public static List<String> parseVod(String manifest,String baseUrl)throws Exception{
  if(!manifest.startsWith("#EXTM3U"))throw new IOException("Not an HLS playlist");
  if(!manifest.contains("#EXT-X-ENDLIST"))throw new IOException("Only finished VOD playlists supported");
  if(manifest.contains("#EXT-X-KEY")||manifest.contains("#EXT-X-SESSION-KEY"))throw new IOException("Encrypted HLS not supported");
  if(manifest.contains("#EXT-X-STREAM-INF")||manifest.contains("#EXT-X-MAP")||manifest.contains("#EXT-X-BYTERANGE"))throw new IOException("Variant/fMP4/range HLS not supported");
  URI base=new URI(baseUrl);List<String> out=new ArrayList<>();
  for(String line:manifest.split("\\r?\\n")){
   line=line.trim();if(line.isEmpty()||line.startsWith("#"))continue;
   URI segment=base.resolve(line);if(!"https".equalsIgnoreCase(segment.getScheme()))throw new IOException("HTTPS only");
   if(!segment.getPath().toLowerCase(Locale.ROOT).endsWith(".ts"))throw new IOException("Only TS segments supported");
   out.add(segment.toString());if(out.size()>2000)throw new IOException("Too many segments");
  }
  if(out.isEmpty())throw new IOException("No segments");return out;
 }
 public static void download(Context c,String playlist,File output,Progress progress)throws Exception{
  List<String> urls=parseVod(text(c,playlist),playlist);
  if(output.exists())throw new IOException("Output exists");File temp=new File(output.getAbsolutePath()+".part");
  boolean success=false;
  try(FileOutputStream out=new FileOutputStream(temp,false)){
   for(int i=0;i<urls.size();i++){
    java.net.HttpURLConnection conn=ProxySettings.connect(c,urls.get(i));
    try{if(conn.getResponseCode()!=200)throw new IOException("Segment HTTP "+conn.getResponseCode());
     try(InputStream in=conn.getInputStream()){byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}
    }finally{conn.disconnect();}
    progress.update(i+1,urls.size());
   }
   out.getFD().sync();success=true;
  }finally{if(!success)temp.delete();}
  if(!temp.renameTo(output))throw new IOException("Cannot finalize TS output");
 }
}
