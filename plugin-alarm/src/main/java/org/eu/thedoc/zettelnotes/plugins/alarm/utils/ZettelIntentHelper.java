package org.eu.thedoc.zettelnotes.plugins.alarm.utils;

import android.content.Context;
import android.content.Intent;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import org.eu.thedoc.zettelnotes.broadcasts.AbstractPluginReceiver;
import org.eu.thedoc.zettelnotes.plugins.alarm.BuildConfig;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.AlarmModel;

/**
 * Builds intents targeting Zettel Notes, falling back to the debug package when running a debug build.
 */
public final class ZettelIntentHelper {

  private ZettelIntentHelper() {
  }

  @NonNull
  public static Intent buildOpenIntent(@NonNull Context context, @NonNull AlarmModel model) {
    AbstractPluginReceiver.IntentBuilder builder = AbstractPluginReceiver.IntentBuilder
        .getInstance()
        .setActionOpenUri()
        .setUri(model.getFileUri())
        .setLineIndexes(model.getEffectiveIndexes())
        .setEdit(true)
        .setRepository(model.getCategory());
    return resolvePackage(context, builder);
  }

  @NonNull
  public static Intent buildReplaceIntent(
      @NonNull Context context,
      @NonNull AlarmModel model,
      @NonNull String replacement) {
    return buildReplaceIntent(context, model, model.getEffectiveIndexes(), replacement);
  }

  @NonNull
  public static Intent buildReplaceIntent(
      @NonNull Context context,
      @NonNull AlarmModel model,
      @NonNull int[] indexes,
      @NonNull String replacement) {
    AbstractPluginReceiver.IntentBuilder builder = AbstractPluginReceiver.IntentBuilder
        .getInstance()
        .setUri(model.getFileUri())
        .setLineIndexes(indexes)
        .setActionOpenAndReplace(replacement)
        .setEdit(true)
        .setRepository(model.getCategory());
    return resolvePackage(context, builder);
  }

  @Nullable
  public static String getBroadcastPermission(@NonNull Context context) {
    return BuildConfig.DEBUG
        ? "org.eu.thedoc.zettelnotes.debug.permission.broadcast"
        : "org.eu.thedoc.zettelnotes.permission.broadcast";
  }

  private static Intent resolvePackage(Context context, AbstractPluginReceiver.IntentBuilder builder) {
    Intent releaseIntent = builder.build();
    if (BuildConfig.DEBUG && context.getPackageManager().resolveActivity(releaseIntent, 0) == null) {
      return builder.setDebug().build();
    }
    return releaseIntent;
  }
}
