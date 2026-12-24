package org.eu.thedoc.zettelnotes.plugins.alarm;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.eu.thedoc.zettelnotes.interfaces.ScanInterface;
import org.eu.thedoc.zettelnotes.plugins.alarm.screens.AlarmScanReceiver;
import org.eu.thedoc.zettelnotes.plugins.alarm.screens.DatabaseService;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.KnownAlarmsStore;

/**
 * Entry point loaded dynamically inside Zettel Notes via {@code PathClassLoader}.
 * <p>
 * Keep this class free of {@code java.time} references (plugin compiles with minSdk 24 desugaring
 * into {@code j$.time.*}, while Zettel Notes runs minSdk 26) and keep {@link KnownAlarmsStore}
 * reads/writes strictly in the host process.
 */
public class Scan
    extends ScanInterface {

  private static final String TAG = "AlarmScan";
  private static final String PLUGIN_PACKAGE = "org.eu.thedoc.zettelnotes.plugins.alarm";
  private static final String RECEIVER_CLASS = "org.eu.thedoc.zettelnotes.plugins.alarm.screens.AlarmScanReceiver";

  @Override
  public String getName() {
    return "Alarm";
  }

  @Override
  public Listener getListener() {
    return new Listener() {
      @Override
      public boolean onScanText(Context context, String category, String fileUri, String fileTitle, String text) {
        if (context == null || category == null || fileUri == null) {
          return false;
        }
        boolean hasMatch = hasScheduledSyntax(text);
        boolean hadStoredAlarms = KnownAlarmsStore.contains(context, fileUri);
        if (hasMatch || hadStoredAlarms) {
          if (hasMatch) {
            KnownAlarmsStore.add(context, fileUri);
          } else {
            KnownAlarmsStore.remove(context, fileUri);
          }
          Log.v(TAG, "Dispatching alarm scan (hasMatch=" + hasMatch + ", hadStored=" + hadStoredAlarms + ")");
          dispatchScan(context, category, fileTitle, fileUri, text != null ? text : "");
          return hasMatch;
        }
        return false;
      }

      @Override
      public String onProcessText(Context context, String text) {
        return null;
      }

      @Override
      public void onDeleteUris(Context context, String category, List<String> fileUris) {
        if (context == null || category == null || fileUris == null || fileUris.isEmpty()) {
          return;
        }
        KnownAlarmsStore.removeAll(context, fileUris);
        Log.v(TAG, "Dispatching alarm delete for " + fileUris.size() + " URIs");
        dispatchDelete(context, category, new ArrayList<>(fileUris));
      }
    };
  }

  private static boolean hasScheduledSyntax(String text) {
    if (text == null || text.isEmpty()) {
      return false;
    }
    return text.toLowerCase(Locale.ROOT).contains("[scheduled]:");
  }

  private static void dispatchScan(Context context, String category, String fileTitle, String fileUri, String text) {
    try {
      Intent intent = new Intent(AlarmScanReceiver.ACTION_SCAN);
      intent.setComponent(new ComponentName(PLUGIN_PACKAGE, RECEIVER_CLASS));
      intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
      intent.putExtra(DatabaseService.ARGS_CATEGORY, category);
      intent.putExtra(DatabaseService.ARGS_TITLE, fileTitle);
      intent.putExtra(DatabaseService.ARGS_FILE_URI, fileUri);
      intent.putExtra(DatabaseService.ARGS_CONTENT, text);
      context.sendBroadcast(intent);
    } catch (Exception e) {
      Log.e(TAG, "Broadcast scan dispatch failed; falling back to DatabaseService", e);
      DatabaseService.startService(context, category, fileTitle, fileUri, text);
    }
  }

  private static void dispatchDelete(Context context, String category, ArrayList<String> fileUris) {
    try {
      Intent intent = new Intent(AlarmScanReceiver.ACTION_DELETE_URIS);
      intent.setComponent(new ComponentName(PLUGIN_PACKAGE, RECEIVER_CLASS));
      intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
      intent.putExtra(DatabaseService.ARGS_CATEGORY, category);
      intent.putStringArrayListExtra(DatabaseService.ARGS_FILE_URIS, fileUris);
      context.sendBroadcast(intent);
    } catch (Exception e) {
      Log.e(TAG, "Broadcast delete dispatch failed; falling back to DatabaseService", e);
      DatabaseService.startService(context, category, fileUris);
    }
  }
}