package org.eu.thedoc.zettelnotes.buttons.chat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.eu.thedoc.zettelnotes.buttons.chat.Message.State;

/**
 * A saved chat. Holds the name of the note it was about, never the note's text.
 */
public class Chat {

  private static final int MAX_TITLE_LENGTH = 60;

  @SerializedName("id")
  private final String id;
  @SerializedName("messages")
  private final List<Message> messages;
  @SerializedName("noteName")
  private String noteName;
  @SerializedName("server")
  private String server;

  //also used by Gson
  public Chat() {
    this(UUID.randomUUID().toString(), new ArrayList<>(), null, null);
  }

  private Chat(String id, List<Message> messages, String noteName, String server) {
    this.id = id;
    this.messages = messages;
    this.noteName = noteName;
    this.server = server;
  }

  /**
   * @return null if this is not a saved chat
   */
  @Nullable
  public static Chat fromJson(@NonNull String json) {
    Chat chat;
    try {
      chat = new Gson().fromJson(json, Chat.class);
    } catch (JsonParseException e) {
      return null;
    }
    if (chat == null || chat.id == null || chat.messages == null) {
      return null;
    }
    List<Message> messages = new ArrayList<>();
    for (int i = 0; i + 1 < chat.messages.size(); i += 2) {
      Message reply = chat.messages.get(i + 1);
      if (reply.getState() == State.STREAMING) {
        //the app was closed while the reply was arriving
        if (reply.getContent().isEmpty()) {
          continue;
        }
        reply.finish(State.DONE, reply.getContent(), null);
      }
      messages.add(chat.messages.get(i));
      messages.add(reply);
    }
    return new Chat(chat.id, messages, chat.noteName, chat.server);
  }

  @NonNull
  public String toJson() {
    return new Gson().toJson(this);
  }

  @NonNull
  public String getId() {
    return id;
  }

  @NonNull
  public List<Message> getMessages() {
    return messages;
  }

  @Nullable
  public String getNoteName() {
    return noteName;
  }

  public void setNoteName(@Nullable String noteName) {
    this.noteName = noteName;
  }

  /**
   * @param host where the messages go from now on
   */
  public void setServer(@NonNull String host) {
    server = host;
  }

  /**
   * @return true if going on with this chat would show the host earlier messages that went to another one
   */
  public boolean isNewServer(@NonNull String host) {
    //a chat with failed replies only has nothing to send again
    return !host.equals(server) && messages.stream().anyMatch(m -> m.getRole().equals(Message.ROLE_ASSISTANT) && m.getState() == State.DONE);
  }

  @NonNull
  public String getTitle() {
    if (messages.isEmpty()) {
      return "";
    }
    String title = messages.get(0).getContent().trim().replaceAll("\\s+", " ");
    return title.length() <= MAX_TITLE_LENGTH ? title : title.substring(0, MAX_TITLE_LENGTH).trim() + "…";
  }

  @NonNull
  public String toMarkdown(@NonNull String userLabel, @NonNull String assistantLabel) {
    StringBuilder builder = new StringBuilder("# ").append(getTitle()).append('\n');
    for (int i = 0; i + 1 < messages.size(); i += 2) {
      Message reply = messages.get(i + 1);
      if (!reply.getContent().isEmpty()) {
        append(builder, userLabel, messages.get(i));
        append(builder, assistantLabel, reply);
      }
    }
    return builder.toString();
  }

  private static void append(StringBuilder builder, String label, Message message) {
    //on its own line, so that a list or heading at the start of the text still works
    builder.append("\n**").append(label).append("**\n\n").append(message.getContent().trim()).append('\n');
  }
}
