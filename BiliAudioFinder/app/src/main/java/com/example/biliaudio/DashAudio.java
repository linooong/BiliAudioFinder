package com.example.biliaudio;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.MediaCodec;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
/** Public playback metadata parsing and unencrypted, supported audio-only MP4 remux. */
public final class DashAudio {
 public static final class Track {public final String url,codecs;public final int id;Track(String u,String c,int i){url=u;codecs=c;id=i;}}
 public static List<Track> parsePublicAudio(JSONObject response)throws Exception{
  if(response.optInt("code",-1)!=0)throw new Exception(response.optString("message","播放接口拒绝"));
  JSONObject data=response.optJSONObject("data"),dash=data==null?null:data.optJSONObject("dash");
  JSONArray audio=dash==null?null:dash.optJSONArray("audio");List<Track> out=new ArrayList<>();
  if(audio==null)return out;
  for(int i=0;i<audio.length();i++){JSONObject t=audio.optJSONObject(i);if(t==null)continue;String url=t.optString("baseUrl",t.optString("base_url",""));if(url.startsWith("https://"))out.add(new Track(url,t.optString("codecs"),t.optInt("id")));}
  return out;
 }
 public static void remuxToM4a(File input,File output)throws Exception{remuxToM4a(input,output,MediaCancellation.NONE);}
 public static void remuxToM4a(File input,File output,MediaCancellation cancellation)throws Exception{
  if(output.exists())throw new Exception("目标文件已存在");MediaExtractor ex=new MediaExtractor();MediaMuxer mux=null;boolean started=false,success=false;
  try{ex.setDataSource(input.getAbsolutePath());int index=-1;MediaFormat format=null;
   for(int i=0;i<ex.getTrackCount();i++){MediaFormat f=ex.getTrackFormat(i);String mime=f.getString(MediaFormat.KEY_MIME);if(mime!=null&&mime.startsWith("audio/")){index=i;format=f;break;}}
   if(index<0)throw new Exception("未找到音轨");ex.selectTrack(index);mux=new MediaMuxer(output.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);int track=mux.addTrack(format);mux.start();started=true;
   ByteBuffer buffer=ByteBuffer.allocateDirect(4*1024*1024);MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();int n;
   while((n=ex.readSampleData(buffer,0))>=0){cancellation.checkpoint();if((ex.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_ENCRYPTED)!=0)throw new Exception("不支持加密音轨");info.set(0,n,ex.getSampleTime(),ex.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_SYNC);mux.writeSampleData(track,buffer,info);buffer.clear();ex.advance();}
   success=true;
  }finally{ex.release();if(mux!=null){try{if(started)mux.stop();}catch(Exception e){success=false;}mux.release();}if(!success)output.delete();}
 }
}
