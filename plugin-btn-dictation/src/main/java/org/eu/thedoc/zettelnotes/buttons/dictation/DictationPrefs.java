package org.eu.thedoc.zettelnotes.buttons.dictation;

import android.content.Context;
import android.content.SharedPreferences;
import org.eu.thedoc.zettelnotes.plugins.tinyasr.TinyAsrModels;

final class DictationPrefs {

  private static final String PREFS_NAME = "dictation_prefs";
  private static final String KEY_LANGUAGE_CODE = "language_code";
  private static final String DEFAULT_LANGUAGE = "en";

  private DictationPrefs() {
  }

  static String getLanguageCode(Context context) {
    SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    String code = prefs.getString(KEY_LANGUAGE_CODE, DEFAULT_LANGUAGE);
    return TinyAsrModels.findLanguage(code) != null ? code : DEFAULT_LANGUAGE;
  }

  static void setLanguageCode(Context context, String languageCode) {
    if (TinyAsrModels.findLanguage(languageCode) == null) {
      return;
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_LANGUAGE_CODE, languageCode)
        .apply();
  }
}
