#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <lame/lame.h>
typedef struct { lame_t state; int channels; } Encoder;
JNIEXPORT jlong JNICALL Java_com_example_biliaudio_Mp3Encoder_create(JNIEnv *env,jclass cls,jint rate,jint channels,jint bitrate){
 (void)env;(void)cls;if(rate<8000||rate>48000||(channels!=1&&channels!=2)||bitrate<32||bitrate>320)return 0;
 Encoder *e=calloc(1,sizeof(*e));if(!e)return 0;e->state=lame_init();if(!e->state){free(e);return 0;}e->channels=channels;
 lame_set_in_samplerate(e->state,rate);lame_set_num_channels(e->state,channels);lame_set_brate(e->state,bitrate);
 if(lame_init_params(e->state)<0){lame_close(e->state);free(e);return 0;}return (jlong)(intptr_t)e;
}
JNIEXPORT jint JNICALL Java_com_example_biliaudio_Mp3Encoder_encode(JNIEnv *env,jclass cls,jlong handle,jshortArray pcm,jint frames,jbyteArray dst){
 (void)cls;Encoder *e=(Encoder*)(intptr_t)handle;if(!e||!pcm||!dst||frames<0)return -1;
 jsize samples=(*env)->GetArrayLength(env,pcm),cap=(*env)->GetArrayLength(env,dst);
 if((int64_t)frames*e->channels>samples||cap<(int)(1.25*frames+7200))return -2;
 jshort *in=(*env)->GetShortArrayElements(env,pcm,NULL);if(!in)return -3;
 jbyte *out=(*env)->GetByteArrayElements(env,dst,NULL);if(!out){(*env)->ReleaseShortArrayElements(env,pcm,in,JNI_ABORT);return -4;}
 int n=e->channels==2?lame_encode_buffer_interleaved(e->state,in,frames,(unsigned char*)out,cap):lame_encode_buffer(e->state,in,NULL,frames,(unsigned char*)out,cap);
 (*env)->ReleaseShortArrayElements(env,pcm,in,JNI_ABORT);(*env)->ReleaseByteArrayElements(env,dst,out,0);return n;
}
JNIEXPORT jint JNICALL Java_com_example_biliaudio_Mp3Encoder_flush(JNIEnv *env,jclass cls,jlong handle,jbyteArray dst){
 (void)cls;Encoder *e=(Encoder*)(intptr_t)handle;if(!e||!dst||(*env)->GetArrayLength(env,dst)<7200)return -1;
 jbyte *out=(*env)->GetByteArrayElements(env,dst,NULL);if(!out)return -2;
 int n=lame_encode_flush(e->state,(unsigned char*)out,(*env)->GetArrayLength(env,dst));(*env)->ReleaseByteArrayElements(env,dst,out,0);return n;
}
JNIEXPORT void JNICALL Java_com_example_biliaudio_Mp3Encoder_closeNative(JNIEnv *env,jclass cls,jlong handle){(void)env;(void)cls;Encoder *e=(Encoder*)(intptr_t)handle;if(e){lame_close(e->state);free(e);}}
