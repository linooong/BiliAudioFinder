package com.example.biliaudio;
public final class GenericMediaLinksTest {
 public static void main(String[] args){
  if(GenericMediaLinks.classify("https://example.org/audio.mp3?token=x")!=GenericMediaLinks.Type.AUDIO)throw new AssertionError();
  if(GenericMediaLinks.classify("https://example.org/live.m3u8")!=GenericMediaLinks.Type.HLS_M3U8)throw new AssertionError();
  if(GenericMediaLinks.classify("https://example.org/stream.mpd")!=GenericMediaLinks.Type.DASH_MPD)throw new AssertionError();
  if(GenericMediaLinks.classify("http://example.org/audio.mp3")!=GenericMediaLinks.Type.UNKNOWN)throw new AssertionError();
  System.out.println("PASS: generic media URL classification");
 }
}
