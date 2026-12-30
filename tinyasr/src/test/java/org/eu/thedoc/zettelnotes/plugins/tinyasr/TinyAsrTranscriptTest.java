package org.eu.thedoc.zettelnotes.plugins.tinyasr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class TinyAsrTranscriptTest {

  @Test
  void parsesEmptyAndNull() {
    assertTrue(TinyAsrTranscript.parseEvents(null).isEmpty());
    assertTrue(TinyAsrTranscript.parseEvents("").isEmpty());
    assertTrue(TinyAsrTranscript.parseEvents("[]").isEmpty());
  }

  @Test
  void parsesCommitPartialAndEouEvents() {
    String json = "["
        + "{\"type\":\"commit\",\"words\":["
        + "{\"text\":\"Call\",\"start\":0.1,\"end\":0.3},"
        + "{\"text\":\"the\",\"start\":0.3,\"end\":0.4},"
        + "{\"text\":\"lab\",\"start\":0.4,\"end\":0.7},"
        + "{\"text\":\".\",\"start\":0.7,\"end\":0.7,\"join\":true}"
        + "]},"
        + "{\"type\":\"partial\",\"open\":["
        + "{\"text\":\"Ask\",\"start\":1.0,\"end\":1.2}"
        + "],\"tail\":["
        + "{\"text\":\"about\",\"start\":1.2,\"end\":1.5}"
        + "]},"
        + "{\"type\":\"eou\",\"end_of_sentence\":true}"
        + "]";

    List<TinyAsrTranscript.Event> events = TinyAsrTranscript.parseEvents(json);
    assertEquals(3, events.size());

    TinyAsrTranscript.CommitEvent commit = assertInstanceOf(TinyAsrTranscript.CommitEvent.class, events.get(0));
    assertEquals("Call the lab.", commit.getText());
    assertEquals(4, commit.words.size());
    assertFalse(commit.words.get(0).join);
    assertTrue(commit.words.get(3).join);

    TinyAsrTranscript.PartialEvent partial = assertInstanceOf(TinyAsrTranscript.PartialEvent.class, events.get(1));
    assertEquals("Ask about", partial.getText());

    TinyAsrTranscript.EouEvent eou = assertInstanceOf(TinyAsrTranscript.EouEvent.class, events.get(2));
    assertTrue(eou.endOfSentence);
  }

  @Test
  void parsesUnicodeAndEscapedCharacters() {
    String json = "[{\"type\":\"commit\",\"words\":["
        + "{\"text\":\"\\\"Caf\\u00e9\\\"\",\"start\":0.0,\"end\":0.5},"
        + "{\"text\":\"\\u0928\\u092e\\u0938\\u094d\\u0924\\u0947\",\"start\":0.5,\"end\":1.0}"
        + "]}]";

    List<TinyAsrTranscript.Event> events = TinyAsrTranscript.parseEvents(json);
    TinyAsrTranscript.CommitEvent commit = assertInstanceOf(TinyAsrTranscript.CommitEvent.class, events.get(0));
    assertEquals("\"Café\" नमस्ते", commit.getText());
  }

  @Test
  void joinWordsRespectsJoinFlagAndWhitespace() {
    List<TinyAsrTranscript.Word> words = Arrays.asList(
        new TinyAsrTranscript.Word("Hello", 0.0, 0.2, false),
        new TinyAsrTranscript.Word(",", 0.2, 0.2, true),
        new TinyAsrTranscript.Word("world", 0.3, 0.6, false),
        new TinyAsrTranscript.Word("!", 0.6, 0.6, true));
    assertEquals("Hello, world!", TinyAsrTranscript.joinWords(words));
  }

  @Test
  void appendCommittedPreservesUserEdits() {
    String edited = "Call the main lab tomorrow.";
    String result = TinyAsrTranscript.appendCommitted(edited, "Ask about the second sample.");
    assertEquals("Call the main lab tomorrow. Ask about the second sample.", result);

    assertEquals("First sentence.", TinyAsrTranscript.appendCommitted("", "First sentence."));
    assertEquals("Hello\nWorld.", TinyAsrTranscript.appendCommitted("Hello\n", "World."));
    assertEquals("Wait...", TinyAsrTranscript.appendCommitted("Wait", "..."));
  }

  @Test
  void appendCommittedHonorsFirstWordJoinFlag() {
    List<TinyAsrTranscript.Word> suffix = Arrays.asList(
        new TinyAsrTranscript.Word(".", 0.1, 0.1, true),
        new TinyAsrTranscript.Word("Next", 0.2, 0.4, false));
    assertEquals("Edited line. Next", TinyAsrTranscript.appendCommitted("Edited line", suffix));
  }
}
