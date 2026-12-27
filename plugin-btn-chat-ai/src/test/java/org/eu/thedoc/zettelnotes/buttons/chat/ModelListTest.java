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
  void hidesModelsThatCannotChatOnOpenAiOnly() {
    List<String> models = List.of("gpt-6.2-sol", "gpt-image-2", "text-embedding-3-small", "gpt-6-luna");
    assertEquals(List.of("gpt-6-luna", "gpt-6.2-sol"), ModelList.usable(models, true));
    assertEquals(4, ModelList.usable(models, false).size());
  }
}
