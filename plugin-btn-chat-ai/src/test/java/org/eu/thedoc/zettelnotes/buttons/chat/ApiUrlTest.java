package org.eu.thedoc.zettelnotes.buttons.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ApiUrlTest {

  @ParameterizedTest
  @CsvSource({
      "https://api.openai.com, https://api.openai.com/v1/chat/completions",
      "https://api.openai.com/, https://api.openai.com/v1/chat/completions",
      "api.openai.com, https://api.openai.com/v1/chat/completions",
      "https://api.openai.com/v1/, https://api.openai.com/v1/chat/completions",
      "https://api.openai.com/v1/chat/completions, https://api.openai.com/v1/chat/completions",
      "https://openrouter.ai/api, https://openrouter.ai/api/v1/chat/completions",
      "https://generativelanguage.googleapis.com/v1beta/openai, https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
      "https://example.com/chat/completions, https://example.com/chat/completions",
      "192.168.1.5:11434, http://192.168.1.5:11434/v1/chat/completions"})
  void acceptsEveryForm(String input, String expected) {
    assertEquals(expected, ApiUrl.parse(input).chatCompletions().toString());
  }

  @Test
  void blankIsOpenAi() {
    assertTrue(ApiUrl.parse(" ").isOpenAi());
    assertEquals("https://api.openai.com/v1/models", ApiUrl.parse(null).models().toString());
  }

  @ParameterizedTest
  @ValueSource(strings = {"http://api.openai.com", "http://8.8.8.8", "http://10.example.com", "http://172.32.0.1", "http://100.128.0.1",
      "ftp://192.168.1.5", "https://"})
  void refusesPublicHttpAndInvalid(String input) {
    assertThrows(IllegalArgumentException.class, () -> ApiUrl.parse(input));
  }

  @ParameterizedTest
  @ValueSource(strings = {"localhost", "my-pc", "nas.local", "10.0.0.2", "172.16.0.1", "192.168.0.1", "100.100.1.1", "::1", "fd00::1",
      "fe80::1"})
  void privateHosts(String host) {
    assertTrue(ApiUrl.isPrivateHost(host));
  }

  @ParameterizedTest
  @ValueSource(strings = {"example.com", "134744072", "local.example.com", "2001:4860:4860::8888"})
  void publicHosts(String host) {
    assertFalse(ApiUrl.isPrivateHost(host));
  }
}
