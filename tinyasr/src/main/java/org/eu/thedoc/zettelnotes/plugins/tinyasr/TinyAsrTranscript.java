package org.eu.thedoc.zettelnotes.plugins.tinyasr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java parser for TinyASR JSON event arrays and helpers for joining words and appending committed text
 * without overwriting user edits.
 */
public final class TinyAsrTranscript {

  private static final String LEADING_PUNCTUATION = ".,!?;:%)]}\u2026";

  private TinyAsrTranscript() {
  }

  /** Parses the JSON array returned by {@link TinyAsr.Session#push} or {@link TinyAsr.Session#finish}. */
  public static List<Event> parseEvents(String json) {
    if (json == null) {
      return Collections.emptyList();
    }
    String trimmed = json.trim();
    if (trimmed.isEmpty() || "[]".equals(trimmed)) {
      return Collections.emptyList();
    }
    Object parsed = new JsonReader(trimmed).readValue();
    if (!(parsed instanceof List<?> rawEvents)) {
      return Collections.emptyList();
    }

    List<Event> out = new ArrayList<>();
    for (Object item : rawEvents) {
      if (!(item instanceof Map<?, ?> map)) {
        continue;
      }
      String type = asString(map.get("type"));
      if ("commit".equals(type)) {
        out.add(new CommitEvent(parseWords(map.get("words"))));
      } else if ("partial".equals(type)) {
        out.add(new PartialEvent(parseWords(map.get("open")), parseWords(map.get("tail"))));
      } else if ("eou".equals(type)) {
        boolean endOfSentence = asBoolean(map.get("end_of_sentence")) || asBoolean(map.get("eos"));
        out.add(new EouEvent(endOfSentence));
      }
    }
    return out;
  }

  private static List<Word> parseWords(Object raw) {
    if (!(raw instanceof List<?> list) || list.isEmpty()) {
      return Collections.emptyList();
    }
    List<Word> words = new ArrayList<>(list.size());
    for (Object entry : list) {
      if (!(entry instanceof Map<?, ?> map)) {
        continue;
      }
      String text = asString(map.get("text"));
      if (text == null || text.isEmpty()) {
        continue;
      }
      double start = asDouble(map.get("start"));
      double end = asDouble(map.get("end"));
      boolean join = asBoolean(map.get("join"));
      words.add(new Word(text, start, end, join));
    }
    return words;
  }

  /** Joins a sequence of TinyASR words, omitting spaces before words with {@code join == true}. */
  public static String joinWords(List<Word> words) {
    if (words == null || words.isEmpty()) {
      return "";
    }
    StringBuilder sb = new StringBuilder();
    for (Word word : words) {
      if (word == null || word.text == null || word.text.isEmpty()) {
        continue;
      }
      if (sb.length() > 0
          && !word.join
          && !Character.isWhitespace(sb.charAt(sb.length() - 1))
          && !Character.isWhitespace(word.text.charAt(0))) {
        sb.append(' ');
      }
      sb.append(word.text);
    }
    return sb.toString();
  }

  /**
   * Appends newly committed words onto the end of {@code existing} without modifying earlier characters
   * (preserving any edits the user made while dictating).
   */
  public static String appendCommitted(String existing, List<Word> words) {
    if (words == null || words.isEmpty()) {
      return existing == null ? "" : existing;
    }
    String joined = joinWords(words);
    if (joined.isEmpty()) {
      return existing == null ? "" : existing;
    }
    boolean firstJoins = words.get(0).join;
    return appendCommittedInternal(existing, joined, firstJoins);
  }

  /**
   * Appends {@code addition} onto the end of {@code existing} without modifying earlier characters
   * (preserving any edits the user made while dictating).
   */
  public static String appendCommitted(String existing, String addition) {
    return appendCommittedInternal(existing, addition, false);
  }

  private static String appendCommittedInternal(String existing, String addition, boolean forceNoSpace) {
    String base = existing == null ? "" : existing;
    if (addition == null || addition.isEmpty()) {
      return base;
    }
    if (base.isEmpty()) {
      return addition;
    }
    char last = base.charAt(base.length() - 1);
    char first = addition.charAt(0);
    boolean needsSpace = !forceNoSpace
        && !Character.isWhitespace(last)
        && !Character.isWhitespace(first)
        && !isLeadingPunctuation(first);
    return needsSpace ? base + ' ' + addition : base + addition;
  }

  private static boolean isLeadingPunctuation(char c) {
    return LEADING_PUNCTUATION.indexOf(c) >= 0;
  }

  private static String asString(Object v) {
    return v instanceof String ? (String) v : null;
  }

  private static boolean asBoolean(Object v) {
    return v instanceof Boolean && (Boolean) v;
  }

  private static double asDouble(Object v) {
    return v instanceof Number ? ((Number) v).doubleValue() : 0.0;
  }

  /** Base type for parsed TinyASR events. */
  public interface Event {
  }

