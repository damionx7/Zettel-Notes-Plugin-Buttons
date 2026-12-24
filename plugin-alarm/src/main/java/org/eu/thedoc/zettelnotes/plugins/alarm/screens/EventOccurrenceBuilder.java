package org.eu.thedoc.zettelnotes.plugins.alarm.screens;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.AlarmModel;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.RecurrenceRule;

/**
 * Pure-Java builder that transforms raw {@link AlarmModel} rows into:
 * <ul>
 *   <li>Sectioned upcoming agenda items (Overdue, Today, Tomorrow, This Week, Later)</li>
 *   <li>Month marker counts for the calendar grid</li>
 *   <li>Sorted day agenda items (all-day first, then chronological)</li>
 *   <li>Filtered flat lists for the All tab</li>
 * </ul>
 */
public final class EventOccurrenceBuilder {

  public enum Filter {
    ALL,
    EVENTS,
    TASKS
  }

  public enum Section {
    OVERDUE,
    TODAY,
    TOMORROW,
    THIS_WEEK,
    LATER
  }

  public static final class ListItem {
    public static final int TYPE_HEADER = 0;
    public static final int TYPE_EVENT = 1;

    public final int type;
    @Nullable
    public final Section section;
    public final int sectionCount;
    @Nullable
    public final EventOccurrence occurrence;

    private ListItem(int type, @Nullable Section section, int sectionCount, @Nullable EventOccurrence occurrence) {
      this.type = type;
      this.section = section;
      this.sectionCount = sectionCount;
      this.occurrence = occurrence;
    }

    public static ListItem header(@NonNull Section section, int count) {
      return new ListItem(TYPE_HEADER, section, count, null);
    }

    public static ListItem event(@NonNull EventOccurrence occurrence) {
      return new ListItem(TYPE_EVENT, null, 0, occurrence);
    }
  }

  public static final class DayMarker {
    public int count;
    public boolean hasOverdue;
    public boolean hasTask;

    public DayMarker(int count, boolean hasOverdue, boolean hasTask) {
      this.count = count;
      this.hasOverdue = hasOverdue;
      this.hasTask = hasTask;
    }
  }

  private static final int UPCOMING_HORIZON_DAYS = 90;
  private static final int MAX_OCCURRENCES_PER_MODEL = 120;

  private static final Comparator<EventOccurrence> OCCURRENCE_COMPARATOR = (a, b) -> {
    int dateCmp = a.date.compareTo(b.date);
    if (dateCmp != 0) {
      return dateCmp;
    }
    if (a.allDay != b.allDay) {
      return a.allDay ? -1 : 1;
    }
    int timeCmp = Integer.compare(a.minuteOfDay, b.minuteOfDay);
    if (timeCmp != 0) {
      return timeCmp;
    }
    return a.model.getEffectiveTitle().compareToIgnoreCase(b.model.getEffectiveTitle());
  };

  private EventOccurrenceBuilder() {
  }

