package org.eu.thedoc.zettelnotes.buttons.chat;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.EditTextPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import com.google.android.material.color.DynamicColors;
import java.io.IOException;
import java.security.GeneralSecurityException;
import org.eu.thedoc.zettelnotes.plugins.base.BaseActivity;
import org.eu.thedoc.zettelnotes.plugins.base.utils.ToastsHelper;

public class SettingsActivity
    extends BaseActivity {

  @Override
  protected void onCreate(
      @Nullable Bundle savedInstanceState) {
    new ChatSettings(this).applyTheme(this);
    super.onCreate(savedInstanceState);
    getSupportFragmentManager().beginTransaction().replace(android.R.id.content, SettingsFragment.newInstance()).commit();
  }

  public static class SettingsFragment
      extends PreferenceFragmentCompat {

    private ChatSettings mChatSettings;
    private Preference mModelPreference;

    public static SettingsFragment newInstance() {
      return new SettingsFragment();
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
      mChatSettings = new ChatSettings(requireContext());

      getPreferenceManager().setSharedPreferencesName(ChatSettings.PREFS);
      addPreferencesFromResource(R.xml.prefs);

      mModelPreference = findPreference(getString(R.string.prefs_api_model_key));
      mModelPreference.setSummary(mChatSettings.getModel());

      //not persistent: ChatSettings stores it encrypted
      EditTextPreference apiKey = findPreference(getString(R.string.prefs_api_key));
      apiKey.setText(mChatSettings.getApiKey());
      apiKey.setOnPreferenceChangeListener((preference, value) -> {
        try {
          mChatSettings.setApiKey((String) value);
          return true;
        } catch (IOException | GeneralSecurityException e) {
          Log.w("SETTINGS", e);
          ToastsHelper.showToast(requireContext(), getString(R.string.api_key_not_saved));
          return false;
        }
      });

      Preference materialYou = findPreference(getString(R.string.prefs_material_you_key));
      materialYou.setVisible(DynamicColors.isDynamicColorAvailable());
      materialYou.setOnPreferenceChangeListener((preference, value) -> {
        //after this listener returns, when the new value is stored
        getListView().post(() -> requireActivity().recreate());
        return true;
      });

      findPreference(getString(R.string.prefs_api_url_key)).setOnPreferenceChangeListener((preference, value) -> {
        try {
          ApiUrl.parse((String) value);
          return true;
        } catch (IllegalArgumentException e) {
          ToastsHelper.showToast(requireContext(), e.getMessage());
          return false;
        }
      });
    }

    @Override
    public boolean onPreferenceTreeClick(
        @NonNull Preference preference) {
      String key = preference.getKey();
      if (getString(R.string.prefs_register_key).equals(key)) {
        try {
          Uri uri = Uri.parse("https://platform.openai.com/account/api-keys");
          startActivity(new Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
          Log.e("SETTINGS", e.toString());
        }
        return true;
      } else if (getString(R.string.prefs_api_model_key).equals(key)) {
        ModelDialog.show(requireContext(), mChatSettings, () -> mModelPreference.setSummary(mChatSettings.getModel()));
        return true;
      }
      return super.onPreferenceTreeClick(preference);
    }
  }
}
