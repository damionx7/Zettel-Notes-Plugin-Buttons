package org.eu.thedoc.zettelnotes.buttons.chat;

import android.content.Context;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Shows messages from the bottom up, and scrolls only when the user would expect it.
 */
public class ChatLayoutManager
    extends LinearLayoutManager {

  public ChatLayoutManager(@NonNull Context context) {
    super(context);
    setStackFromEnd(true);
  }

  /**
   * Touching selectable text gives it focus, and the list would then scroll to the top of a message taller than the screen.
   */
  @Override
  public boolean onRequestChildFocus(@NonNull RecyclerView parent, @NonNull RecyclerView.State state, @NonNull View child, @Nullable View focused) {
    //with a keyboard, focus still has to bring the message into view
    return parent.isInTouchMode() || super.onRequestChildFocus(parent, state, child, focused);
  }
}
