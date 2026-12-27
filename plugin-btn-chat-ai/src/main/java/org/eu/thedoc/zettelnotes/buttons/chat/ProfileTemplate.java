package org.eu.thedoc.zettelnotes.buttons.chat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

/**
 * Providers offered when adding a profile, so that the user does not have to look up the address.
 */
public enum ProfileTemplate {
  OPENAI(R.string.template_openai, ApiUrl.DEFAULT, "https://platform.openai.com/account/api-keys"),
  //https://platform.claude.com/docs/en/cli-sdks-libraries/libraries/openai-sdk
  CLAUDE(R.string.template_claude, "https://api.anthropic.com/v1", "https://platform.claude.com/keys/api-keys"),
  //https://ai.google.dev/gemini-api/docs/openai
  GEMINI(R.string.template_gemini, "https://generativelanguage.googleapis.com/v1beta/openai", "https://aistudio.google.com/apikey"),
  //https://openrouter.ai/docs/quickstart
  OPENROUTER(R.string.template_openrouter, "https://openrouter.ai/api/v1", "https://openrouter.ai/settings/keys"),
  LOCAL(R.string.template_local, "", null),
  OTHER(R.string.template_other, "", null);

  @StringRes
  private final int mName;
  private final String mUrl;
  private final String mKeyPage;

  ProfileTemplate(@StringRes int name, String url, String keyPage) {
    mName = name;
    mUrl = url;
    mKeyPage = keyPage;
  }

  /**
   * @return the page where the user gets a key for this server, or null if it is not known
   */
  @Nullable
  public static String findKeyPage(@NonNull String url) {
    if (url.isBlank()) {
      return null;
    }
    String host;
    try {
      host = ApiUrl.parse(url).getHost();
    } catch (IllegalArgumentException e) {
      return null;
    }
    for (ProfileTemplate template : values()) {
      if (template.mKeyPage != null && ApiUrl.parse(template.mUrl).getHost().equals(host)) {
        return template.mKeyPage;
      }
    }
    return null;
  }

  @StringRes
  public int getName() {
    return mName;
  }

  @NonNull
  public String getUrl() {
    return mUrl;
  }
}
