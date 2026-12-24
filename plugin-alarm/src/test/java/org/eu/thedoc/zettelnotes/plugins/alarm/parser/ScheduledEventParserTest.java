package org.eu.thedoc.zettelnotes.plugins.alarm.parser;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.ScheduledEventParser.ParsedEvent;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class ScheduledEventParserTest {

  @Test
  void parsesTimedAllDayAndRecurringEvents() {
    String note = ""
        + "[scheduled]: <2026-12-25 22:00>\n"
        + "Chemistry class\n"
        + "\n"
        + "[scheduled]: <2026-12-26>\n"
        + "Holiday\n"
        + "\n"
        + "[scheduled]: <2026-12-27 09:00 .+1w>\n"
        + "- [ ] Weekly review\n";

    List<ParsedEvent> events = ScheduledEventParser.parse(note);
    Assertions.assertEquals(3, events.size());

    ParsedEvent timed = events.get(0);
    Assertions.assertEquals(LocalDate.of(2026, 12, 25), timed.date);
    Assertions.assertEquals(LocalTime.of(22, 0), timed.time);
    Assertions.assertFalse(timed.allDay);
    Assertions.assertEquals("Chemistry class", timed.displayText);
    Assertions.assertEquals(timed.rawBlock, note.substring(timed.lineStart, timed.lineEnd));

    ParsedEvent allDay = events.get(1);
    Assertions.assertEquals(LocalDate.of(2026, 12, 26), allDay.date);
    Assertions.assertNull(allDay.time);
    Assertions.assertTrue(allDay.allDay);
    Assertions.assertEquals(-1, allDay.getMinuteOfDay());
    Assertions.assertEquals("Holiday", allDay.displayText);

    ParsedEvent recurringTask = events.get(2);
    Assertions.assertEquals("+1w", recurringTask.recurrence.toNormalizedString());
    Assertions.assertTrue(recurringTask.isTask);
    Assertions.assertFalse(recurringTask.isCompleted);
    Assertions.assertEquals("Weekly review", recurringTask.displayText);
  }

  @Test
  void skipsCodeFencesCommentsInvalidDatesAndSubDailyAllDay() {
    String note = ""
        + "```markdown\n"
        + "[scheduled]: <2026-12-25 10:00>\n"
        + "Inside code block\n"
        + "```\n"
        + "%%[scheduled]: <2026-12-25 11:00>%%\n"
        + "%%\n"
        + "[scheduled]: <2026-12-25 12:00>\n"
        + "Inside multiline comment\n"
        + "%%\n"
        + "[scheduled]: <2026-02-30 10:00>\n"
        + "Invalid date\n"
        + "[scheduled]: <2026-12-25 +1h>\n"
        + "Sub-daily all-day invalid\n"
        + "[scheduled]: <2026-12-28 08:30>\n"
        + "* [x] Done star task\n";

    List<ParsedEvent> events = ScheduledEventParser.parse(note);
    Assertions.assertEquals(1, events.size());
    Assertions.assertTrue(events.get(0).isTask);
    Assertions.assertTrue(events.get(0).isCompleted);
    Assertions.assertEquals("Done star task", events.get(0).displayText);
  }

  @Test
  void handlesHeaderOnlyAndConsecutiveHeaders() {
    String note = "[scheduled]: <2026-12-25 10:00>\n[scheduled]: <2026-12-26>\nNext event";
    List<ParsedEvent> events = ScheduledEventParser.parse(note);
    Assertions.assertEquals(2, events.size());
    Assertions.assertEquals("", events.get(0).displayText);
    Assertions.assertEquals("Next event", events.get(1).displayText);
  }

  @Test
  void handlesCrLfOffsetsAccurately() {
    String note = "Intro\r\n[scheduled]: <2026-12-25 22:00>\r\nChemistry class\r\n";
    List<ParsedEvent> events = ScheduledEventParser.parse(note);
    Assertions.assertEquals(1, events.size());
    ParsedEvent e = events.get(0);
    Assertions.assertEquals("[scheduled]: <2026-12-25 22:00>\r\nChemistry class", e.rawBlock);
    Assertions.assertEquals(e.rawBlock, note.substring(e.lineStart, e.lineEnd));
  }

  @Test
  void findHeaderExtractsRecurrenceAndAllDay() {
    ScheduledEventParser.ParsedHeader h1 = ScheduledEventParser.findHeader("Prefix [scheduled]: <2026-12-25 22:00 +1M> suffix");
    Assertions.assertNotNull(h1);
    Assertions.assertEquals(LocalDate.of(2026, 12, 25), h1.date);
    Assertions.assertEquals(LocalTime.of(22, 0), h1.time);
    Assertions.assertEquals("+1M", h1.recurrence.toNormalizedString());

    ScheduledEventParser.ParsedHeader h2 = ScheduledEventParser.findHeader("[scheduled]: <2026-12-25>");
    Assertions.assertNotNull(h2);
    Assertions.assertTrue(h2.allDay);
  }

  @Test
  void parsesInlineSameLineAndIndentedEvents() {
    String note = ""
        + "  [scheduled]: <2026-12-25 10:00>\n"
        + "  Indented event\n"
        + "[scheduled]: <2026-12-25 14:00> Dentist appointment\n"
        + "- [ ] Chemistry class [scheduled]: <2026-12-25 22:00>\n"
        + "Call mom [scheduled]:<2026-12-26>\n";

    List<ParsedEvent> events = ScheduledEventParser.parse(note);
    Assertions.assertEquals(4, events.size());

    Assertions.assertEquals("Indented event", events.get(0).displayText);
    Assertions.assertEquals("Dentist appointment", events.get(1).displayText);
    Assertions.assertEquals(LocalTime.of(14, 0), events.get(1).time);

    Assertions.assertTrue(events.get(2).isTask);
    Assertions.assertFalse(events.get(2).isCompleted);
    Assertions.assertEquals("Chemistry class", events.get(2).displayText);
    Assertions.assertEquals(events.get(2).rawBlock, note.substring(events.get(2).lineStart, events.get(2).lineEnd));

    Assertions.assertTrue(events.get(3).allDay);
    Assertions.assertEquals("Call mom", events.get(3).displayText);
  }
}
