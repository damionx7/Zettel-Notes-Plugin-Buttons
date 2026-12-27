package org.eu.thedoc.zettelnotes.buttons.chat;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import androidx.annotation.NonNull;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.File;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.LinkedList;
import java.util.List;

public class ChatSettings {

  public static final String PREFS = "_prefs";
  //value of the model setting in older versions, when the name was in a separate "Custom Model" setting
  private static final String LEGACY_MODEL_CUSTOM = "custom";

  private final Context mContext;
  private static final String TAG = "ChatSettings";
  private static final String API_KEY_FILE = "api_key";

  private final SharedPreferences mPrefs;

  public ChatSettings(@NonNull Context context) {
    mContext = context.getApplicationContext();
    mPrefs = mContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    migrate();
    encryptApiKey();
  }

  /**
   * Older versions kept the API key unencrypted in the settings.
   */
  private void encryptApiKey() {
    String plain = mPrefs.getString(key(R.string.prefs_api_key), "");
    if (plain.isEmpty()) {
      return;
    }
    try {
      setApiKey(plain);
      mPrefs.edit().remove(key(R.string.prefs_api_key)).apply();
    } catch (IOException | GeneralSecurityException e) {
      //stays where it is, and is tried again next time
      Log.w(TAG, "API key was not encrypted", e);
    }
  }

  private File getApiKeyFile() {
    return new File(SecretStore.getFolder(mContext), API_KEY_FILE);
  }

  @NonNull
  public String getApiKey() {
    if (getApiKeyFile().exists()) {
      try {
        return SecretStore.read(getApiKeyFile());
      } catch (IOException | GeneralSecurityException e) {
        Log.w(TAG, "API key can't be read", e);
      }
    }
    return mPrefs.getString(key(R.string.prefs_api_key), "");
  }

  public void setApiKey(@NonNull String apiKey) throws IOException, GeneralSecurityException {
    if (apiKey.isBlank()) {
      getApiKeyFile().delete();
    } else {
      SecretStore.write(getApiKeyFile(), apiKey.trim());
    }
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
    } else if (isOpenAi(getSavedUrl())) {
      editor.putString(key(R.string.prefs_api_model_key), ModelList.replaceRetired(model));
    }
    editor.remove(key(R.string.prefs_custom_model_key));

    //older versions stored every prompt as the user's choice, which hid later changes to the System Prompt setting
    if (!getPrompts().contains(mPrefs.getString(key(R.string.prefs_user_selected_system_prompt_key), ""))) {
      editor.remove(key(R.string.prefs_user_selected_system_prompt_key));
    }

    editor.putBoolean(key(R.string.prefs_migrated_key), true).apply();
  }

  private static boolean isOpenAi(String url) {
    try {
      return ApiUrl.parse(url).isOpenAi();
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  /**
   * OpenAI does not work without a key, so the free server answers instead. Any other address is the user's choice.
   */
  static boolean isFreeServer(boolean hasApiKey, @NonNull String savedUrl) {
    return !hasApiKey && isOpenAi(savedUrl);
  }

  public boolean isFreeServer() {
    return isFreeServer(hasApiKey(), getSavedUrl());
  }

  /**
   * Also true for a key that can't be read: its messages must not go to another server without the user knowing.
   */
  private boolean hasApiKey() {
    return getApiKeyFile().exists() || !mPrefs.getString(key(R.string.prefs_api_key), "").isBlank();
  }

  private String getSavedUrl() {
    return mPrefs.getString(key(R.string.prefs_api_url_key), "");
  }

  /**
   * @throws IllegalArgumentException with a message for the user, if the saved address can't be used
   */
  @NonNull
  public ApiUrl getApiUrl() {
    return ApiUrl.parse(isFreeServer() ? ApiUrl.FREE : getSavedUrl());
  }

  /**
   * @throws IllegalArgumentException with a message for the user, if the saved address can't be used
   */
  @NonNull
  public ChatClient newClient() {
    return new ChatClient(getApiUrl(), getApiKey());
  }

  @NonNull
  public String getModel() {
    boolean free = isFreeServer();
    String model = mPrefs.getString(getModelKey(free), "");
    return !model.isBlank() ? model : free ? ModelList.FREE_DEFAULT : ModelList.DEFAULT;
  }

  public void setModel(@NonNull String model) {
    mPrefs.edit().putString(getModelKey(isFreeServer()), model.trim()).apply();
  }

  /**
   * The free server has its own setting, so that adding or removing a key never leaves a model the server doesn't have.
   */
  private String getModelKey(boolean free) {
    return key(free ? R.string.prefs_free_model_key : R.string.prefs_api_model_key);
  }

  /**
   * Shown when the server's own list can't be loaded.
   */
  @NonNull
  public List<String> getFallbackModels() {
    return isFreeServer() ? ModelList.FREE_FALLBACK : ModelList.FALLBACK;
  }

  public boolean isSingleMessage() {
    return mPrefs.getBoolean(key(R.string.prefs_single_message_key), false);
  }

  /**
   * True once the user has agreed to send a note to the server.
   */
  public boolean isNoteSendingAccepted() {
    return mPrefs.getBoolean(key(R.string.prefs_note_sending_accepted_key), false);
  }

  public void setNoteSendingAccepted() {
    mPrefs.edit().putBoolean(key(R.string.prefs_note_sending_accepted_key), true).apply();
  }

  /**
   * True once the user has agreed to send messages to the free server.
   */
  public boolean isFreeServerAccepted() {
    return mPrefs.getBoolean(key(R.string.prefs_free_server_accepted_key), false);
  }

  public void setFreeServerAccepted() {
    mPrefs.edit().putBoolean(key(R.string.prefs_free_server_accepted_key), true).apply();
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
