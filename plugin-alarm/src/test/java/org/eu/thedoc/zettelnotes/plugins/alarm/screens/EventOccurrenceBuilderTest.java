package org.eu.thedoc.zettelnotes.plugins.alarm.screens;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.AlarmModel;
import org.eu.thedoc.zettelnotes.plugins.alarm.screens.EventOccurrenceBuilder.DayMarker;
import org.eu.thedoc.zettelnotes.plugins.alarm.screens.EventOccurrenceBuilder.Filter;
import org.eu.thedoc.zettelnotes.plugins.alarm.screens.EventOccurrenceBuilder.ListItem;
import org.eu.thedoc.zettelnotes.plugins.alarm.screens.EventOccurrenceBuilder.Section;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class EventOccurrenceBuilderTest {

  private static AlarmModel createModel(int id, int dateInt, int minuteOfDay, boolean allDay, String type, String title, String recurrence) {
    AlarmModel m = new AlarmModel();
    m.setId(id);
    m.setEventDate(dateInt);
    m.setMinuteOfDay(minuteOfDay);
    m.setAllDay(allDay);
    m.setType(type);
    m.setDisplayText(title);
    m.setRecurrence(recurrence);
    m.setChecked(false);
    return m;
  }

  @Test
  void groupsUpcomingSectionsAndFiltersTasks() {
    LocalDateTime now = LocalDateTime.of(2026, 12, 24, 10, 0);
    AlarmModel overdueTask = createModel(1, 20261223, 9 * 60, false, AlarmModel.TYPE_TASK, "Overdue lab", null);
    AlarmModel todayPast = createModel(2, 20261224, 7 * 60, false, AlarmModel.TYPE_NOTE, "Morning goals", "+1d");
    AlarmModel todayAllDay = createModel(3, 20261224, -1, true, AlarmModel.TYPE_NOTE, "Christmas Eve", null);
    AlarmModel tomorrowClass = createModel(4, 20261225, 22 * 60, false, AlarmModel.TYPE_NOTE, "Chemistry class", null);

    List<AlarmModel> models = List.of(overdueTask, todayPast, todayAllDay, tomorrowClass);
    List<ListItem> allUpcoming = EventOccurrenceBuilder.buildUpcoming(models, now, Filter.ALL);

    Assertions.assertEquals(Section.OVERDUE, allUpcoming.get(0).section);
    Assertions.assertEquals("Overdue lab", allUpcoming.get(1).occurrence.model.getDisplayText());
    Assertions.assertTrue(allUpcoming.get(1).showDate);
    Assertions.assertEquals(Section.TODAY, allUpcoming.get(2).section);
    Assertions.assertNotNull(allUpcoming.get(2).sectionSubtitle);
    Assertions.assertEquals("Christmas Eve", allUpcoming.get(3).occurrence.model.getDisplayText());
    Assertions.assertFalse(allUpcoming.get(3).occurrence.overdue);
    Assertions.assertFalse(allUpcoming.get(3).showDate);
    Assertions.assertEquals("Morning goals", allUpcoming.get(4).occurrence.model.getDisplayText());
    Assertions.assertTrue(allUpcoming.get(4).occurrence.overdue);
    Assertions.assertFalse(allUpcoming.get(4).showDate);
    Assertions.assertEquals(Section.TOMORROW, allUpcoming.get(5).section);
    Assertions.assertNotNull(allUpcoming.get(5).sectionSubtitle);
    Assertions.assertEquals("Chemistry class", allUpcoming.get(6).occurrence.model.getDisplayText());
    Assertions.assertFalse(allUpcoming.get(6).showDate);
    // Daily recurring event must appear only once in Upcoming (not expanded across future days).
    Assertions.assertEquals(7, allUpcoming.size());

    List<ListItem> tasksOnly = EventOccurrenceBuilder.buildUpcoming(models, now, Filter.TASKS);
    Assertions.assertEquals(2, tasksOnly.size());
    Assertions.assertEquals(Section.OVERDUE, tasksOnly.get(0).section);
    Assertions.assertEquals("Overdue lab", tasksOnly.get(1).occurrence.model.getDisplayText());
  }

  @Test
  void buildsMonthMarkersAndDayAgendaWithAllDayFirst() {
    LocalDateTime now = LocalDateTime.of(2026, 12, 24, 10, 0);
    AlarmModel timed = createModel(1, 20261225, 22 * 60, false, AlarmModel.TYPE_NOTE, "Chemistry class", null);
    AlarmModel allDay = createModel(2, 20261225, -1, true, AlarmModel.TYPE_NOTE, "Holiday", null);
    AlarmModel weekly = createModel(3, 20261211, 9 * 60, false, AlarmModel.TYPE_TASK, "Weekly sync", "+1w");

    Map<LocalDate, DayMarker> markers = EventOccurrenceBuilder.buildMonthMarkers(
        List.of(timed, allDay, weekly),
        LocalDate.of(2026, 12, 1),
        LocalDate.of(2026, 12, 31),
        now);

    Assertions.assertEquals(3, markers.get(LocalDate.of(2026, 12, 25)).count);
    Assertions.assertTrue(markers.get(LocalDate.of(2026, 12, 25)).hasTask);

    List<ListItem> dayItems = EventOccurrenceBuilder.buildForDay(
        List.of(timed, allDay, weekly),
        LocalDate.of(2026, 12, 25),
        now);
    Assertions.assertEquals(3, dayItems.size());
    Assertions.assertEquals("Holiday", dayItems.get(0).occurrence.model.getDisplayText());
    Assertions.assertFalse(dayItems.get(0).showDate);
    Assertions.assertEquals("Weekly sync", dayItems.get(1).occurrence.model.getDisplayText());
    Assertions.assertEquals("Chemistry class", dayItems.get(2).occurrence.model.getDisplayText());
  }

  @Test
  void untitledAlarmNeverShowsRawScheduledSyntax() {
    AlarmModel untitled = new AlarmModel();
    untitled.setText("[scheduled]: <2026-12-24>");
    untitled.setDisplayText("");
    untitled.setFileTitle("Untitled_3");
    Assertions.assertFalse(untitled.hasCustomTitle());
    Assertions.assertEquals("Untitled alarm", untitled.getEffectiveTitle());
  }
}
