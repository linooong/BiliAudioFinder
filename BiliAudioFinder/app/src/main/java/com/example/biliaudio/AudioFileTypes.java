package com.example.biliaudio;
import java.io.*;
import java.net.URI;
import java.util.Locale;
/** Identifies media using filename and first bytes; never assumes .audio is MP3. */
public final class AudioFileTypes {
 public static String extensionFromUrl(String url) {
  try { String p=new URI(url).getPath().toLowerCase(Locale.ROOT); for(String ext:new String[]{".m4s",".m4a",".mp4",".mp3",".aac",".flac",".wav",".ogg"})if(p.endsWith(ext))return ext; }catch(Exception ignored){}return ".audio";
 }
 public static String detect(File file)throws IOException {
  byte[] b=new byte[64];int n;try(InputStream in=new FileInputStream(file)){n=in.read(b);}if(n<4)return "unknown";
  if(n>=8 && b[4]=='f'&&b[5]=='t'&&b[6]=='y'&&b[7]=='p')return "mp4";
  if(n>=8 && b[4]=='m'&&b[5]=='o'&&b[6]=='o'&&b[7]=='f')return "fmp4-fragment";
  if(b[0]=='I'&&b[1]=='D'&&b[2]=='3')return "mp3";
  if((b[0]&255)==255 && ((b[1]&224)==224))return "mpeg-or-aac";
  if(b[0]=='f'&&b[1]=='L'&&b[2]=='a'&&b[3]=='C')return "flac";
  if(b[0]=='O'&&b[1]=='g'&&b[2]=='g'&&b[3]=='S')return "ogg";
  if(n>=12&&b[0]=='R'&&b[1]=='I'&&b[2]=='F'&&b[3]=='F'&&b[8]=='W'&&b[9]=='A')return "wav";
  return "unknown";
 }
 public static boolean mp4Like(File file)throws IOException {String type=detect(file);return type.equals("mp4")||type.equals("fmp4-fragment");}
}
