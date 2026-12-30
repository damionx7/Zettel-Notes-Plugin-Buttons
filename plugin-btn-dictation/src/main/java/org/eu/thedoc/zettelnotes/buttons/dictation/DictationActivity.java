package org.eu.thedoc.zettelnotes.buttons.dictation;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import java.util.List;
import java.util.Locale;
import org.eu.thedoc.zettelnotes.plugins.base.BaseActivity;
import org.eu.thedoc.zettelnotes.plugins.tinyasr.TinyAsr;
import org.eu.thedoc.zettelnotes.plugins.tinyasr.TinyAsrModels;

/**
 * Floating translucent popup for live offline dictation over the note editor.
 * <p>
 * Uses a transparent Activity theme (no overlay permission needed). Audio and recognized text are kept in
 * memory only and never logged or written to disk.
 */
public class DictationActivity
    extends BaseActivity {

  private DictationViewModel mViewModel;
  private EditText mTranscriptEdit;
  private TextView mPartialText;
  private TextView mLanguageButton;
  private TextView mStatusText;
  private View mStatusDot;
  private View mRestoreBanner;
  private View mDownloadContainer;
  private ProgressBar mDownloadProgress;
  private TextView mDownloadLabel;
  private Button mPauseResumeButton;
  private Button mInsertButton;
  private Button mCopyButton;

  private boolean mUpdatingText;
  private boolean mStartedOnce;

  private final ActivityResultLauncher<String> mMicPermissionLauncher =
      registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
        if (granted) {
          ensureLanguageAndStart();
        } else {
          Toast.makeText(this, R.string.error_mic_permission_denied, Toast.LENGTH_LONG).show();
        }
      });

  @Override
  protected void onCreate(@Nullable Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_dictation);
    configurePopupWindow();

    mViewModel = new ViewModelProvider(this).get(DictationViewModel.class);

    View dragHandle = findViewById(R.id.drag_handle);
    ImageButton closeButton = findViewById(R.id.btn_close);
    mLanguageButton = findViewById(R.id.btn_language);
    mTranscriptEdit = findViewById(R.id.edit_transcript);
    mPartialText = findViewById(R.id.text_partial);
    mStatusDot = findViewById(R.id.status_dot);
    mStatusText = findViewById(R.id.text_status);
    mRestoreBanner = findViewById(R.id.restore_banner);
    Button restoreButton = findViewById(R.id.btn_restore);
    mDownloadContainer = findViewById(R.id.download_container);
    mDownloadProgress = findViewById(R.id.progress_download);
    mDownloadLabel = findViewById(R.id.text_download);
    Button cancelDownloadButton = findViewById(R.id.btn_cancel_download);
    mPauseResumeButton = findViewById(R.id.btn_pause_resume);
    mCopyButton = findViewById(R.id.btn_copy);
    mInsertButton = findViewById(R.id.btn_insert);

    attachDragListener(dragHandle);

    closeButton.setOnClickListener(v -> confirmDismiss());
    mLanguageButton.setOnClickListener(v -> showLanguageMenu());
    restoreButton.setOnClickListener(v -> {
      mViewModel.restoreLastDictation();
      mRestoreBanner.setVisibility(View.GONE);
    });
    cancelDownloadButton.setOnClickListener(v -> mViewModel.cancelDownload());
    mPauseResumeButton.setOnClickListener(v -> togglePauseResume());
    mCopyButton.setOnClickListener(v -> copyText());
    mInsertButton.setOnClickListener(v -> insertAndClose());

    mTranscriptEdit.addTextChangedListener(new TextWatcher() {
      @Override
      public void beforeTextChanged(CharSequence s, int start, int count, int after) {
      }

      @Override
      public void onTextChanged(CharSequence s, int start, int before, int count) {
      }

      @Override
      public void afterTextChanged(Editable s) {
        if (!mUpdatingText) {
          mViewModel.onUserEditedText(s.toString());
          updateActionButtons(s.toString());
          if (s.length() > 0) {
            mRestoreBanner.setVisibility(View.GONE);
          }
        }
      }
    });

    getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
      @Override
      public void handleOnBackPressed() {
        confirmDismiss();
      }
    });

    observeViewModel();

    if (mViewModel.hasLastDictation() && mViewModel.getCurrentText().isEmpty()) {
      mRestoreBanner.setVisibility(View.VISIBLE);
    }

    if (savedInstanceState == null) {
      ensurePermissionAndStart();
    } else {
      mStartedOnce = true;
    }
  }

  @Override
  protected void onStop() {
    super.onStop();
    if (!isChangingConfigurations()) {
      mViewModel.pause();
    }
  }

  private void configurePopupWindow() {
    Window window = getWindow();
    if (window == null) {
      return;
    }
    WindowManager.LayoutParams lp = window.getAttributes();
    int screenWidth = getResources().getDisplayMetrics().widthPixels;
    lp.width = Math.min(screenWidth - dpToPx(24), dpToPx(460));
    lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
    lp.gravity = Gravity.CENTER;
    lp.dimAmount = 0f;
    window.setAttributes(lp);
  }

  @SuppressLint("ClickableViewAccessibility")
  private void attachDragListener(View handle) {
    handle.setOnTouchListener(new View.OnTouchListener() {
      private float mStartX;
      private float mStartY;
      private int mInitialX;
      private int mInitialY;

      @Override
      public boolean onTouch(View v, MotionEvent event) {
        Window window = getWindow();
        if (window == null) {
          return false;
        }
        WindowManager.LayoutParams lp = window.getAttributes();
        switch (event.getActionMasked()) {
          case MotionEvent.ACTION_DOWN:
            mStartX = event.getRawX();
            mStartY = event.getRawY();
            mInitialX = lp.x;
            mInitialY = lp.y;
            return true;
          case MotionEvent.ACTION_MOVE:
            lp.x = mInitialX + Math.round(event.getRawX() - mStartX);
            lp.y = mInitialY + Math.round(event.getRawY() - mStartY);
            window.setAttributes(lp);
            return true;
          default:
            return false;
        }
      }
    });
  }

  private void observeViewModel() {
    mViewModel.getCommittedText().observe(this, text -> {
      String safe = text == null ? "" : text;
      String current = mTranscriptEdit.getText() == null ? "" : mTranscriptEdit.getText().toString();
      if (!safe.equals(current)) {
        mUpdatingText = true;
        int selStart = mTranscriptEdit.getSelectionStart();
        int selEnd = mTranscriptEdit.getSelectionEnd();
        mTranscriptEdit.setText(safe);
        if (selStart >= 0 && selStart <= safe.length() && selEnd >= 0 && selEnd <= safe.length()) {
          mTranscriptEdit.setSelection(selStart, selEnd);
        } else {
          mTranscriptEdit.setSelection(safe.length());
        }
        mUpdatingText = false;
      }
      updateActionButtons(safe);
    });

    mViewModel.getPartialText().observe(this, partial -> {
      String safe = partial == null ? "" : partial;
      mPartialText.setText(safe);
      mPartialText.setVisibility(safe.isEmpty() ? View.GONE : View.VISIBLE);
      updateActionButtons(mViewModel.getCurrentText());
    });

    mViewModel.getLanguageCode().observe(this, code -> {
      TinyAsrModels.Language lang = TinyAsrModels.findLanguage(code);
      if (lang != null) {
        mLanguageButton.setText(getString(R.string.language_selector_format, lang.displayName));
      }
    });

    mViewModel.getElapsedSeconds().observe(this, sec -> updateStatusLine(mViewModel.getUiState().getValue(), sec));

    mViewModel.getDownloadPercent().observe(this, pct -> {
      int value = pct == null ? 0 : pct;
      mDownloadProgress.setProgress(value);
      TinyAsrModels.Language lang = mViewModel.getCurrentLanguage();
      String name = lang != null ? lang.displayName : "";
      mDownloadLabel.setText(getString(R.string.downloading_language_progress, name, value));
    });

    mViewModel.getUiState().observe(this, state -> {
      mDownloadContainer.setVisibility(state == DictationViewModel.UiState.DOWNLOADING ? View.VISIBLE : View.GONE);
      boolean isRecording = state == DictationViewModel.UiState.RECORDING;
      boolean isLoading = state == DictationViewModel.UiState.LOADING;
      mStatusDot.setAlpha(isRecording ? 1.0f : 0.35f);
      mPauseResumeButton.setText(isRecording || isLoading ? R.string.action_pause : R.string.action_resume);
      mPauseResumeButton.setEnabled(state != DictationViewModel.UiState.DOWNLOADING && TinyAsr.isSupported());
      updateStatusLine(state, mViewModel.getElapsedSeconds().getValue());
    });

    mViewModel.getErrorMessage().observe(this, msg -> {
      if (msg != null && !msg.isEmpty()) {
        mStatusText.setText(msg);
      }
    });
  }

  private void updateStatusLine(@Nullable DictationViewModel.UiState state, @Nullable Integer elapsed) {
    if (state == null) {
      return;
    }
    int seconds = elapsed == null ? 0 : elapsed;
    String timer = String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    switch (state) {
      case RECORDING:
        mStatusText.setText(timer);
        break;
      case LOADING:
        mStatusText.setText(R.string.status_loading);
        break;
      case PAUSED:
        mStatusText.setText(getString(R.string.status_paused_timer, timer));
        break;
      case DOWNLOADING:
        mStatusText.setText(R.string.status_downloading);
        break;
      case ERROR:
        String err = mViewModel.getErrorMessage().getValue();
        mStatusText.setText(err != null ? err : getString(R.string.error_recording_failed));
        break;
      case IDLE:
      default:
        mStatusText.setText(timer);
        break;
    }
  }

  private void updateActionButtons(String committed) {
    String partial = mViewModel.getPartialText().getValue();
    boolean hasText = (committed != null && !committed.trim().isEmpty())
        || (partial != null && !partial.trim().isEmpty());
    mInsertButton.setEnabled(hasText);
    mCopyButton.setEnabled(hasText);
  }

  private void ensurePermissionAndStart() {
    if (!TinyAsr.isSupported()) {
      mViewModel.startOrResume();
      return;
    }
    if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
        == PackageManager.PERMISSION_GRANTED) {
      ensureLanguageAndStart();
    } else {
      mMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
    }
  }

  private void ensureLanguageAndStart() {
    if (mViewModel.isCurrentLanguageReady()) {
      if (!mStartedOnce) {
        mStartedOnce = true;
        mViewModel.startOrResume();
      }
      return;
    }
    promptDownloadLanguage(mViewModel.getCurrentLanguage());
  }

  private void promptDownloadLanguage(TinyAsrModels.Language lang) {
    if (lang == null) {
      return;
    }
    long mb = Math.round(lang.pack.getCompressedBytes() / (1024.0 * 1024.0));
    new androidx.appcompat.app.AlertDialog.Builder(this)
        .setTitle(getString(R.string.download_language_title, lang.displayName))
        .setMessage(getString(R.string.download_language_message, lang.displayName, mb))
        .setPositiveButton(R.string.action_download, (d, w) -> mViewModel.downloadCurrentLanguage(() -> {
          mStartedOnce = true;
          mViewModel.startOrResume();
        }))
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  private void showLanguageMenu() {
    PopupMenu menu = new PopupMenu(this, mLanguageButton);
    List<TinyAsrModels.Language> languages = TinyAsrModels.getLanguages();
    java.io.File modelsDir = TinyAsrModels.getModelsDir(this);
    for (int i = 0; i < languages.size(); i++) {
      TinyAsrModels.Language lang = languages.get(i);
      boolean ready = TinyAsrModels.isLanguageReady(modelsDir, lang);
      String label = ready ? lang.displayName : lang.displayName + " ↓";
      menu.getMenu().add(0, i, i, label);
    }
    menu.setOnMenuItemClickListener(item -> {
      TinyAsrModels.Language chosen = languages.get(item.getItemId());
      mViewModel.setLanguage(chosen.code);
      mStartedOnce = false;
      ensurePermissionAndStart();
      return true;
    });
    menu.show();
  }

  private void togglePauseResume() {
    DictationViewModel.UiState state = mViewModel.getUiState().getValue();
    if (state == DictationViewModel.UiState.RECORDING || state == DictationViewModel.UiState.LOADING) {
      mViewModel.pause();
    } else {
      if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
          != PackageManager.PERMISSION_GRANTED) {
        mMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
      } else if (!mViewModel.isCurrentLanguageReady()) {
        promptDownloadLanguage(mViewModel.getCurrentLanguage());
      } else {
        mViewModel.startOrResume();
      }
    }
  }

  private void copyText() {
    String text = mViewModel.getFinalText();
    if (text.trim().isEmpty()) {
      return;
    }
    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
    if (cm != null) {
      cm.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text));
      Toast.makeText(this, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show();
    }
  }

  private void insertAndClose() {
    mViewModel.finishAndStop();
    String text = mViewModel.getFinalText();
    Intent result = new Intent();
    result.putExtra(org.eu.thedoc.zettelnotes.buttons.dictation.Button.RESULT_STRING, text);
    setResult(RESULT_OK, result);
    finish();
  }

  private void confirmDismiss() {
    String text = mViewModel.getFinalText();
    if (text.trim().isEmpty()) {
      mViewModel.finishAndStop();
      setResult(RESULT_CANCELED);
      finish();
      return;
    }
    mViewModel.pause();
    new androidx.appcompat.app.AlertDialog.Builder(this)
        .setTitle(R.string.discard_title)
        .setMessage(R.string.discard_message)
        .setPositiveButton(R.string.action_discard, (d, w) -> {
          mViewModel.finishAndStop();
          setResult(RESULT_CANCELED);
          finish();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  private int dpToPx(int dp) {
    return Math.round(dp * getResources().getDisplayMetrics().density);
  }
}
