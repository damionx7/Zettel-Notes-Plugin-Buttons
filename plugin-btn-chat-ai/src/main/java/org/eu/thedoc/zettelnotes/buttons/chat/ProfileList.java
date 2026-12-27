package org.eu.thedoc.zettelnotes.buttons.chat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The user's profiles and which one is in use. The free one is always there, and first.
 */
class ProfileList {

  @SerializedName("profiles")
  private final List<Profile> profiles;
  @SerializedName("selected")
  private String selected;

  //also used by Gson
  ProfileList() {
    profiles = new ArrayList<>();
    selected = Profile.ID_FREE;
  }

  @NonNull
  static ProfileList create(@NonNull Profile free, @Nullable Profile selected) {
    ProfileList list = new ProfileList();
    list.profiles.add(free);
    if (selected != null) {
      list.profiles.add(selected);
      list.selected = selected.getId();
    }
    return list;
  }

  /**
   * @return null if this is not a saved list
   */
  @Nullable
  static ProfileList fromJson(@Nullable String json) {
    ProfileList list;
    try {
      list = new Gson().fromJson(json, ProfileList.class);
    } catch (JsonParseException e) {
      return null;
    }
    return list == null || list.profiles == null || list.find(Profile.ID_FREE) == null ? null : list;
  }

  @NonNull
  String toJson() {
    return new Gson().toJson(this);
  }

  @NonNull
  List<Profile> getAll() {
    return Collections.unmodifiableList(profiles);
  }

  @Nullable
  Profile find(@Nullable String id) {
    for (Profile profile : profiles) {
      if (profile.getId().equals(id)) {
        return profile;
      }
    }
    return null;
  }

  @NonNull
  Profile getSelected() {
    Profile profile = find(selected);
    return profile == null ? profiles.get(0) : profile;
  }

  void select(@NonNull String id) {
    selected = id;
  }

  /**
   * Adds the profile, or replaces the one with its id.
   */
  void put(@NonNull Profile profile) {
    for (int i = 0; i < profiles.size(); i++) {
      if (profiles.get(i).getId().equals(profile.getId())) {
        profiles.set(i, profile);
        return;
      }
    }
    profiles.add(profile);
  }

  /**
   * Goes back to the free profile if the deleted one was in use.
   */
  void remove(@NonNull String id) {
    if (id.equals(Profile.ID_FREE)) {
      return;
    }
    profiles.removeIf(profile -> profile.getId().equals(id));
    if (id.equals(selected)) {
      selected = Profile.ID_FREE;
    }
  }
}
