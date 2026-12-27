package org.eu.thedoc.zettelnotes.buttons.chat;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import okhttp3.Call;
import org.eu.thedoc.zettelnotes.buttons.chat.Message.State;
import org.eu.thedoc.zettelnotes.plugins.base.utils.AppExecutor;

/**
 * Holds the chat and receives replies, so that both survive rotation. Use it on the main thread only.
 */
public class ChatViewModel
    extends AndroidViewModel {

  private static final String TAG = "ChatViewModel";
  private static final long UPDATE_INTERVAL_MS = 100;

  private final AppExecutor mAppExecutor = AppExecutor.getInstance();
  private final Handler mHandler = new Handler(Looper.getMainLooper());
  private final ChatSettings mChatSettings;
  private final ChatStore mChatStore;
  private final MutableLiveData<List<Message>> mMessagesLiveData = new MutableLiveData<>(Collections.emptyList());
  private Chat mChat = new Chat();
  private final MutableLiveData<String> mUnsentText = new MutableLiveData<>();
  //the request being answered, if any
  private Call mCall;
  //off each time the chat opens, so that a note is never sent by accident
  private boolean mIncludeNote;

  public ChatViewModel(@NonNull Application application) {
    super(application);
    mChatSettings = new ChatSettings(application);
    mChatStore = new ChatStore(application);
    if (mChatSettings.isSaveChats()) {
      mChatStore.loadLatest(chat -> {
        //unless the user was faster
        if (chat != null && mChat.getMessages().isEmpty()) {
          mChat = chat;
          notifyChanged();
        }
      });
    }
  }

  /**
   * What the server gets: the system prompt, the earlier messages that were answered, and the new text.
   */
  @NonNull
  static List<Message> buildRequest(@NonNull String systemPrompt, @NonNull List<Message> history, @NonNull String text) {
    List<Message> request = new ArrayList<>();
    request.add(new Message(Message.ROLE_SYSTEM, systemPrompt));
    //the chat is made of pairs: a message and its reply
    for (int i = 0; i + 1 < history.size(); i += 2) {
      if (history.get(i + 1).getState() == State.DONE) {
        request.add(history.get(i));
        request.add(history.get(i + 1));
      }
    }
    request.add(new Message(Message.ROLE_USER, text));
    return request;
  }

  /**
   * Sent again after every change.
   */
  @NonNull
  public LiveData<List<Message>> getMessages() {
    return mMessagesLiveData;
  }

  /**
   * Text of a message that was not answered, to put back in the text field.
   */
  @NonNull
  public LiveData<String> getUnsentText() {
    return mUnsentText;
  }

  public void clearUnsentText() {
    mUnsentText.setValue(null);
  }

  public boolean isStreaming() {
    return mCall != null;
  }

  @NonNull
  public Chat getChat() {
    return mChat;
  }

  /**
   * Starts an empty chat, or goes on with a saved one.
   */
  public void openChat(@NonNull Chat chat) {
    endReplyNow();
    mChat = chat;
    notifyChanged();
  }

  public void loadChats(@NonNull ChatStore.Listener<List<Chat>> listener) {
    mChatStore.loadAll(listener);
  }

  public void deleteChat(@NonNull Chat chat) {
    if (chat.getId().equals(mChat.getId())) {
      openChat(new Chat());
    }
    mChatStore.delete(chat.getId());
  }

  public void deleteAllChats() {
    openChat(new Chat());
    mChatStore.deleteAll();
  }

  public boolean isNoteIncluded() {
    return mIncludeNote;
  }

  public void setNoteIncluded(boolean included) {
    mIncludeNote = included;
  }

  /**
   * @return true if the next message would send earlier ones to a server that has not seen them
   * @throws IllegalArgumentException with a message for the user, if the profile can't be used
   */
  public boolean isNewServer() {
    return !mChatSettings.isSingleMessage() && mChat.isNewServer(mChatSettings.newClient(mChatSettings.getProfile()).getHost());
  }

  /**
   * @param noteName name of the current note
   * @param noteText its text, or null without one. Sent only if {@link #isNoteIncluded()}
   * @throws IllegalArgumentException with a message for the user, if the settings can't be used
   */
  public void send(@NonNull String text, @Nullable String noteName, @Nullable String noteText) {
    if (isStreaming()) {
      return;
    }
    Profile profile = mChatSettings.getProfile();
    ChatClient client = mChatSettings.newClient(profile);
    if (profile.getModel().isEmpty()) {
      throw new IllegalArgumentException(getApplication().getString(R.string.profile_error_no_model, profile.getName()));
    }
    List<Message> history = mChatSettings.isSingleMessage() ? Collections.emptyList() : mChat.getMessages();
    String systemPrompt = mChatSettings.getSystemPrompt();
    if (mIncludeNote && noteText != null) {
      systemPrompt = NoteContext.addTo(systemPrompt, noteName == null ? "" : noteName, noteText);
    }
    Call call = client.newChatCall(profile.getModel(), buildRequest(systemPrompt, history, text));

    Message reply = new Message(Message.ROLE_ASSISTANT, "", State.STREAMING);
    mChat.getMessages().add(new Message(Message.ROLE_USER, text));
    mChat.getMessages().add(reply);
    if (noteName != null && !noteName.isBlank()) {
      mChat.setNoteName(noteName);
    }
    mChat.setServer(client.getHost());
    mCall = call;
    save();
    notifyChanged();

    mAppExecutor.networkIO().execute(() -> receive(client, call, reply, profile.isFree()));
  }

  public void stop() {
    if (mCall != null) {
      mCall.cancel();
    }
  }

  /**
   * Stops without waiting for the request to end, keeping what has arrived in the chat.
   */
  private void endReplyNow() {
    if (mCall == null) {
      return;
    }
    mCall.cancel();
    mCall = null;

    List<Message> messages = mChat.getMessages();
    Message reply = messages.get(messages.size() - 1);
    if (reply.getContent().isEmpty()) {
      removeLastPair();
    } else {
      reply.finish(State.DONE, reply.getContent(), null);
    }
    save();
  }

  private void removeLastPair() {
    List<Message> messages = mChat.getMessages();
    messages.remove(messages.size() - 1);
    messages.remove(messages.size() - 1);
  }

  private void save() {
    if (!mChatSettings.isSaveChats()) {
      return;
    }
    if (mChat.getMessages().isEmpty()) {
      mChatStore.delete(mChat.getId());
    } else {
      mChatStore.save(mChat);
    }
  }

  private void receive(ChatClient client, Call call, Message reply, boolean free) {
    //thread safe: written here, read on the main thread
    StringBuffer content = new StringBuffer();
    AtomicBoolean updatePending = new AtomicBoolean();
    String notice = null;
    State state = State.DONE;
    try {
      boolean finished = client.readChat(call, text -> {
        content.append(text);
        //a few screen updates a second, however fast the text arrives: each one formats the whole reply again
        if (updatePending.compareAndSet(false, true)) {
          mHandler.postDelayed(() -> {
            updatePending.set(false);
            if (reply.getState() == State.STREAMING) {
              reply.setContent(content.toString());
              notifyChanged();
            }
          }, UPDATE_INTERVAL_MS);
        }
      });
      if (content.length() == 0) {
        throw new IOException(getApplication().getString(R.string.chat_reply_empty));
      }
      if (!finished) {
        notice = getApplication().getString(R.string.chat_reply_incomplete);
      }
    } catch (Exception e) {
      if (!call.isCanceled()) {
        Log.w(TAG, "Request failed", e);
        state = State.FAILED;
        notice = e.getMessage() == null ? e.toString() : e.getMessage();
        if (free && e instanceof ChatClient.HttpException) {
          notice = describeFreeServerError(((ChatClient.HttpException) e).getCode(), notice);
        }
      }
    }
    State finalState = state;
    String finalNotice = notice;
    mAppExecutor.mainThread().execute(() -> onReplyEnded(call, reply, finalState, content.toString(), finalNotice));
  }

  private String describeFreeServerError(int code, String message) {
    switch (code) {
      case 429:
        return getApplication().getString(R.string.free_server_limit);
      case 401:
      case 403:
      case 404:
        //free access has ended, or the model is gone
        return getApplication().getString(R.string.free_server_unavailable, message);
      default:
        return message;
    }
  }

  private void onReplyEnded(Call call, Message reply, State state, String content, @Nullable String notice) {
    if (mCall != call) {
      //another chat was opened meanwhile
      return;
    }
    mCall = null;
    reply.finish(state, content, notice);

    List<Message> messages = mChat.getMessages();
    boolean stoppedEmpty = state == State.DONE && content.isEmpty();
    if (stoppedEmpty || state == State.FAILED) {
      mUnsentText.setValue(messages.get(messages.size() - 2).getContent());
    }
    if (stoppedEmpty) {
      removeLastPair();
    }
    save();
    notifyChanged();
  }

  private void notifyChanged() {
    mMessagesLiveData.setValue(Collections.unmodifiableList(mChat.getMessages()));
  }

  @Override
  protected void onCleared() {
    endReplyNow();
  }
}
