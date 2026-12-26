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
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.EventTextFormatter;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.RecurrenceRule;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.ScheduledEventParser;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.AlarmHelper;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.DateTimeHelper;

/**
 * Serialized repository for alarm persistence and {@code AlarmManager} scheduling.
 * <p>
 * All mutations run FIFO on a single background executor so rapid multi-note scans
 * are never dropped.
 */
public class DatabaseRepository {

  public static final class DoneResult {
    @NonNull
    public final AlarmModel model;
    @NonNull
    public final int[] oldIndexes;
    @NonNull
    public final String replacement;
    public final boolean advancedToNext;

    public DoneResult(
        @NonNull AlarmModel model,
        @NonNull int[] oldIndexes,
        @NonNull String replacement,
        boolean advancedToNext) {
      this.model = model;
      this.oldIndexes = oldIndexes;
      this.replacement = replacement;
      this.advancedToNext = advancedToNext;
    }
  }

  public interface DoneCallback {
    void onDone(@Nullable DoneResult result);
  }

  private static final String TAG = "DatabaseRepository";
  private static final ExecutorService sExecutor = Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "plugin-alarm-db");
    t.setDaemon(true);
    return t;
  });

  private final AlarmModelDao mDao;
  private final AlarmHelper mAlarmHelper;

  public DatabaseRepository(@NonNull Context context) {
    Context appContext = context.getApplicationContext();
    mDao = AppDatabaseClient.getInstance(appContext).getAppDatabase().mAlarmModelDao();
    mAlarmHelper = new AlarmHelper(appContext);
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
      } catch (Exception e) {
        Log.e(TAG, "delete failed", e);
      }
    });
  }

  /**
   * Marks an event or task done on the background executor:
   * recurring alarms advance to their next occurrence (updating Room & rescheduling),
   * while one-shot alarms/tasks are unscheduled and removed.
   */
  public void markDone(int alarmId, @NonNull LocalDateTime now, @Nullable DoneCallback callback) {
    sExecutor.execute(() -> {
      DoneResult result = null;
      try {
        result = markDoneSync(alarmId, now);
      } catch (Exception e) {
        Log.e(TAG, "markDone failed", e);
      }
      if (callback != null) {
        callback.onDone(result);
      }
    });
  }

  @WorkerThread
  @Nullable
  public DoneResult markDoneSync(int alarmId, @NonNull LocalDateTime now) {
    AlarmModel model = mDao.getById(alarmId);
    if (model == null) {
      return null;
    }

    int[] oldIndexes = model.getEffectiveIndexes();
    String source = (model.getRawBlock() != null && !model.getRawBlock().isEmpty())
        ? model.getRawBlock()
        : model.getText();

    RecurrenceRule rule = model.isRecurring() ? RecurrenceRule.parse(model.getRecurrence()) : null;
    if (rule != null) {
      LocalDateTime base = model.getStartLocalDateTime();
      LocalDateTime reference = now.isAfter(base) ? now : base;
      LocalDateTime next = rule.nextAfter(base, reference);
      String nextDateStr = DateTimeHelper.formatDate(next.toLocalDate());
      String nextTimeStr = model.isAllDay() ? null : DateTimeHelper.formatTime(next.toLocalTime());
      String newRawBlock = EventTextFormatter.rescheduleBlock(source, nextDateStr, nextTimeStr, rule.toNormalizedString());

      mAlarmHelper.unschedule(model);
      model.setEventDate(ScheduledEventParser.toDateInt(next.toLocalDate()));
      model.setMinuteOfDay(model.isAllDay() ? -1 : next.getHour() * 60 + next.getMinute());
      long nextMillis = DateTimeHelper.toEpochMillis(next);
      model.setNextTriggerMillis(nextMillis);
      model.setCalendar(DateTimeHelper.toCalendar(next));
      model.setText(newRawBlock);
      model.setRawBlock(newRawBlock);
      model.setChecked(false);
      int start = model.getLineStart();
      int newEnd = start + newRawBlock.length();
      model.setLineEnd(newEnd);
      model.setIndexes(new int[]{start, newEnd});
      mDao.update(model);
      mAlarmHelper.schedule(model);
      return new DoneResult(model, oldIndexes, newRawBlock, true);
    }

    String replacement = model.isTask() ? model.transformChecked() : model.transformCommented();
    mAlarmHelper.unschedule(model);
    mDao.deleteById(alarmId);
    return new DoneResult(model, oldIndexes, replacement, false);
  }

  /**
   * Advances a recurring alarm's trigger past {@code now} without changing {@code eventDate}
   * so today's event remains visible until the user explicitly marks it Done.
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
}