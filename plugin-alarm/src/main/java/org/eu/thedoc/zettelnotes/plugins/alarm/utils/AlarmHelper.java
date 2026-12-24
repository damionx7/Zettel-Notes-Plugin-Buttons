package org.eu.thedoc.zettelnotes.plugins.alarm.utils;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build.VERSION;
import android.os.Build.VERSION_CODES;
import android.util.Log;
import androidx.annotation.NonNull;
import java.util.List;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.AlarmModel;
import org.eu.thedoc.zettelnotes.plugins.alarm.screens.AlarmReceiver;

/**
 * Schedules and cancels {@link AlarmManager} triggers using only the alarm's database ID
 * in the {@link PendingIntent} extra so updated/deleted events never show stale data.
 */
public class AlarmHelper {

  private static final String TAG = "AlarmHelper";
  public static final String EXTRA_ALARM_ID = "extra_alarm_id";

  private final Context mContext;
  private final AlarmManager mAlarmManager;

  public AlarmHelper(@NonNull Context context) {
    mContext = context.getApplicationContext();
    mAlarmManager = (AlarmManager) mContext.getSystemService(Context.ALARM_SERVICE);
  }

  public void schedule(@NonNull List<AlarmModel> models) {
    for (AlarmModel model : models) {
      schedule(model);
    }
  }

  public void schedule(@NonNull AlarmModel model) {
    if (mAlarmManager == null || model.isChecked()) {
      return;
    }
    long triggerAtMillis = model.getNextTriggerMillis();
    if (triggerAtMillis <= 0 && model.getCalendar() != null) {
      triggerAtMillis = model.getCalendar().getTimeInMillis();
    }
    long now = System.currentTimeMillis();
    if (triggerAtMillis <= now) {
      Log.v(TAG, "Skipping past trigger for alarm id=" + model.getId());
      return;
    }

    PendingIntent pendingIntent = getPendingIntent(model.getId());
    try {
      if (VERSION.SDK_INT < VERSION_CODES.S || mAlarmManager.canScheduleExactAlarms()) {
        mAlarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
      } else {
        // Fallback avoids SecurityException when exact alarm permission is revoked.
        mAlarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
        Log.w(TAG, "Exact alarm permission not granted; scheduled inexact alarm id=" + model.getId());
      }
    } catch (SecurityException e) {
      Log.w(TAG, "Exact alarm denied; falling back to inexact alarm id=" + model.getId());
      try {
        mAlarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
      } catch (Exception ignored) {
        Log.e(TAG, "Failed to schedule alarm id=" + model.getId(), ignored);
      }
    }
  }

  public boolean canScheduleAlarms() {
    if (mAlarmManager == null) {
      return false;
    }
    if (VERSION.SDK_INT >= VERSION_CODES.S) {
      return mAlarmManager.canScheduleExactAlarms();
    }
    return true;
  }

  public void unschedule(@NonNull List<AlarmModel> alarmModels) {
    for (AlarmModel model : alarmModels) {
      unschedule(model);
    }
  }

  public void unschedule(@NonNull AlarmModel model) {
    if (mAlarmManager == null) {
      return;
    }
    mAlarmManager.cancel(getPendingIntent(model.getId()));
  }

  private PendingIntent getPendingIntent(int alarmId) {
    Intent intent = new Intent(mContext, AlarmReceiver.class);
    intent.putExtra(EXTRA_ALARM_ID, alarmId);
    return PendingIntent.getBroadcast(
        mContext,
        alarmId,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }
}