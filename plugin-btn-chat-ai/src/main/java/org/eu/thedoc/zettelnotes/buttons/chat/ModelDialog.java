package org.eu.thedoc.zettelnotes.buttons.chat;

import android.content.Context;
import android.content.DialogInterface;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.ArrayList;
import java.util.List;

/**
 * Model picker: the server's own list, and a field to type any other name.
 */
public class ModelDialog
    implements ModelLoader.Listener {

  private final Context mContext;
  private final ChatSettings mChatSettings;
  private final Profile mProfile;
  private final ModelLoader mModelLoader = new ModelLoader();
  private final ArrayAdapter<String> mAdapter;
  private final TextView mStatus;

  private ModelDialog(Context context, ChatSettings chatSettings, Profile profile, Runnable onModelSaved) {
    mContext = context;
    mChatSettings = chatSettings;
    mProfile = profile;

    View view = LayoutInflater.from(context).inflate(R.layout.dialog_model, null);
    mStatus = view.findViewById(R.id.dialog_model_status);
    EditText name = view.findViewById(R.id.dialog_model_name);
    name.setText(profile.getModel());

    mAdapter = new ArrayAdapter<>(context, android.R.layout.simple_list_item_1, new ArrayList<>());
    ListView listView = view.findViewById(R.id.dialog_model_list);
    listView.setAdapter(mAdapter);
    listView.setOnItemClickListener((parent, v, position, id) -> name.setText(mAdapter.getItem(position)));

    AlertDialog dialog = new MaterialAlertDialogBuilder(context)
        .setTitle(R.string.prefs_model_title)
        .setView(view)
        .setPositiveButton(android.R.string.ok, (d, w) -> {
          profile.setModel(name.getText().toString());
          chatSettings.getProfileStore().save(profile);
          onModelSaved.run();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .setNeutralButton(R.string.model_dialog_refresh, null)
        .show();
    //set here so that Refresh does not close the dialog
    dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v -> load());
    load();
  }

  public static void show(@NonNull Context context, @NonNull ChatSettings chatSettings, @NonNull Profile profile,
      @NonNull Runnable onModelSaved) {
    new ModelDialog(context, chatSettings, profile, onModelSaved);
  }

  private void load() {
    mStatus.setText(R.string.model_dialog_loading);
    try {
      mModelLoader.load(mChatSettings.newClient(mProfile), this);
    } catch (IllegalArgumentException e) {
      onModelsFailed(e.getMessage());
    }
  }

  private void setModels(List<String> models) {
    mAdapter.clear();
    mAdapter.addAll(models);
  }

  @Override
  public void onModelsLoaded(@NonNull List<String> models) {
    mStatus.setText(R.string.model_dialog_loaded);
    setModels(models);
  }

  @Override
  public void onModelsFailed(@NonNull String error) {
    List<String> fallback = ModelList.getFallback(mProfile);
    mStatus.setText(mContext.getString(fallback.isEmpty() ? R.string.model_dialog_failed_empty : R.string.model_dialog_failed, error));
    setModels(fallback);
  }
}
