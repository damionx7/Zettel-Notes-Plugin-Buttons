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
   * Call before the last message grows. The list follows it only from the very end, and stays still if the user has scrolled up or is
   * selecting text. On its own it keeps the bottom of the message in place, which moves the text being read.
   */
  public void prepareForGrowth(@NonNull RecyclerView list) {
    int lastPosition = getItemCount() - 1;
    View last = findViewByPosition(lastPosition);
    if (last == null || list.hasPendingAdapterUpdates()) {
      //out of view, so nothing moves, or not laid out since the last change
      return;
    }
    if (getDecoratedBottom(last) <= getHeight() - getPaddingBottom() && !isSelectingText()) {
      scrollToPosition(lastPosition);
      return;
    }
    int firstPosition = findFirstVisibleItemPosition();
    View first = findViewByPosition(firstPosition);
    if (first != null) {
      scrollToPositionWithOffset(firstPosition, getDecoratedTop(first) - getPaddingTop());
    }
  }

  private boolean isSelectingText() {
    View child = getFocusedChild();
    View focused = child == null ? null : child.findFocus();
    return focused instanceof TextView && ((TextView) focused).hasSelection();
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
