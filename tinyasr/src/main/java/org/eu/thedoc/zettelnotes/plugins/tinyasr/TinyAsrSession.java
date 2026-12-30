package org.eu.thedoc.zettelnotes.plugins.tinyasr;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Live microphone recognition session backed by {@link TinyAsr}.
 * <p>
 * Runs two dedicated background threads: one captures 16 kHz mono PCM from {@link AudioRecord} and converts
 * it to normalized float samples; the other loads the model (calling {@link TinyAsr#useBigCores()} on that
 * thread) and feeds audio to {@link TinyAsr.Session}. Events are delivered on the main thread.
 * <p>
 * Audio and recognized text are kept strictly in memory and never written to disk or logged. The optional
 * paragraph-rewriting model is never loaded.
 */
public final class TinyAsrSession
    implements Closeable {

  private static final int CHUNK_SAMPLES = TinyAsr.SAMPLE_RATE / 10; // 100 ms
  private static final int MAX_QUEUED_CHUNKS = 100; // 10 s cap
  private static final AudioChunk FINISH_SENTINEL = new AudioChunk(new float[0], -1);
  private static final AudioChunk CLOSE_SENTINEL = new AudioChunk(new float[0], -2);

  public enum State {
    IDLE,
    LOADING,
    RECORDING,
    PAUSED,
    CLOSED
  }

  public interface Listener {
    void onStateChanged(State state);

    void onCommit(TinyAsrTranscript.CommitEvent event);

    void onPartial(TinyAsrTranscript.PartialEvent event);

    default void onEou(TinyAsrTranscript.EouEvent event) {
    }

    void onError(Throwable error);
  }

  private final File mModelFile;
  private final File mVadFile;
  private final String mLanguageCode;
  private final Listener mListener;
  private final Handler mMainHandler;

  private final BlockingQueue<AudioChunk> mQueue = new ArrayBlockingQueue<>(MAX_QUEUED_CHUNKS);
  private final AtomicBoolean mRecording = new AtomicBoolean(false);
  private final AtomicBoolean mClosing = new AtomicBoolean(false);
  private final Object mLock = new Object();

  private volatile State mState = State.IDLE;
  private Thread mRecognizerThread;
  private Thread mRecorderThread;
  private volatile boolean mWantSession;

  public TinyAsrSession(File modelFile, File vadFile, String languageCode, Listener listener) {
    this(modelFile, vadFile, languageCode, listener, new Handler(Looper.getMainLooper()));
  }

  TinyAsrSession(File modelFile, File vadFile, String languageCode, Listener listener, Handler callbackHandler) {
    mModelFile = modelFile;
    mVadFile = vadFile;
    mLanguageCode = languageCode;
    mListener = listener;
    mMainHandler = callbackHandler;
  }

  public State getState() {
    return mState;
  }

  /**
   * Loads the model on a dedicated recognizer thread and starts recording from the microphone. Caller must
   * already hold {@code android.permission.RECORD_AUDIO}.
   */
  public void start() {
    synchronized (mLock) {
      if (mState == State.CLOSED) {
        throw new IllegalStateException("Session is closed");
      }
      if (mState == State.LOADING || mState == State.RECORDING) {
        return;
      }
      mClosing.set(false);
      mWantSession = true;
      setState(State.LOADING);
      if (mRecognizerThread == null || !mRecognizerThread.isAlive()) {
        mRecognizerThread = new Thread(this::runRecognizerLoop, "tinyasr-recognizer");
        mRecognizerThread.start();
      } else {
        mLock.notifyAll();
      }
    }
  }

  /**
   * Stops capturing new audio and finishes the current utterance so trailing words commit cleanly. The
   * loaded model stays in memory for a fast {@link #resume()}.
   */
  public void pause() {
    synchronized (mLock) {
      if (mState != State.RECORDING && mState != State.LOADING) {
        return;
      }
      mWantSession = false;
      stopRecorderThread();
      enqueueControl(FINISH_SENTINEL);
      mLock.notifyAll();
    }
  }

  /** Resumes live recognition after {@link #pause()}. */
  public void resume() {
    start();
  }

  /**
   * Stops recording, finishes any pending words, frees the native session and model, and shuts down both
   * background threads.
   */
  @Override
  public void close() {
    Thread recThread;
    Thread asrThread;
    synchronized (mLock) {
      if (mState == State.CLOSED) {
        return;
      }
      mClosing.set(true);
      mWantSession = false;
      recThread = mRecorderThread;
      asrThread = mRecognizerThread;
      mRecording.set(false);
      enqueueControl(CLOSE_SENTINEL);
      mLock.notifyAll();
    }
    joinQuietly(recThread, 2000L);
    joinQuietly(asrThread, 5000L);
    synchronized (mLock) {
      mRecorderThread = null;
      mRecognizerThread = null;
      setState(State.CLOSED);
    }
  }

  private void runRecognizerLoop() {
    TinyAsr asr = null;
    TinyAsr.Session session = null;
    try {
      asr = TinyAsr.load(mModelFile, mVadFile);
      asr.useBigCores();

      while (!mClosing.get()) {
        synchronized (mLock) {
          while (!mWantSession && !mClosing.get()) {
            setState(State.PAUSED);
            try {
              mLock.wait();
            } catch (InterruptedException ignored) {
              Thread.currentThread().interrupt();
              return;
            }
          }
          if (mClosing.get()) {
            break;
          }
          mQueue.clear();
          session = asr.newSession(mLanguageCode);
          startRecorderThread();
          setState(State.RECORDING);
        }

        // Process audio until a FINISH_SENTINEL (pause) or CLOSE_SENTINEL (close).
        while (true) {
          AudioChunk chunk;
          try {
            chunk = mQueue.poll(100, TimeUnit.MILLISECONDS);
          } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
            break;
          }
          if (chunk == null) {
            if (mClosing.get()) {
              break;
            }
            continue;
          }
          if (chunk.length == FINISH_SENTINEL.length || chunk.length == CLOSE_SENTINEL.length) {
            break;
          }
          if (session != null && chunk.length > 0) {
            dispatchJson(session.push(chunk.samples, chunk.length));
          }
        }

        if (session != null) {
          try {
            dispatchJson(session.finish());
          } catch (IllegalStateException ignored) {
            // Session already finished.
          } finally {
            session.close();
            session = null;
          }
        }
      }
    } catch (Throwable t) {
      if (!mClosing.get()) {
        postError(t);
      }
    } finally {
      stopRecorderThread();
      if (session != null) {
        try {
          session.close();
        } catch (RuntimeException ignored) {
        }
      }
      if (asr != null) {
        try {
          asr.close();
        } catch (RuntimeException ignored) {
        }
      }
      synchronized (mLock) {
        mWantSession = false;
        setState(State.CLOSED);
      }
    }
  }

  private void startRecorderThread() {
    if (mRecorderThread != null && mRecorderThread.isAlive()) {
      return;
    }
    mRecording.set(true);
    mRecorderThread = new Thread(this::runRecorderLoop, "tinyasr-recorder");
    mRecorderThread.start();
  }

  private void stopRecorderThread() {
    mRecording.set(false);
    Thread t = mRecorderThread;
    if (t != null && t != Thread.currentThread()) {
      t.interrupt();
    }
  }

  @SuppressLint("MissingPermission")
  private void runRecorderLoop() {
    int minBuffer = AudioRecord.getMinBufferSize(
        TinyAsr.SAMPLE_RATE,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT);
    if (minBuffer <= 0) {
      minBuffer = CHUNK_SAMPLES * 2;
    }
    int bufferBytes = Math.max(minBuffer, CHUNK_SAMPLES * 2 * 4);

    AudioRecord record = null;
    try {
      record = new AudioRecord(
          MediaRecorder.AudioSource.VOICE_RECOGNITION,
          TinyAsr.SAMPLE_RATE,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          bufferBytes);
      if (record.getState() != AudioRecord.STATE_INITIALIZED) {
        throw new IOException("Microphone could not be initialized");
      }

      record.startRecording();
      short[] pcm = new short[CHUNK_SAMPLES];
      while (mRecording.get() && !mClosing.get()) {
        int read = record.read(pcm, 0, pcm.length);
        if (read > 0) {
          float[] floats = new float[read];
          for (int i = 0; i < read; i++) {
            floats[i] = pcm[i] / 32768.0f;
          }
          AudioChunk chunk = new AudioChunk(floats, read);
          if (!mQueue.offer(chunk)) {
            // Drop oldest audio chunk to keep latency bounded.
            mQueue.poll();
            mQueue.offer(chunk);
          }
        } else if (read == AudioRecord.ERROR_INVALID_OPERATION || read == AudioRecord.ERROR_BAD_VALUE) {
          throw new IOException("Microphone read failed (" + read + ")");
        }
      }
    } catch (Throwable t) {
      if (mRecording.get() && !mClosing.get()) {
        postError(t);
        pause();
      }
    } finally {
      if (record != null) {
        try {
          if (record.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
            record.stop();
          }
        } catch (IllegalStateException ignored) {
        }
        record.release();
      }
    }
  }

  private void enqueueControl(AudioChunk sentinel) {
    while (!mQueue.offer(sentinel)) {
      mQueue.poll();
    }
  }

  private void dispatchJson(String json) {
    List<TinyAsrTranscript.Event> events = TinyAsrTranscript.parseEvents(json);
    if (events.isEmpty() || mListener == null) {
      return;
    }
    post(() -> {
      for (TinyAsrTranscript.Event event : events) {
        if (event instanceof TinyAsrTranscript.CommitEvent commit) {
          mListener.onCommit(commit);
        } else if (event instanceof TinyAsrTranscript.PartialEvent partial) {
          mListener.onPartial(partial);
        } else if (event instanceof TinyAsrTranscript.EouEvent eou) {
          mListener.onEou(eou);
        }
      }
    });
  }

  private void setState(State next) {
    if (mState == next) {
      return;
    }
    mState = next;
    if (mListener != null) {
      post(() -> mListener.onStateChanged(next));
    }
  }

  private void postError(Throwable error) {
    if (mListener != null) {
      post(() -> mListener.onError(error));
    }
  }

  private void post(Runnable r) {
    if (mMainHandler != null && Looper.myLooper() != mMainHandler.getLooper()) {
      mMainHandler.post(r);
    } else {
      r.run();
    }
  }

  private static void joinQuietly(Thread thread, long timeoutMs) {
    if (thread == null || thread == Thread.currentThread()) {
      return;
    }
    try {
      thread.join(timeoutMs);
    } catch (InterruptedException ignored) {
      Thread.currentThread().interrupt();
    }
  }

  private static final class AudioChunk {
    final float[] samples;
    final int length;

    AudioChunk(float[] samples, int length) {
      this.samples = samples;
      this.length = length;
    }
  }
}
