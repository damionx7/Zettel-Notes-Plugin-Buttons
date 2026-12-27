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
  private Message mMessage;

  public MessageViewHolder(
      @NonNull View itemView,
      @NonNull Markwon markwon,
      @NonNull MessageAdapter.Listener listener) {
    super(itemView);
    mMarkwon = markwon;
    mText = itemView.findViewById(R.id.message_text);
    mNotice = itemView.findViewById(R.id.message_notice);
    mActions = itemView.findViewById(R.id.message_actions);

    if (mActions != null) {
      View insert = itemView.findViewById(R.id.message_insert);
      insert.setVisibility(listener.canInsert() ? View.VISIBLE : View.GONE);
      insert.setOnClickListener(v -> listener.onInsertClick(mMessage.getContent()));

      View replace = itemView.findViewById(R.id.message_replace);
      replace.setVisibility(listener.canReplace() ? View.VISIBLE : View.GONE);
      replace.setOnClickListener(v -> listener.onReplaceClick(mMessage.getContent()));

      itemView.findViewById(R.id.message_copy).setOnClickListener(v -> listener.onCopyClick(mMessage.getContent()));
    }
  }

  public void bindTo(@NonNull Message message) {
    mMessage = message;
    boolean streaming = message.getState() == State.STREAMING;
    boolean empty = message.getContent().isEmpty();

    mMarkwon.setMarkdown(mText, streaming && empty ? "…" : message.getContent());
    mText.setVisibility(empty && !streaming ? View.GONE : View.VISIBLE);

    if (mNotice != null) {
      mNotice.setText(message.getNotice());
      mNotice.setVisibility(message.getNotice() == null ? View.GONE : View.VISIBLE);
    }
    if (mActions != null) {
      mActions.setVisibility(streaming || empty ? View.GONE : View.VISIBLE);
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
