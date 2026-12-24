package org.eu.thedoc.zettelnotes.plugins.alarm.utils;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * Lightweight SharedPreferences index of note URIs known to have at least one alarm in Room.
 * Lets {@code Scan.onScanText} avoid spawning {@code DatabaseService} for notes with no events
 * while still catching notes whose last event was deleted or commented out.
 */
public final class KnownAlarmsStore {

  private static final String PREFS_NAME = "known_alarm_uris";
  private static final String KEY_URIS = "uris";

  private KnownAlarmsStore() {
  }

  private static SharedPreferences prefs(Context context) {
    return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
  }

  public static synchronized boolean contains(@NonNull Context context, @Nullable String fileUri) {
    if (fileUri == null || fileUri.isEmpty()) {
      return false;
    }
    Set<String> uris = prefs(context).getStringSet(KEY_URIS, null);
    return uris != null && uris.contains(fileUri);
  }

  public static synchronized void add(@NonNull Context context, @Nullable String fileUri) {
    if (fileUri == null || fileUri.isEmpty()) {
      return;
    }
    Set<String> current = prefs(context).getStringSet(KEY_URIS, null);
    Set<String> updated = current == null ? new HashSet<>() : new HashSet<>(current);
    if (updated.add(fileUri)) {
      prefs(context).edit().putStringSet(KEY_URIS, updated).apply();
    }
  }

  public static synchronized void remove(@NonNull Context context, @Nullable String fileUri) {
    if (fileUri == null || fileUri.isEmpty()) {
      return;
    }
    Set<String> current = prefs(context).getStringSet(KEY_URIS, null);
    if (current == null || !current.contains(fileUri)) {
      return;
    }
    Set<String> updated = new HashSet<>(current);
    updated.remove(fileUri);
    prefs(context).edit().putStringSet(KEY_URIS, updated).apply();
  }

  public static synchronized void removeAll(@NonNull Context context, @NonNull Collection<String> fileUris) {
    if (fileUris.isEmpty()) {
      return;
    }
    Set<String> current = prefs(context).getStringSet(KEY_URIS, null);
    if (current == null || current.isEmpty()) {
      return;
    }
    Set<String> updated = new HashSet<>(current);
    if (updated.removeAll(fileUris)) {
      prefs(context).edit().putStringSet(KEY_URIS, updated).apply();
    }
  }

  public static synchronized void replaceAll(@NonNull Context context, @NonNull Collection<String> fileUris) {
    prefs(context).edit().putStringSet(KEY_URIS, new HashSet<>(fileUris)).apply();
  }
}
