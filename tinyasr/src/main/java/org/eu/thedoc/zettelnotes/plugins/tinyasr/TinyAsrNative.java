package org.eu.thedoc.zettelnotes.plugins.tinyasr;

import java.io.IOException;

/**
 * The functions of libtinyasr_jni.so (tinyasr/native/tinyasr_jni.c). Use {@link TinyAsr} instead: a stale handle here crashes the app.
 */
final class TinyAsrNative {

  static final boolean LOADED = load();

  private TinyAsrNative() {
  }

  private static boolean load() {
    try {
      System.loadLibrary("tinyasr_jni");
      return true;
    } catch (UnsatisfiedLinkError | SecurityException e) {
      return false;
    }
  }

  static native long load(String modelPath, String vadPath) throws IOException;

  static native void free(long models);

  static native void useBigCores(long models);

  static native String[] languages(long models);

  static native long newSession(long models, String language) throws IOException;

  /** UTF-8 JSON, or null if there is nothing new. */
  static native byte[] push(long session, float[] audio, int length);

  /** UTF-8 JSON, or null if there is nothing new. */
  static native byte[] finish(long session);

  static native void freeSession(long session);

}
