package org.eu.thedoc.zettelnotes.buttons.chat;

import android.content.Context;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.RecyclerView;
import io.noties.markwon.Markwon;
import org.eu.thedoc.zettelnotes.buttons.chat.CustomTextView.Listener;

public class MessageViewHolder
    extends RecyclerView.ViewHolder
    implements Listener {

  protected final Context mContext;
  private final CardView mCardView;
  private final CustomTextView mChatView;
  private final Listener mListener;
  private Message mMessage;
  private Markwon mMarkwon;

  public MessageViewHolder(
      @NonNull View itemView, CustomTextView.Listener listener) {
    super(itemView);
    mContext = itemView.getContext();
    mCardView = itemView.findViewById(R.id.card_view);
    mChatView = itemView.findViewById(R.id.tv_chat);
    mChatView.setListener(this);
    mListener = listener;
    mMarkwon = Markwon.create(itemView.getContext());
  }

  public void bindTo(
      @Nullable Message item) {
    if (item != null) {
      mMessage = item;

      mMarkwon.setMarkdown(mChatView, item.getContent());
      mChatView.setSelectAllOnFocus(true);
    }
  }

  @Override
  public void onMenuItemInsertClick(String text) {
    if (mListener != null && mMessage != null) {
      mListener.onMenuItemInsertClick(mMessage.getContent());
    }
  }

  @Override
  public void onMenuItemReplaceClick(String text) {
    if (mListener != null && mMessage != null) {
      mListener.onMenuItemReplaceClick(mMessage.getContent());
    }
  }

  @Override
  public boolean enableInsertMenuItem() {
    if (mListener != null) {
      return mListener.enableInsertMenuItem();
    }
    return false;
  }

  @Override
  public boolean enableReplaceMenuItem() {
    if (mListener != null) {
      return mListener.enableReplaceMenuItem();
    }
    return false;
  }
}