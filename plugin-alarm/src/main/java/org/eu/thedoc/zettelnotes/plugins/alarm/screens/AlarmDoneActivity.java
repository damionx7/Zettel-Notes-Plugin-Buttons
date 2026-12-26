package org.eu.thedoc.zettelnotes.plugins.alarm.screens;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.color.DynamicColors;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.AlarmModel;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.DatabaseRepository;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.AlarmHelper;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.DateTimeHelper;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.NotificationHelper;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.ZettelIntentHelper;

/**
 * Trampoline-free Activity invoked by the notification "Done" button.
 * Cancels the notification, marks the alarm done (advancing recurring alarms to their next
 * occurrence, or removing one-shot events/tasks), and forwards the note update to Zettel Notes.
 */
public class AlarmDoneActivity
    extends AppCompatActivity {

  private static final String TAG = "AlarmDoneActivity";

  @NonNull
  public static Intent createIntent(@NonNull Context context, int alarmId) {
    Intent intent = new Intent(context, AlarmDoneActivity.class);
    intent.putExtra(AlarmHelper.EXTRA_ALARM_ID, alarmId);
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    return intent;
  }

  @Override
  protected void onCreate(@Nullable Bundle savedInstanceState) {
    DynamicColors.applyToActivityIfAvailable(this);
    super.onCreate(savedInstanceState);

    int alarmId = getIntent() != null ? getIntent().getIntExtra(AlarmHelper.EXTRA_ALARM_ID, -1) : -1;
    if (alarmId <= 0) {
      finish();
      return;
    }

    Context appContext = getApplicationContext();
    new NotificationHelper(appContext).cancelNotification(AlarmReceiver.CHANNEL_ID_NOTIFY, alarmId);

    DatabaseRepository repository = new DatabaseRepository(appContext);
    repository.markDone(alarmId, DateTimeHelper.getCurrentLocalDateTime(), result -> {
      runOnUiThread(() -> {
        try {
          if (result != null) {
            Intent replaceIntent = ZettelIntentHelper.buildReplaceIntent(
                this, result.model, result.oldIndexes, result.replacement);
            startActivity(replaceIntent);
          }
        } catch (Exception e) {
          Log.e(TAG, "Failed opening Zettel Notes to update event", e);
        } finally {
          finish();
        }
      });
    });
  }
}
