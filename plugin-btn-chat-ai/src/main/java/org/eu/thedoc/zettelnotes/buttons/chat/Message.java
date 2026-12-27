package org.eu.thedoc.zettelnotes.buttons.chat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public class Message {

  public static final String ROLE_SYSTEM = "system";
  public static final String ROLE_USER = "user";
  public static final String ROLE_ASSISTANT = "assistant";

  private final String role;
  private String content;
  private State state;
  //error or hint shown under the text
  private String notice;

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
    DONE, STREAMING, FAILED
  }
}
