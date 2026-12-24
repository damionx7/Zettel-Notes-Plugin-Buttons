package org.eu.thedoc.zettelnotes.plugins.alarm.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.FormatStyle;
import java.time.format.ResolverStyle;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.ScheduledEventParser;

/**
 * Thread-safe date/time helper backed by immutable {@link java.time} formatters.
 */
public final class DateTimeHelper {

  public static final String SIMPLE_DATE_FORMAT = "yyyy-MM-dd HH:mm";
  public static final String SIMPLE_DATE_ONLY_FORMAT = "yyyy-MM-dd";

  private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter
      .ofPattern("uuuu-MM-dd HH:mm", Locale.ENGLISH)
      .withResolverStyle(ResolverStyle.STRICT);
  private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter
      .ofPattern("uuuu-MM-dd", Locale.ENGLISH)
      .withResolverStyle(ResolverStyle.STRICT);
  private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter
      .ofPattern("HH:mm", Locale.ENGLISH)
      .withResolverStyle(ResolverStyle.STRICT);

  private DateTimeHelper() {
  }

  public static Calendar getCurrent() {
    return Calendar.getInstance(TimeZone.getDefault());
  }

  public static LocalDateTime getCurrentLocalDateTime() {
    return LocalDateTime.now(ZoneId.systemDefault());
  }

  public static Calendar getCalendar(final String time, boolean returnDefault) {
    Calendar calendar = getCalendar(time);
    if (calendar == null && returnDefault) {
      return getCurrent();
    }
    return calendar;
  }

  @Nullable
  public static Calendar getCalendar(@Nullable final String time) {
    if (time == null || time.trim().isEmpty()) {
      return null;
    }
    String trimmed = time.trim();
    LocalDateTime dateTime = parseDateTimeOrDate(trimmed);
    if (dateTime == null) {
      return null;
    }
    long millis = toEpochMillis(dateTime);
    Calendar calendar = getCurrent();
    calendar.setTimeInMillis(millis);
    return calendar;
  }

  @Nullable
  public static LocalDateTime parseDateTimeOrDate(@Nullable String raw) {
    if (raw == null) {
      return null;
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    try {
      return LocalDateTime.parse(trimmed, DATE_TIME_FORMATTER);
    } catch (DateTimeParseException ignored) {
    }
    try {
      LocalDate date = LocalDate.parse(trimmed, DATE_FORMATTER);
      return date.atTime(ScheduledEventParser.DEFAULT_ALL_DAY_HOUR, ScheduledEventParser.DEFAULT_ALL_DAY_MINUTE);
    } catch (DateTimeParseException ignored) {
    }
    return null;
  }

  public static long toEpochMillis(@NonNull LocalDateTime dateTime) {
    return dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
  }

  @NonNull
  public static LocalDateTime toLocalDateTime(long epochMillis) {
    return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDateTime();
  }

  @NonNull
  public static String fromCurrentCalendar() {
    return LocalDateTime.now(ZoneId.systemDefault()).format(DATE_TIME_FORMATTER);
  }

  @NonNull
  public static String fromCalendar(@NonNull final Calendar calendar) {
    return toLocalDateTime(calendar.getTimeInMillis()).format(DATE_TIME_FORMATTER);
  }

  @NonNull
  public static String formatDate(@NonNull LocalDate date) {
    return date.format(DATE_FORMATTER);
  }

  @NonNull
  public static String formatTime(@NonNull LocalTime time) {
    return time.format(TIME_FORMATTER);
  }

  @NonNull
  public static String formatDisplayTime(int minuteOfDay, boolean allDay) {
    if (allDay || minuteOfDay < 0) {
      return "All day";
    }
    LocalTime time = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60);
    return time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()));
  }

  @NonNull
  public static String formatDisplayDate(@NonNull LocalDate date) {
    LocalDate today = LocalDate.now(ZoneId.systemDefault());
    if (date.equals(today)) {
      return "Today";
    }
    if (date.equals(today.plusDays(1))) {
      return "Tomorrow";
    }
    if (date.equals(today.minusDays(1))) {
      return "Yesterday";
    }
    String pattern = date.getYear() == today.getYear() ? "EEE, MMM d" : "EEE, MMM d, yyyy";
    return date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()));
  }

  @NonNull
  public static String formatMonthYear(@NonNull LocalDate date) {
    return date.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()));
  }

  @NonNull
  public static String formatShortMonthDay(@NonNull LocalDate date) {
    return date.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()));
  }

  @NonNull
  public static Calendar toCalendar(@NonNull LocalDateTime dateTime) {
    Calendar calendar = getCurrent();
    calendar.setTimeInMillis(toEpochMillis(dateTime));
    return calendar;
  }
}
