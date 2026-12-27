package org.eu.thedoc.zettelnotes.buttons.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.eu.thedoc.zettelnotes.buttons.chat.Message.State;
import org.junit.jupiter.api.Test;

class ChatTest {

  private static void add(Chat chat, String text, String reply, State state) {
    chat.getMessages().add(new Message(Message.ROLE_USER, text));
    chat.getMessages().add(new Message(Message.ROLE_ASSISTANT, reply, state));
  }

  @Test
  void keepsChatOverSaveAndLoad() {
    Chat chat = new Chat();
    chat.setNoteName("todo.md");
    add(chat, "Hi", "Hello", State.DONE);
    chat.getMessages().get(1).finish(State.FAILED, "Hel", "HTTP 500");

    Chat loaded = Chat.fromJson(chat.toJson());

    assertEquals(chat.getId(), loaded.getId());
    assertEquals("todo.md", loaded.getNoteName());
    assertEquals(2, loaded.getMessages().size());
    assertEquals(State.FAILED, loaded.getMessages().get(1).getState());
    assertEquals("HTTP 500", loaded.getMessages().get(1).getNotice());
  }

  @Test
  void asksOnlyWhenAnsweredMessagesWouldReachAnotherServer() {
    Chat chat = new Chat();
    assertFalse(chat.isNewServer("a.com"));

    chat.setServer("a.com");
    add(chat, "Hi", "", State.FAILED);
    assertFalse(chat.isNewServer("b.com"));

    add(chat, "Hi", "Hello", State.DONE);
    assertFalse(chat.isNewServer("a.com"));
    assertTrue(chat.isNewServer("b.com"));
    assertFalse(Chat.fromJson(chat.toJson()).isNewServer("a.com"));
  }

  @Test
  void repairsReplyThatWasArriving() {
    Chat chat = new Chat();
    add(chat, "a", "half", State.STREAMING);
    add(chat, "b", "", State.STREAMING);

    Chat loaded = Chat.fromJson(chat.toJson());

    assertEquals(2, loaded.getMessages().size());
    assertEquals(State.DONE, loaded.getMessages().get(1).getState());
  }

  @Test
  void otherJsonGivesNoMessages() {
    assertNull(Chat.fromJson(""));
    assertTrue(Chat.fromJson("{}").getMessages().isEmpty());
    assertNull(Chat.fromJson("[1"));
  }

  @Test
  void titleIsShortAndOnOneLine() {
    Chat chat = new Chat();
    assertEquals("", chat.getTitle());
    add(chat, "First\nline " + "x".repeat(100), "ok", State.DONE);
    assertTrue(chat.getTitle().startsWith("First line x"));
    assertEquals(61, chat.getTitle().length());
  }

  @Test
  void markdownSkipsUnansweredMessages() {
    Chat chat = new Chat();
    add(chat, "Hi", "- one\n- two", State.DONE);
    add(chat, "Lost", "", State.FAILED);
    assertEquals("# Hi\n\n**You**\n\nHi\n\n**AI**\n\n- one\n- two\n", chat.toMarkdown("You", "AI"));
  }
}