  @NonNull
  public static List<ListItem> buildUpcoming(
      @NonNull List<AlarmModel> models,
      @NonNull LocalDateTime now,
      @NonNull Filter filter) {
    LocalDate today = now.toLocalDate();
    LocalDate tomorrow = today.plusDays(1);
    LocalDate weekEnd = today.plusDays(7);
    LocalDate horizonEnd = today.plusDays(UPCOMING_HORIZON_DAYS);

    List<EventOccurrence> overdue = new ArrayList<>();
    List<EventOccurrence> todayList = new ArrayList<>();
    List<EventOccurrence> tomorrowList = new ArrayList<>();
    List<EventOccurrence> weekList = new ArrayList<>();
    List<EventOccurrence> laterList = new ArrayList<>();

    for (AlarmModel model : models) {
      if (model.isChecked() || !matchesFilter(model, filter)) {
        continue;
      }
      LocalDate baseDate = model.getLocalDate();
      if (baseDate == null) {
        continue;
      }

      if (model.isRecurring()) {
        RecurrenceRule rule = RecurrenceRule.parse(model.getRecurrence());
        if (rule != null) {
          List<LocalDate> dates = rule.expandDates(baseDate, today, horizonEnd, MAX_OCCURRENCES_PER_MODEL);
          for (LocalDate d : dates) {
            boolean isPastToday = d.equals(today) && isPastNow(model, d, now);
            if (isPastToday && !rule.getUnit().isDateBased()) {
              continue;
            }
            EventOccurrence occ = new EventOccurrence(
                model, d, model.getMinuteOfDay(), model.isAllDay(), isPastToday, !d.equals(baseDate));
            bucket(occ, today, tomorrow, weekEnd, overdue, todayList, tomorrowList, weekList, laterList);
          }
          continue;
        }
      }

      boolean isOverdue = isPastNow(model, baseDate, now);
      if (isOverdue) {
        overdue.add(new EventOccurrence(model, baseDate, model.getMinuteOfDay(), model.isAllDay(), true, false));
      } else if (!baseDate.isAfter(horizonEnd)) {
        EventOccurrence occ = new EventOccurrence(model, baseDate, model.getMinuteOfDay(), model.isAllDay(), false, false);
        bucket(occ, today, tomorrow, weekEnd, overdue, todayList, tomorrowList, weekList, laterList);
      }
    }

    List<ListItem> items = new ArrayList<>();
    appendSection(items, Section.OVERDUE, overdue);
    appendSection(items, Section.TODAY, todayList);
    appendSection(items, Section.TOMORROW, tomorrowList);
    appendSection(items, Section.THIS_WEEK, weekList);
    appendSection(items, Section.LATER, laterList);
    return items;
  }

  @NonNull
  public static Map<LocalDate, DayMarker> buildMonthMarkers(
      @NonNull List<AlarmModel> models,
      @NonNull LocalDate monthStart,
      @NonNull LocalDate monthEnd,
      @NonNull LocalDateTime now) {
    Map<LocalDate, DayMarker> markers = new HashMap<>();
    for (AlarmModel model : models) {
      if (model.isChecked()) {
        continue;
      }
      LocalDate baseDate = model.getLocalDate();
      if (baseDate == null) {
        continue;
      }
      if (model.isRecurring()) {
        RecurrenceRule rule = RecurrenceRule.parse(model.getRecurrence());
        if (rule != null) {
          List<LocalDate> dates = rule.expandDates(baseDate, monthStart, monthEnd, MAX_OCCURRENCES_PER_MODEL);
          for (LocalDate d : dates) {
            recordMarker(markers, d, isPastNow(model, d, now), model.isTask());
          }
          continue;
        }
      }
      if (!baseDate.isBefore(monthStart) && !baseDate.isAfter(monthEnd)) {
        recordMarker(markers, baseDate, isPastNow(model, baseDate, now), model.isTask());
      }
    }
    return markers;
  }

  @NonNull
  public static List<ListItem> buildForDay(
      @NonNull List<AlarmModel> models,
      @NonNull LocalDate day,
      @NonNull LocalDateTime now) {
    List<EventOccurrence> occurrences = new ArrayList<>();
    for (AlarmModel model : models) {
      if (model.isChecked()) {
        continue;
      }
      LocalDate baseDate = model.getLocalDate();
      if (baseDate == null) {
        continue;
      }
      if (model.isRecurring()) {
        RecurrenceRule rule = RecurrenceRule.parse(model.getRecurrence());
        if (rule != null) {
          List<LocalDate> dates = rule.expandDates(baseDate, day, day, 1);
          if (!dates.isEmpty()) {
            occurrences.add(new EventOccurrence(
                model, day, model.getMinuteOfDay(), model.isAllDay(), isPastNow(model, day, now), !day.equals(baseDate)));
          }
          continue;
        }
      }
      if (baseDate.equals(day)) {
        occurrences.add(new EventOccurrence(
            model, day, model.getMinuteOfDay(), model.isAllDay(), isPastNow(model, day, now), false));
      }
    }
    occurrences.sort(OCCURRENCE_COMPARATOR);
    List<ListItem> items = new ArrayList<>(occurrences.size());
    for (EventOccurrence occ : occurrences) {
      items.add(ListItem.event(occ));
    }
    return items;
  }

