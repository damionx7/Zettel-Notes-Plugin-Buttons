package org.eu.thedoc.zettelnotes.buttons.chat;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.List;

public class ChatHistoryDialog {

  public static void show(@NonNull Context context, @NonNull List<Chat> chats, @NonNull Listener listener) {
    MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context)
        .setTitle(R.string.history_title)
        .setNegativeButton(android.R.string.cancel, null);
    if (chats.isEmpty()) {
      builder.setMessage(R.string.history_empty).show();
      return;
    }
    ChatAdapter adapter = new ChatAdapter(context, chats, listener);
    builder
        .setAdapter(adapter, (d, which) -> listener.onChatClick(adapter.getItem(which)))
        .setNeutralButton(R.string.history_delete_all, (d, w) -> confirmDeleteAll(context, listener))
        .show();
  }

  private static void confirmDeleteAll(Context context, Listener listener) {
    new MaterialAlertDialogBuilder(context)
        .setTitle(R.string.history_delete_all_title)
        .setMessage(R.string.history_delete_all_message)
        .setPositiveButton(R.string.history_delete_all, (d, w) -> listener.onDeleteAllChats())
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  public interface Listener {

    void onChatClick(@NonNull Chat chat);

    void onDeleteChat(@NonNull Chat chat);

    void onDeleteAllChats();
  }

  private static class ChatAdapter
      extends ArrayAdapter<Chat> {

    private final Listener mListener;

    ChatAdapter(Context context, List<Chat> chats, Listener listener) {
      super(context, R.layout.item_chat, chats);
      mListener = listener;
    }

    @NonNull
    @Override
    public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
      View view = convertView == null ? LayoutInflater.from(getContext()).inflate(R.layout.item_chat, parent, false) : convertView;
      Chat chat = getItem(position);

      TextView title = view.findViewById(R.id.chat_title);
      title.setText(chat.getTitle());

      TextView note = view.findViewById(R.id.chat_note);
      note.setText(chat.getNoteName());
      note.setVisibility(chat.getNoteName() == null ? View.GONE : View.VISIBLE);

      view.findViewById(R.id.chat_delete).setOnClickListener(v -> {
        mListener.onDeleteChat(chat);
        remove(chat);
      });
      return view;
    }
  }
}