  /** One recognized word token from TinyASR. */
  public static final class Word {
    public final String text;
    public final double start;
    public final double end;
    public final boolean join;

    public Word(String text, double start, double end, boolean join) {
      this.text = text;
      this.start = start;
      this.end = end;
      this.join = join;
    }
  }

  /** Finalized words to append to the editable transcript. */
  public static final class CommitEvent implements Event {
    public final List<Word> words;

    public CommitEvent(List<Word> words) {
      this.words = Collections.unmodifiableList(words);
    }

    public String getText() {
      return joinWords(words);
    }
  }

  /** Live words that replace the previous partial preview. */
  public static final class PartialEvent implements Event {
    public final List<Word> open;
    public final List<Word> tail;

    public PartialEvent(List<Word> open, List<Word> tail) {
      this.open = Collections.unmodifiableList(open);
      this.tail = Collections.unmodifiableList(tail);
    }

    public String getText() {
      List<Word> all = new ArrayList<>(open.size() + tail.size());
      all.addAll(open);
      all.addAll(tail);
      return joinWords(all);
    }
  }

  /** End-of-utterance notification after a pause in speech. */
  public static final class EouEvent implements Event {
    public final boolean endOfSentence;

    public EouEvent(boolean endOfSentence) {
      this.endOfSentence = endOfSentence;
    }
  }

  /** Minimal dependency-free JSON parser for TinyASR output events. */
  private static final class JsonReader {
    private final String s;
    private int i;

    JsonReader(String s) {
      this.s = s;
    }

    Object readValue() {
      skipWs();
      if (i >= s.length()) {
        return null;
      }
      char c = s.charAt(i);
      if (c == '{') {
        return readObject();
      }
      if (c == '[') {
        return readArray();
      }
      if (c == '"') {
        return readString();
      }
      if (c == 't' && s.startsWith("true", i)) {
        i += 4;
        return Boolean.TRUE;
      }
      if (c == 'f' && s.startsWith("false", i)) {
        i += 5;
        return Boolean.FALSE;
      }
      if (c == 'n' && s.startsWith("null", i)) {
        i += 4;
        return null;
      }
      return readNumber();
    }

    private Map<String, Object> readObject() {
      Map<String, Object> map = new LinkedHashMap<>();
      i++; // '{'
      skipWs();
      if (i < s.length() && s.charAt(i) == '}') {
        i++;
        return map;
      }
      while (i < s.length()) {
        skipWs();
        if (i >= s.length() || s.charAt(i) != '"') {
          break;
        }
        String key = readString();
        skipWs();
        if (i < s.length() && s.charAt(i) == ':') {
          i++;
        }
        Object val = readValue();
        map.put(key, val);
        skipWs();
        if (i < s.length() && s.charAt(i) == ',') {
          i++;
        } else if (i < s.length() && s.charAt(i) == '}') {
          i++;
          break;
        } else {
          break;
        }
      }
      return map;
    }

    private List<Object> readArray() {
      List<Object> list = new ArrayList<>();
      i++; // '['
      skipWs();
      if (i < s.length() && s.charAt(i) == ']') {
        i++;
        return list;
      }
      while (i < s.length()) {
        list.add(readValue());
        skipWs();
        if (i < s.length() && s.charAt(i) == ',') {
          i++;
        } else if (i < s.length() && s.charAt(i) == ']') {
          i++;
          break;
        } else {
          break;
        }
      }
      return list;
    }

    private String readString() {
      i++; // opening '"'
      StringBuilder sb = new StringBuilder();
      while (i < s.length()) {
        char c = s.charAt(i++);
        if (c == '"') {
          return sb.toString();
        }
        if (c == '\\' && i < s.length()) {
          char esc = s.charAt(i++);
          switch (esc) {
            case '"':
            case '\\':
            case '/':
              sb.append(esc);
              break;
            case 'b':
              sb.append('\b');
              break;
            case 'f':
              sb.append('\f');
              break;
            case 'n':
              sb.append('\n');
              break;
            case 'r':
              sb.append('\r');
              break;
            case 't':
              sb.append('\t');
              break;
            case 'u':
              if (i + 4 <= s.length()) {
                String hex = s.substring(i, i + 4);
                i += 4;
                try {
                  sb.append((char) Integer.parseInt(hex, 16));
                } catch (NumberFormatException ignored) {
                  sb.append('\uFFFD');
                }
              }
              break;
            default:
              sb.append(esc);
              break;
          }
        } else {
          sb.append(c);
        }
      }
      return sb.toString();
    }

    private Double readNumber() {
      int start = i;
      while (i < s.length()) {
        char c = s.charAt(i);
        if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') {
          i++;
        } else {
          break;
        }
      }
      try {
        return Double.parseDouble(s.substring(start, i));
      } catch (NumberFormatException e) {
        return 0.0;
      }
    }

    private void skipWs() {
      while (i < s.length() && Character.isWhitespace(s.charAt(i))) {
        i++;
      }
    }
  }
}
