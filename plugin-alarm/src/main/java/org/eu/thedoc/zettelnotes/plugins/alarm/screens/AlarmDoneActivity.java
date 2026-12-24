package org.eu.thedoc.zettelnotes.plugins.alarm.screens;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.AlarmModel;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.DatabaseRepository;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.AlarmHelper;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.NotificationHelper;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.ZettelIntentHelper;

/**
 * Trampoline-free Activity invoked by the notification "Done" button.
 * Cancels the notification, removes/unschedules the alarm in Room, and forwards
 * the task completion replacement intent to Zettel Notes.
 */
public class AlarmDoneActivity
    extends AppCompatActivity {

  private static final String TAG = "AlarmDoneActivity";
  private static final ExecutorService sExecutor = Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "plugin-alarm-done");
    t.setDaemon(true);
    return t;
  });

  @NonNull
  public static Intent createIntent(@NonNull Context context, int alarmId) {
    Intent intent = new Intent(context, AlarmDoneActivity.class);
    intent.putExtra(AlarmHelper.EXTRA_ALARM_ID, alarmId);
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    return intent;
  }

  @Override
  protected void onCreate(@Nullable Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);

    int alarmId = getIntent() != null ? getIntent().getIntExtra(AlarmHelper.EXTRA_ALARM_ID, -1) : -1;
    if (alarmId <= 0) {
      finish();
      return;
    }

    Context appContext = getApplicationContext();
    new NotificationHelper(appContext).cancelNotification(AlarmReceiver.CHANNEL_ID_NOTIFY, alarmId);

    sExecutor.execute(() -> {
      try {
        DatabaseRepository repository = new DatabaseRepository(appContext);
        AlarmModel model = repository.getByIdSync(alarmId);
        if (model == null) {
          runOnUiThread(this::finish);
          return;
        }
        String replacement = model.transformChecked();
        repository.markDoneById(alarmId, null);

        runOnUiThread(() -> {
          try {
            Intent replaceIntent = ZettelIntentHelper.buildReplaceIntent(this, model, replacement);
            startActivity(replaceIntent);
          } catch (Exception e) {
            Log.e(TAG, "Failed opening Zettel Notes to mark task done", e);
          } finally {
            finish();
          }
        });
      } catch (Exception e) {
        Log.e(TAG, "Failed processing Done action for id=" + alarmId, e);
        runOnUiThread(this::finish);
      }
    });
  }
}
