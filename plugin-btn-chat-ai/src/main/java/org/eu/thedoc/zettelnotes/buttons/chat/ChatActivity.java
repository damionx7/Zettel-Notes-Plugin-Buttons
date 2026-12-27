package org.eu.thedoc.zettelnotes.buttons.chat;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import java.util.List;
import org.eu.thedoc.zettelnotes.interfaces.BuildConfig;
import org.eu.thedoc.zettelnotes.plugins.base.BaseActivity;
import org.eu.thedoc.zettelnotes.plugins.base.utils.ToastsHelper;
import org.eu.thedoc.zettelnotes.plugins.base.utils.Utils;

public class ChatActivity
    extends BaseActivity
    implements MessageAdapter.Listener, ChatHistoryDialog.Listener {

  public static final String ERROR_STRING = "intent-error";
  public static final String INTENT_EXTRA_BUTTON_MODE = "intent-extra-button-mode";
  public static final String INTENT_EXTRA_TEXT_SELECTED = "intent-extra-text-selected";
  public static final String INTENT_EXTRA_REPLACE_TEXT = "intent-extra-text-replace";
  public static final String INTENT_EXTRA_INSERT_TEXT = "intent-extra-insert-text";
  public static final String INTENT_EXTRA_NOTE_TEXT = "intent-extra-note-text";
  public static final String INTENT_EXTRA_NOTE_NAME = "intent-extra-note-name";
  public static final String INTENT_EXTRA_NOTE_CAPPED = "intent-extra-note-capped";
  //Android refuses intents near 1 MB (2 bytes for each character)
  private static final int MAX_SHARE_LENGTH = 200_000;

  private ChatViewModel mChatViewModel;
  private MessageAdapter mMessageAdapter;

  private MaterialButton mSendButton, mPromptButton;

  private LinearProgressIndicator mProgressIndicator;

  private TextInputEditText mEditText;
  private Chip mNoteChip;
  private ChipGroup mNoteChips;
  private ChatSettings mChatSettings;
  private boolean mMaterialYou;
  private boolean mShowsStreaming;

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
    } else if (id == R.id.menu_new_chat) {
      mChatViewModel.openChat(new Chat());
      mEditText.requestFocus();
      WindowCompat.getInsetsController(getWindow(), mEditText).show(WindowInsetsCompat.Type.ime());
      return true;
    } else if (id == R.id.menu_save_as_note) {
      saveAsNote();
      return true;
    } else if (id == R.id.menu_history) {
      mChatViewModel.loadChats(chats -> {
        if (!isFinishing() && !isDestroyed()) {
          ChatHistoryDialog.show(this, chats, this);
        }
      });
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  private void saveAsNote() {
    Chat chat = mChatViewModel.getChat();
    if (chat.getMessages().isEmpty()) {
      ToastsHelper.showToast(this, getString(R.string.chat_empty));
      return;
    }
    String markdown = chat.toMarkdown(getString(R.string.chat_label_user), getString(R.string.chat_label_assistant));
    if (markdown.length() > MAX_SHARE_LENGTH) {
      ToastsHelper.showToast(this, getString(R.string.chat_too_long));
      return;
    }
    Intent intent = new Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .setPackage(BuildConfig.ZETTEL_PACKAGE_NAME)
        .putExtra(Intent.EXTRA_TEXT, markdown);
    try {
      startActivity(intent);
    } catch (ActivityNotFoundException e) {
      //debug build of the app, or not installed
      startActivity(Intent.createChooser(intent.setPackage(null), getString(R.string.menu_save_as_note)));
    }
  }

  private static String getTextSelected(Intent intent) {
    String string = intent.getStringExtra(INTENT_EXTRA_TEXT_SELECTED);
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
    if (savedInstanceState == null) {
      mEditText.setText(getTextSelected(getIntent()));
    }
    mEditText.requestFocus();

    mProgressIndicator = findViewById(R.id.activity_main_progress_bar);

    mPromptButton = findViewById(R.id.activity_main_button_system_prompt);
    mPromptButton.setOnClickListener(v -> showPromptSelectDialog());
    TooltipCompat.setTooltipText(mPromptButton, mPromptButton.getContentDescription());

    mSendButton = findViewById(R.id.send_button);

    mMessageAdapter = new MessageAdapter(this, this);

    ChatLayoutManager layoutManager = new ChatLayoutManager(this);
    RecyclerView messageList = findViewById(R.id.message_list);
    messageList.setLayoutManager(layoutManager);
    //the default animation flickers while a reply is arriving
    messageList.setItemAnimator(null);
    messageList.setAdapter(mMessageAdapter);

    mChatViewModel = new ViewModelProvider(this).get(ChatViewModel.class);
    mChatViewModel.getMessages().observe(this, messages -> {
      layoutManager.prepareForGrowth(messageList);
      if (mMessageAdapter.setMessages(mChatViewModel.getChat().getId(), messages) && !messages.isEmpty()) {
        messageList.scrollToPosition(messages.size() - 1);
      }
      showStreaming(mChatViewModel.isStreaming());
    });
    mChatViewModel.getUnsentText().observe(this, text -> {
      if (text != null) {
        if (mEditText.length() == 0) {
          mEditText.setText(text);
        }
        mChatViewModel.clearUnsentText();
      }
    });

    mNoteChips = findViewById(R.id.note_chips);
    mNoteChip = findViewById(R.id.note_chip_include);
    mNoteChip.setOnClickListener(v -> {
      if (mNoteChip.isChecked()) {
        //checked once the user agrees
        mNoteChip.setChecked(false);
        includeNote(null);
      } else {
        mChatViewModel.setNoteIncluded(false);
      }
    });
    addQuickPrompt(R.string.quick_summarise, R.string.quick_summarise_prompt);
    addQuickPrompt(R.string.quick_gaps, R.string.quick_gaps_prompt);
    addQuickPrompt(R.string.quick_tags, R.string.quick_tags_prompt);
    addQuickPrompt(R.string.quick_links, R.string.quick_links_prompt);
    showNoteChips();

    mSendButton.setOnClickListener(v -> {
      if (mChatViewModel.isStreaming()) {
        mChatViewModel.stop();
      } else {
        String text = mEditText
            .getText()
            .toString();
        if (!text.isBlank()) {
          askBeforeFreeServer(() -> askBeforeNewServer(() -> {
            if (send(text)) {
              mEditText.setText("");
            }
          }));
        }
      }
    });
  }

  private void addQuickPrompt(int title, int prompt) {
    Chip chip = new Chip(this);
    chip.setText(title);
    chip.setOnClickListener(v -> {
      if (!mChatViewModel.isStreaming()) {
        includeNote(() -> askBeforeNewServer(() -> send(getString(prompt))));
      }
    });
    mNoteChips.addView(chip);
  }

  private void showNoteChips() {
    Intent intent = getIntent();
    boolean hasNote = intent.hasExtra(INTENT_EXTRA_NOTE_TEXT);
    findViewById(R.id.note_chips_scroll).setVisibility(hasNote ? View.VISIBLE : View.GONE);
    if (!hasNote) {
      return;
    }
    mNoteChip.setText(getString(intent.getBooleanExtra(INTENT_EXTRA_NOTE_CAPPED, false) ? R.string.note_include_capped : R.string.note_include,
        intent.getStringExtra(INTENT_EXTRA_NOTE_NAME), NoteContext.MAX_LENGTH));
    mNoteChip.setChecked(mChatViewModel.isNoteIncluded());
  }

  /**
   * Runs the action, after telling the user once where messages go when the free server is used.
   */
  private void askBeforeFreeServer(Runnable then) {
    Profile profile = mChatSettings.getProfile();
    if (!profile.isFree() || profile.isAccepted()) {
      then.run();
      return;
    }
    new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.free_server_title)
        .setMessage(R.string.free_server_message)
        .setPositiveButton(R.string.free_server_ok, (d, w) -> {
          accept(profile);
          then.run();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  /**
   * Runs the action, after asking what to do with earlier messages if they went to another server.
   */
  private void askBeforeNewServer(Runnable then) {
    try {
      if (!mChatViewModel.isNewServer()) {
        then.run();
        return;
      }
    } catch (IllegalArgumentException e) {
      ToastsHelper.showToast(this, e.getMessage());
      return;
    }
    new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.new_server_title)
        .setMessage(getString(R.string.new_server_message, mChatSettings.getProfile().getName()))
        .setPositiveButton(R.string.menu_new_chat, (d, w) -> {
          mChatViewModel.openChat(new Chat());
          then.run();
        })
        .setNegativeButton(R.string.new_server_continue, (d, w) -> then.run())
        .show();
  }

  private void accept(Profile profile) {
    profile.setAccepted(true);
    mChatSettings.getProfileStore().save(profile);
  }

  private void turnNoteOn(@Nullable Runnable then) {
    mChatViewModel.setNoteIncluded(true);
    mNoteChip.setChecked(true);
    if (then != null) {
      then.run();
    }
  }

  /**
   * Turns the note on, after asking the first time for each profile.
   */
  private void includeNote(@Nullable Runnable then) {
    Profile profile = mChatSettings.getProfile();
    if (profile.isFree()) {
      //its own notice covers notes too
      askBeforeFreeServer(() -> turnNoteOn(then));
      return;
    }
    if (profile.isAccepted()) {
      turnNoteOn(then);
      return;
    }

    String host;
    try {
      mChatSettings.newClient(profile);
      host = ApiUrl.parse(profile.getUrl()).getHost();
    } catch (IllegalArgumentException e) {
      ToastsHelper.showToast(this, e.getMessage());
      return;
    }
    new MaterialAlertDialogBuilder(this)
        .setTitle(R.string.note_send_title)
        .setMessage(getString(R.string.note_send_message, host))
        .setPositiveButton(R.string.note_send_ok, (d, w) -> {
          accept(profile);
          includeNote(then);
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  /**
   * @return false if the settings don't allow sending; the user has been told why
   */
  private boolean send(String text) {
    try {
      mChatViewModel.send(text, getIntent().getStringExtra(INTENT_EXTRA_NOTE_NAME), getIntent().getStringExtra(INTENT_EXTRA_NOTE_TEXT));
      return true;
    } catch (IllegalArgumentException e) {
      ToastsHelper.showToast(this, e.getMessage());
      return false;
    }
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    if (intent.getBooleanExtra(INTENT_EXTRA_BUTTON_MODE, false)) {
      setIntent(intent);
      //another note may be open now
      mChatViewModel.setNoteIncluded(false);
      showNoteChips();
      mMessageAdapter.notifyDataSetChanged();
    }
    //otherwise text shared from another app: the chat stays tied to the note it was opened from

    String text = getTextSelected(intent);
    if (!text.isEmpty()) {
      if (mEditText.length() > 0) {
        mEditText.append("\n");
      }
      mEditText.append(text);
    }
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (mMaterialYou != mChatSettings.isMaterialYou()) {
      //changed in the settings
      recreate();
    }
    if (!mChatSettings.getProfile().isAccepted()) {
      //another profile or server was picked in the settings: ask again before the note goes there
      mChatViewModel.setNoteIncluded(false);
      mNoteChip.setChecked(false);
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

  private void showStreaming(boolean streaming) {
    if (streaming == mShowsStreaming) {
      //called for each part of a reply, and a new icon lays out the whole screen again
      return;
    }
    mShowsStreaming = streaming;
    mProgressIndicator.setVisibility(streaming ? View.VISIBLE : View.GONE);
    mSendButton.setIconResource(streaming ? R.drawable.ic_stop : R.drawable.ic_send);
    mSendButton.setContentDescription(getString(streaming ? R.string.chat_stop : R.string.chat_send));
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
  public void onChatClick(@NonNull Chat chat) {
    //the open chat may have changed since the list was loaded
    if (!chat.getId().equals(mChatViewModel.getChat().getId())) {
      mChatViewModel.openChat(chat);
    }
  }

  @Override
  public void onDeleteChat(@NonNull Chat chat) {
    mChatViewModel.deleteChat(chat);
  }

  @Override
  public void onDeleteAllChats() {
    mChatViewModel.deleteAllChats();
  }

  @Override
  public boolean canInsert() {
    return isButtonMode();
  }

  @Override
  public boolean canReplace() {
    return isButtonMode() && !getTextSelected(getIntent()).isEmpty();
  }

  @Override
  public void onInsertClick(@NonNull String text) {
    returnText(INTENT_EXTRA_INSERT_TEXT, text);
  }

  @Override
  public void onReplaceClick(@NonNull String text) {
    returnText(INTENT_EXTRA_REPLACE_TEXT, text);
  }

  private void returnText(String extra, String text) {
    setResult(RESULT_OK, new Intent().putExtra(extra, text));
    finish();
  }

  @Override
  public void onCopyClick(@NonNull String text) {
    getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text));
    //Android 13 and later show their own confirmation
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
      ToastsHelper.showToast(this, getString(R.string.chat_copied));
    }
  }
}
