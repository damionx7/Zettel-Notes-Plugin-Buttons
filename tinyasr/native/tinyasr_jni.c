/* JNI bridge between TinyAsrNative.java and TinyASR's C API (include/tinyasr.h of the pinned commit in build.sh). */
#define _GNU_SOURCE
#include <jni.h>
#include <sched.h>
#include <stdio.h>
#include <string.h>
#include "tinyasr.h"

#define FN(name) Java_org_eu_thedoc_zettelnotes_plugins_tinyasr_TinyAsrNative_##name
#define ERR_LEN 512

/* The engine's messages are plain ASCII except for text it quotes; anything else becomes '?', as NewStringUTF needs
 * modified UTF-8. */
static void throw_io(JNIEnv *env, char *msg) {
  for (char *p = msg; *p; p++) {
    if ((unsigned char) *p >= 0x80) *p = '?';
  }
  jclass c = (*env)->FindClass(env, "java/io/IOException");
  if (c) (*env)->ThrowNew(env, c, msg[0] ? msg : "TinyASR failed");
}

static jbyteArray to_bytes(JNIEnv *env, const char *s) {
  if (!s) return NULL;
  jsize n = (jsize) strlen(s);
  jbyteArray a = (*env)->NewByteArray(env, n);
  if (a) (*env)->SetByteArrayRegion(env, a, 0, n, (const jbyte *) s);
  return a;
}

JNIEXPORT jlong JNICALL FN(load)(JNIEnv *env, jclass cls, jstring model, jstring vad) {
  char err[ERR_LEN] = "";
  tinyasr_models *m = NULL;
  const char *mp = (*env)->GetStringUTFChars(env, model, NULL);
  if (!mp) return 0;
  const char *vp = (*env)->GetStringUTFChars(env, vad, NULL);
  if (vp) {
    m = tinyasr_load_file(mp, vp, err, sizeof err);
    (*env)->ReleaseStringUTFChars(env, vad, vp);
  }
  (*env)->ReleaseStringUTFChars(env, model, mp);
  if (!m && vp) throw_io(env, err);
  return (jlong) (intptr_t) m;
}

JNIEXPORT void JNICALL FN(free)(JNIEnv *env, jclass cls, jlong m) {
  tinyasr_free((tinyasr_models *) (intptr_t) m);
}

/* From tinyasr.h: pins the calling thread to the big cores and returns how many there are (0: unknown, not pinned). */
static int pin_to_big_cores(void) {
  int cap[CPU_SETSIZE], n = 0, max = 0, big = 0;
  for (; n < CPU_SETSIZE; n++) {
    char path[64];
    snprintf(path, sizeof path, "/sys/devices/system/cpu/cpu%d/cpu_capacity", n);
    FILE *f = fopen(path, "r");
    if (!f) break;
    if (fscanf(f, "%d", &cap[n]) != 1) cap[n] = 0;
    fclose(f);
    if (cap[n] > max) max = cap[n];
  }
  cpu_set_t set;
  CPU_ZERO(&set);
  for (int i = 0; i < n; i++) {
    if (max > 0 && cap[i] * 10 >= max * 9) {
      CPU_SET(i, &set);
      big++;
    }
  }
  if (big > 0 && sched_setaffinity(0, sizeof set, &set) != 0) big = 0;
  return big;
}

JNIEXPORT void JNICALL FN(useBigCores)(JNIEnv *env, jclass cls, jlong m) {
  int big = pin_to_big_cores();
  tinyasr_set_threads((tinyasr_models *) (intptr_t) m, big > 0 ? (uint32_t) big : 1);
}

JNIEXPORT jobjectArray JNICALL FN(languages)(JNIEnv *env, jclass cls, jlong handle) {
  const tinyasr_models *m = (const tinyasr_models *) (intptr_t) handle;
  jclass string = (*env)->FindClass(env, "java/lang/String");
  if (!string) return NULL;
  uint32_t n = tinyasr_lang_count(m);
  jobjectArray out = (*env)->NewObjectArray(env, (jsize) n, string, NULL);
  for (uint32_t i = 0; out && i < n; i++) {
    jstring s = (*env)->NewStringUTF(env, tinyasr_lang(m, i));
    if (!s) return NULL;
    (*env)->SetObjectArrayElement(env, out, (jsize) i, s);
    (*env)->DeleteLocalRef(env, s);
  }
  return out;
}

JNIEXPORT jlong JNICALL FN(newSession)(JNIEnv *env, jclass cls, jlong m, jstring language) {
  char err[ERR_LEN] = "";
  const char *lang = (*env)->GetStringUTFChars(env, language, NULL);
  if (!lang) return 0;
  /* default beam; low_cpu: only the live words use the faster search, finished sentences keep the full one */
  tinyasr_session *s = tinyasr_session_new((const tinyasr_models *) (intptr_t) m, lang, NULL, 0, 1, err, sizeof err);
  (*env)->ReleaseStringUTFChars(env, language, lang);
  if (!s) throw_io(env, err);
  return (jlong) (intptr_t) s;
}

JNIEXPORT jbyteArray JNICALL FN(push)(JNIEnv *env, jclass cls, jlong s, jfloatArray audio, jint length) {
  jfloat *pcm = (*env)->GetFloatArrayElements(env, audio, NULL);
  if (!pcm) return NULL;
  const char *json = tinyasr_session_push((tinyasr_session *) (intptr_t) s, pcm, (size_t) length);
  (*env)->ReleaseFloatArrayElements(env, audio, pcm, JNI_ABORT);
  return to_bytes(env, json);
}

JNIEXPORT jbyteArray JNICALL FN(finish)(JNIEnv *env, jclass cls, jlong s) {
  return to_bytes(env, tinyasr_session_finish((tinyasr_session *) (intptr_t) s));
}

JNIEXPORT void JNICALL FN(freeSession)(JNIEnv *env, jclass cls, jlong s) {
  tinyasr_session_free((tinyasr_session *) (intptr_t) s);
}
