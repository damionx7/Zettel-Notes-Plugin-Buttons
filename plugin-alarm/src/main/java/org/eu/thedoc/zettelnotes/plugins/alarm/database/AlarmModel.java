package org.eu.thedoc.zettelnotes.plugins.alarm.database;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;
import androidx.room.TypeConverters;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Objects;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.EventTextFormatter;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.ScheduledEventParser;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.DateTimeHelper;

@TypeConverters(TypeConverter.class)
@Entity(indices = {
    @Index(value = {"id"}, unique = true),
    @Index(value = {"fileUri"}),
    @Index(value = {"eventDate"}),
    @Index(value = {"nextTriggerMillis"})
})
public class AlarmModel {

  public static final String TYPE_NOTE = "note";
  public static final String TYPE_TASK = "task";

  @PrimaryKey(autoGenerate = true)
  private int id;
  private String text;
  private Calendar calendar;
  private String recurrence;
  private String category;
  private String fileTitle;
  private String fileUri;
  private int[] indexes;
  private boolean checked;
  private String type;

  // Schema v6 fields
  private String displayText;
  private String rawBlock;
  @ColumnInfo(defaultValue = "0")
  private int eventDate;
  @ColumnInfo(defaultValue = "-1")
  private int minuteOfDay = -1;
  @ColumnInfo(defaultValue = "0")
  private boolean allDay;
  @ColumnInfo(defaultValue = "0")
  private long nextTriggerMillis;
  @ColumnInfo(defaultValue = "0")
  private int lineStart;
  @ColumnInfo(defaultValue = "0")
  private int lineEnd;

  public int getId() {
    return id;
  }

  public void setId(int id) {
    this.id = id;
  }

  public String getText() {
    return text;
  }

  public void setText(String text) {
    this.text = text;
  }

  public Calendar getCalendar() {
    return calendar;
  }

  public void setCalendar(Calendar calendar) {
    this.calendar = calendar;
  }

  public String getRecurrence() {
    return recurrence;
  }

  public void setRecurrence(String recurrence) {
    this.recurrence = recurrence;
  }

  public String getCategory() {
    return category;
  }

  public void setCategory(String category) {
    this.category = category;
  }

  public String getFileTitle() {
    return fileTitle;
  }

  public void setFileTitle(String fileTitle) {
    this.fileTitle = fileTitle;
  }

  public String getFileUri() {
    return fileUri;
  }

  public void setFileUri(String fileUri) {
    this.fileUri = fileUri;
  }

  public int[] getIndexes() {
    return indexes;
  }

  public void setIndexes(int[] indexes) {
    this.indexes = indexes;
  }

  public boolean isChecked() {
    return checked;
  }

  public void setChecked(boolean checked) {
    this.checked = checked;
  }

  public String getType() {
    return type;
  }

  public void setType(String type) {
    this.type = type;
  }

  public String getDisplayText() {
    return displayText;
  }

  public void setDisplayText(String displayText) {
    this.displayText = displayText;
  }

  public String getRawBlock() {
    return rawBlock;
  }

  public void setRawBlock(String rawBlock) {
    this.rawBlock = rawBlock;
  }

  public int getEventDate() {
    return eventDate;
  }

  public void setEventDate(int eventDate) {
    this.eventDate = eventDate;
  }

  public int getMinuteOfDay() {
    return minuteOfDay;
  }

  public void setMinuteOfDay(int minuteOfDay) {
    this.minuteOfDay = minuteOfDay;
  }

  public boolean isAllDay() {
    return allDay;
  }

  public void setAllDay(boolean allDay) {
    this.allDay = allDay;
  }

  public long getNextTriggerMillis() {
    return nextTriggerMillis;
  }

  public void setNextTriggerMillis(long nextTriggerMillis) {
    this.nextTriggerMillis = nextTriggerMillis;
  }

  public int getLineStart() {
    return lineStart;
  }

  public void setLineStart(int lineStart) {
    this.lineStart = lineStart;
  }

  public int getLineEnd() {
    return lineEnd;
  }

  public void setLineEnd(int lineEnd) {
    this.lineEnd = lineEnd;
  }

  @Ignore
  public boolean isTask() {
    return TYPE_TASK.equals(type);
  }

  @Ignore
  public boolean isRecurring() {
    return recurrence != null && !recurrence.trim().isEmpty();
  }

