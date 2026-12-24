package org.eu.thedoc.zettelnotes.plugins.alarm.parser;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java parser for {@code [scheduled]: <yyyy-MM-dd [HH:mm] [.]+[interval][unit]>} blocks.
 * <p>
 * Supports standard 2-line blocks, indented blocks, same-line text after the tag, and inline tags
 * (e.g. {@code - [ ] Task [scheduled]: <2026-12-25 22:00>}).
 * Skips fenced code blocks (triple backticks / tildes) and Obsidian {@code %%...%%} comments
 * (both inline and multiline), validates calendar dates strictly, and supports all-day events
 * as well as both {@code - [ ]} and {@code * [ ]} tasks.
 */
public final class ScheduledEventParser {

  public static final int DEFAULT_ALL_DAY_HOUR = 9;
  public static final int DEFAULT_ALL_DAY_MINUTE = 0;

  private static final DateTimeFormatter STRICT_DATE = DateTimeFormatter
      .ofPattern("uuuu-MM-dd", Locale.ENGLISH)
      .withResolverStyle(ResolverStyle.STRICT);
  private static final DateTimeFormatter STRICT_TIME = DateTimeFormatter
      .ofPattern("HH:mm", Locale.ENGLISH)
      .withResolverStyle(ResolverStyle.STRICT);

  private static final Pattern HEADER_ONLY_PATTERN = Pattern.compile(
      "^[ \\t]*\\[scheduled\\]:[ \\t]*<(\\d{4}-\\d{2}-\\d{2})(?:[ \\t]+(\\d{2}:\\d{2}))?(?:[ \\t]+(\\.?\\+\\d+[mhdwMy]))?>[ \\t]*$",
      Pattern.CASE_INSENSITIVE);

  private static final Pattern HEADER_FIND_PATTERN = Pattern.compile(
      "\\[scheduled\\]:[ \\t]*<(\\d{4}-\\d{2}-\\d{2})(?:[ \\t]+(\\d{2}:\\d{2}))?(?:[ \\t]+(\\.?\\+\\d+[mhdwMy]))?>",
      Pattern.CASE_INSENSITIVE);

  private static final Pattern TASK_PATTERN = Pattern.compile("^[ \\t]*[-*]\\s\\[([ xX])\\]\\s+(.*)$");
  private static final Pattern FENCE_PATTERN = Pattern.compile("^[ \\t]*(`{3,}|~{3,})");

  private ScheduledEventParser() {
  }

  public static final class ParsedEvent {
    public final LocalDate date;
    @Nullable
    public final LocalTime time;
    public final boolean allDay;
    @Nullable
    public final RecurrenceRule recurrence;
    public final String rawBlock;
    public final String displayText;
    public final boolean isTask;
    public final boolean isCompleted;
    public final int lineStart;
    public final int lineEnd;

    public ParsedEvent(
        @NonNull LocalDate date,
        @Nullable LocalTime time,
        boolean allDay,
        @Nullable RecurrenceRule recurrence,
        @NonNull String rawBlock,
        @NonNull String displayText,
        boolean isTask,
        boolean isCompleted,
        int lineStart,
        int lineEnd) {
      this.date = date;
      this.time = time;
      this.allDay = allDay;
      this.recurrence = recurrence;
      this.rawBlock = rawBlock;
      this.displayText = displayText;
      this.isTask = isTask;
      this.isCompleted = isCompleted;
      this.lineStart = lineStart;
      this.lineEnd = lineEnd;
    }

    public int getDateInt() {
      return toDateInt(date);
    }

    public int getMinuteOfDay() {
      if (allDay || time == null) {
        return -1;
      }
      return time.getHour() * 60 + time.getMinute();
    }

    @NonNull
    public LocalDateTime getTriggerLocalDateTime() {
      LocalTime triggerTime = (allDay || time == null)
          ? LocalTime.of(DEFAULT_ALL_DAY_HOUR, DEFAULT_ALL_DAY_MINUTE)
          : time;
      return LocalDateTime.of(date, triggerTime);
    }
  }

  /** Lightweight DTO used when editing a single {@code [scheduled]:} header in the picker dialog. */
  public static final class ParsedHeader {
    public final LocalDate date;
    @Nullable
    public final LocalTime time;
    public final boolean allDay;
    @Nullable
    public final RecurrenceRule recurrence;

