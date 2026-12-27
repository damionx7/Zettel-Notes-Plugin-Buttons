package org.eu.thedoc.zettelnotes.buttons.chat;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.List;

/**
 * Saves the profiles in the settings, and each profile's API key in its own encrypted file.
 */
public class ProfileStore {

  private static final String TAG = "ProfileStore";
  private static final String KEY_FILE = "api_key";

  private final Context mContext;
  private final SharedPreferences mPrefs;

  ProfileStore(@NonNull Context context, @NonNull SharedPreferences prefs) {
    mContext = context;
    mPrefs = prefs;
  }

  /**
   * Turns the settings of a version without profiles into a profile. Does nothing if that was done before.
   */
  void moveOldSettings() {
    if (mPrefs.contains(key(R.string.prefs_profiles_key))) {
      return;
    }
    Profile free = newFreeProfile();
    free.setModel(mPrefs.getString(key(R.string.prefs_free_model_key), ""));
    free.setAccepted(mPrefs.getBoolean(key(R.string.prefs_free_server_accepted_key), false));

    boolean hasApiKey = new File(SecretStore.getFolder(mContext), KEY_FILE).exists()
        || !mPrefs.getString(key(R.string.prefs_api_key), "").isBlank();
    Profile moved = Profile.fromOldSettings(hasApiKey, mPrefs.getString(key(R.string.prefs_api_url_key), ""),
        mPrefs.getString(key(R.string.prefs_api_model_key), ""));
    if (moved != null) {
      moved.setAccepted(mPrefs.getBoolean(key(R.string.prefs_note_sending_accepted_key), false));
    }

    //one edit, so that the old settings are never gone without the new ones
    mPrefs.edit()
        .putString(key(R.string.prefs_profiles_key), ProfileList.create(free, moved).toJson())
        .remove(key(R.string.prefs_api_url_key))
        .remove(key(R.string.prefs_api_model_key))
        .remove(key(R.string.prefs_free_model_key))
        .remove(key(R.string.prefs_free_server_accepted_key))
        .remove(key(R.string.prefs_note_sending_accepted_key))
        .apply();
  }

  /**
   * Oldest versions kept the API key unencrypted in the settings. Call after {@link #moveOldSettings()}.
   */
  void encryptOldApiKey() {
    String plain = mPrefs.getString(key(R.string.prefs_api_key), "");
    if (plain.isEmpty()) {
      return;
    }
    Profile moved = find(Profile.ID_MOVED);
    try {
      if (moved != null && getApiKey(moved).isEmpty()) {
        setApiKey(moved, plain);
      }
      mPrefs.edit().remove(key(R.string.prefs_api_key)).apply();
    } catch (IOException | GeneralSecurityException e) {
      //stays where it is, and is tried again next time
      Log.w(TAG, "API key was not encrypted", e);
    }
  }

  @NonNull
  public List<Profile> getProfiles() {
    return load().getAll();
  }

  @Nullable
  public Profile find(@Nullable String id) {
    return load().find(id);
  }

  @NonNull
  public Profile getSelected() {
    return load().getSelected();
  }

  public void select(@NonNull Profile profile) {
    ProfileList list = load();
    list.select(profile.getId());
    save(list);
  }

  /**
   * Adds the profile, or saves its changes.
   */
  public void save(@NonNull Profile profile) {
    ProfileList list = load();
    list.put(profile);
    save(list);
  }

  public void delete(@NonNull Profile profile) {
    if (profile.isFree()) {
      return;
    }
    deleteApiKeyFile(profile);
    ProfileList list = load();
    list.remove(profile.getId());
    save(list);
  }

  private ProfileList load() {
    ProfileList list = ProfileList.fromJson(mPrefs.getString(key(R.string.prefs_profiles_key), null));
    return list == null ? ProfileList.create(newFreeProfile(), null) : list;
  }

  private void save(ProfileList list) {
    mPrefs.edit().putString(key(R.string.prefs_profiles_key), list.toJson()).apply();
  }

  private Profile newFreeProfile() {
    return new Profile(Profile.ID_FREE, mContext.getString(R.string.free_profile_name), ApiUrl.FREE);
  }

  /**
   * @return the key, or "" if there is none or it can't be read
   */
  @NonNull
  public String getApiKey(@NonNull Profile profile) {
    File file = getApiKeyFile(profile);
    if (!file.exists()) {
      //not empty only if encrypting it failed
      return profile.getId().equals(Profile.ID_MOVED) ? mPrefs.getString(key(R.string.prefs_api_key), "") : "";
    }
    try {
      return SecretStore.read(file);
    } catch (IOException | GeneralSecurityException e) {
      Log.w(TAG, "API key can't be read", e);
      return "";
    }
  }

  /**
   * Saves the profile too.
   */
  public void setApiKey(@NonNull Profile profile, @NonNull String apiKey) throws IOException, GeneralSecurityException {
    if (apiKey.isBlank()) {
      deleteApiKey(profile);
      return;
    }
    SecretStore.write(getApiKeyFile(profile), apiKey.trim());
    profile.setKeySet(true);
    save(profile);
  }

  /**
   * Saves the profile too.
   */
  public void deleteApiKey(@NonNull Profile profile) {
    deleteApiKeyFile(profile);
    profile.setKeySet(false);
    save(profile);
  }

  private void deleteApiKeyFile(Profile profile) {
    if (profile.getId().equals(Profile.ID_MOVED)) {
      mPrefs.edit().remove(key(R.string.prefs_api_key)).apply();
    }
    File file = getApiKeyFile(profile);
    if (file.exists() && !file.delete()) {
      Log.w(TAG, "API key file was not deleted");
    }
  }

  private File getApiKeyFile(Profile profile) {
    //the moved profile keeps the file of versions without profiles
    String name = profile.getId().equals(Profile.ID_MOVED) ? KEY_FILE : KEY_FILE + "_" + profile.getId();
    return new File(SecretStore.getFolder(mContext), name);
  }

  private String key(int resId) {
    return mContext.getString(resId);
  }
}
