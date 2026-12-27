package org.eu.thedoc.zettelnotes.buttons.chat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Client for OpenAI-compatible servers: streamed chat replies and the model list. Its methods block, so call them off
 * the main thread. Cancel a request with {@link Call#cancel()}.
 */
public class ChatClient {

  private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
  private static final int MAX_ERROR_LENGTH = 300;

  //redirects are off: following one could send notes and the key to an address the user did not enter
  private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
      .connectTimeout(30, TimeUnit.SECONDS)
      .writeTimeout(60, TimeUnit.SECONDS)
      //slow models can think for a while before the first word
      .readTimeout(3, TimeUnit.MINUTES)
      .followRedirects(false)
      .followSslRedirects(false)
      .build();

  private final ApiUrl mApiUrl;
  private final String mApiKey;

  public ChatClient(@NonNull ApiUrl apiUrl, @Nullable String apiKey) {
    mApiUrl = apiUrl;
    mApiKey = apiKey == null ? "" : apiKey.trim();
  }

  @NonNull
  public String getHost() {
    return mApiUrl.getHost();
  }

  /**
   * Reads a streamed reply, passing each piece of text to the listener.
   *
   * @return false if the reply stopped before the server marked it as finished
   */
  static boolean readReply(@NonNull Reader source, @NonNull TextListener listener) throws IOException {
    BufferedReader reader = new BufferedReader(source);
    boolean finished = false;
    String line;
    while ((line = reader.readLine()) != null) {
      if (line.startsWith("{")) {
        //server ignored "stream" and sent the whole reply as one json
        StringBuilder json = new StringBuilder(line);
        while ((line = reader.readLine()) != null) {
          json.append('\n').append(line);
        }
        readChunk(json.toString(), "message", listener);
        return true;
      }
      if (!line.startsWith("data:")) {
        continue;
      }
      String data = line.substring("data:".length()).trim();
      if (data.equals("[DONE]")) {
        return true;
      }
      if (!data.isEmpty()) {
        finished |= readChunk(data, "delta", listener);
      }
    }
    return finished;
  }

  /**
   * @return true if this chunk is marked as the last one with text
   */
  private static boolean readChunk(String json, String messageKey, TextListener listener) throws IOException {
    JsonObject root = asObject(parse(json));
    if (root == null) {
      throw new IOException("Unexpected reply from server");
    }
    if (isPresent(root.get("error"))) {
      throw new IOException(getErrorMessage(json, "Server error"));
    }
    //the last chunk may hold only token counts, with no choices
    JsonElement choices = root.get("choices");
    if (choices == null || !choices.isJsonArray() || choices.getAsJsonArray().isEmpty()) {
      return false;
    }
    JsonObject choice = asObject(choices.getAsJsonArray().get(0));
    if (choice == null) {
      return false;
    }
    JsonObject message = asObject(choice.get(messageKey));
    String text = message == null ? null : asString(message.get("content"));
    if (text != null && !text.isEmpty()) {
      listener.onText(text);
    }
    return isPresent(choice.get("finish_reason"));
  }

  /**
   * Finds the server's own message in an error body. Servers use {"error":{"message":""}}, {"error":""},
   * {"message":""}, {"detail":""}, or a list with one of them.
   */
  @NonNull
  static String getErrorMessage(@Nullable String body, @NonNull String fallback) {
    if (body == null || body.isBlank()) {
      return fallback;
    }
    try {
      JsonElement element = parse(body);
      if (element.isJsonArray() && !element.getAsJsonArray().isEmpty()) {
        element = element.getAsJsonArray().get(0);
      }
      JsonObject root = asObject(element);
      if (root != null) {
        JsonObject error = asObject(root.get("error"));
        String[] candidates = {error == null ? null : asString(error.get("message")), asString(root.get("error")),
            asString(root.get("message")), asString(root.get("detail"))};
        for (String candidate : candidates) {
          if (candidate != null && !candidate.isBlank()) {
            return fallback + ": " + candidate;
          }
        }
      }
    } catch (IOException e) {
      //not json, for example a proxy's html page
      return fallback;
    }
    return fallback + ": " + (body.length() > MAX_ERROR_LENGTH ? body.substring(0, MAX_ERROR_LENGTH) : body);
  }

  @NonNull
  static List<String> parseModels(@NonNull String json) throws IOException {
    JsonElement element = parse(json);
    JsonObject root = asObject(element);
    JsonElement data = root == null ? element : root.get("data");
    if (data == null || !data.isJsonArray()) {
      throw new IOException("Server sent no model list");
    }
    List<String> models = new ArrayList<>();
    for (JsonElement item : data.getAsJsonArray()) {
      JsonObject model = asObject(item);
      String id = model == null ? null : asString(model.get("id"));
      if (id != null && !id.isBlank()) {
        models.add(id);
      }
    }
    return models;
  }

  private static JsonElement parse(String json) throws IOException {
    try {
      return JsonParser.parseString(json);
    } catch (JsonParseException e) {
      throw new IOException("Unexpected reply from server", e);
    }
  }

  private static boolean isPresent(@Nullable JsonElement element) {
    return element != null && !element.isJsonNull();
  }

  @Nullable
  private static JsonObject asObject(@Nullable JsonElement element) {
    return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
  }

  @Nullable
  private static String asString(@Nullable JsonElement element) {
    return element != null && element.isJsonPrimitive() ? element.getAsString() : null;
  }

  @NonNull
  public Call newChatCall(@NonNull String model, @NonNull List<Message> messages) {
    JsonArray array = new JsonArray();
    for (Message message : messages) {
      JsonObject object = new JsonObject();
      object.addProperty("role", message.getRole());
      object.addProperty("content", message.getContent());
      array.add(object);
    }
    JsonObject body = new JsonObject();
    body.addProperty("model", model);
    body.addProperty("stream", true);
    body.add("messages", array);

    return newCall(newRequest(mApiUrl.chatCompletions()).post(RequestBody.create(new Gson().toJson(body), JSON)));
  }

  /**
   * @return false if the reply stopped before the server marked it as finished
   */
  public boolean readChat(@NonNull Call call, @NonNull TextListener listener) throws IOException {
    try (Response response = call.execute()) {
      throwIfFailed(response);
      return readReply(response.body().charStream(), listener);
    }
  }

  @NonNull
  public List<String> listModels() throws IOException {
    try (Response response = newCall(newRequest(mApiUrl.models())).execute()) {
      throwIfFailed(response);
      return ModelList.usable(parseModels(response.body().string()), mApiUrl);
    }
  }

  private Request.Builder newRequest(HttpUrl url) {
    Request.Builder builder = new Request.Builder().url(url);
    if (!mApiKey.isEmpty()) {
      builder.header("Authorization", "Bearer " + mApiKey);
    }
    return builder;
  }

  private Call newCall(Request.Builder builder) {
    return CLIENT.newCall(builder.build());
  }

  private void throwIfFailed(Response response) throws IOException {
    if (!response.isSuccessful()) {
      throw new HttpException(response.code(), getErrorMessage(response.body().string(), "HTTP " + response.code()));
    }
  }

  /**
   * The server refused the request. The message holds the server's own words.
   */
  public static class HttpException
      extends IOException {

    private final int mCode;

    HttpException(int code, String message) {
      super(message);
      mCode = code;
    }

    public int getCode() {
      return mCode;
    }
  }

  public interface TextListener {

    void onText(@NonNull String text);
  }
}
