package com.example.biliaudio;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import java.io.*;
import java.nio.*;
/** Local, unencrypted audio -> PCM16 -> optional ARM64 LAME JNI -> MP3. */
public final class Mp3Transcoder {
 public static void convert(File input,File output)throws Exception {convert(input,output,MediaCancellation.NONE);}
 public static void convert(File input,File output,MediaCancellation cancellation)throws Exception {
  if(!Mp3Encoder.isAvailable())throw new IOException("LAME ARM64 library not installed in this build");
  if(output.exists())throw new IOException("MP3 output already exists");
  MediaExtractor extractor=new MediaExtractor();MediaCodec decoder=null;File temp=new File(output.getAbsolutePath()+".part");boolean success=false;
  try{
   extractor.setDataSource(input.getAbsolutePath());MediaFormat fmt=null;int track=-1;
   for(int i=0;i<extractor.getTrackCount();i++){MediaFormat f=extractor.getTrackFormat(i);String mime=f.getString(MediaFormat.KEY_MIME);if(mime!=null&&mime.startsWith("audio/")){fmt=f;track=i;break;}}
   if(track<0)throw new IOException("No audio track");int rate=fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE),channels=fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
   if(channels<1||channels>2||rate<8000||rate>48000)throw new IOException("Unsupported rate/channels");
   extractor.selectTrack(track);decoder=MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));decoder.configure(fmt,null,null,0);decoder.start();
   boolean inputEnded=false,outputEnded=false;MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
   try(Mp3Encoder encoder=new Mp3Encoder(rate,channels,192);FileOutputStream out=new FileOutputStream(temp)){
    while(!outputEnded){cancellation.checkpoint();
     if(!inputEnded){int index=decoder.dequeueInputBuffer(10000);if(index>=0){ByteBuffer buf=decoder.getInputBuffer(index);buf.clear();int size=extractor.readSampleData(buf,0);if(size<0){decoder.queueInputBuffer(index,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputEnded=true;}else{decoder.queueInputBuffer(index,0,size,extractor.getSampleTime(),0);extractor.advance();}}}
     int index=decoder.dequeueOutputBuffer(info,10000);
     if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){MediaFormat decoded=decoder.getOutputFormat();int encoding=decoded.containsKey(MediaFormat.KEY_PCM_ENCODING)?decoded.getInteger(MediaFormat.KEY_PCM_ENCODING):2;if(encoding!=2||decoded.getInteger(MediaFormat.KEY_SAMPLE_RATE)!=rate||decoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT)!=channels)throw new IOException("PCM output needs resampling/conversion");}
     else if(index>=0){ByteBuffer buf=decoder.getOutputBuffer(index);if(info.size>0){if(info.size%(2*channels)!=0)throw new IOException("Misaligned PCM");ByteBuffer view=buf.duplicate().order(ByteOrder.LITTLE_ENDIAN);view.position(info.offset);view.limit(info.offset+info.size);short[] pcm=new short[info.size/2];view.asShortBuffer().get(pcm);int frames=pcm.length/channels;byte[] encoded=new byte[(int)(1.25*frames+7200)+16];int count=encoder.write(pcm,frames,encoded);out.write(encoded,0,count);}outputEnded=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;decoder.releaseOutputBuffer(index,false);}
    }
    cancellation.checkpoint();byte[] tail=new byte[8192];int count=encoder.finish(tail);out.write(tail,0,count);out.getFD().sync();
   }
   cancellation.checkpoint();if(!temp.renameTo(output))throw new IOException("Cannot finalize MP3");success=true;
  }finally{if(decoder!=null){try{decoder.stop();}catch(Exception ignored){}decoder.release();}extractor.release();if(!success)temp.delete();}
 }
}
