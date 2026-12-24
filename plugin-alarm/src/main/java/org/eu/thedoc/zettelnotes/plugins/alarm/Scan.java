package org.eu.thedoc.zettelnotes.plugins.alarm;

import android.content.Context;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;
import org.eu.thedoc.zettelnotes.interfaces.ScanInterface;
import org.eu.thedoc.zettelnotes.plugins.alarm.screens.DatabaseService;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.KnownAlarmsStore;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.RegexHelper;

public class Scan
    extends ScanInterface {

  private static final String TAG = "AlarmScan";

  @Override
  public String getName() {
    return "Alarm";
  }

  @Override
  public Listener getListener() {
    return new Listener() {
      @Override
      public boolean onScanText(Context context, String category, String fileUri, String fileTitle, String text) {
        boolean hasMatch = RegexHelper.matches(text);
        boolean hadStoredAlarms = KnownAlarmsStore.contains(context, fileUri);
        if (hasMatch || hadStoredAlarms) {
          Log.v(TAG, "Scheduling alarm scan (hasMatch=" + hasMatch + ", hadStored=" + hadStoredAlarms + ")");
          DatabaseService.startService(context, category, fileTitle, fileUri, text != null ? text : "");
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
        if (fileUris != null && !fileUris.isEmpty()) {
          Log.v(TAG, "Deleting alarms for " + fileUris.size() + " URIs");
          DatabaseService.startService(context, category, new ArrayList<>(fileUris));
        }
      }
    };
  }
}