    public ParsedHeader(
        @NonNull LocalDate date,
        @Nullable LocalTime time,
        boolean allDay,
        @Nullable RecurrenceRule recurrence) {
      this.date = date;
      this.time = time;
      this.allDay = allDay;
      this.recurrence = recurrence;
    }
  }

  public static int toDateInt(@NonNull LocalDate date) {
    return date.getYear() * 10_000 + date.getMonthValue() * 100 + date.getDayOfMonth();
  }

  @Nullable
  public static LocalDate fromDateInt(int dateInt) {
    if (dateInt <= 0) {
      return null;
    }
    int year = dateInt / 10_000;
    int month = (dateInt / 100) % 100;
    int day = dateInt % 100;
    try {
      return LocalDate.of(year, month, day);
    } catch (Exception e) {
      return null;
    }
  }

  @Nullable
  public static LocalDate parseStrictDate(@Nullable String raw) {
    if (raw == null) {
      return null;
    }
    try {
      return LocalDate.parse(raw.trim(), STRICT_DATE);
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  @Nullable
  public static LocalTime parseStrictTime(@Nullable String raw) {
    if (raw == null) {
      return null;
    }
    try {
      return LocalTime.parse(raw.trim(), STRICT_TIME);
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  @NonNull
  public static String formatDate(@NonNull LocalDate date) {
    return date.format(STRICT_DATE);
  }

  @NonNull
  public static String formatTime(@NonNull LocalTime time) {
    return time.format(STRICT_TIME);
  }

  /** Fast pre-check used before running full parsing. */
  public static boolean hasScheduledSyntax(@Nullable String text) {
    if (text == null || text.isEmpty()) {
      return false;
    }
    return text.toLowerCase(Locale.ROOT).contains("[scheduled]:");
  }

  /** Finds and parses the first {@code [scheduled]: <...>} header inside arbitrary text. */
  @Nullable
  public static ParsedHeader findHeader(@Nullable String text) {
    if (text == null || text.isEmpty()) {
      return null;
    }
    Matcher matcher = HEADER_FIND_PATTERN.matcher(text);
    if (!matcher.find()) {
      return null;
    }
    return buildHeader(matcher.group(1), matcher.group(2), matcher.group(3));
  }

  @NonNull
  public static List<ParsedEvent> parse(@Nullable String content) {
    List<ParsedEvent> events = new ArrayList<>();
    if (content == null || content.isEmpty()) {
      return events;
    }

    List<LineSpan> lines = splitLines(content);
    boolean inFence = false;
    char fenceChar = 0;
    int fenceLen = 0;
    boolean inComment = false;

    for (int i = 0; i < lines.size(); i++) {
      LineSpan span = lines.get(i);
      String line = span.text;

      // Toggle fenced code blocks (only when not inside a %% comment).
      if (!inComment) {
        Matcher fenceMatcher = FENCE_PATTERN.matcher(line);
        if (fenceMatcher.find()) {
          String marker = fenceMatcher.group(1);
          char c = marker.charAt(0);
          if (!inFence) {
            inFence = true;
            fenceChar = c;
            fenceLen = marker.length();
          } else if (c == fenceChar && marker.length() >= fenceLen) {
            inFence = false;
          }
          continue;
        }
      }

      if (inFence) {
        continue;
      }

      // Track Obsidian %%...%% comment blocks across lines.
      int commentCount = countOccurrences(line, "%%");
      if (inComment) {
        if (commentCount % 2 == 1) {
          inComment = false;
        }
        continue;
      }
      if (commentCount > 0) {
        if (commentCount % 2 == 1) {
          inComment = true;
        }
        continue;
      }

      // 1. Standard / indented header-only line (optionally followed by a body/task line).
      Matcher headerOnlyMatcher = HEADER_ONLY_PATTERN.matcher(line);
      if (headerOnlyMatcher.matches()) {
        ParsedHeader header = buildHeader(
            headerOnlyMatcher.group(1),
            headerOnlyMatcher.group(2),
            headerOnlyMatcher.group(3));
        if (header == null) {
          continue;
        }

        int startOffset = span.start;
        int endOffset = span.end;
        String rawBlock = line;
        String displayText = "";
        boolean isTask = false;
        boolean isCompleted = false;

        if (i + 1 < lines.size()) {
          LineSpan nextSpan = lines.get(i + 1);
          String nextLine = nextSpan.text;
          boolean nextIsBlank = nextLine.trim().isEmpty();
          boolean nextHasHeader = HEADER_FIND_PATTERN.matcher(nextLine).find();
          boolean nextIsComment = nextLine.contains("%%");
          if (!nextIsBlank && !nextHasHeader && !nextIsComment) {
            Matcher taskMatcher = TASK_PATTERN.matcher(nextLine);
            if (taskMatcher.matches()) {
              isTask = true;
              String mark = taskMatcher.group(1);
              isCompleted = mark != null && mark.equalsIgnoreCase("x");
              displayText = taskMatcher.group(2) != null ? taskMatcher.group(2).trim() : "";
            } else {
              displayText = nextLine.trim();
            }
            rawBlock = content.substring(startOffset, nextSpan.end);
            endOffset = nextSpan.end;
            i++; // Consume body line so we don't rescan it.
          }
        }

        events.add(new ParsedEvent(
            header.date,
            header.time,
            header.allDay,
            header.recurrence,
            rawBlock,
            displayText,
            isTask,
            isCompleted,
            startOffset,
            endOffset));
        continue;
      }

      // 2. Inline / same-line tag (e.g. "[scheduled]: <...> Text" or "- [ ] Task [scheduled]: <...>").
      Matcher inlineMatcher = HEADER_FIND_PATTERN.matcher(line);
      if (inlineMatcher.find()) {
        ParsedHeader header = buildHeader(
            inlineMatcher.group(1),
            inlineMatcher.group(2),
            inlineMatcher.group(3));
        if (header == null) {
          continue;
        }

        String withoutTag = (line.substring(0, inlineMatcher.start()) + " " + line.substring(inlineMatcher.end()))
            .replaceAll("[ \\t]{2,}", " ")
            .trim();
        boolean isTask = false;
        boolean isCompleted = false;
        String displayText = withoutTag;

        Matcher taskMatcher = TASK_PATTERN.matcher(withoutTag);
        if (taskMatcher.matches()) {
          isTask = true;
          String mark = taskMatcher.group(1);
          isCompleted = mark != null && mark.equalsIgnoreCase("x");
          displayText = taskMatcher.group(2) != null ? taskMatcher.group(2).trim() : "";
        }

        events.add(new ParsedEvent(
            header.date,
            header.time,
            header.allDay,
            header.recurrence,
            line,
            displayText,
            isTask,
            isCompleted,
            span.start,
            span.end));
      }
    }

    return events;
  }

  @Nullable
  private static ParsedHeader buildHeader(@Nullable String dateStr, @Nullable String timeStr, @Nullable String recurrenceStr) {
    LocalDate date = parseStrictDate(dateStr);
    if (date == null) {
      return null;
    }
    boolean allDay = timeStr == null || timeStr.isEmpty();
    LocalTime time = null;
    if (!allDay) {
      time = parseStrictTime(timeStr);
      if (time == null) {
        return null;
      }
    }
    RecurrenceRule rule = null;
    if (recurrenceStr != null && !recurrenceStr.isEmpty()) {
      rule = RecurrenceRule.parse(recurrenceStr);
      if (rule == null) {
        return null;
      }
      if (allDay && !rule.getUnit().isDateBased()) {
        return null;
      }
    }
    return new ParsedHeader(date, time, allDay, rule);
  }

  private static int countOccurrences(String haystack, String needle) {
    int count = 0;
    int idx = 0;
    while ((idx = haystack.indexOf(needle, idx)) >= 0) {
      count++;
      idx += needle.length();
    }
    return count;
  }

  private static List<LineSpan> splitLines(String content) {
    List<LineSpan> result = new ArrayList<>();
    int len = content.length();
    int lineStart = 0;
    for (int i = 0; i < len; i++) {
      char c = content.charAt(i);
      if (c == '\n') {
        int lineEnd = (i > lineStart && content.charAt(i - 1) == '\r') ? i - 1 : i;
        result.add(new LineSpan(content.substring(lineStart, lineEnd), lineStart, lineEnd));
        lineStart = i + 1;
      }
    }
    if (lineStart <= len) {
      int lineEnd = len;
      if (lineEnd > lineStart && content.charAt(lineEnd - 1) == '\r') {
        lineEnd--;
      }
      result.add(new LineSpan(content.substring(lineStart, lineEnd), lineStart, lineEnd));
    }
    return result;
  }

  private static final class LineSpan {
    final String text;
    final int start;
    final int end;

    LineSpan(String text, int start, int end) {
      this.text = text;
      this.start = start;
      this.end = end;
    }
  }
}