  @Ignore
  @Nullable
  public LocalDate getLocalDate() {
    LocalDate parsed = ScheduledEventParser.fromDateInt(eventDate);
    if (parsed != null) {
      return parsed;
    }
    if (calendar != null) {
      return DateTimeHelper.toLocalDateTime(calendar.getTimeInMillis()).toLocalDate();
    }
    return null;
  }

  @Ignore
  @NonNull
  public LocalDateTime getStartLocalDateTime() {
    LocalDate date = getLocalDate();
    if (date != null) {
      LocalTime time = (allDay || minuteOfDay < 0)
          ? LocalTime.of(ScheduledEventParser.DEFAULT_ALL_DAY_HOUR, ScheduledEventParser.DEFAULT_ALL_DAY_MINUTE)
          : LocalTime.of(minuteOfDay / 60, minuteOfDay % 60);
      return LocalDateTime.of(date, time);
    }
    if (calendar != null) {
      return DateTimeHelper.toLocalDateTime(calendar.getTimeInMillis());
    }
    return DateTimeHelper.getCurrentLocalDateTime();
  }

  @Ignore
  public boolean hasCustomTitle() {
    return !extractCustomTitle().isEmpty();
  }

  @Ignore
  @NonNull
  public String getEffectiveTitle() {
    String custom = extractCustomTitle();
    return custom.isEmpty() ? "Untitled alarm" : custom;
  }

  @Ignore
  @NonNull
  private String extractCustomTitle() {
    if (displayText != null) {
      String cleaned = EventTextFormatter.stripTaskPrefix(EventTextFormatter.stripScheduledTag(displayText));
      if (!cleaned.isEmpty()) {
        return cleaned;
      }
    }
    if (text != null && !text.trim().isEmpty()) {
      int nl = text.indexOf('\n');
      if (nl >= 0 && nl + 1 < text.length()) {
        String body = EventTextFormatter.stripTaskPrefix(EventTextFormatter.stripScheduledTag(text.substring(nl + 1)));
        if (!body.isEmpty()) {
          return body;
        }
      }
      String singleLine = EventTextFormatter.stripTaskPrefix(EventTextFormatter.stripScheduledTag(text));
      if (!singleLine.isEmpty()) {
        return singleLine;
      }
    }
    return "";
  }

  @Ignore
  @NonNull
  public int[] getEffectiveIndexes() {
    if (indexes != null && indexes.length == 2) {
      return indexes;
    }
    return new int[]{lineStart, lineEnd};
  }

  @Ignore
  @NonNull
  public String transformCommented() {
    String source = (rawBlock != null && !rawBlock.isEmpty()) ? rawBlock : text;
    return EventTextFormatter.commentOut(source);
  }

  @Ignore
  @NonNull
  public String transformChecked() {
    String source = (rawBlock != null && !rawBlock.isEmpty()) ? rawBlock : text;
    return EventTextFormatter.markTaskDone(source);
  }

  @Override
  public int hashCode() {
    return Objects.hash(
        id, text, calendar, category, fileTitle, fileUri, recurrence,
        Arrays.hashCode(indexes), checked, type, displayText, rawBlock,
        eventDate, minuteOfDay, allDay, nextTriggerMillis, lineStart, lineEnd);
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof AlarmModel that)) {
      return false;
    }
    return id == that.id
        && checked == that.checked
        && eventDate == that.eventDate
        && minuteOfDay == that.minuteOfDay
        && allDay == that.allDay
        && nextTriggerMillis == that.nextTriggerMillis
        && lineStart == that.lineStart
        && lineEnd == that.lineEnd
        && Objects.equals(text, that.text)
        && Objects.equals(calendar, that.calendar)
        && Objects.equals(category, that.category)
        && Objects.equals(fileTitle, that.fileTitle)
        && Objects.equals(fileUri, that.fileUri)
        && Objects.equals(recurrence, that.recurrence)
        && Arrays.equals(indexes, that.indexes)
        && Objects.equals(type, that.type)
        && Objects.equals(displayText, that.displayText)
        && Objects.equals(rawBlock, that.rawBlock);
  }

  public enum Recurrence {
    MIN("m"),
    HOUR("h"),
    DAY("d"),
    WEEK("w"),
    MONTH("M"),
    YEAR("y");

    final String constant;

    Recurrence(String constant) {
      this.constant = constant;
    }

    public String getConstant() {
      return this.constant;
    }
  }
}