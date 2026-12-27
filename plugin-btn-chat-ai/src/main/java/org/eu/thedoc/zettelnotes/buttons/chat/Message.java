package org.eu.thedoc.zettelnotes.buttons.chat;

import androidx.annotation.NonNull;

public class Message {

  public static final String ROLE_SYSTEM = "system";
  public static final String ROLE_USER = "user";
  public static final String ROLE_ASSISTANT = "assistant";

  private final String role;
  private String content;

  public Message(@NonNull String role, @NonNull String content) {
    this.role = role;
    this.content = content;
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
}
