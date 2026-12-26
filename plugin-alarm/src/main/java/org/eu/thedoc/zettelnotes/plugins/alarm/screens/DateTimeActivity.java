package org.eu.thedoc.zettelnotes.plugins.alarm.screens;

import android.content.Intent;
import android.os.Bundle;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.color.DynamicColors;
import org.eu.thedoc.zettelnotes.plugins.alarm.R;

public class DateTimeActivity
    extends AppCompatActivity
    implements DateTimeDialogFragment.Listener {

  public static final String EXTRAS_TEXT = "extras-text";
  public static final String EXTRAS_INDEXES = "extras-indexes";

  @Override
  public void onCreate(@Nullable Bundle savedInstanceState) {
    DynamicColors.applyToActivityIfAvailable(this);
    super.onCreate(savedInstanceState);
    setContentView(R.layout.date_time_activity);

    if (savedInstanceState == null) {
      String text = getIntent() != null ? getIntent().getStringExtra(EXTRAS_TEXT) : null;
      DateTimeDialogFragment fragment = DateTimeDialogFragment.getInstance(text);
      fragment.show(getSupportFragmentManager(), "DATE_TIME_DIALOG");
    }
  }

  private int[] getIndexes() {
    return getIntent() != null ? getIntent().getIntArrayExtra(EXTRAS_INDEXES) : null;
  }

  @Override
  public void onDateTimeDialogInsertClick(String formattedHeader) {
    setResult(RESULT_OK, new Intent()
        .putExtra(EXTRAS_TEXT, formattedHeader)
        .putExtra(EXTRAS_INDEXES, getIndexes()));
    finish();
  }

  @Override
  public void onDateTimeDialogCancel() {
    setResult(RESULT_CANCELED);
    finish();
  }
}
