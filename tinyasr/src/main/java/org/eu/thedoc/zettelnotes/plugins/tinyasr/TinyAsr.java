package org.eu.thedoc.zettelnotes.plugins.tinyasr;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/**
 * A loaded TinyASR language pack: offline speech recognition (https://github.com/dkaraush/tinyasr).
 * <p>
 * Loading and recognition are slow: use one background thread of your own for this object and its sessions. Close every session
 * before closing this.
 */
public final class TinyAsr
    implements Closeable {

  public static final int SAMPLE_RATE = 16000;

  private long mModels;
  private int mOpenSessions;

  private TinyAsr(long models) {
    mModels = models;
  }

  /** False where there is no native library for the device's processor (32-bit devices). */
  public static boolean isSupported() {
    return TinyAsrNative.LOADED;
  }

  /**
   * @param model the unzipped language pack (.tzf)
   * @param vad   the unzipped silero_vad.onnx
   * @throws IOException if a file is missing, damaged or for another version, or the device is not supported
   */
  public static TinyAsr load(File model, File vad) throws IOException {
    if (!isSupported()) {
      throw new IOException("Speech recognition is not supported on this device");
    }
    return new TinyAsr(TinyAsrNative.load(model.getAbsolutePath(), vad.getAbsolutePath()));
  }

  /**
   * Runs recognition on the fastest cores. It pins the calling thread to them for good, so call it on the thread that will use the
   * sessions, before the first one, and never on a shared or main thread.
   */
  public synchronized void useBigCores() {
    checkOpen();
    if (mOpenSessions > 0) {
      throw new IllegalStateException("A session is open");
    }
    TinyAsrNative.useBigCores(mModels);
  }

  /** The language codes in this pack, such as "en". */
  public synchronized List<String> getLanguages() {
    checkOpen();
    return Arrays.asList(TinyAsrNative.languages(mModels));
  }

  /**
   * Starts recognizing live audio in one language.
   *
   * @throws IOException if this pack doesn't have the language
   */
  public synchronized Session newSession(String language) throws IOException {
    checkOpen();
    Session session = new Session(TinyAsrNative.newSession(mModels, language));
    mOpenSessions++;
    return session;
  }

  @Override
  public synchronized void close() {
    if (mOpenSessions > 0) {
      throw new IllegalStateException("A session is open");
    }
    if (mModels != 0) {
      TinyAsrNative.free(mModels);
      mModels = 0;
    }
  }

  private void checkOpen() {
    if (mModels == 0) {
      throw new IllegalStateException("Closed");
    }
  }

  /**
   * One live recording. {@link #push} and {@link #finish} return a JSON array of events, "[]" if nothing is new:
   * <ul>
   * <li>{"type":"commit","words":[...]}: final words, to append</li>
   * <li>{"type":"partial","open":[...],"tail":[...]}: words that may still change; they replace the previous partial</li>
   * <li>{"type":"eou",...}: a pause, and whether the sentence ended there</li>
   * </ul>
   * A word is {"text","start","end"}, with "join": true if there is no space before it.
   */
  public final class Session
      implements Closeable {

    private long mSession;
    private boolean mFinished;

    private Session(long session) {
      mSession = session;
    }

    /** @param audio mono, {@link #SAMPLE_RATE}, from -1 to 1; the first {@code length} samples are used */
    public String push(float[] audio, int length) {
      synchronized (TinyAsr.this) {
        checkUsable();
        if (length < 0 || length > audio.length) {
          throw new IllegalArgumentException("length");
        }
        return toJson(TinyAsrNative.push(mSession, audio, length));
      }
    }

    /** Ends the recording and returns its last words. Nothing can be pushed after it. */
    public String finish() {
      synchronized (TinyAsr.this) {
        checkUsable();
        mFinished = true;
        return toJson(TinyAsrNative.finish(mSession));
      }
    }

    @Override
    public void close() {
      synchronized (TinyAsr.this) {
        if (mSession != 0) {
          TinyAsrNative.freeSession(mSession);
          mSession = 0;
          mOpenSessions--;
        }
      }
    }

    private void checkUsable() {
      if (mSession == 0 || mFinished) {
        throw new IllegalStateException("Finished");
      }
    }

    private String toJson(byte[] utf8) {
      return utf8 == null ? "[]" : new String(utf8, StandardCharsets.UTF_8);
    }
  }

}
