package org.eu.thedoc.zettelnotes.plugins.alarm.screens;

import android.app.AlarmManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.DatabaseRepository;

/**
 * Restores all scheduled alarms after device reboot, package updates, clock/timezone changes,
 * or exact-alarm permission changes.
 */
public class SystemEventReceiver
    extends BroadcastReceiver {

  private static final String TAG = "SystemEventReceiver";

  @Override
  public void onReceive(Context context, Intent intent) {
    if (intent == null || intent.getAction() == null) {
      return;
    }
    String action = intent.getAction();
    if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
        && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
        && !Intent.ACTION_TIME_CHANGED.equals(action)
        && !Intent.ACTION_TIMEZONE_CHANGED.equals(action)
        && !AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action)) {
      return;
    }

    Log.v(TAG, "Rescheduling alarms for action=" + action);
    PendingResult pendingResult = goAsync();
    DatabaseRepository repository = new DatabaseRepository(context.getApplicationContext());
    repository.rescheduleAll(pendingResult::finish);
  }
}
