package com.example.biliaudio;
public class MpdTimelineTest {
 public static void main(String[] args)throws Exception{
  String mpd="<MPD xmlns='urn:mpeg:dash:schema:mpd:2011' type='static'><Period><AdaptationSet mimeType='audio/mp4'><Representation id='a1'><SegmentTemplate initialization='init-$RepresentationID$.mp4' media='chunk-$Number$-$Time$.m4s' startNumber='5'><SegmentTimeline><S t='0' d='1000' r='2'/></SegmentTimeline></SegmentTemplate></Representation></AdaptationSet></Period></MPD>";
  MpdTimeline.Plan p=MpdTimeline.parse(mpd,"https://example.org/manifest.mpd",10);
  if(p.media.size()!=3||!p.media.get(2).equals("https://example.org/chunk-7-2000.m4s")||!p.init.endsWith("init-a1.mp4"))throw new AssertionError("timeline incorrect");
  boolean rejected=false;try{MpdTimeline.parse("<!DOCTYPE foo [<!ENTITY x SYSTEM 'file:///etc/passwd'>]><MPD>&x;</MPD>","https://example.org/m.mpd",10);}catch(Exception ex){rejected=true;}
  if(!rejected)throw new AssertionError("DOCTYPE accepted");
  System.out.println("PASS MPD timeline and XML external entity rejection");
 }
}
