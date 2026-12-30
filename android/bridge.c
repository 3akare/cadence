#include <jni.h>
#include <stdint.h>
#include <string.h>
#include "tinyasr.h"
#include "cadence.h"

// Engine and session are confined to the keyboard's single worker.
#define JNI(name) Java_local_cadence_Engine_##name
JNIEXPORT jboolean JNICALL JNI(allowed)(JNIEnv *env, jclass cls, jint type) {
    return cadence_allowed(type);
}
JNIEXPORT jlong JNICALL JNI(load)(JNIEnv *env, jclass cls, jobject model, jobject vad) {
    tinyasr_models *m = tinyasr_load((*env)->GetDirectBufferAddress(env,model),
        (*env)->GetDirectBufferCapacity(env,model), (*env)->GetDirectBufferAddress(env,vad),
        (*env)->GetDirectBufferCapacity(env,vad), NULL, 0);
    if (m) tinyasr_set_threads(m, 2);
    return (jlong)m;
}
JNIEXPORT void JNICALL JNI(unload)(JNIEnv *env, jclass cls, jlong model) {
    tinyasr_free((tinyasr_models *)model);
}
JNIEXPORT jlong JNICALL JNI(start)(JNIEnv *env, jclass cls, jlong model, jint language) {
    const char *languages[] = {"en","es","it","pt"};
    if (language < 0 || language > 3) return 0;
    return (jlong)tinyasr_session_new((tinyasr_models *)model, languages[language], NULL, 4, 0, NULL, 0);
}
JNIEXPORT void JNICALL JNI(vocabulary)(JNIEnv *env, jclass cls, jlong session, jbyteArray words) {
    char utf8[4097];
    jsize n = (*env)->GetArrayLength(env, words);
    if (n <= 0 || n >= sizeof utf8) return;
    (*env)->GetByteArrayRegion(env,words,0,n,(jbyte *)utf8);
    utf8[n]=0;
    tinyasr_session_set_context((tinyasr_session *)session,utf8,NULL,NULL,0);
}
JNIEXPORT void JNICALL JNI(close)(JNIEnv *env, jclass cls, jlong session) {
    tinyasr_session_free((tinyasr_session *)session);
}
JNIEXPORT jobjectArray JNICALL JNI(process)(JNIEnv *env, jclass cls, jlong ptr, jfloatArray samples, jint count) {
    tinyasr_session *s = (tinyasr_session *)ptr;
    const char *json;
    if (samples) {
        if (count < 0 || count > (*env)->GetArrayLength(env,samples)) return NULL;
        jfloat *pcm = (*env)->GetFloatArrayElements(env,samples,NULL);
        if (!pcm) return NULL;
        json = tinyasr_session_push(s, pcm, count);
        (*env)->ReleaseFloatArrayElements(env,samples,pcm,JNI_ABORT);
    } else json = tinyasr_session_finish(s);
    if (!json) return NULL;
    jobjectArray result = (*env)->NewObjectArray(env,2,(*env)->FindClass(env,"[B"),NULL);
    if (!result) return NULL;
    for (int i=0; i<2; i++) {
        uint8_t buf[16384];
        int n = cadence_render((const uint8_t *)json,strlen(json),i,buf,sizeof buf);
        if (n < 0 || blood_last_trap_code()) return NULL;
        jbyteArray bytes = (*env)->NewByteArray(env,n);
        if (!bytes) return NULL;
        (*env)->SetByteArrayRegion(env,bytes,0,n,(jbyte *)buf);
        (*env)->SetObjectArrayElement(env,result,i,bytes);
    }
    return result;
}
