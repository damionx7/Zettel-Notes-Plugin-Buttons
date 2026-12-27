package org.eu.thedoc.zettelnotes.buttons.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class ProfileTemplateTest {

  @Test
  void addressesLeadToChat() {
    assertChat("https://api.openai.com/v1/chat/completions", ProfileTemplate.OPENAI);
    assertChat("https://api.anthropic.com/v1/chat/completions", ProfileTemplate.CLAUDE);
    assertChat("https://generativelanguage.googleapis.com/v1beta/openai/chat/completions", ProfileTemplate.GEMINI);
    assertChat("https://openrouter.ai/api/v1/chat/completions", ProfileTemplate.OPENROUTER);
  }

  private static void assertChat(String expected, ProfileTemplate template) {
    assertEquals(expected, ApiUrl.parse(template.getUrl()).chatCompletions().toString());
  }

  @Test
  void keyPageGoesWithTheServer() {
    assertNotNull(ProfileTemplate.findKeyPage("api.openai.com"));
    assertNull(ProfileTemplate.findKeyPage("http://192.168.1.5:11434"));
    assertNull(ProfileTemplate.findKeyPage(""));
  }
}
