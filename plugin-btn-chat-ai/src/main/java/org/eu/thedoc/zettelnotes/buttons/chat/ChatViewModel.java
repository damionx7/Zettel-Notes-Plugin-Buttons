package org.eu.thedoc.zettelnotes.buttons.chat;

import android.app.Application;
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

  private final AppExecutor mAppExecutor = AppExecutor.getInstance();
  private final ChatSettings mChatSettings;
  private final List<Message> mMessages = new ArrayList<>();
  private final MutableLiveData<List<Message>> mMessagesLiveData = new MutableLiveData<>(Collections.unmodifiableList(mMessages));
  private final MutableLiveData<String> mUnsentText = new MutableLiveData<>();
  //the request being answered, if any
  private Call mCall;
  //off each time the chat opens, so that a note is never sent by accident
  private boolean mIncludeNote;

  public ChatViewModel(@NonNull Application application) {
    super(application);
    mChatSettings = new ChatSettings(application);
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
   * The same list each time, sent again after every change.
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

  public boolean isNoteIncluded() {
    return mIncludeNote;
  }

  public void setNoteIncluded(boolean included) {
    mIncludeNote = included;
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
    ChatClient client = mChatSettings.newClient();
    List<Message> history = mChatSettings.isSingleMessage() ? Collections.emptyList() : mMessages;
    String systemPrompt = mChatSettings.getSystemPrompt();
    if (mIncludeNote && noteText != null) {
      systemPrompt = NoteContext.addTo(systemPrompt, noteName == null ? "" : noteName, noteText);
    }
    Call call = client.newChatCall(mChatSettings.getModel(), buildRequest(systemPrompt, history, text));

    Message reply = new Message(Message.ROLE_ASSISTANT, "", State.STREAMING);
    mMessages.add(new Message(Message.ROLE_USER, text));
    mMessages.add(reply);
    mCall = call;
    notifyChanged();

    mAppExecutor.networkIO().execute(() -> receive(client, call, reply));
  }

  public void stop() {
    if (mCall != null) {
      mCall.cancel();
    }
  }

  private void receive(ChatClient client, Call call, Message reply) {
    //thread safe: written here, read on the main thread
    StringBuffer content = new StringBuffer();
    AtomicBoolean updatePending = new AtomicBoolean();
    String notice = null;
    State state = State.DONE;
    try {
      boolean finished = client.readChat(call, text -> {
        content.append(text);
        //one screen update at a time, however fast the text arrives
        if (updatePending.compareAndSet(false, true)) {
          mAppExecutor.mainThread().execute(() -> {
            updatePending.set(false);
            if (reply.getState() == State.STREAMING) {
              reply.setContent(content.toString());
              notifyChanged();
            }
          });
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
      }
    }
    State finalState = state;
    String finalNotice = notice;
    mAppExecutor.mainThread().execute(() -> onReplyEnded(reply, finalState, content.toString(), finalNotice));
  }

  private void onReplyEnded(Message reply, State state, String content, @Nullable String notice) {
    mCall = null;
    reply.finish(state, content, notice);

    int index = mMessages.indexOf(reply);
    boolean stoppedEmpty = state == State.DONE && content.isEmpty();
    if (stoppedEmpty || state == State.FAILED) {
      mUnsentText.setValue(mMessages.get(index - 1).getContent());
    }
    if (stoppedEmpty) {
      mMessages.remove(index);
      mMessages.remove(index - 1);
    }
    notifyChanged();
  }

  private void notifyChanged() {
    mMessagesLiveData.setValue(mMessagesLiveData.getValue());
  }

  @Override
  protected void onCleared() {
    stop();
  }
}
