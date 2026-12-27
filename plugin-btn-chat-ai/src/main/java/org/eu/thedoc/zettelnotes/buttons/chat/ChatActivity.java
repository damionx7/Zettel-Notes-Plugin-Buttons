package org.eu.thedoc.zettelnotes.buttons.chat;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ListView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.appcompat.widget.TooltipCompat;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import okhttp3.Call;
import org.eu.thedoc.zettelnotes.buttons.chat.CustomTextView.Listener;
import org.eu.thedoc.zettelnotes.plugins.base.BaseActivity;
import org.eu.thedoc.zettelnotes.plugins.base.utils.AppExecutor;
import org.eu.thedoc.zettelnotes.plugins.base.utils.ToastsHelper;
import org.eu.thedoc.zettelnotes.plugins.base.utils.Utils;

public class ChatActivity
    extends BaseActivity
    implements Listener {

  public static final String ERROR_STRING = "intent-error";
  public static final String INTENT_EXTRA_BUTTON_MODE = "intent-extra-button-mode";
  public static final String INTENT_EXTRA_TEXT_SELECTED = "intent-extra-text-selected";
  public static final String INTENT_EXTRA_REPLACE_TEXT = "intent-extra-text-replace";
  public static final String INTENT_EXTRA_INSERT_TEXT = "intent-extra-insert-text";
  //messages the server gets with the next one, without the system prompt
  private final List<Message> mHistory = new ArrayList<>();
  private final Executor mNetworkIO = AppExecutor
      .getInstance()
      .networkIO();
  private MessageAdapter mMessageAdapter;

  private AppCompatImageButton mSendButton, mPromptButton;

  private LinearProgressIndicator mProgressIndicator;

  private TextInputEditText mEditText;
  private ChatSettings mChatSettings;
  private boolean mMaterialYou;

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.main, menu);
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(
      @NonNull MenuItem item) {
    int id = item.getItemId();
    if (id == R.id.menu_settings) {
      Intent intent = new Intent();
      intent.setClass(getApplicationContext(), SettingsActivity.class);
      startActivity(intent);
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  private String getTextSelected() {
    String string = getIntent().getStringExtra(INTENT_EXTRA_TEXT_SELECTED);
    if (string != null && !string.isEmpty()) {
      return String.format("\"%s\"", string);
    }
    return "";
  }

  private boolean isButtonMode() {
    return getIntent().getBooleanExtra(INTENT_EXTRA_BUTTON_MODE, false);
  }

  @Override
  protected void onCreate(
      @Nullable Bundle savedInstanceState) {
    mChatSettings = new ChatSettings(this);
    mChatSettings.applyTheme(this);
    mMaterialYou = mChatSettings.isMaterialYou();
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);

    mEditText = findViewById(R.id.edit_text);
    mEditText.setText(getTextSelected());
    mEditText.requestFocus();

    mProgressIndicator = findViewById(R.id.activity_main_progress_bar);

    mPromptButton = findViewById(R.id.activity_main_button_system_prompt);
    mPromptButton.setOnClickListener(v -> showPromptSelectDialog());
    TooltipCompat.setTooltipText(mPromptButton, mPromptButton.getContentDescription());

    mSendButton = findViewById(R.id.send_button);

    mMessageAdapter = new MessageAdapter();
    mMessageAdapter.setListener(this);

    ListView listView = findViewById(R.id.list_view);
    listView.setAdapter(mMessageAdapter);

    mSendButton.setOnClickListener(v -> {
      String text = mEditText
          .getText()
          .toString();
      if (!text.isEmpty()) {
        sendMessage(new Message(Message.ROLE_USER, text));
      }
    });
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (mMaterialYou != mChatSettings.isMaterialYou()) {
      //changed in the settings
      recreate();
    }
  }

  private void showPromptSelectDialog() {
    List<String> prompts = mChatSettings.getPrompts();
    int selected = Math.max(-1, prompts.indexOf(mChatSettings.getSystemPrompt()));

    new MaterialAlertDialogBuilder(this)
        .setTitle("Select prompt")
        .setSingleChoiceItems(new ArrayAdapter<>(this, R.layout.item_prompt_single_choice, prompts), selected, (d, which) -> {
          mChatSettings.pickSystemPrompt(prompts.get(which));
          d.dismiss();
        })
        .setNeutralButton("Default", (d, w) -> mChatSettings.clearPickedSystemPrompt())
        .setPositiveButton("Add", (d, w) -> showPromptEnterDialog())
        .setNegativeButton("Remove", (d, w) -> {
          if (!prompts.isEmpty() && selected >= 0) {
            prompts.remove(selected);
            mChatSettings.savePrompts(prompts);
            mChatSettings.clearPickedSystemPrompt();
            showPromptSelectDialog();
          }
        })
        .show();
  }

  private void showPromptEnterDialog() {
    int pad = Utils.getPx(this, 16);

    EditText input = new EditText(this);
    input.setHint("Type your prompt");

    FrameLayout box = new FrameLayout(this);
    box.setPadding(pad, pad / 2, pad, 0);
    box.addView(input);

    new MaterialAlertDialogBuilder(this)
        .setTitle("Enter prompt")
        .setView(box)
        .setPositiveButton("Add", (d, w) -> {
          String text = input
              .getText()
              .toString()
              .trim();
          if (!text.isEmpty()) {
            List<String> prompts = mChatSettings.getPrompts();
            prompts.add(text);
            mChatSettings.savePrompts(prompts);
          }
          showPromptSelectDialog();
        })
        .setNegativeButton("Cancel", null)
        .show();
  }

  private void sendMessage(Message message) {
    ChatClient client;
    try {
      client = mChatSettings.newClient();
    } catch (IllegalArgumentException e) {
      ToastsHelper.showToast(this, e.getMessage());
      return;
    }

    List<Message> request = new ArrayList<>();
    request.add(new Message(Message.ROLE_SYSTEM, mChatSettings.getSystemPrompt()));
    if (!mChatSettings.isSingleMessage()) {
      request.addAll(mHistory);
    }
    request.add(message);

    mEditText.setText("");
    mMessageAdapter.addItem(message);
    int pos = mMessageAdapter.addItem(new Message(Message.ROLE_ASSISTANT, ""));
    toggleUIProgressIndicators(false);

    String model = mChatSettings.getModel();
    mNetworkIO.execute(() -> {
      StringBuilder reply = new StringBuilder();
      try {
        Call call = client.newChatCall(model, request);
        boolean finished = client.readChat(call, text -> {
          reply.append(text);
          String content = reply.toString();
          runOnUiThread(() -> mMessageAdapter.updateItem(pos, content));
        });
        if (reply.length() == 0) {
          throw new IOException("The server sent an empty reply");
        }
        runOnUiThread(() -> {
          mHistory.add(message);
          mHistory.add(new Message(Message.ROLE_ASSISTANT, reply.toString()));
          if (!finished) {
            ToastsHelper.showToast(this, getString(R.string.chat_reply_incomplete));
          }
        });
      } catch (Exception e) {
        Log.e("ERROR", e.toString(), e);
        String error = e.getMessage() == null ? e.toString() : e.getMessage();
        String content = reply.length() == 0 ? error : reply + "\n\n" + error;
        runOnUiThread(() -> onSendFailed(message, pos, content));
      } finally {
        runOnUiThread(() -> toggleUIProgressIndicators(true));
      }
    });
  }

  private void onSendFailed(Message message, int pos, String content) {
    mMessageAdapter.updateItem(pos, content);
    //the failed message is not part of the history: give its text back to send again
    if (mEditText.length() == 0) {
      mEditText.setText(message.getContent());
    }
  }

  private void toggleUIProgressIndicators(boolean b) {
    mProgressIndicator.setVisibility(b ? View.GONE : View.VISIBLE);
    mSendButton.setEnabled(b);
  }

  @Override
  protected void onStop() {
    super.onStop();
    setResult(RESULT_OK);
  }

  @Override
  public void onBackPressed() {
    super.onBackPressed();
    finish();
  }

  @Override
  public void onMenuItemInsertClick(String text) {
    ToastsHelper.showToast(this, text);
    setResult(RESULT_OK, new Intent().putExtra(INTENT_EXTRA_INSERT_TEXT, text));
    finish();
  }

  @Override
  public void onMenuItemReplaceClick(String text) {
    ToastsHelper.showToast(this, text);
    setResult(RESULT_OK, new Intent().putExtra(INTENT_EXTRA_REPLACE_TEXT, text));
    finish();
  }

  @Override
  public boolean enableInsertMenuItem() {
    return isButtonMode();
  }

  @Override
  public boolean enableReplaceMenuItem() {
    return !getTextSelected().isEmpty();
  }
}