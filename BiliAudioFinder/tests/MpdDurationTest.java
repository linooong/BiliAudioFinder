package com.example.biliaudio;
public class MpdDurationTest {
 public static void main(String[] args)throws Exception{
  String xml="<MPD xmlns='urn:mpeg:dash:schema:mpd:2011' type='static'><Period><AdaptationSet><Representation id='a'><SegmentTemplate timescale='1000' initialization='init.mp4' media='seg-$Number$.m4s'><SegmentTimeline><S d='1000' r='2'/></SegmentTimeline></SegmentTemplate></Representation></AdaptationSet></Period></MPD>";
  MpdTimeline.Plan plan=MpdTimeline.parse(xml,"https://example.org/a.mpd",10);
  if(plan.expectedDurationUs!=3000000L)throw new AssertionError(plan.expectedDurationUs);
  System.out.println("PASS MPD expected duration 3000000 us");
 }
}
