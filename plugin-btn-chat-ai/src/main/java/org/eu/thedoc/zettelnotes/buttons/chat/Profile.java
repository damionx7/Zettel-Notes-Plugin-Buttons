package org.eu.thedoc.zettelnotes.buttons.chat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.gson.annotations.SerializedName;
import java.util.UUID;

/**
 * One AI provider the user can chat with. Its API key is not in here: {@link ProfileStore} keeps it encrypted.
 */
public class Profile {

  //built in, always first, can't be deleted
  static final String ID_FREE = "free";
  //made from the settings of versions without profiles
  static final String ID_MOVED = "moved";

  @SerializedName("id")
  private final String id;
  @SerializedName("name")
  private String name;
  @SerializedName("url")
  private String url;
  @SerializedName("model")
  private String model;
  @SerializedName("accepted")
  private boolean accepted;
  @SerializedName("keySet")
  private boolean keySet;

  public Profile(@NonNull String name, @NonNull String url) {
    this(UUID.randomUUID().toString(), name, url);
  }

  Profile(@NonNull String id, @NonNull String name, @NonNull String url) {
    this.id = id;
    this.name = name;
    this.url = url;
  }

  //used by Gson
  @SuppressWarnings("unused")
  private Profile() {
    this("", "", "");
  }

  /**
   * @param hasApiKey true also for a key that can't be read, so that its messages never move to the free server unnoticed
   * @return the profile for the settings of a version without profiles, or null if they used the free server
   */
  @Nullable
  static Profile fromOldSettings(boolean hasApiKey, @NonNull String url, @NonNull String model) {
    boolean openAi = ApiUrl.isOpenAi(url);
    if (openAi && !hasApiKey) {
      return null;
    }
    String host = getHost(url);
    Profile profile = new Profile(ID_MOVED, openAi ? "OpenAI" : host == null ? "Server" : host, url.isBlank() ? ApiUrl.DEFAULT : url.trim());
    //older versions sent this name to every server when none was picked
    profile.setModel(model.isBlank() ? ModelList.DEFAULT : model);
    profile.setKeySet(hasApiKey);
    return profile;
  }

  @Nullable
  private static String getHost(String url) {
    if (url.isBlank()) {
      //not filled in yet; ApiUrl would take it as OpenAI's
      return null;
    }
    try {
      return ApiUrl.parse(url).getHost();
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  @NonNull
  public String getId() {
    return id;
  }

  public boolean isFree() {
    return ID_FREE.equals(id);
  }

  @NonNull
  public String getName() {
    return name;
  }

  public void setName(@NonNull String name) {
    this.name = name.trim();
  }

  @NonNull
  public String getUrl() {
    return url;
  }

  /**
   * @return true if this is another server. The user has not agreed to send notes there, and the key must be deleted:
   *     it belongs to the old server
   */
  public boolean setUrl(@NonNull String url) {
    String oldHost = getHost(this.url);
    this.url = url.trim();
    if (oldHost != null && oldHost.equals(getHost(url))) {
      return false;
    }
    accepted = false;
    return true;
  }

  /**
   * @return the model to use, or "" if the user has to pick one first
   */
  @NonNull
  public String getModel() {
    if (model != null && !model.isBlank()) {
      return model;
    }
    if (isFree()) {
      return ModelList.FREE_DEFAULT;
    }
    return !url.isBlank() && ApiUrl.isOpenAi(url) ? ModelList.DEFAULT : "";
  }

  public void setModel(@NonNull String model) {
    this.model = model.trim();
  }

  /**
   * True once the user has agreed to send notes to this server, or anything at all to the free one.
   */
  public boolean isAccepted() {
    return accepted;
  }

  public void setAccepted(boolean accepted) {
    this.accepted = accepted;
  }

  /**
   * True if the user entered a key, also when it is lost: keys are not in backups.
   */
  public boolean isKeySet() {
    return keySet;
  }

  void setKeySet(boolean keySet) {
    this.keySet = keySet;
  }
}
