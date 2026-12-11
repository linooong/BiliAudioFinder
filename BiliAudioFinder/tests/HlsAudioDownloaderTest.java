package com.example.biliaudio;
public class HlsAudioDownloaderTest {
 public static void main(String[] args)throws Exception{
  String m="#EXTM3U\n#EXT-X-VERSION:3\n#EXTINF:2,\na.ts\n#EXTINF:2,\nb.ts\n#EXT-X-ENDLIST\n";
  if(HlsAudioDownloader.parseVod(m,"https://example.org/audio/list.m3u8").size()!=2)throw new AssertionError();
  boolean rejected=false;try{HlsAudioDownloader.parseVod(m.replace("#EXTINF:2,","#EXT-X-KEY:METHOD=AES-128,URI=\"key\"\n#EXTINF:2,"),"https://example.org/a.m3u8");}catch(Exception e){rejected=true;}
  if(!rejected)throw new AssertionError("encrypted playlist accepted");
  System.out.println("PASS basic VOD HLS parsing and encrypted playlist rejection");
 }
}
