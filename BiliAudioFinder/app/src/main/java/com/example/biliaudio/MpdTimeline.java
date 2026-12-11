package com.example.biliaudio;
import java.io.StringReader;
import java.net.URI;
import java.util.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;
import org.xml.sax.InputSource;
/** Subset of MPEG-DASH static MPD SegmentTemplate + SegmentTimeline expansion. No DRM bypass. */
public final class MpdTimeline {
 public static final class Plan {public final String init;public final List<String> media;public final long expectedDurationUs;Plan(String i,List<String> m,long duration){init=i;media=m;expectedDurationUs=duration;}}
 private static String attr(Element e,String key,String fallback){String v=e.getAttribute(key);return v.isEmpty()?fallback:v;}
 private static Element first(Element root,String name){NodeList n=root.getElementsByTagNameNS("*",name);return n.getLength()==0?null:(Element)n.item(0);}
 private static String template(String s,String rep,long number,long time){return s.replace("$RepresentationID$",rep).replace("$Number$",Long.toString(number)).replace("$Time$",Long.toString(time));}
 public static Plan parse(String xml,String mpdUrl,int maxSegments)throws Exception{
  if(maxSegments<1||maxSegments>10000)throw new IllegalArgumentException("maxSegments must be 1..10000");
  DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();f.setNamespaceAware(true);f.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);f.setFeature("http://xml.org/sax/features/external-general-entities",false);f.setFeature("http://xml.org/sax/features/external-parameter-entities",false);f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true);f.setXIncludeAware(false);f.setExpandEntityReferences(false);
  Element mpd=f.newDocumentBuilder().parse(new InputSource(new StringReader(xml))).getDocumentElement();
  if(!"static".equals(attr(mpd,"type","static")))throw new IllegalArgumentException("Only static MPDs supported");
  Element rep=first(mpd,"Representation");if(rep==null)throw new IllegalArgumentException("No representation");
  Element templ=first(rep,"SegmentTemplate");if(templ==null)templ=first(mpd,"SegmentTemplate");if(templ==null)throw new IllegalArgumentException("No SegmentTemplate");
  String id=attr(rep,"id","");String media=attr(templ,"media","");String init=attr(templ,"initialization","");if(media.isEmpty()||init.isEmpty())throw new IllegalArgumentException("Missing segment URLs");
  URI base=new URI(mpdUrl);if(!"https".equalsIgnoreCase(base.getScheme()))throw new IllegalArgumentException("MPD URL must be HTTPS");
  Element baseUrl=first(mpd,"BaseURL");if(baseUrl!=null)base=base.resolve(baseUrl.getTextContent().trim());
  long number=Long.parseLong(attr(templ,"startNumber","1"));long time=0;long durationTicks=0;long timescale=Long.parseLong(attr(templ,"timescale","1"));if(timescale<=0)throw new IllegalArgumentException("Invalid timescale");List<String> segments=new ArrayList<>();
  Element timeline=first(templ,"SegmentTimeline");if(timeline==null)throw new IllegalArgumentException("SegmentTimeline required; duration-only MPD not supported");
  NodeList entries=timeline.getElementsByTagNameNS("*","S");
  for(int i=0;i<entries.getLength();i++){
   Element s=(Element)entries.item(i);long duration=Long.parseLong(attr(s,"d","0"));if(duration<=0)throw new IllegalArgumentException("Invalid duration");
   if(s.hasAttribute("t"))time=Long.parseLong(s.getAttribute("t"));int repeats=Integer.parseInt(attr(s,"r","0"));if(repeats<0)throw new IllegalArgumentException("Open-ended repeats require MPD duration parsing");
   for(int k=0;k<=repeats;k++){if(segments.size()>=maxSegments)throw new IllegalArgumentException("Segment limit exceeded");URI u=base.resolve(template(media,id,number++,time));if(!"https".equalsIgnoreCase(u.getScheme()))throw new IllegalArgumentException("Non-HTTPS media URL");segments.add(u.toString());durationTicks=Math.addExact(durationTicks,duration);time=Math.addExact(time,duration);}
  }
  URI initUri=base.resolve(template(init,id,0,0));if(!"https".equalsIgnoreCase(initUri.getScheme()))throw new IllegalArgumentException("Non-HTTPS init URL");
  return new Plan(initUri.toString(),segments,Math.multiplyExact(durationTicks,1000000L)/timescale);
 }
}
