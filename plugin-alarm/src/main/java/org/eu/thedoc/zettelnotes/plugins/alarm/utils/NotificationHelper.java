package org.eu.thedoc.zettelnotes.plugins.alarm.utils;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.MaterialColors;

@SuppressLint("MissingPermission")
public class NotificationHelper {

  private final NotificationManagerCompat mNotificationManager;
  private final Context mContext;

  public NotificationHelper(@NonNull Context context) {
    mContext = context.getApplicationContext();
    mNotificationManager = NotificationManagerCompat.from(mContext);
  }

  public boolean areNotificationsEnabled() {
    return mNotificationManager.areNotificationsEnabled();
  }

  public NotificationCompat.Builder buildNotification(
      String channelID,
      String title,
      String body,
      String expandedText,
      String ticker,
      int icon,
      boolean silent) {
    NotificationCompat.Builder builder = new NotificationCompat.Builder(mContext, channelID)
        .setSmallIcon(icon)
        .setContentTitle(title)
        .setContentText(body)
        .setTicker(ticker)
        .setPriority(silent ? NotificationCompat.PRIORITY_LOW : NotificationCompat.PRIORITY_HIGH)
        .setWhen(System.currentTimeMillis())
        .setColor(resolveNotificationAccentColor())
        .setAutoCancel(!silent)
        .setSilent(silent);
    if (!silent) {
      builder.setDefaults(Notification.DEFAULT_LIGHTS | Notification.DEFAULT_SOUND | Notification.DEFAULT_VIBRATE);
    }
    if (expandedText != null && !expandedText.isEmpty()) {
      builder.setStyle(new NotificationCompat.BigTextStyle().bigText(expandedText));
    }
    return builder;
  }

  private int resolveNotificationAccentColor() {
    Context themed = new ContextThemeWrapper(mContext, org.eu.thedoc.zettelnotes.plugins.base.R.style.AppTheme);
    Context dynamic = DynamicColors.wrapContextIfAvailable(themed);
    int fallback = ContextCompat.getColor(mContext, org.eu.thedoc.zettelnotes.plugins.base.R.color.ic_launcher_background);
    return MaterialColors.getColor(dynamic, com.google.android.material.R.attr.colorPrimary, fallback);
  }

  public void createNotificationChannel(String channelID, String channelName) {
    createNotificationChannel(channelID, channelName, NotificationManager.IMPORTANCE_HIGH);
  }

  public void createNotificationChannel(String channelID, String channelName, int importance) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      NotificationChannel channel = new NotificationChannel(channelID, channelName, importance);
      channel.setDescription(channelName);
      mNotificationManager.createNotificationChannel(channel);
    }
  }

  public void showNotification(String channelID, String channelName, int notificationID, Notification notification) {
    showNotification(channelID, channelName, NotificationManager.IMPORTANCE_HIGH, notificationID, notification);
  }

  public void showNotification(
      String channelID, String channelName, int importance, int notificationID, Notification notification) {
    createNotificationChannel(channelID, channelName, importance);
    if (areNotificationsEnabled()) {
      mNotificationManager.notify(channelID, notificationID, notification);
    }
  }

  public void cancelNotification(String channelID, int notificationID) {
    mNotificationManager.cancel(channelID, notificationID);
  }
}
