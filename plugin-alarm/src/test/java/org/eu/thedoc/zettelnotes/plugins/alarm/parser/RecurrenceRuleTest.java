package org.eu.thedoc.zettelnotes.plugins.alarm.parser;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.RecurrenceRule.Unit;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class RecurrenceRuleTest {

  @Test
  void parseValidRulesAndCaseSensitivity() {
    RecurrenceRule min = RecurrenceRule.parse("+15m");
    Assertions.assertNotNull(min);
    Assertions.assertEquals(15, min.getInterval());
    Assertions.assertEquals(Unit.MINUTE, min.getUnit());
    Assertions.assertEquals("+15m", min.toNormalizedString());

    RecurrenceRule month = RecurrenceRule.parse("+1M");
    Assertions.assertNotNull(month);
    Assertions.assertEquals(1, month.getInterval());
    Assertions.assertEquals(Unit.MONTH, month.getUnit());
    Assertions.assertEquals("Every month", month.toDisplayLabel());

    RecurrenceRule legacy = RecurrenceRule.parse(".+2w");
    Assertions.assertNotNull(legacy);
    Assertions.assertEquals(2, legacy.getInterval());
    Assertions.assertEquals(Unit.WEEK, legacy.getUnit());
    Assertions.assertEquals("+2w", legacy.toNormalizedString());
  }

  @Test
  void rejectInvalidRules() {
    Assertions.assertNull(RecurrenceRule.parse(null));
    Assertions.assertNull(RecurrenceRule.parse(""));
    Assertions.assertNull(RecurrenceRule.parse("+0d"));
    Assertions.assertNull(RecurrenceRule.parse("+1x"));
    Assertions.assertNull(RecurrenceRule.parse("1w"));
    Assertions.assertNull(RecurrenceRule.parse("-1d"));
    Assertions.assertNull(RecurrenceRule.parse("+999999999999999d"));
  }

  @Test
  void nextAfterSkipsMultipleMissedIntervals() {
    RecurrenceRule daily = RecurrenceRule.parse("+1d");
    LocalDateTime start = LocalDateTime.of(2026, 1, 1, 10, 0);
    LocalDateTime after = LocalDateTime.of(2026, 1, 10, 11, 30);
    Assertions.assertEquals(LocalDateTime.of(2026, 1, 11, 10, 0), daily.nextAfter(start, after));

    RecurrenceRule every5Min = RecurrenceRule.parse("+5m");
    LocalDateTime farFuture = LocalDateTime.of(2027, 1, 1, 10, 3);
    Assertions.assertEquals(LocalDateTime.of(2027, 1, 1, 10, 5), every5Min.nextAfter(start, farFuture));
  }

  @Test
  void nextAfterMonthEndClamping() {
    RecurrenceRule monthly = RecurrenceRule.parse("+1M");
    LocalDateTime start = LocalDateTime.of(2026, 1, 31, 9, 0);
    Assertions.assertEquals(
        LocalDateTime.of(2026, 2, 28, 9, 0),
        monthly.nextAfter(start, LocalDateTime.of(2026, 2, 1, 0, 0)));
    Assertions.assertEquals(
        LocalDateTime.of(2026, 3, 31, 9, 0),
        monthly.nextAfter(start, LocalDateTime.of(2026, 2, 28, 9, 0)));
  }

  @Test
  void expandDatesInRange() {
    RecurrenceRule weekly = RecurrenceRule.parse("+1w");
    List<LocalDate> dates = weekly.expandDates(
        LocalDate.of(2026, 12, 1),
        LocalDate.of(2026, 12, 10),
        LocalDate.of(2026, 12, 31),
        10);
    Assertions.assertEquals(List.of(
        LocalDate.of(2026, 12, 15),
        LocalDate.of(2026, 12, 22),
        LocalDate.of(2026, 12, 29)), dates);
  }
}
