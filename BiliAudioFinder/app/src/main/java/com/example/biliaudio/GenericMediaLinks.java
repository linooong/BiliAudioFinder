package com.example.biliaudio;
import java.net.URI;
import java.util.Locale;
/** Detects publicly addressable media links without circumventing access control. */
public final class GenericMediaLinks {
 public enum Type { AUDIO, DASH_MPD, HLS_M3U8, UNKNOWN }
 private GenericMediaLinks(){}
 public static Type classify(String url){
  if(url==null)return Type.UNKNOWN;
  try{
   URI u=new URI(url);if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null)return Type.UNKNOWN;
   String p=u.getPath();if(p==null)return Type.UNKNOWN;p=p.toLowerCase(Locale.ROOT);
   if(p.endsWith(".mpd"))return Type.DASH_MPD;
   if(p.endsWith(".m3u8"))return Type.HLS_M3U8;
   for(String ext:new String[]{".mp3",".m4a",".aac",".flac",".wav",".ogg",".opus",".mp4",".m4s"})if(p.endsWith(ext))return Type.AUDIO;
  }catch(Exception ignored){}
  return Type.UNKNOWN;
 }
}
