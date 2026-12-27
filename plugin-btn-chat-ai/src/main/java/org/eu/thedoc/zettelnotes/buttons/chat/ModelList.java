package org.eu.thedoc.zettelnotes.buttons.chat;

import androidx.annotation.NonNull;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ModelList {

  //https://developers.openai.com/api/docs/deprecations
  public static final String DEFAULT = "gpt-6.2-sol";
  private static final List<String> FALLBACK = Collections.unmodifiableList(Arrays.asList(DEFAULT, "gpt-6.1-terra", "gpt-6-luna"));

  //the server picks its newest Qwen model that can take a long note, so this name stays valid when a model is retired:
  //https://docs.ovhcloud.com/en/guides/public-cloud/ai-machine-learning/ai-endpoints-virtual-models
  public static final String FREE_DEFAULT = "qwen@latest?context_size>100000";
  private static final List<String> FREE_FALLBACK = Collections.unmodifiableList(
      Arrays.asList(FREE_DEFAULT, "Qwen3.8-27B", "gemma-4-26b-a4b", "gpt-oss-120b"));

  //models that were built into the plugin and are being shut down, with OpenAI's named replacements
  private static final Map<String, String> REPLACEMENTS = Map.of("gpt-5.1", DEFAULT, "gpt-5-mini", "gpt-6.1-terra", "gpt-4.1", "gpt-6-luna");

  //OpenAI lists every kind of model; these can't be used for a text chat
  private static final List<String> NOT_CHAT = Arrays.asList("image", "audio", "realtime", "live", "transcribe", "tts", "instruct", "codex",
      "-pro");
  private static final List<String> NOT_CHAT_OVH = Arrays.asList("whisper", "solaria", "stable-diffusion", "embedding", "bge-", "tts",
      "guard", "clef");

  /**
   * @return names to offer when the server's own list can't be loaded, empty if none are known for this server
   */
  @NonNull
  public static List<String> getFallback(@NonNull Profile profile) {
    if (profile.isFree()) {
      return FREE_FALLBACK;
    }
    return !profile.getUrl().isBlank() && ApiUrl.isOpenAi(profile.getUrl()) ? FALLBACK : Collections.emptyList();
  }

  /**
   * @return the model to use instead of one that was built into an older version of the plugin
   */
  @NonNull
  public static String replaceRetired(@NonNull String model) {
    return REPLACEMENTS.getOrDefault(model, model);
  }

  @NonNull
  public static List<String> usable(@NonNull List<String> models, @NonNull ApiUrl server) {
    List<String> list = new ArrayList<>();
    for (String model : models) {
      if (isChatModel(model, server)) {
        list.add(model);
      }
    }
    list.sort(String.CASE_INSENSITIVE_ORDER);
    return list;
  }

  private static boolean isChatModel(String model, ApiUrl server) {
    if (server.isOpenAi()) {
      return isOpenAiChatModel(model);
    }
    String name = model.toLowerCase(Locale.ROOT);
    return !server.isOvh() || NOT_CHAT_OVH.stream().noneMatch(name::contains);
  }

  private static boolean isOpenAiChatModel(String model) {
    //"ft:" are the user's own fine-tuned models
    return (model.startsWith("gpt-") || model.startsWith("ft:gpt-") || model.matches("o\\d.*"))
        && NOT_CHAT.stream().noneMatch(model::contains);
  }
}
