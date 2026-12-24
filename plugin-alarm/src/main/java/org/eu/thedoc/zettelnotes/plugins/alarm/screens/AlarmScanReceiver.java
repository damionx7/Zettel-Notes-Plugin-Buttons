package org.eu.thedoc.zettelnotes.plugins.alarm.screens;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.AlarmModel;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.DatabaseRepository;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.RegexHelper;

/**
 * Receives scan/delete updates from Zettel Notes without requiring a foreground service start
 * (avoids Android 12-16 {@code ForegroundServiceStartNotAllowedException} when triggered from
 * another app).
 */
public class AlarmScanReceiver
    extends BroadcastReceiver {

  private static final String TAG = "AlarmScanReceiver";
  public static final String ACTION_SCAN = "org.eu.thedoc.zettelnotes.plugins.alarm.ACTION_SCAN";
  public static final String ACTION_DELETE_URIS = "org.eu.thedoc.zettelnotes.plugins.alarm.ACTION_DELETE_URIS";

  @Override
  public void onReceive(Context context, Intent intent) {
    if (intent == null || intent.getAction() == null) {
      return;
    }
    String action = intent.getAction();
    PendingResult pendingResult = goAsync();
    Context appContext = context.getApplicationContext();
    DatabaseRepository repository = new DatabaseRepository(appContext);

    try {
      if (ACTION_SCAN.equals(action)) {
        String category = intent.getStringExtra(DatabaseService.ARGS_CATEGORY);
        String fileUri = intent.getStringExtra(DatabaseService.ARGS_FILE_URI);
        String fileTitle = intent.getStringExtra(DatabaseService.ARGS_TITLE);
        String text = intent.getStringExtra(DatabaseService.ARGS_CONTENT);
        if (category == null || fileUri == null) {
          pendingResult.finish();
          return;
        }
        List<AlarmModel> models = RegexHelper.parse(category, fileTitle, fileUri, text);
        Log.v(TAG, "Received scan: parsed " + models.size() + " event(s)");
        repository.replaceForNote(category, fileUri, models, pendingResult::finish);
      } else if (ACTION_DELETE_URIS.equals(action)) {
        String category = intent.getStringExtra(DatabaseService.ARGS_CATEGORY);
        ArrayList<String> uris = intent.getStringArrayListExtra(DatabaseService.ARGS_FILE_URIS);
        if (category == null || uris == null || uris.isEmpty()) {
          pendingResult.finish();
          return;
        }
        Log.v(TAG, "Received delete for " + uris.size() + " URI(s)");
        repository.deleteAll(category, uris, pendingResult::finish);
      } else {
        pendingResult.finish();
      }
    } catch (Exception e) {
      Log.e(TAG, "Failed handling action=" + action, e);
      pendingResult.finish();
    }
  }
}
