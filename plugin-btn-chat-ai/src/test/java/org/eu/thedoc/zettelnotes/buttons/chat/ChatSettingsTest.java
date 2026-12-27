package org.eu.thedoc.zettelnotes.buttons.chat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ChatSettingsTest {

  @Test
  void freeServerOnlyForOpenAiWithoutKey() {
    assertTrue(ChatSettings.isFreeServer(false, ""));
    assertTrue(ChatSettings.isFreeServer(false, "https://api.openai.com/v1"));
    assertFalse(ChatSettings.isFreeServer(true, ""));
  }

  @Test
  void keepsOtherServersWithoutKey() {
    assertFalse(ChatSettings.isFreeServer(false, "http://192.168.1.5:11434"));
    assertFalse(ChatSettings.isFreeServer(false, "https://openrouter.ai/api"));
    assertFalse(ChatSettings.isFreeServer(false, "not a url"));
  }
}
