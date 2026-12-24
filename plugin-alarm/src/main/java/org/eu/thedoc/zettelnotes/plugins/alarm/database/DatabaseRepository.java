package org.eu.thedoc.zettelnotes.plugins.alarm.database;

import android.content.Context;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import androidx.lifecycle.LiveData;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.RecurrenceRule;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.AlarmHelper;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.DateTimeHelper;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.KnownAlarmsStore;

/**
 * Serialized repository for alarm persistence, {@code AlarmManager} scheduling,
 * and {@link KnownAlarmsStore} synchronization.
 * <p>
 * All mutations run FIFO on a single background executor so rapid multi-note scans
 * are never dropped.
 */
public class DatabaseRepository {

  private static final String TAG = "DatabaseRepository";
  private static final ExecutorService sExecutor = Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "plugin-alarm-db");
    t.setDaemon(true);
    return t;
  });

  private final Context mAppContext;
  private final AlarmModelDao mDao;
  private final AlarmHelper mAlarmHelper;

  public DatabaseRepository(@NonNull Context context) {
    mAppContext = context.getApplicationContext();
    mDao = AppDatabaseClient.getInstance(mAppContext).getAppDatabase().mAlarmModelDao();
    mAlarmHelper = new AlarmHelper(mAppContext);
  }

  public LiveData<List<AlarmModel>> observeAll() {
    return mDao.observeAll();
  }

  @WorkerThread
  @Nullable
  public AlarmModel getByIdSync(int id) {
    return mDao.getById(id);
  }

  /**
   * Atomically replaces all alarms for {@code (category, fileUri)}.
   * Passing an empty {@code models} list clears stale alarms and unschedules them.
   */
  public void replaceForNote(
      @NonNull String category,
      @NonNull String fileUri,
      @NonNull List<AlarmModel> models,
      @Nullable Runnable onComplete) {
    sExecutor.execute(() -> {
      try {
        unscheduleAndDelete(category, fileUri);
        if (!models.isEmpty()) {
          scheduleAndInsert(models);
        }
        syncKnownUri(fileUri);
      } catch (Exception e) {
        Log.e(TAG, "replaceForNote failed", e);
      } finally {
        if (onComplete != null) {
          onComplete.run();
        }
      }
    });
  }

  public void deleteAll(
      @NonNull String category,
      @NonNull List<String> uris,
      @Nullable Runnable onComplete) {
    sExecutor.execute(() -> {
      try {
        if (!uris.isEmpty()) {
          List<AlarmModel> models = mDao.get(category, uris);
          mAlarmHelper.unschedule(models);
          mDao.delete(models);
          for (String uri : uris) {
            syncKnownUri(uri);
          }
        }
      } catch (Exception e) {
        Log.e(TAG, "deleteAll failed", e);
      } finally {
        if (onComplete != null) {
          onComplete.run();
        }
      }
    });
  }

  public void delete(@NonNull AlarmModel model) {
    sExecutor.execute(() -> {
      try {
        mAlarmHelper.unschedule(model);
        mDao.deleteById(model.getId());
        if (model.getFileUri() != null) {
          syncKnownUri(model.getFileUri());
        }
      } catch (Exception e) {
        Log.e(TAG, "delete failed", e);
      }
    });
  }

  public void markDoneById(int alarmId, @Nullable Runnable onComplete) {
    sExecutor.execute(() -> {
      try {
        AlarmModel model = mDao.getById(alarmId);
        if (model != null) {
          mAlarmHelper.unschedule(model);
          mDao.deleteById(alarmId);
          if (model.getFileUri() != null) {
            syncKnownUri(model.getFileUri());
          }
        }
      } catch (Exception e) {
        Log.e(TAG, "markDoneById failed", e);
      } finally {
        if (onComplete != null) {
          onComplete.run();
        }
      }
    });
  }

  /**
   * Advances a recurring alarm past {@code now}, persists {@code nextTriggerMillis},
   * and schedules its next trigger.
   */
  @WorkerThread
  public void advanceAndRescheduleSync(@NonNull AlarmModel model) {
    if (!model.isRecurring() || model.isChecked()) {
      return;
    }
    RecurrenceRule rule = RecurrenceRule.parse(model.getRecurrence());
    if (rule == null) {
      return;
    }
    LocalDateTime now = DateTimeHelper.getCurrentLocalDateTime();
    LocalDateTime base = model.getStartLocalDateTime();
    LocalDateTime next = rule.nextAfter(base, now);
    long nextMillis = DateTimeHelper.toEpochMillis(next);
    mDao.updateNextTriggerMillis(model.getId(), nextMillis);
    model.setNextTriggerMillis(nextMillis);
    mAlarmHelper.schedule(model);
  }

  /**
   * Re-computes next triggers for recurring alarms and reschedules all future unchecked alarms.
   * Called after reboot, app upgrade, clock/timezone changes, or exact-alarm permission changes.
   */
  public void rescheduleAll(@Nullable Runnable onComplete) {
    sExecutor.execute(() -> {
      try {
        long nowMillis = System.currentTimeMillis();
        LocalDateTime now = DateTimeHelper.toLocalDateTime(nowMillis);
        List<AlarmModel> all = mDao.getAll();
        for (AlarmModel model : all) {
          if (model.isChecked()) {
            continue;
          }
          if (model.isRecurring() && model.getNextTriggerMillis() <= nowMillis) {
            RecurrenceRule rule = RecurrenceRule.parse(model.getRecurrence());
            if (rule != null) {
              LocalDateTime next = rule.nextAfter(model.getStartLocalDateTime(), now);
              long nextMillis = DateTimeHelper.toEpochMillis(next);
              mDao.updateNextTriggerMillis(model.getId(), nextMillis);
              model.setNextTriggerMillis(nextMillis);
            }
          }
          if (model.getNextTriggerMillis() > nowMillis) {
            mAlarmHelper.schedule(model);
          }
        }
        KnownAlarmsStore.replaceAll(mAppContext, mDao.getAllFileUris());
      } catch (Exception e) {
        Log.e(TAG, "rescheduleAll failed", e);
      } finally {
        if (onComplete != null) {
          onComplete.run();
        }
      }
    });
  }

  @WorkerThread
  private void scheduleAndInsert(@NonNull List<AlarmModel> models) {
    List<Long> rowIds = mDao.insert(models);
    Log.v(TAG, "inserted " + rowIds.size() + " alarms");
    long now = System.currentTimeMillis();
    List<AlarmModel> toSchedule = mDao.get(rowIds, now);
    mAlarmHelper.schedule(toSchedule);
  }

  @WorkerThread
  private void unscheduleAndDelete(@NonNull String category, @NonNull String fileUri) {
    List<AlarmModel> previousModels = mDao.get(category, fileUri);
    if (!previousModels.isEmpty()) {
      mAlarmHelper.unschedule(previousModels);
      mDao.delete(previousModels);
    }
  }

  @WorkerThread
  private void syncKnownUri(@NonNull String fileUri) {
    if (mDao.countByFileUri(fileUri) > 0) {
      KnownAlarmsStore.add(mAppContext, fileUri);
    } else {
      KnownAlarmsStore.remove(mAppContext, fileUri);
    }
  }
}