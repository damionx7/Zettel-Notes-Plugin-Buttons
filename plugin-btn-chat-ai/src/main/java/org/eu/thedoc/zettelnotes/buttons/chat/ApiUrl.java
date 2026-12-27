package org.eu.thedoc.zettelnotes.buttons.chat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import okhttp3.HttpUrl;

/**
 * Base address of an OpenAI-compatible server. Accepts the host alone, an address ending in a version ("/v1"),
 * or the full "/chat/completions" address.
 */
public class ApiUrl {

  public static final String DEFAULT = "https://api.openai.com";
  //OVHcloud AI Endpoints, which needs no key: https://docs.ovhcloud.com/en/guides/public-cloud/ai-machine-learning/ai-endpoints-capabilities
  public static final String FREE = "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1";
  private static final String OPENAI_HOST = "api.openai.com";
  private static final Pattern VERSION_SEGMENT = Pattern.compile("v\\d+\\w*");
  private static final Pattern IPV4 = Pattern.compile("(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})");

  private final HttpUrl mBaseUrl;

  private ApiUrl(HttpUrl baseUrl) {
    mBaseUrl = baseUrl;
  }

  /**
   * @throws IllegalArgumentException with a message for the user, if the address is invalid or not allowed
   */
  @NonNull
  public static ApiUrl parse(@Nullable String input) {
    String url = input == null || input.isBlank() ? DEFAULT : input.trim();
    if (!url.contains("://")) {
      HttpUrl guess = HttpUrl.parse("http://" + url);
      url = (guess != null && isPrivateHost(guess.host()) ? "http://" : "https://") + url;
    }

    HttpUrl parsed = HttpUrl.parse(url);
    if (parsed == null) {
      throw new IllegalArgumentException("API URL is not valid");
    }
    if (!parsed.isHttps() && !isPrivateHost(parsed.host())) {
      throw new IllegalArgumentException("API URL must start with https:// unless the server is on your own network");
    }

    List<String> segments = new ArrayList<>(parsed.pathSegments());
    segments.removeIf(String::isEmpty);
    int size = segments.size();
    if (size >= 2 && segments.get(size - 2).equals("chat") && segments.get(size - 1).equals("completions")) {
      //full address: use it exactly as given
      segments = segments.subList(0, size - 2);
    } else if (segments.stream().noneMatch(s -> VERSION_SEGMENT.matcher(s).matches())) {
      segments.add("v1");
    }

    HttpUrl.Builder builder = parsed.newBuilder().encodedPath("/").query(null).fragment(null);
    for (String segment : segments) {
      builder.addPathSegment(segment);
    }
    return new ApiUrl(builder.build());
  }

  static boolean isPrivateHost(@NonNull String hostName) {
    String host = hostName.toLowerCase(Locale.ROOT);

    if (host.contains(":")) {
      //ipv6: loopback, unique local (fc00::/7), link local (fe80::/10)
      return host.equals("::1") || host.matches("f[cd][0-9a-f]{2}:.*") || host.matches("fe[89ab][0-9a-f]:.*");
    }

    Matcher matcher = IPV4.matcher(host);
    if (matcher.matches()) {
      int a = Integer.parseInt(matcher.group(1));
      int b = Integer.parseInt(matcher.group(2));
      return a == 10 || a == 127
          || (a == 172 && b >= 16 && b <= 31)
          || (a == 192 && b == 168)
          || (a == 169 && b == 254)
          //shared range, used by Tailscale
          || (a == 100 && b >= 64 && b <= 127);
    }

    if (!host.contains(".")) {
      //"localhost" or a computer's name; a bare number is another way to write a public ipv4 address
      return !host.isEmpty() && Character.isLetter(host.charAt(0));
    }
    return host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home.arpa") || host.endsWith(".internal");
  }

  @NonNull
  public String getHost() {
    return mBaseUrl.host();
  }

  /**
   * @return false also for an address that is not valid
   */
  public static boolean isOpenAi(@Nullable String url) {
    try {
      return parse(url).isOpenAi();
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  public boolean isOpenAi() {
    return mBaseUrl.host().equals(OPENAI_HOST);
  }

  public boolean isOvh() {
    return mBaseUrl.host().endsWith(".ai.cloud.ovh.net");
  }

  @NonNull
  public HttpUrl chatCompletions() {
    return mBaseUrl.newBuilder().addPathSegments("chat/completions").build();
  }

  @NonNull
  public HttpUrl models() {
    return mBaseUrl.newBuilder().addPathSegment("models").build();
  }
}
