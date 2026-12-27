package org.eu.thedoc.zettelnotes.buttons.chat;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import androidx.annotation.NonNull;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.util.LinkedList;
import java.util.List;

public class ChatSettings {

  public static final String PREFS = "_prefs";
  //value of the model setting in older versions, when the name was in a separate "Custom Model" setting
  private static final String LEGACY_MODEL_CUSTOM = "custom";

  private final Context mContext;
  private final SharedPreferences mPrefs;
  private final ProfileStore mProfileStore;

  public ChatSettings(@NonNull Context context) {
    mContext = context.getApplicationContext();
    mPrefs = mContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    migrate();
    mProfileStore = new ProfileStore(mContext, mPrefs);
    mProfileStore.moveOldSettings();
    mProfileStore.encryptOldApiKey();
  }

  @NonNull
  public ProfileStore getProfileStore() {
    return mProfileStore;
  }

  /**
   * The profile the chat uses.
   */
  @NonNull
  public Profile getProfile() {
    return mProfileStore.getSelected();
  }

  /**
   * Runs once, for settings saved by older versions.
   */
  private void migrate() {
    if (mPrefs.getBoolean(key(R.string.prefs_migrated_key), false)) {
      return;
    }
    SharedPreferences.Editor editor = mPrefs.edit();

    String model = mPrefs.getString(key(R.string.prefs_api_model_key), "");
    if (model.equals(LEGACY_MODEL_CUSTOM)) {
      editor.putString(key(R.string.prefs_api_model_key), mPrefs.getString(key(R.string.prefs_custom_model_key), "").trim());
    } else if (ApiUrl.isOpenAi(mPrefs.getString(key(R.string.prefs_api_url_key), ""))) {
      editor.putString(key(R.string.prefs_api_model_key), ModelList.replaceRetired(model));
    }
    editor.remove(key(R.string.prefs_custom_model_key));

    //older versions stored every prompt as the user's choice, which hid later changes to the System Prompt setting
    if (!getPrompts().contains(mPrefs.getString(key(R.string.prefs_user_selected_system_prompt_key), ""))) {
      editor.remove(key(R.string.prefs_user_selected_system_prompt_key));
    }

    editor.putBoolean(key(R.string.prefs_migrated_key), true).apply();
  }

  /**
   * @throws IllegalArgumentException with a message for the user, if the profile can't be used
   */
  @NonNull
  public ChatClient newClient(@NonNull Profile profile) {
    if (profile.getUrl().isBlank()) {
      throw new IllegalArgumentException(mContext.getString(R.string.profile_error_no_url, profile.getName()));
    }
    String apiKey = mProfileStore.getApiKey(profile);
    if (apiKey.isEmpty() && profile.isKeySet()) {
      //for example after restoring a backup, which has no keys
      throw new IllegalArgumentException(mContext.getString(R.string.profile_error_key_lost, profile.getName()));
    }
    return new ChatClient(ApiUrl.parse(profile.getUrl()), apiKey);
  }

  public boolean isSingleMessage() {
    return mPrefs.getBoolean(key(R.string.prefs_single_message_key), false);
  }

  public boolean isSaveChats() {
    return mPrefs.getBoolean(key(R.string.prefs_save_chats_key), true);
  }

  public boolean isMaterialYou() {
    return mPrefs.getBoolean(key(R.string.prefs_material_you_key), true);
  }

  /**
   * Call before the activity's super.onCreate.
   */
  public void applyTheme(@NonNull Activity activity) {
    if (!isMaterialYou()) {
      activity.setTheme(R.style.AppThemeStaticColors);
    }
  }

  /**
   * @return the prompt picked in the chat, or else the one from the settings
   */
  @NonNull
  public String getSystemPrompt() {
    String picked = mPrefs.getString(key(R.string.prefs_user_selected_system_prompt_key), "");
    return picked.isEmpty() ? mPrefs.getString(key(R.string.prefs_system_prompt_key), key(R.string.prefs_default_system_prompt)) : picked;
  }

  public void pickSystemPrompt(@NonNull String prompt) {
    mPrefs.edit().putString(key(R.string.prefs_user_selected_system_prompt_key), prompt).apply();
  }

  /**
   * Goes back to the prompt from the settings.
   */
  public void clearPickedSystemPrompt() {
    mPrefs.edit().remove(key(R.string.prefs_user_selected_system_prompt_key)).apply();
  }

  @NonNull
  public List<String> getPrompts() {
    String json = mPrefs.getString(key(R.string.prefs_system_prompts_key), "");
    List<String> prompts = new Gson().fromJson(json, new TypeToken<LinkedList<String>>() {}.getType());
    return prompts == null ? new LinkedList<>() : prompts;
  }

  public void savePrompts(@NonNull List<String> prompts) {
    mPrefs.edit().putString(key(R.string.prefs_system_prompts_key), new Gson().toJson(prompts)).apply();
  }

  private String key(int resId) {
    return mContext.getString(resId);
  }
}