  @NonNull
  public static List<ListItem> buildAll(
      @NonNull List<AlarmModel> models,
      @NonNull LocalDateTime now,
      @Nullable String query) {
    String q = query == null ? "" : query.trim().toLowerCase(Locale.getDefault());
    List<EventOccurrence> occurrences = new ArrayList<>();
    for (AlarmModel model : models) {
      if (!q.isEmpty() && !matchesQuery(model, q)) {
        continue;
      }
      LocalDate baseDate = model.getLocalDate();
      if (baseDate == null) {
        continue;
      }
      boolean isOverdue = !model.isChecked() && isPastNow(model, baseDate, now);
      occurrences.add(new EventOccurrence(
          model, baseDate, model.getMinuteOfDay(), model.isAllDay(), isOverdue, false));
    }
    occurrences.sort(OCCURRENCE_COMPARATOR);
    List<ListItem> items = new ArrayList<>(occurrences.size());
    for (EventOccurrence occ : occurrences) {
      items.add(ListItem.event(occ));
    }
    return items;
  }

  private static boolean matchesFilter(AlarmModel model, Filter filter) {
    return switch (filter) {
      case ALL -> true;
      case EVENTS -> !model.isTask();
      case TASKS -> model.isTask();
    };
  }

  private static boolean matchesQuery(AlarmModel model, String q) {
    return containsIgnoreCase(model.getEffectiveTitle(), q)
        || containsIgnoreCase(model.getFileTitle(), q)
        || containsIgnoreCase(model.getCategory(), q);
  }

  private static boolean containsIgnoreCase(@Nullable String value, String lowerQuery) {
    return value != null && value.toLowerCase(Locale.getDefault()).contains(lowerQuery);
  }

  private static boolean isPastNow(AlarmModel model, LocalDate date, LocalDateTime now) {
    if (model.isAllDay() || model.getMinuteOfDay() < 0) {
      return date.isBefore(now.toLocalDate());
    }
    LocalTime time = LocalTime.of(model.getMinuteOfDay() / 60, model.getMinuteOfDay() % 60);
    return LocalDateTime.of(date, time).isBefore(now);
  }

  private static void recordMarker(Map<LocalDate, DayMarker> markers, LocalDate date, boolean overdue, boolean task) {
    DayMarker existing = markers.get(date);
    if (existing == null) {
      markers.put(date, new DayMarker(1, overdue, task));
    } else {
      existing.count++;
      existing.hasOverdue |= overdue;
      existing.hasTask |= task;
    }
  }

  private static void bucket(
      EventOccurrence occ,
      LocalDate today,
      LocalDate tomorrow,
      LocalDate weekEnd,
      List<EventOccurrence> overdue,
      List<EventOccurrence> todayList,
      List<EventOccurrence> tomorrowList,
      List<EventOccurrence> weekList,
      List<EventOccurrence> laterList) {
    if (occ.date.isBefore(today)) {
      overdue.add(occ);
    } else if (occ.date.equals(today)) {
      todayList.add(occ);
    } else if (occ.date.equals(tomorrow)) {
      tomorrowList.add(occ);
    } else if (!occ.date.isAfter(weekEnd)) {
      weekList.add(occ);
    } else {
      laterList.add(occ);
    }
  }

  private static void appendSection(List<ListItem> out, Section section, List<EventOccurrence> list) {
    if (list.isEmpty()) {
      return;
    }
    list.sort(OCCURRENCE_COMPARATOR);
    out.add(ListItem.header(section, list.size()));
    for (EventOccurrence occ : list) {
      out.add(ListItem.event(occ));
    }
  }
}
