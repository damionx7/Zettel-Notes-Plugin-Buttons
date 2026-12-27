package org.eu.thedoc.zettelnotes.buttons.chat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.gson.annotations.SerializedName;

public class Message {

  public static final String ROLE_SYSTEM = "system";
  public static final String ROLE_USER = "user";
  public static final String ROLE_ASSISTANT = "assistant";

  @SerializedName("role")
  private final String role;
  @SerializedName("content")
  private String content;
  @SerializedName("state")
  private State state;
  //error or hint shown under the text
  @SerializedName("notice")
  private String notice;

  //for Gson
  private Message() {
    this(ROLE_USER, "");
  }

  public Message(@NonNull String role, @NonNull String content) {
    this(role, content, State.DONE);
  }

  public Message(@NonNull String role, @NonNull String content, @NonNull State state) {
    this.role = role;
    this.content = content;
    this.state = state;
  }

  @NonNull
  public String getRole() {
    return role;
  }

  @NonNull
  public String getContent() {
    return content;
  }

  public void setContent(@NonNull String content) {
    this.content = content;
  }

  @NonNull
  public State getState() {
    return state;
  }

  @Nullable
  public String getNotice() {
    return notice;
  }

  public void finish(@NonNull State state, @NonNull String content, @Nullable String notice) {
    this.state = state;
    this.content = content;
    this.notice = notice;
  }

  public enum State {
    @SerializedName("done") DONE,
    @SerializedName("streaming") STREAMING,
    @SerializedName("failed") FAILED
  }
}
