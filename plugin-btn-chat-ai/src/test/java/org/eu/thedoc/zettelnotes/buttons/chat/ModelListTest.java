package org.eu.thedoc.zettelnotes.buttons.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class ModelListTest {

  @Test
  void replacesOnlyRetiredModels() {
    assertEquals("gpt-6.2-sol", ModelList.replaceRetired("gpt-5.1"));
    assertEquals("gpt-6.1-terra", ModelList.replaceRetired("gpt-5-mini"));
    assertEquals("gpt-6-luna", ModelList.replaceRetired("gpt-4.1"));
    assertEquals("llama3", ModelList.replaceRetired("llama3"));
    assertEquals("", ModelList.replaceRetired(""));
  }

  @Test
  void hidesOpenAiModelsThatCannotChat() {
    List<String> models = List.of("gpt-6.2-sol", "gpt-image-2", "text-embedding-3-small", "gpt-6-luna");
    assertEquals(List.of("gpt-6-luna", "gpt-6.2-sol"), ModelList.usable(models, ApiUrl.parse(ApiUrl.DEFAULT)));
    assertEquals(4, ModelList.usable(models, ApiUrl.parse("https://example.com")).size());
  }

  @Test
  void hidesOvhModelsThatCannotChat() {
    List<String> models = List.of("whisper-large-v3", "Qwen3-Embedding-8B", "Qwen3Guard-Gen-8B", "nvr-tts-en-us", "bge-m3", "gpt-oss-120b",
        "Qwen3.8-27B");
    assertEquals(List.of("gpt-oss-120b", "Qwen3.8-27B"), ModelList.usable(models, ApiUrl.parse(ApiUrl.FREE)));
  }
}
