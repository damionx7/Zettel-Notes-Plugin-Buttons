package org.eu.thedoc.zettelnotes.buttons.chat;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import io.noties.markwon.Markwon;
import java.util.Collections;
import java.util.List;

public class MessageAdapter
    extends RecyclerView.Adapter<MessageViewHolder> {

  private final Markwon mMarkwon;
  private final Listener mListener;
  private List<Message> mMessages = Collections.emptyList();
  //size of the list at the last change, since the list itself is updated in place
  private int mCount;
  private String mChatId;

  public MessageAdapter(@NonNull Context context, @NonNull Listener listener) {
    mMarkwon = Markwon.create(context);
    mListener = listener;
  }

  /**
   * @return true if messages were added, or another chat was opened
   */
  public boolean setMessages(@NonNull String chatId, @NonNull List<Message> messages) {
    int previous = mCount;
    boolean sameChat = chatId.equals(mChatId);
    mChatId = chatId;
    mMessages = messages;
    mCount = messages.size();

    if (!sameChat) {
      notifyDataSetChanged();
    } else if (mCount > previous) {
      notifyItemRangeInserted(previous, mCount - previous);
    } else if (mCount == previous && mCount > 0) {
      //only the last reply changes
      notifyItemChanged(mCount - 1);
    } else {
      notifyDataSetChanged();
    }
    return !sameChat || mCount > previous;
  }

  @Override
  public int getItemCount() {
    return mCount;
  }

  @Override
  public int getItemViewType(int position) {
    return mMessages.get(position).getRole().equals(Message.ROLE_USER) ? R.layout.item_message_user : R.layout.item_message_assistant;
  }

  @NonNull
  @Override
  public MessageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    return new MessageViewHolder(LayoutInflater.from(parent.getContext()).inflate(viewType, parent, false), mMarkwon, mListener);
  }

  @Override
  public void onBindViewHolder(@NonNull MessageViewHolder holder, int position) {
    holder.bindTo(mMessages.get(position));
  }

  @Override
  public void onViewAttachedToWindow(@NonNull MessageViewHolder holder) {
    holder.restoreTextSelection();
  }

  public interface Listener {

    boolean canInsert();

    boolean canReplace();

    void onInsertClick(@NonNull String text);

    void onReplaceClick(@NonNull String text);

    void onCopyClick(@NonNull String text);
  }
}
