package org.eu.thedoc.zettelnotes.plugins.alarm.screens;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.eu.thedoc.zettelnotes.plugins.alarm.BuildConfig;
import org.eu.thedoc.zettelnotes.plugins.alarm.R;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.AlarmModel;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.DatabaseRepository;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.NotificationHelper;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.RegexHelper;

public class DatabaseService
    extends Service {

  private static final String TAG = "DatabaseService";

  public static final String ARGS_CONTENT = "args-content";
  public static final String ARGS_CATEGORY = "args-category";
  public static final String ARGS_FILE_URI = "args-file-uri";
  public static final String ARGS_FILE_URIS = "args-file-uris";
  public static final String ARGS_TITLE = "args-title";

  public static final String PACKAGE_NAME = BuildConfig.APPLICATION_ID;

  private static final String QUERY_INTENT_SCAN = "org.eu.thedoc.zettelnotes.plugins.alarm.SCAN";
  private static final String QUERY_INTENT_DELETE_URIS = "org.eu.thedoc.zettelnotes.plugins.alarm.DELETE_URIS";
  private static final String CHANNEL_ID_SCAN = "channel_scan";
  private static final int NOTIFICATION_ID_SCAN = 1;

  private final AtomicInteger mPendingTasks = new AtomicInteger(0);
  private final Handler mMainHandler = new Handler(Looper.getMainLooper());
  private boolean mForegroundStarted = false;
  private int mLastStartId = 0;

  private NotificationHelper mNotificationHelper;
  private DatabaseRepository mRepository;

  public static void startService(Context context, String category, String fileTitle, String fileUri, String text) {
    Intent intent = new Intent(QUERY_INTENT_SCAN);
    intent.setComponent(new ComponentName(PACKAGE_NAME, DatabaseService.class.getName()));
    intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
    intent.putExtra(ARGS_CONTENT, text);
    intent.putExtra(ARGS_CATEGORY, category);
    intent.putExtra(ARGS_FILE_URI, fileUri);
    intent.putExtra(ARGS_TITLE, fileTitle);
    try {
      ContextCompat.startForegroundService(context, intent);
    } catch (Exception e) {
      Log.e(TAG, "Failed to start scan service", e);
    }
  }

  public static void startService(Context context, String category, ArrayList<String> fileUris) {
    Intent intent = new Intent(QUERY_INTENT_DELETE_URIS);
    intent.setComponent(new ComponentName(PACKAGE_NAME, DatabaseService.class.getName()));
    intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
    intent.putExtra(ARGS_CATEGORY, category);
    intent.putStringArrayListExtra(ARGS_FILE_URIS, fileUris);
    try {
      ContextCompat.startForegroundService(context, intent);
    } catch (Exception e) {
      Log.e(TAG, "Failed to start delete service", e);
    }
  }

  @Override
  public void onCreate() {
    super.onCreate();
    mNotificationHelper = new NotificationHelper(getApplicationContext());
    mRepository = new DatabaseRepository(getApplicationContext());
    mNotificationHelper.createNotificationChannel(CHANNEL_ID_SCAN, getString(R.string.notification_channel_scanner),
        NotificationManager.IMPORTANCE_LOW);
  }

  @Override
  public int onStartCommand(Intent intent, int flags, int startId) {
    mLastStartId = startId;
    if (!mForegroundStarted) {
      makeForeground();
      mForegroundStarted = true;
    }
    if (intent == null) {
      stopIfIdle(startId);
      return START_NOT_STICKY;
    }
    processAction(intent, startId);
    return START_NOT_STICKY;
  }

  @Override
  public IBinder onBind(Intent intent) {
    throw new UnsupportedOperationException("Not yet implemented");
  }

  @Override
  public void onTimeout(int startId) {
    super.onTimeout(startId);
    Log.w(TAG, "Short service timeout reached for startId=" + startId);
    stopForegroundAndSelf(startId);
  }

  private void makeForeground() {
    Notification notification = mNotificationHelper
        .buildNotification(
            CHANNEL_ID_SCAN,
            getString(R.string.notification_scanning_title),
            "",
            "",
            getString(R.string.notification_scanning_title),
            R.drawable.ic_notification_alarm,
            true)
        .build();
    ServiceCompat.startForeground(this, NOTIFICATION_ID_SCAN, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE);
  }

  private void processAction(Intent intent, int startId) {
    String action = intent.getAction();
    if (action == null) {
      stopIfIdle(startId);
      return;
    }

    if (QUERY_INTENT_SCAN.equals(action)) {
      String text = intent.getStringExtra(ARGS_CONTENT);
      String category = intent.getStringExtra(ARGS_CATEGORY);
      String fileUri = intent.getStringExtra(ARGS_FILE_URI);
      String fileTitle = intent.getStringExtra(ARGS_TITLE);

      if (category == null || fileUri == null) {
        stopIfIdle(startId);
        return;
      }

      List<AlarmModel> models = RegexHelper.parse(category, fileTitle, fileUri, text);
      mPendingTasks.incrementAndGet();
      mRepository.replaceForNote(category, fileUri, models, () -> onTaskFinished(startId));
    } else if (QUERY_INTENT_DELETE_URIS.equals(action)) {
      String category = intent.getStringExtra(ARGS_CATEGORY);
      ArrayList<String> uris = intent.getStringArrayListExtra(ARGS_FILE_URIS);

      if (category == null || uris == null || uris.isEmpty()) {
        stopIfIdle(startId);
        return;
      }

      mPendingTasks.incrementAndGet();
      mRepository.deleteAll(category, uris, () -> onTaskFinished(startId));
    } else {
      stopIfIdle(startId);
    }
  }

  private void onTaskFinished(int startId) {
    int remaining = mPendingTasks.decrementAndGet();
    if (remaining <= 0) {
      mMainHandler.post(() -> stopIfIdle(Math.max(startId, mLastStartId)));
    }
  }

  private void stopIfIdle(int startId) {
    if (mPendingTasks.get() <= 0) {
      stopForegroundAndSelf(startId);
    }
  }

  private void stopForegroundAndSelf(int startId) {
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
    mForegroundStarted = false;
    stopSelfResult(startId);
  }
}