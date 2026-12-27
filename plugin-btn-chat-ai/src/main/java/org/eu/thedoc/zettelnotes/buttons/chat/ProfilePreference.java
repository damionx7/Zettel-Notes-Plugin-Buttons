package org.eu.thedoc.zettelnotes.buttons.chat;

import android.content.Context;
import android.widget.CompoundButton;
import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;

/**
 * One row of the profile list: a tap selects the profile, the button edits it.
 */
public class ProfilePreference
    extends Preference {

  private final boolean mSelected;
  private final Runnable mOnEditClick;

  public ProfilePreference(@NonNull Context context, @NonNull Profile profile, boolean selected, @NonNull Runnable onEditClick) {
    super(context);
    mSelected = selected;
    mOnEditClick = onEditClick;
    setLayoutResource(R.layout.preference_profile);
    setPersistent(false);
    setTitle(profile.getName());
    setSummary(getModelSummary(context, profile));
  }

  @NonNull
  public static String getModelSummary(@NonNull Context context, @NonNull Profile profile) {
    String model = profile.getModel();
    if (model.isEmpty()) {
      return context.getString(R.string.profile_no_model);
    }
    return model.equals(ModelList.FREE_DEFAULT) ? context.getString(R.string.free_model_summary) : model;
  }

  @Override
  public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
    super.onBindViewHolder(holder);
    ((CompoundButton) holder.findViewById(R.id.profile_selected)).setChecked(mSelected);
    holder.findViewById(R.id.profile_edit).setOnClickListener(v -> mOnEditClick.run());
  }
}
