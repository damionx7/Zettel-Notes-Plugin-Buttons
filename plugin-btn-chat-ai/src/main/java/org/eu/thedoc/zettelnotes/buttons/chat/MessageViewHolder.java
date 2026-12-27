package org.eu.thedoc.zettelnotes.buttons.chat;

import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;
import io.noties.markwon.Markwon;
import org.eu.thedoc.zettelnotes.buttons.chat.Message.State;

public class MessageViewHolder
    extends RecyclerView.ViewHolder {

  private final Markwon mMarkwon;
  private final TextView mText;
  //only in the layout for replies
  @Nullable
  private final TextView mNotice;
  @Nullable
  private final View mActions;
  private final MessageAdapter.Listener mListener;
  private Message mMessage;

  public MessageViewHolder(
      @NonNull View itemView,
      @NonNull Markwon markwon,
      @NonNull MessageAdapter.Listener listener) {
    super(itemView);
    mMarkwon = markwon;
    mListener = listener;
    mText = itemView.findViewById(R.id.message_text);
    mNotice = itemView.findViewById(R.id.message_notice);
    mActions = itemView.findViewById(R.id.message_actions);

    if (mActions != null) {
      itemView.findViewById(R.id.message_insert).setOnClickListener(v -> listener.onInsertClick(mMessage.getContent()));
      itemView.findViewById(R.id.message_replace).setOnClickListener(v -> listener.onReplaceClick(mMessage.getContent()));
      itemView.findViewById(R.id.message_copy).setOnClickListener(v -> listener.onCopyClick(mMessage.getContent()));
    }
  }

  public void bindTo(@NonNull Message message) {
    mMessage = message;
    boolean streaming = message.getState() == State.STREAMING;
    boolean empty = message.getContent().isEmpty();

    //each new part of a reply replaces the text, which would drop the selection and scroll to the start of the message
    mText.setTextIsSelectable(!streaming);
    mMarkwon.setMarkdown(mText, streaming && empty ? "…" : message.getContent());
    mText.setVisibility(empty && !streaming ? View.GONE : View.VISIBLE);

    if (mNotice != null) {
      mNotice.setText(message.getNotice());
      mNotice.setVisibility(message.getNotice() == null ? View.GONE : View.VISIBLE);
    }
    if (mActions != null) {
      mActions.setVisibility(streaming || empty ? View.GONE : View.VISIBLE);
      mActions.findViewById(R.id.message_insert).setVisibility(mListener.canInsert() ? View.VISIBLE : View.GONE);
      mActions.findViewById(R.id.message_replace).setVisibility(mListener.canReplace() ? View.VISIBLE : View.GONE);
    }
  }

  /**
   * A TextView in a RecyclerView loses long-press selection when its row is reused, until it is enabled again.
   */
  public void restoreTextSelection() {
    mText.setEnabled(false);
    mText.setEnabled(true);
  }
}
