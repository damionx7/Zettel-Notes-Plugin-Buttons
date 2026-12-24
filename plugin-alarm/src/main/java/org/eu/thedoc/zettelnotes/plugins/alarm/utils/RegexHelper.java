package org.eu.thedoc.zettelnotes.plugins.alarm.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.AlarmModel;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.ScheduledEventParser;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.ScheduledEventParser.ParsedEvent;

/**
 * Adapter converting {@link ScheduledEventParser} results into Room {@link AlarmModel} entities.
 */
public final class RegexHelper {

  private RegexHelper() {
  }

  public static boolean matches(@Nullable String text) {
    return ScheduledEventParser.hasScheduledSyntax(text);
  }

  @NonNull
  public static List<AlarmModel> parse(
      @Nullable String category,
      @Nullable String fileTitle,
      @Nullable String fileUri,
      @Nullable String content) {
    List<AlarmModel> models = new ArrayList<>();
    if (content == null || content.isEmpty()) {
      return models;
    }

    LocalDateTime now = DateTimeHelper.getCurrentLocalDateTime();
    List<ParsedEvent> parsedEvents = ScheduledEventParser.parse(content);
    for (ParsedEvent event : parsedEvents) {
      AlarmModel model = new AlarmModel();
      model.setCategory(category != null ? category : "");
      model.setFileTitle(fileTitle != null ? fileTitle : "");
      model.setFileUri(fileUri != null ? fileUri : "");
      model.setType(event.isTask ? AlarmModel.TYPE_TASK : AlarmModel.TYPE_NOTE);
      model.setChecked(event.isCompleted);
      model.setText(event.rawBlock);
      model.setRawBlock(event.rawBlock);
      model.setDisplayText(event.displayText);
      model.setEventDate(event.getDateInt());
      model.setMinuteOfDay(event.getMinuteOfDay());
      model.setAllDay(event.allDay);
      model.setLineStart(event.lineStart);
      model.setLineEnd(event.lineEnd);
      model.setIndexes(new int[]{event.lineStart, event.lineEnd});

      LocalDateTime trigger = event.getTriggerLocalDateTime();
      if (event.recurrence != null) {
        model.setRecurrence(event.recurrence.toNormalizedString());
        if (!event.isCompleted && !trigger.isAfter(now)) {
          trigger = event.recurrence.nextAfter(trigger, now);
        }
      }
      long triggerMillis = DateTimeHelper.toEpochMillis(trigger);
      model.setCalendar(DateTimeHelper.toCalendar(event.getTriggerLocalDateTime()));
      model.setNextTriggerMillis(triggerMillis);

      models.add(model);
    }
    return models;
  }
}
