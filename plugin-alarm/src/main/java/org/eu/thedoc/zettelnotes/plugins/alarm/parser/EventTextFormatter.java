package org.eu.thedoc.zettelnotes.plugins.alarm.parser;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Formats, toggles, and comments out {@code [scheduled]:} blocks in Markdown notes.
 */
public final class EventTextFormatter {

  private static final Pattern TASK_UNCHECKED = Pattern.compile("^([ \\t]*[-*]\\s)\\[ \\](\\s.*)$");
  private static final Pattern SCHEDULED_TAG = Pattern.compile(
      "\\[scheduled\\]:\\s*<[^>]+>",
      Pattern.CASE_INSENSITIVE);

  private EventTextFormatter() {
  }

  @NonNull
  public static String formatScheduledHeader(@NonNull String datePart, @Nullable String timePart, @Nullable String recurrence) {
    StringBuilder sb = new StringBuilder("[scheduled]: <").append(datePart.trim());
    if (timePart != null && !timePart.trim().isEmpty()) {
      sb.append(' ').append(timePart.trim());
    }
    if (recurrence != null && !recurrence.trim().isEmpty()) {
      RecurrenceRule rule = RecurrenceRule.parse(recurrence);
      if (rule != null) {
        sb.append(' ').append(rule.toNormalizedString());
      }
    }
    sb.append('>');
    return sb.toString();
  }

  /**
   * Comments out a scheduled block using Obsidian comment syntax ({@code %%...%%}),
   * preserving an optional body line below the header or surrounding text on an inline line.
   */
  @NonNull
  public static String commentOut(@Nullable String rawBlock) {
    if (rawBlock == null || rawBlock.isEmpty()) {
      return "";
    }
    String normalized = rawBlock.replace("\r\n", "\n");
    int newline = normalized.indexOf('\n');
    if (newline >= 0) {
      String header = normalized.substring(0, newline);
      String body = normalized.substring(newline + 1);
      if (body.isEmpty()) {
        return "%%" + header + "%%";
      }
      return "%%" + header + "%%\n" + body;
    }
    Matcher tagMatcher = SCHEDULED_TAG.matcher(normalized);
    if (tagMatcher.find() && (tagMatcher.start() > 0 || tagMatcher.end() < normalized.length())) {
      return normalized.substring(0, tagMatcher.start())
          + "%%" + tagMatcher.group() + "%%"
          + normalized.substring(tagMatcher.end());
    }
    return "%%" + normalized + "%%";
  }

  /**
   * Comments out the scheduled tag/header and checks off a markdown task ({@code - [ ]} or {@code * [ ]})
   * either on the body line or inline on the same line.
   */
  @NonNull
  public static String markTaskDone(@Nullable String rawBlock) {
    if (rawBlock == null || rawBlock.isEmpty()) {
      return "";
    }
    String normalized = rawBlock.replace("\r\n", "\n");
    int newline = normalized.indexOf('\n');
    if (newline < 0) {
      String commented = commentOut(normalized);
      Matcher taskMatcher = TASK_UNCHECKED.matcher(commented);
      if (taskMatcher.matches()) {
        return taskMatcher.group(1) + "[x]" + taskMatcher.group(2);
      }
      return commented;
    }
    String header = normalized.substring(0, newline);
    String body = normalized.substring(newline + 1);
    Matcher matcher = TASK_UNCHECKED.matcher(body);
    if (matcher.matches()) {
      body = matcher.group(1) + "[x]" + matcher.group(2);
    }
    return "%%" + header + "%%\n" + body;
  }

  /**
   * Strips a leading Markdown task checkbox prefix (e.g. {@code - [ ] } or {@code * [x] })
   * for concise display in event cards.
   */
  @NonNull
  public static String stripTaskPrefix(@NonNull String line) {
    return line.replaceFirst("^[ \\t]*[-*]\\s\\[[ xX]\\]\\s+", "").trim();
  }

  /**
   * Removes any {@code [scheduled]: <...>} tags from text so raw syntax never leaks into UI titles.
   */
  @NonNull
  public static String stripScheduledTag(@Nullable String text) {
    if (text == null || text.isEmpty()) {
      return "";
    }
    return SCHEDULED_TAG.matcher(text).replaceAll("").replaceAll("[ \\t]{2,}", " ").trim();
  }

  /**
   * Replaces only the {@code [scheduled]: <...>} tag inside {@code rawBlock} with the next
   * occurrence date/time, preserving surrounding text, task checkbox state, indentation, and line endings.
   */
  @NonNull
  public static String rescheduleBlock(
      @Nullable String rawBlock,
      @NonNull String newDatePart,
      @Nullable String newTimePart,
      @Nullable String recurrence) {
    String newHeader = formatScheduledHeader(newDatePart, newTimePart, recurrence);
    if (rawBlock == null || rawBlock.isEmpty()) {
      return newHeader;
    }
    Matcher matcher = SCHEDULED_TAG.matcher(rawBlock);
    if (matcher.find()) {
      return rawBlock.substring(0, matcher.start())
          + newHeader
          + rawBlock.substring(matcher.end());
    }
    return newHeader + "\n" + rawBlock;
  }
}
