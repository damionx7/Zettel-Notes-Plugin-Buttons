package org.eu.thedoc.zettelnotes.buttons.dictation;

import android.app.Activity;
import android.content.Intent;
import org.eu.thedoc.zettelnotes.interfaces.ButtonInterface;

/**
 * Editor toolbar button that launches the offline Live Dictation popup and inserts the resulting text at
 * the cursor. Never logs recognized text.
 */
public class Button
    extends ButtonInterface {

  public static final String INTENT_ACTION = "org.eu.thedoc.zettelnotes.intent.buttons.live_dictation";
  public static final String RESULT_STRING = "args-result";
  public static final String ERROR_STRING = "args-error";

  private final ActivityResultListener mActivityResultListener = result -> {
    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
      String text = result.getData().getStringExtra(RESULT_STRING);
      if (mCallback != null && text != null && !text.isEmpty()) {
        mCallback.insertText(text);
      }
    }
  };

  private final Listener mListener = new Listener() {
    @Override
    public void onClick() {
      if (mCallback != null) {
        mCallback.setActivityResultListener(mActivityResultListener);
        mCallback.startActivityForResult(new Intent(INTENT_ACTION));
      }
    }

    @Override
    public boolean onLongClick() {
      return false;
    }
  };

  @Override
  public String getName() {
    return "Live Dictation";
  }

  @Override
  public Listener getListener() {
    return mListener;
  }
}
