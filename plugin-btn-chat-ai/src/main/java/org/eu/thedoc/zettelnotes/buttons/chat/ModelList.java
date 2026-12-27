package org.eu.thedoc.zettelnotes.buttons.chat;

import androidx.annotation.NonNull;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class ModelList {

  //https://developers.openai.com/api/docs/deprecations
  public static final String DEFAULT = "gpt-6.2-sol";
  //shown when the server's own list can't be loaded
  public static final List<String> FALLBACK = Collections.unmodifiableList(Arrays.asList(DEFAULT, "gpt-6.1-terra", "gpt-6-luna"));

  //models that were built into the plugin and are being shut down, with OpenAI's named replacements
  private static final Map<String, String> REPLACEMENTS = Map.of("gpt-5.1", DEFAULT, "gpt-5-mini", "gpt-6.1-terra", "gpt-4.1", "gpt-6-luna");

  //OpenAI lists every kind of model; these can't be used for a text chat
  private static final List<String> NOT_CHAT = Arrays.asList("image", "audio", "realtime", "live", "transcribe", "tts", "instruct", "codex",
      "-pro");

  /**
   * @return the model to use instead of one that was built into an older version of the plugin
   */
  @NonNull
  public static String replaceRetired(@NonNull String model) {
    return REPLACEMENTS.getOrDefault(model, model);
  }

  @NonNull
  public static List<String> usable(@NonNull List<String> models, boolean isOpenAi) {
    List<String> list = new ArrayList<>();
    for (String model : models) {
      if (!isOpenAi || isOpenAiChatModel(model)) {
        list.add(model);
      }
    }
    list.sort(String.CASE_INSENSITIVE_ORDER);
    return list;
  }

  private static boolean isOpenAiChatModel(String model) {
    //"ft:" are the user's own fine-tuned models
    return (model.startsWith("gpt-") || model.startsWith("ft:gpt-") || model.matches("o\\d.*"))
        && NOT_CHAT.stream().noneMatch(model::contains);
  }
}
