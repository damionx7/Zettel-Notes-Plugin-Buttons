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
      return "";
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
      deleteApiKeyFile(profile);
    } else {
      SecretStore.write(getApiKeyFile(profile), apiKey.trim());
    }
    profile.setKeySet(!apiKey.isBlank());
    save(profile);
  }

  private void deleteApiKeyFile(Profile profile) {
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
