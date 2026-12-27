package org.eu.thedoc.zettelnotes.buttons.chat;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.preference.EditTextPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.security.GeneralSecurityException;
import org.eu.thedoc.zettelnotes.plugins.base.utils.ToastsHelper;

/**
 * Edits one profile. The preferences are not persistent: {@link ProfileStore} saves every change.
 */
public class ProfileFragment
    extends PreferenceFragmentCompat {

  private static final String TAG = "ProfileFragment";
  private static final String ARG_ID = "arg-id";

  private ChatSettings mChatSettings;
  private ProfileStore mProfileStore;
  private Profile mProfile;

  private EditTextPreference mName, mUrl, mApiKey;
  private Preference mModel, mKeyPage;

  @NonNull
  public static ProfileFragment newInstance(@NonNull Profile profile) {
    Bundle args = new Bundle();
    args.putString(ARG_ID, profile.getId());
    ProfileFragment fragment = new ProfileFragment();
    fragment.setArguments(args);
    return fragment;
  }

  @Override
  public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
    mChatSettings = new ChatSettings(requireContext());
    mProfileStore = mChatSettings.getProfileStore();
    mProfile = mProfileStore.find(requireArguments().getString(ARG_ID));
    if (mProfile == null) {
      //deleted
      getParentFragmentManager().popBackStack();
      return;
    }

    addPreferencesFromResource(R.xml.profile);
    mName = findPreference("profile_name");
    mUrl = findPreference("profile_url");
    mApiKey = findPreference("profile_api_key");
    mModel = findPreference("profile_model");
    mKeyPage = findPreference("profile_key_page");
    Preference delete = findPreference("profile_delete");

    mName.setText(mProfile.getName());
    mUrl.setText(mProfile.getUrl());
    mApiKey.setText(mProfileStore.getApiKey(mProfile));
    for (Preference preference : new Preference[]{mName, mUrl, mApiKey, delete}) {
      preference.setVisible(!mProfile.isFree());
    }

    mName.setOnPreferenceChangeListener((preference, value) -> saveName((String) value));
    mUrl.setOnPreferenceChangeListener((preference, value) -> saveUrl((String) value));
    mApiKey.setOnPreferenceChangeListener((preference, value) -> saveApiKey((String) value));
    mModel.setOnPreferenceClickListener(preference -> {
      ModelDialog.show(requireContext(), mChatSettings, mProfile, this::showProfile);
      return true;
    });
    mKeyPage.setOnPreferenceClickListener(preference -> {
      openKeyPage();
      return true;
    });
    delete.setOnPreferenceClickListener(preference -> {
      confirmDelete();
      return true;
    });
    showProfile();
  }

  private void showProfile() {
    mName.setSummary(mProfile.getName());
    mUrl.setSummary(mProfile.getUrl().isBlank() ? getString(R.string.profile_url_summary) : mProfile.getUrl());
    boolean keyLost = mProfile.isKeySet() && mProfileStore.getApiKey(mProfile).isEmpty();
    mApiKey.setSummary(keyLost ? R.string.profile_key_lost : mProfile.isKeySet() ? R.string.profile_key_set : R.string.profile_key_empty);
    mModel.setSummary(ProfilePreference.getModelSummary(requireContext(), mProfile));
    mKeyPage.setVisible(!mProfile.isFree() && ProfileTemplate.findKeyPage(mProfile.getUrl()) != null);
  }

  private boolean saveName(String name) {
    if (name.isBlank()) {
      return false;
    }
    mProfile.setName(name);
    mProfileStore.save(mProfile);
    showProfile();
    return true;
  }

  private boolean saveUrl(String url) {
    try {
      if (url.isBlank()) {
        throw new IllegalArgumentException(getString(R.string.profile_url_summary));
      }
      ApiUrl.parse(url);
    } catch (IllegalArgumentException e) {
      ToastsHelper.showToast(requireContext(), e.getMessage());
      return false;
    }

    if (mProfile.setUrl(url)) {
      //the key and the model belong to the old server
      if (mProfile.isKeySet()) {
        ToastsHelper.showToast(requireContext(), getString(R.string.profile_key_cleared));
      }
      mProfile.setModel("");
      mProfileStore.deleteApiKey(mProfile);
      mApiKey.setText("");
    } else {
      mProfileStore.save(mProfile);
    }
    showProfile();
    return true;
  }

  private boolean saveApiKey(String apiKey) {
    try {
      mProfileStore.setApiKey(mProfile, apiKey);
    } catch (IOException | GeneralSecurityException e) {
      Log.w(TAG, "API key was not saved", e);
      ToastsHelper.showToast(requireContext(), getString(R.string.api_key_not_saved));
      return false;
    }
    showProfile();
    return true;
  }

  private void openKeyPage() {
    try {
      startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(ProfileTemplate.findKeyPage(mProfile.getUrl()))));
    } catch (ActivityNotFoundException e) {
      Log.w(TAG, "No browser", e);
    }
  }

  private void confirmDelete() {
    new MaterialAlertDialogBuilder(requireContext())
        .setTitle(getString(R.string.profile_delete_title, mProfile.getName()))
        .setMessage(R.string.profile_delete_message)
        .setPositiveButton(R.string.profile_delete, (d, w) -> {
          mProfileStore.delete(mProfile);
          getParentFragmentManager().popBackStack();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }
}
