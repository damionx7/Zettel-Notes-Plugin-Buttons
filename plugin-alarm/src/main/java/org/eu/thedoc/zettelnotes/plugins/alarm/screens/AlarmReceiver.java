package org.eu.thedoc.zettelnotes.plugins.alarm.screens;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationCompat.Action;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.eu.thedoc.zettelnotes.plugins.alarm.R;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.AlarmModel;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.DatabaseRepository;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.AlarmHelper;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.NotificationHelper;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.ZettelIntentHelper;

/**
 * Fires reminders by loading the current {@link AlarmModel} from Room (via {@code goAsync()})
 * and advances recurring events cleanly in the database.
 */
public class AlarmReceiver
    extends BroadcastReceiver {

  private static final String TAG = "AlarmReceiver";
  public static final String CHANNEL_ID_NOTIFY = "channel_notify";
  private static final int REQUEST_CODE_CONTENT_OFFSET = 0;
  private static final int REQUEST_CODE_DONE_OFFSET = 1_000_000;

  private static final ExecutorService sExecutor = Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "plugin-alarm-receiver");
    t.setDaemon(true);
    return t;
  });

  @Override
  public void onReceive(Context context, Intent intent) {
    if (intent == null) {
      return;
    }
    int alarmId = intent.getIntExtra(AlarmHelper.EXTRA_ALARM_ID, -1);
    if (alarmId <= 0) {
      return;
    }

    PendingResult pendingResult = goAsync();
    Context appContext = context.getApplicationContext();
    sExecutor.execute(() -> {
      try {
        DatabaseRepository repository = new DatabaseRepository(appContext);
        AlarmModel model = repository.getByIdSync(alarmId);
        if (model == null || model.isChecked()) {
          return;
        }

        showNotification(appContext, model);

        if (model.isRecurring()) {
          repository.advanceAndRescheduleSync(model);
        }
      } catch (Exception e) {
        Log.e(TAG, "Failed handling alarm id=" + alarmId, e);
      } finally {
        pendingResult.finish();
      }
    });
  }

  private void showNotification(Context context, AlarmModel model) {
    NotificationHelper notificationHelper = new NotificationHelper(context);
    String noteTitle = model.getFileTitle() != null ? model.getFileTitle().trim() : "";
    String title;
    String subtitle;
    if (model.hasCustomTitle()) {
      title = model.getEffectiveTitle();
      subtitle = noteTitle;
    } else if (!noteTitle.isEmpty()) {
      title = noteTitle;
      subtitle = model.getCategory() != null ? model.getCategory().trim() : "";
    } else {
      title = context.getString(R.string.label_untitled_alarm);
      subtitle = "";
    }
    String channelName = context.getString(R.string.notification_channel_reminder);

    NotificationCompat.Builder notification = notificationHelper.buildNotification(
        CHANNEL_ID_NOTIFY,
        title,
        subtitle,
        title,
        context.getString(R.string.notification_reminder_ticker),
        R.drawable.ic_notification_alarm,
        false);
    notification.setPriority(NotificationCompat.PRIORITY_HIGH);
    notification.setCategory(NotificationCompat.CATEGORY_REMINDER);
    notification.setAutoCancel(true);

    Intent openIntent = ZettelIntentHelper.buildOpenIntent(context, model);
    PendingIntent contentPendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_CODE_CONTENT_OFFSET + model.getId(),
        openIntent,
        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    notification.setContentIntent(contentPendingIntent);

    // Use a trampoline-free Activity for the Done action (Android 12+ blocks BroadcastReceiver -> startActivity).
    if (!model.isChecked()) {
      Intent doneIntent = AlarmDoneActivity.createIntent(context, model.getId());
      PendingIntent donePendingIntent = PendingIntent.getActivity(
          context,
          REQUEST_CODE_DONE_OFFSET + model.getId(),
          doneIntent,
          PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
      notification.addAction(new Action(
          R.drawable.ic_notification_check,
          context.getString(R.string.action_done),
          donePendingIntent));
    }

    notificationHelper.showNotification(
        CHANNEL_ID_NOTIFY,
        channelName,
        NotificationManager.IMPORTANCE_HIGH,
        model.getId(),
        notification.build());
  }
}
