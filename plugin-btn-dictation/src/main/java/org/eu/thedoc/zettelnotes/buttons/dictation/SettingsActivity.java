package org.eu.thedoc.zettelnotes.buttons.dictation;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.eu.thedoc.zettelnotes.plugins.base.BaseActivity;
import org.eu.thedoc.zettelnotes.plugins.tinyasr.TinyAsr;
import org.eu.thedoc.zettelnotes.plugins.tinyasr.TinyAsrDownloader;
import org.eu.thedoc.zettelnotes.plugins.tinyasr.TinyAsrModels;

/**
 * Lets the user choose the default dictation language and download or delete TinyASR language packs.
 */
public class SettingsActivity
    extends BaseActivity {

  private final Handler mMainHandler = new Handler(Looper.getMainLooper());
  private List<TinyAsrModels.Language> mLanguages;
  private File mModelsDir;
  private LanguageAdapter mAdapter;
  private String mDownloadingPackId;
  private int mDownloadPercent;
  private AtomicBoolean mDownloadCancel;

  @Override
  protected void onCreate(@Nullable Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_settings);

    mLanguages = TinyAsrModels.getLanguages();
    mModelsDir = TinyAsrModels.getModelsDir(this);

    TextView deviceNotice = findViewById(R.id.text_device_notice);
    if (!TinyAsr.isSupported()) {
      deviceNotice.setVisibility(View.VISIBLE);
      deviceNotice.setText(R.string.error_unsupported_device);
    }

    ListView listView = findViewById(R.id.list_languages);
    mAdapter = new LanguageAdapter();
    listView.setAdapter(mAdapter);
    listView.setOnItemClickListener((parent, view, position, id) -> onLanguageClicked(mLanguages.get(position)));
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    if (mDownloadCancel != null) {
      mDownloadCancel.set(true);
    }
  }

  private void onLanguageClicked(TinyAsrModels.Language lang) {
    DictationPrefs.setLanguageCode(this, lang.code);
    mAdapter.notifyDataSetChanged();
    if (TinyAsrModels.isLanguageReady(mModelsDir, lang)) {
      Toast.makeText(this, getString(R.string.selected_language, lang.displayName), Toast.LENGTH_SHORT).show();
    } else if (mDownloadingPackId == null) {
      startDownload(lang);
    }
  }

  private void startDownload(TinyAsrModels.Language lang) {
    mDownloadingPackId = lang.pack.id;
    mDownloadPercent = 0;
    AtomicBoolean cancel = new AtomicBoolean(false);
    mDownloadCancel = cancel;
    mAdapter.notifyDataSetChanged();

    new Thread(() -> {
      try {
        TinyAsrDownloader.downloadPack(mModelsDir, lang.pack, (done, total) -> {
          int pct = total > 0 ? (int) Math.min(100, (done * 100L) / total) : 0;
          mMainHandler.post(() -> {
            mDownloadPercent = pct;
            mAdapter.notifyDataSetChanged();
          });
        }, cancel);
        mMainHandler.post(() -> {
          mDownloadingPackId = null;
          mDownloadCancel = null;
          mAdapter.notifyDataSetChanged();
          Toast.makeText(this, getString(R.string.downloaded_language, lang.displayName), Toast.LENGTH_SHORT).show();
        });
      } catch (CancellationException ignored) {
        mMainHandler.post(() -> {
          mDownloadingPackId = null;
          mDownloadCancel = null;
          mAdapter.notifyDataSetChanged();
        });
      } catch (IOException e) {
        mMainHandler.post(() -> {
          mDownloadingPackId = null;
          mDownloadCancel = null;
          mAdapter.notifyDataSetChanged();
          Toast.makeText(this, R.string.error_download_failed, Toast.LENGTH_LONG).show();
        });
      }
    }, "tinyasr-settings-download").start();
  }

  private void confirmDelete(TinyAsrModels.Language lang) {
    new AlertDialog.Builder(this)
        .setTitle(getString(R.string.delete_language_title, lang.displayName))
        .setMessage(R.string.delete_language_message)
        .setPositiveButton(R.string.action_delete, (d, w) -> {
          TinyAsrModels.deletePack(mModelsDir, lang.pack);
          mAdapter.notifyDataSetChanged();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  private final class LanguageAdapter
      extends BaseAdapter {

    @Override
    public int getCount() {
      return mLanguages.size();
    }

    @Override
    public TinyAsrModels.Language getItem(int position) {
      return mLanguages.get(position);
    }

    @Override
    public long getItemId(int position) {
      return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
      View row = convertView != null
          ? convertView
          : LayoutInflater.from(SettingsActivity.this).inflate(R.layout.item_language, parent, false);

      TinyAsrModels.Language lang = getItem(position);
      TextView nameView = row.findViewById(R.id.text_language_name);
      TextView metaView = row.findViewById(R.id.text_language_meta);
      Button actionBtn = row.findViewById(R.id.btn_language_action);

      boolean selected = lang.code.equals(DictationPrefs.getLanguageCode(SettingsActivity.this));
      boolean ready = TinyAsrModels.isLanguageReady(mModelsDir, lang);
      boolean downloading = lang.pack.id.equals(mDownloadingPackId);
      long mb = Math.round(lang.pack.getCompressedBytes() / (1024.0 * 1024.0));

      nameView.setText(selected ? getString(R.string.language_selected_format, lang.displayName) : lang.displayName);
      if (downloading) {
        metaView.setText(getString(R.string.downloading_language_progress, lang.displayName, mDownloadPercent));
        actionBtn.setText(android.R.string.cancel);
        actionBtn.setOnClickListener(v -> {
          if (mDownloadCancel != null) {
            mDownloadCancel.set(true);
          }
        });
      } else if (ready) {
        metaView.setText(getString(R.string.language_downloaded_size, mb));
        actionBtn.setText(R.string.action_delete);
        actionBtn.setOnClickListener(v -> confirmDelete(lang));
      } else {
        metaView.setText(getString(R.string.language_download_size, mb));
        actionBtn.setText(R.string.action_download);
        actionBtn.setOnClickListener(v -> {
          if (mDownloadingPackId == null) {
            startDownload(lang);
          }
        });
      }
      return row;
    }
  }
}
