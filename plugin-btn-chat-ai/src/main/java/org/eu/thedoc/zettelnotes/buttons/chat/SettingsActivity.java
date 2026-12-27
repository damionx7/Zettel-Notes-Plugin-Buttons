package org.eu.thedoc.zettelnotes.buttons.chat;

import android.os.Bundle;
import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import org.eu.thedoc.zettelnotes.plugins.base.BaseActivity;

public class SettingsActivity
    extends BaseActivity {

  @Override
  protected void onCreate(
      @Nullable Bundle savedInstanceState) {
    new ChatSettings(this).applyTheme(this);
    super.onCreate(savedInstanceState);
    if (savedInstanceState == null) {
      getSupportFragmentManager().beginTransaction().replace(android.R.id.content, SettingsFragment.newInstance()).commit();
    }
  }

  public static class SettingsFragment
      extends PreferenceFragmentCompat {

    private ChatSettings mChatSettings;
    private PreferenceCategory mProfiles;

    public static SettingsFragment newInstance() {
      return new SettingsFragment();
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
      mChatSettings = new ChatSettings(requireContext());

      getPreferenceManager().setSharedPreferencesName(ChatSettings.PREFS);
      addPreferencesFromResource(R.xml.prefs);

      mProfiles = findPreference(getString(R.string.prefs_category_profiles_key));

      Preference materialYou = findPreference(getString(R.string.prefs_material_you_key));
      materialYou.setVisible(DynamicColors.isDynamicColorAvailable());
      materialYou.setOnPreferenceChangeListener((preference, value) -> {
        //after this listener returns, when the new value is stored
        getListView().post(() -> requireActivity().recreate());
        return true;
      });
    }

    @Override
    public void onResume() {
      super.onResume();
      //also after a profile was edited
      showProfiles();
    }

    private void showProfiles() {
      ProfileStore store = mChatSettings.getProfileStore();
      String selectedId = store.getSelected().getId();
      mProfiles.removeAll();
      for (Profile profile : store.getProfiles()) {
        Preference row = new ProfilePreference(requireContext(), profile, profile.getId().equals(selectedId), () -> edit(profile));
        row.setOnPreferenceClickListener(preference -> {
          store.select(profile);
          showProfiles();
          return true;
        });
        mProfiles.addPreference(row);
      }

      Preference add = new Preference(requireContext());
      add.setPersistent(false);
      add.setTitle(R.string.profile_add);
      add.setIcon(R.drawable.ic_add);
      add.setOnPreferenceClickListener(preference -> {
        showTemplates();
        return true;
      });
      mProfiles.addPreference(add);
    }

    private void edit(Profile profile) {
      getParentFragmentManager()
          .beginTransaction()
          .replace(android.R.id.content, ProfileFragment.newInstance(profile))
          .addToBackStack(null)
          .commit();
    }

    private void showTemplates() {
      ProfileTemplate[] templates = ProfileTemplate.values();
      String[] names = new String[templates.length];
      for (int i = 0; i < templates.length; i++) {
        names[i] = getString(templates[i].getName());
      }
      new MaterialAlertDialogBuilder(requireContext())
          .setTitle(R.string.profile_add)
          .setItems(names, (d, which) -> {
            Profile profile = new Profile(names[which], templates[which].getUrl());
            ProfileStore store = mChatSettings.getProfileStore();
            store.save(profile);
            store.select(profile);
            edit(profile);
          })
          .setNegativeButton(android.R.string.cancel, null)
          .show();
    }
  }
}
