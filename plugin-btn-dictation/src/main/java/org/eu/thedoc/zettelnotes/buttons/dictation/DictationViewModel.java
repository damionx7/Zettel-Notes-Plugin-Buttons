package org.eu.thedoc.zettelnotes.buttons.dictation;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.eu.thedoc.zettelnotes.plugins.tinyasr.TinyAsr;
import org.eu.thedoc.zettelnotes.plugins.tinyasr.TinyAsrDownloader;
import org.eu.thedoc.zettelnotes.plugins.tinyasr.TinyAsrModels;
import org.eu.thedoc.zettelnotes.plugins.tinyasr.TinyAsrSession;
import org.eu.thedoc.zettelnotes.plugins.tinyasr.TinyAsrTranscript;

/**
 * Holds the active {@link TinyAsrSession}, editable transcript, live partial words, elapsed timer, and
 * download state across configuration changes (such as screen rotation).
 * <p>
 * Keeps only an in-memory copy of the last dictation so the user can restore it if the host note screen
 * rotated and dropped the activity result. Nothing is written to disk or logged.
 */
public class DictationViewModel
    extends AndroidViewModel {

  public enum UiState {
    IDLE,
    DOWNLOADING,
    LOADING,
    RECORDING,
    PAUSED,
    ERROR
  }

  /** Process-scoped, memory-only backup for rotation recovery. Never written to disk or logged. */
  private static volatile String sLastDictation = "";

  private final MutableLiveData<UiState> mUiState = new MutableLiveData<>(UiState.IDLE);
  private final MutableLiveData<String> mCommittedText = new MutableLiveData<>("");
  private final MutableLiveData<String> mPartialText = new MutableLiveData<>("");
  private final MutableLiveData<String> mLanguageCode = new MutableLiveData<>();
  private final MutableLiveData<Integer> mElapsedSeconds = new MutableLiveData<>(0);
  private final MutableLiveData<Integer> mDownloadPercent = new MutableLiveData<>(0);
  private final MutableLiveData<String> mErrorMessage = new MutableLiveData<>(null);

  private final Handler mTimerHandler = new Handler(Looper.getMainLooper());
  private final Runnable mTimerTick = new Runnable() {
    @Override
    public void run() {
      if (mUiState.getValue() == UiState.RECORDING) {
        Integer current = mElapsedSeconds.getValue();
        mElapsedSeconds.setValue((current == null ? 0 : current) + 1);
        mTimerHandler.postDelayed(this, 1000L);
      }
    }
  };

  private TinyAsrSession mSession;
  private String mSessionLanguage;
  private AtomicBoolean mDownloadCancel;
  private Thread mDownloadThread;

  public DictationViewModel(@NonNull Application application) {
    super(application);
    mLanguageCode.setValue(DictationPrefs.getLanguageCode(application));
  }

  public LiveData<UiState> getUiState() {
    return mUiState;
  }

  public LiveData<String> getCommittedText() {
    return mCommittedText;
  }

  public LiveData<String> getPartialText() {
    return mPartialText;
  }

  public LiveData<String> getLanguageCode() {
    return mLanguageCode;
  }

  public LiveData<Integer> getElapsedSeconds() {
    return mElapsedSeconds;
  }

  public LiveData<Integer> getDownloadPercent() {
    return mDownloadPercent;
  }

  public LiveData<String> getErrorMessage() {
    return mErrorMessage;
  }

  public boolean hasLastDictation() {
    String last = sLastDictation;
    return last != null && !last.isEmpty();
  }

  public void restoreLastDictation() {
    String last = sLastDictation;
    if (last != null && !last.isEmpty()) {
      mCommittedText.setValue(last);
    }
  }

  public void rememberLastDictation(String text) {
    if (text != null && !text.trim().isEmpty()) {
      sLastDictation = text;
    }
  }

  public String getCurrentText() {
    String committed = mCommittedText.getValue();
    return committed == null ? "" : committed;
  }

  public String getFinalText() {
    String committed = getCurrentText();
    String partial = mPartialText.getValue();
    if (partial == null || partial.isEmpty()) {
      return committed;
    }
    return TinyAsrTranscript.appendCommitted(committed, partial);
  }

  /** Called when the user edits the committed text box directly. */
  public void onUserEditedText(String text) {
    String safe = text == null ? "" : text;
    if (!safe.equals(mCommittedText.getValue())) {
      mCommittedText.setValue(safe);
    }
  }

  public void setLanguage(String code) {
    TinyAsrModels.Language lang = TinyAsrModels.findLanguage(code);
    if (lang == null) {
      return;
    }
    String current = mLanguageCode.getValue();
    if (code.equals(current)) {
      return;
    }
    DictationPrefs.setLanguageCode(getApplication(), code);
    mLanguageCode.setValue(code);
    closeSession();
    mPartialText.setValue("");
    mErrorMessage.setValue(null);
    mUiState.setValue(UiState.IDLE);
  }

  public boolean isCurrentLanguageReady() {
    TinyAsrModels.Language lang = getCurrentLanguage();
    return lang != null && TinyAsrModels.isLanguageReady(TinyAsrModels.getModelsDir(getApplication()), lang);
  }

  public TinyAsrModels.Language getCurrentLanguage() {
    TinyAsrModels.Language lang = TinyAsrModels.findLanguage(mLanguageCode.getValue());
    return lang != null ? lang : TinyAsrModels.findLanguage("en");
  }

  public void startOrResume() {
    if (!TinyAsr.isSupported()) {
      mErrorMessage.setValue(getApplication().getString(R.string.error_unsupported_device));
      mUiState.setValue(UiState.ERROR);
      return;
    }

    TinyAsrModels.Language lang = getCurrentLanguage();
    if (lang == null || !TinyAsrModels.isLanguageReady(TinyAsrModels.getModelsDir(getApplication()), lang)) {
      mUiState.setValue(UiState.IDLE);
      return;
    }

    mErrorMessage.setValue(null);
    File modelsDir = TinyAsrModels.getModelsDir(getApplication());
    if (mSession == null || !lang.code.equals(mSessionLanguage)) {
      closeSession();
      mSessionLanguage = lang.code;
      mSession = new TinyAsrSession(
          TinyAsrModels.getModelFile(modelsDir, lang.pack),
          TinyAsrModels.getVadFile(modelsDir),
          lang.code,
          mSessionListener);
    }
    mSession.start();
  }

  public void pause() {
    stopTimer();
    if (mSession != null) {
      mSession.pause();
    } else if (mUiState.getValue() == UiState.RECORDING || mUiState.getValue() == UiState.LOADING) {
      mUiState.setValue(UiState.PAUSED);
    }
  }

  public void downloadCurrentLanguage(Runnable onReady) {
    TinyAsrModels.Language lang = getCurrentLanguage();
    if (lang == null || mDownloadThread != null && mDownloadThread.isAlive()) {
      return;
    }

    mErrorMessage.setValue(null);
    mDownloadPercent.setValue(0);
    mUiState.setValue(UiState.DOWNLOADING);
    AtomicBoolean cancel = new AtomicBoolean(false);
    mDownloadCancel = cancel;
    File modelsDir = TinyAsrModels.getModelsDir(getApplication());

    mDownloadThread = new Thread(() -> {
      try {
        TinyAsrDownloader.downloadPack(modelsDir, lang.pack, (done, total) -> {
          int pct = total > 0 ? (int) Math.min(100, (done * 100L) / total) : 0;
          mDownloadPercent.postValue(pct);
        }, cancel);
        mTimerHandler.post(() -> {
          mUiState.setValue(UiState.IDLE);
          if (onReady != null) {
            onReady.run();
          }
        });
      } catch (CancellationException ignored) {
        mTimerHandler.post(() -> mUiState.setValue(UiState.IDLE));
      } catch (IOException e) {
        mTimerHandler.post(() -> {
          mErrorMessage.setValue(getApplication().getString(R.string.error_download_failed));
          mUiState.setValue(UiState.ERROR);
        });
      }
    }, "tinyasr-download");
    mDownloadThread.start();
  }

  public void cancelDownload() {
    if (mDownloadCancel != null) {
      mDownloadCancel.set(true);
    }
  }

  public void finishAndStop() {
    stopTimer();
    cancelDownload();
    closeSession();
    String text = getFinalText();
    rememberLastDictation(text);
  }

  private void closeSession() {
    stopTimer();
    if (mSession != null) {
      mSession.close();
      mSession = null;
      mSessionLanguage = null;
    }
  }

  private void startTimer() {
    mTimerHandler.removeCallbacks(mTimerTick);
    mTimerHandler.postDelayed(mTimerTick, 1000L);
  }

  private void stopTimer() {
    mTimerHandler.removeCallbacks(mTimerTick);
  }

  private final TinyAsrSession.Listener mSessionListener = new TinyAsrSession.Listener() {
    @Override
    public void onStateChanged(TinyAsrSession.State state) {
      switch (state) {
        case LOADING:
          mUiState.setValue(UiState.LOADING);
          break;
        case RECORDING:
          mUiState.setValue(UiState.RECORDING);
          startTimer();
          break;
        case PAUSED:
          stopTimer();
          mPartialText.setValue("");
          mUiState.setValue(UiState.PAUSED);
          break;
        case CLOSED:
          stopTimer();
          if (mUiState.getValue() != UiState.ERROR && mUiState.getValue() != UiState.DOWNLOADING) {
            mUiState.setValue(UiState.IDLE);
          }
          break;
        default:
          break;
      }
    }

    @Override
    public void onCommit(TinyAsrTranscript.CommitEvent event) {
      String updated = TinyAsrTranscript.appendCommitted(getCurrentText(), event.words);
      mCommittedText.setValue(updated);
      mPartialText.setValue("");
      rememberLastDictation(updated);
    }

    @Override
    public void onPartial(TinyAsrTranscript.PartialEvent event) {
      mPartialText.setValue(event.getText());
    }

    @Override
    public void onError(Throwable error) {
      stopTimer();
      mErrorMessage.setValue(error.getMessage() != null
          ? error.getMessage()
          : getApplication().getString(R.string.error_recording_failed));
      mUiState.setValue(UiState.ERROR);
    }
  };

  @Override
  protected void onCleared() {
    super.onCleared();
    stopTimer();
    cancelDownload();
    closeSession();
  }
}
