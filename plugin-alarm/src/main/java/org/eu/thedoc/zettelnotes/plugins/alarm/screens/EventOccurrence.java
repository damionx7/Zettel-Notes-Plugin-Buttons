package org.eu.thedoc.zettelnotes.plugins.alarm.screens;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.AlarmModel;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.ScheduledEventParser;

/**
 * Immutable presentation model representing one occurrence of an {@link AlarmModel}
 * on a specific {@link LocalDate} (expanding recurring events when building agenda/calendar views).
 */
public final class EventOccurrence {

  public final AlarmModel model;
  public final LocalDate date;
  public final int minuteOfDay;
  public final boolean allDay;
  public final boolean overdue;
  public final boolean recurringInstance;

  public EventOccurrence(
      @NonNull AlarmModel model,
      @NonNull LocalDate date,
      int minuteOfDay,
      boolean allDay,
      boolean overdue,
      boolean recurringInstance) {
    this.model = model;
    this.date = date;
    this.minuteOfDay = minuteOfDay;
    this.allDay = allDay;
    this.overdue = overdue;
    this.recurringInstance = recurringInstance;
  }

  @NonNull
  public String getStableKey() {
    return model.getId() + "@" + date.toString();
  }

  @NonNull
  public LocalDateTime getDateTime() {
    LocalTime time = (allDay || minuteOfDay < 0)
        ? LocalTime.of(ScheduledEventParser.DEFAULT_ALL_DAY_HOUR, ScheduledEventParser.DEFAULT_ALL_DAY_MINUTE)
        : LocalTime.of(minuteOfDay / 60, minuteOfDay % 60);
    return LocalDateTime.of(date, time);
  }

  @Override
  public boolean equals(@Nullable Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof EventOccurrence that)) {
      return false;
    }
    return minuteOfDay == that.minuteOfDay
        && allDay == that.allDay
        && overdue == that.overdue
        && recurringInstance == that.recurringInstance
        && Objects.equals(model, that.model)
        && Objects.equals(date, that.date);
  }

  @Override
  public int hashCode() {
    return Objects.hash(model, date, minuteOfDay, allDay, overdue, recurringInstance);
  }
}
