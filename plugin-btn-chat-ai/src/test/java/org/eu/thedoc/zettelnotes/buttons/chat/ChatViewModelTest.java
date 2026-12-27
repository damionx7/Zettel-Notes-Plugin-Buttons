package org.eu.thedoc.zettelnotes.buttons.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Collectors;
import org.eu.thedoc.zettelnotes.buttons.chat.Message.State;
import org.junit.jupiter.api.Test;

class ChatViewModelTest {

  @Test
  void requestSkipsFailedPairs() {
    List<Message> history = List.of(
        new Message(Message.ROLE_USER, "a"), new Message(Message.ROLE_ASSISTANT, "A"),
        new Message(Message.ROLE_USER, "b"), new Message(Message.ROLE_ASSISTANT, "half", State.FAILED),
        new Message(Message.ROLE_USER, "c"), new Message(Message.ROLE_ASSISTANT, "C"));

    List<String> request = ChatViewModel
        .buildRequest("sys", history, "d")
        .stream()
        .map(m -> m.getRole() + ":" + m.getContent())
        .collect(Collectors.toList());

    assertEquals(List.of("system:sys", "user:a", "assistant:A", "user:c", "assistant:C", "user:d"), request);
  }
}
