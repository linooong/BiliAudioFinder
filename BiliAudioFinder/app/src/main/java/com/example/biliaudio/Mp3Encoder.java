package com.example.biliaudio;
public final class Mp3Encoder implements AutoCloseable {
 private static final boolean AVAILABLE;
 static {boolean loaded;try{System.loadLibrary("bili_mp3_jni");loaded=true;}catch(UnsatisfiedLinkError ex){loaded=false;}AVAILABLE=loaded;}
 private long handle;
 public static boolean isAvailable(){return AVAILABLE;}
 public Mp3Encoder(int rate,int channels,int kbps){if(!AVAILABLE)throw new IllegalStateException("缺少 ARM64 LAME JNI 库");handle=create(rate,channels,kbps);if(handle==0)throw new IllegalArgumentException("LAME 初始化失败");}
 public int write(short[] samples,int frames,byte[] output){int n=encode(handle,samples,frames,output);if(n<0)throw new IllegalStateException("LAME encode: "+n);return n;}
 public int finish(byte[] output){int n=flush(handle,output);if(n<0)throw new IllegalStateException("LAME flush: "+n);return n;}
 @Override public void close(){if(handle!=0){closeNative(handle);handle=0;}}
 private static native long create(int rate,int channels,int kbps);
 private static native int encode(long handle,short[] pcm,int frames,byte[] output);
 private static native int flush(long handle,byte[] output);
 private static native void closeNative(long handle);
}
