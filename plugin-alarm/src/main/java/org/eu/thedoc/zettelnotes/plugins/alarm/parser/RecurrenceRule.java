package org.eu.thedoc.zettelnotes.plugins.alarm.parser;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Strict parser and calculator for recurrence expressions such as {@code +1d}, {@code +2w},
 * {@code +1M}, {@code +1y}, {@code +30m}, {@code +2h}, and legacy {@code .+1w}.
 * Unit matching is case-sensitive: {@code m} is minutes, {@code M} is months.
 */
public final class RecurrenceRule {

  public enum Unit {
    MINUTE("m", ChronoUnit.MINUTES),
    HOUR("h", ChronoUnit.HOURS),
    DAY("d", ChronoUnit.DAYS),
    WEEK("w", ChronoUnit.WEEKS),
    MONTH("M", ChronoUnit.MONTHS),
    YEAR("y", ChronoUnit.YEARS);

    private final String symbol;
    private final ChronoUnit chronoUnit;

    Unit(String symbol, ChronoUnit chronoUnit) {
      this.symbol = symbol;
      this.chronoUnit = chronoUnit;
    }

    public String getSymbol() {
      return symbol;
    }

    public ChronoUnit getChronoUnit() {
      return chronoUnit;
    }

    public boolean isDateBased() {
      return this == DAY || this == WEEK || this == MONTH || this == YEAR;
    }

    @Nullable
    public static Unit fromSymbol(@Nullable String symbol) {
      if (symbol == null) {
        return null;
      }
      for (Unit unit : values()) {
        if (unit.symbol.equals(symbol)) {
          return unit;
        }
      }
      return null;
    }
  }

  private static final Pattern PATTERN = Pattern.compile("^\\.?\\+(\\d+)([mhdwMy])$");
  private static final int MAX_EXPANSION_ITERATIONS = 10_000;

  private final int interval;
  private final Unit unit;

  public RecurrenceRule(int interval, @NonNull Unit unit) {
    if (interval < 1) {
      throw new IllegalArgumentException("Recurrence interval must be >= 1, got " + interval);
    }
    this.interval = interval;
    this.unit = Objects.requireNonNull(unit, "unit");
  }

  @Nullable
  public static RecurrenceRule parse(@Nullable String raw) {
    if (raw == null) {
      return null;
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    Matcher matcher = PATTERN.matcher(trimmed);
    if (!matcher.matches()) {
      return null;
    }
    int count;
    try {
      count = Integer.parseInt(matcher.group(1));
    } catch (NumberFormatException e) {
      return null;
    }
    if (count < 1) {
      return null;
    }
    Unit unit = Unit.fromSymbol(matcher.group(2));
    if (unit == null) {
      return null;
    }
    return new RecurrenceRule(count, unit);
  }

  public int getInterval() {
    return interval;
  }

  @NonNull
  public Unit getUnit() {
    return unit;
  }

  /** Canonical normalized form, e.g. {@code +1w}. */
  @NonNull
  public String toNormalizedString() {
    return "+" + interval + unit.symbol;
  }

  @NonNull
  public String toDisplayLabel() {
    String noun = switch (unit) {
      case MINUTE -> interval == 1 ? "minute" : "minutes";
      case HOUR -> interval == 1 ? "hour" : "hours";
      case DAY -> interval == 1 ? "day" : "days";
      case WEEK -> interval == 1 ? "week" : "weeks";
      case MONTH -> interval == 1 ? "month" : "months";
      case YEAR -> interval == 1 ? "year" : "years";
    };
    return interval == 1 ? "Every " + noun : "Every " + interval + " " + noun;
  }

  /**
   * Computes the first occurrence strictly after {@code after}, starting from {@code start}.
   * Handles arbitrary gaps efficiently without looping step-by-step for fixed-duration units.
   */
  @NonNull
  public LocalDateTime nextAfter(@NonNull LocalDateTime start, @NonNull LocalDateTime after) {
    if (start.isAfter(after)) {
      return start;
    }
    if (unit == Unit.MINUTE || unit == Unit.HOUR || unit == Unit.DAY || unit == Unit.WEEK) {
      Duration step = unit.chronoUnit.getDuration().multipliedBy(interval);
      long stepSeconds = step.getSeconds();
      long elapsedSeconds = Duration.between(start, after).getSeconds();
      long jumps = (elapsedSeconds / stepSeconds) + 1;
      LocalDateTime candidate = start.plus(step.multipliedBy(jumps));
      while (!candidate.isAfter(after)) {
        candidate = candidate.plus(step);
      }
      return candidate;
    }

    long multiplier = 1;
    if (unit == Unit.MONTH) {
      long monthsBetween = ChronoUnit.MONTHS.between(start, after);
      if (monthsBetween > 0) {
        multiplier = Math.max(1, (monthsBetween / interval));
      }
    } else if (unit == Unit.YEAR) {
      long yearsBetween = ChronoUnit.YEARS.between(start, after);
      if (yearsBetween > 0) {
        multiplier = Math.max(1, (yearsBetween / interval));
      }
    }

    LocalDateTime candidate = start.plus(multiplier * interval, unit.chronoUnit);
    int safety = 0;
    while (!candidate.isAfter(after) && safety++ < MAX_EXPANSION_ITERATIONS) {
      multiplier++;
      candidate = start.plus(multiplier * interval, unit.chronoUnit);
    }
    return candidate;
  }

  /**
   * Returns dates within {@code [rangeStart, rangeEnd]} (inclusive) on which this recurring event occurs,
   * capped at {@code maxCount}. For sub-daily rules ({@code m}/{@code h}), at most one entry per date is emitted.
   */
  @NonNull
  public List<LocalDate> expandDates(
      @NonNull LocalDate startDate,
      @NonNull LocalDate rangeStart,
      @NonNull LocalDate rangeEnd,
      int maxCount) {
    List<LocalDate> result = new ArrayList<>();
    if (rangeEnd.isBefore(rangeStart) || rangeEnd.isBefore(startDate) || maxCount <= 0) {
      return result;
    }
    if (!unit.isDateBased()) {
      // Sub-daily events recur every day once started.
      LocalDate cursor = startDate.isAfter(rangeStart) ? startDate : rangeStart;
      while (!cursor.isAfter(rangeEnd) && result.size() < maxCount) {
        result.add(cursor);
        cursor = cursor.plusDays(1);
      }
      return result;
    }

    long k = 0;
    if (startDate.isBefore(rangeStart)) {
      long between = unit.chronoUnit.between(startDate, rangeStart);
      if (between > 0) {
        k = between / interval;
      }
    }

    int iterations = 0;
    while (iterations++ < MAX_EXPANSION_ITERATIONS && result.size() < maxCount) {
      LocalDate occurrence = startDate.plus(k * interval, unit.chronoUnit);
      if (occurrence.isAfter(rangeEnd)) {
        break;
      }
      if (!occurrence.isBefore(rangeStart)) {
        result.add(occurrence);
      }
      k++;
    }
    return result;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof RecurrenceRule that)) {
      return false;
    }
    return interval == that.interval && unit == that.unit;
  }

  @Override
  public int hashCode() {
    return Objects.hash(interval, unit);
  }

  @NonNull
  @Override
  public String toString() {
    return toNormalizedString();
  }
}
