package org.eu.thedoc.zettelnotes.buttons.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChatClientTest {

  private final StringBuilder mText = new StringBuilder();

  private boolean read(String reply) throws IOException {
    return ChatClient.readReply(new StringReader(reply), mText::append);
  }

  @Test
  void readsStreamWithoutRole() throws IOException {
    assertTrue(read("""
        : comment

        data: {"choices":[{"delta":{"content":"Hel"}}]}

        data:{"choices":[{"delta":{"content":"lo"},"finish_reason":null}]}

        data: {"choices":[{"delta":{},"finish_reason":"stop"}]}

        data: {"choices":[],"usage":{"total_tokens":3}}

        data: [DONE]
        """));
    assertEquals("Hello", mText.toString());
  }

  @Test
  void reportsEarlyEnd() throws IOException {
    assertFalse(read("data: {\"choices\":[{\"delta\":{\"role\":\"assistant\",\"content\":\"Hel\"}}]}\n\n"));
    assertEquals("Hel", mText.toString());
  }

  @Test
  void finishReasonIsEnoughWithoutDone() throws IOException {
    assertTrue(read("data: {\"choices\":[{\"delta\":{\"content\":\"Hi\"},\"finish_reason\":\"stop\"}]}\n\n"));
  }

  @Test
  void readsReplyThatIsNotStreamed() throws IOException {
    assertTrue(read("{\n\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"Hi\"}}]\n}"));
    assertEquals("Hi", mText.toString());
  }

  @Test
  void errorInsideStreamKeepsServerMessage() {
    IOException e = assertThrows(IOException.class, () -> read("data: {\"error\":{\"message\":\"Overloaded\"}}\n\n"));
    assertEquals("Server error: Overloaded", e.getMessage());
  }

  @Test
  void errorBodies() {
    assertEquals("HTTP 401: Bad key", ChatClient.getErrorMessage("{\"error\":{\"message\":\"Bad key\"}}", "HTTP 401"));
    assertEquals("HTTP 404: no model", ChatClient.getErrorMessage("{\"error\":\"no model\"}", "HTTP 404"));
    assertEquals("HTTP 400: Bad", ChatClient.getErrorMessage("[{\"error\":{\"message\":\"Bad\"}}]", "HTTP 400"));
    assertEquals("HTTP 422: x", ChatClient.getErrorMessage("{\"detail\":\"x\"}", "HTTP 422"));
    assertEquals("HTTP 502", ChatClient.getErrorMessage("<html><body>Bad gateway</body></html>", "HTTP 502"));
    assertEquals("HTTP 500", ChatClient.getErrorMessage("", "HTTP 500"));
  }

  @Test
  void parsesModels() throws IOException {
    assertEquals(List.of("b", "a"), ChatClient.parseModels("{\"data\":[{\"id\":\"b\"},{\"id\":\"a\"},{}]}"));
    assertThrows(IOException.class, () -> ChatClient.parseModels("{}"));
  }
}
