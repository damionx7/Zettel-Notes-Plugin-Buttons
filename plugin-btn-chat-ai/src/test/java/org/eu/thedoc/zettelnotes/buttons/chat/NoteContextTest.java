package org.eu.thedoc.zettelnotes.buttons.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NoteContextTest {

  @Test
  void capsLongNotes() {
    assertEquals("short", NoteContext.cap("short"));
    assertEquals(NoteContext.MAX_LENGTH, NoteContext.cap("a".repeat(NoteContext.MAX_LENGTH + 5)).length());
  }

  @Test
  void doesNotCutAnEmojiInHalf() {
    String text = "a".repeat(NoteContext.MAX_LENGTH - 1) + "\uD83D\uDE04";
    assertEquals(NoteContext.MAX_LENGTH - 1, NoteContext.cap(text).length());
  }

  @Test
  void keepsSystemPromptAndNote() {
    String prompt = NoteContext.addTo("Be brief.", "todo.md", "Buy milk");
    assertTrue(prompt.startsWith("Be brief."));
    assertTrue(prompt.contains("todo.md"));
    assertTrue(prompt.contains("<note>\nBuy milk\n</note>"));
  }
}
