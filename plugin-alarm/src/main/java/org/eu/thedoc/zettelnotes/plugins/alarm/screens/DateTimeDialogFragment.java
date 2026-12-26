package org.eu.thedoc.zettelnotes.plugins.alarm.screens;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import org.eu.thedoc.zettelnotes.plugins.alarm.R;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.EventTextFormatter;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.RecurrenceRule;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.ScheduledEventParser;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.ScheduledEventParser.ParsedHeader;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.DateTimeHelper;

public class DateTimeDialogFragment
    extends AppCompatDialogFragment {

  private static final String TAG = "DateTimeDialog";
  private static final String TAG_DATE_PICKER = "MATERIAL_DATE_PICKER";
  private static final String TAG_TIME_PICKER = "MATERIAL_TIME_PICKER";
  private static final String ARGS_TEXT = "args-text";

  private TextInputLayout mInputLayout;
  private TextInputEditText mEditText;
  private MaterialSwitch mAllDaySwitch;
  private MaterialButton mTimeButton;
  private ChipGroup mTimeChipGroup;
  private ChipGroup mRepeatChipGroup;
  private TextView mPreviewView;

  private Listener mListener;
  private boolean mAllDay = false;
  @Nullable
  private String mRecurrence = null;
  private LocalTime mLastTime = LocalTime.of(ScheduledEventParser.DEFAULT_ALL_DAY_HOUR, ScheduledEventParser.DEFAULT_ALL_DAY_MINUTE);
  private boolean mSubmitted = false;

  public static DateTimeDialogFragment getInstance(@Nullable String text) {
    DateTimeDialogFragment fragment = new DateTimeDialogFragment();
    Bundle args = new Bundle();
    args.putString(ARGS_TEXT, text);
    fragment.setArguments(args);
    return fragment;
  }

  @Override
  public void onAttach(@NonNull Context context) {
    super.onAttach(context);
    try {
      mListener = getParentFragment() == null ? (Listener) requireActivity() : (Listener) requireParentFragment();
    } catch (ClassCastException e) {
      Log.e(TAG, "Host must implement Listener", e);
      throw new ClassCastException("Calling activity / fragment must implement DateTimeDialogFragment.Listener");
    }
  }

  @Override
  public void onDismiss(@NonNull DialogInterface dialog) {
    super.onDismiss(dialog);
    if (!mSubmitted && mListener != null) {
      mListener.onDateTimeDialogCancel();
    }
  }

  @NonNull
  @Override
  public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
    View root = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_date_time, null, false);
    mInputLayout = root.findViewById(R.id.input_layout_datetime);
    mEditText = root.findViewById(R.id.edit_datetime);
    mAllDaySwitch = root.findViewById(R.id.switch_all_day);
    MaterialButton dateButton = root.findViewById(R.id.button_pick_date);
    mTimeButton = root.findViewById(R.id.button_pick_time);
    mTimeChipGroup = root.findViewById(R.id.chip_group_times);
    mRepeatChipGroup = root.findViewById(R.id.chip_group_repeat);
    mPreviewView = root.findViewById(R.id.text_preview);

    // Initialize from existing [scheduled]: header when editing an existing line.
    LocalDateTime initial = DateTimeHelper.getCurrentLocalDateTime();
    mLastTime = LocalTime.of(initial.getHour(), initial.getMinute());
    String rawArg = getArguments() != null ? getArguments().getString(ARGS_TEXT) : null;
    ParsedHeader existing = ScheduledEventParser.findHeader(rawArg);
    if (existing != null) {
      mAllDay = existing.allDay;
      if (existing.time != null) {
        mLastTime = existing.time;
      }
      if (existing.recurrence != null) {
        mRecurrence = existing.recurrence.toNormalizedString();
      }
      initial = LocalDateTime.of(existing.date, mLastTime);
    }

    mAllDaySwitch.setChecked(mAllDay);
    setRepeatChipFromValue(mRecurrence);
    mEditText.setText(formatInputValue(initial.toLocalDate(), mLastTime));
    applyAllDayUi();
    updatePreview();

    mAllDaySwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
      if (!isChecked && mAllDay) {
        LocalDate currentDate = readDateOrDefault();
        mAllDay = false;
        mEditText.setText(formatInputValue(currentDate, mLastTime));
      } else if (isChecked && !mAllDay) {
        LocalDateTime current = DateTimeHelper.parseDateTimeOrDate(getInputText());
        if (current != null) {
          mLastTime = current.toLocalTime();
        }
        LocalDate currentDate = current != null ? current.toLocalDate() : LocalDate.now();
        mAllDay = true;
        mEditText.setText(DateTimeHelper.formatDate(currentDate));
      }
      applyAllDayUi();
      updatePreview();
    });

    reattachPickerListeners();

    dateButton.setOnClickListener(v -> showDatePicker());
    mTimeButton.setOnClickListener(v -> showTimePicker());

    // Day chips
    root.findViewById(R.id.chip_today).setOnClickListener(v -> applyDate(LocalDate.now()));
    root.findViewById(R.id.chip_tomorrow).setOnClickListener(v -> applyDate(LocalDate.now().plusDays(1)));
    root.findViewById(R.id.chip_next_week).setOnClickListener(v -> applyDate(readDateOrDefault().plusWeeks(1)));
    root.findViewById(R.id.chip_next_month).setOnClickListener(v -> applyDate(readDateOrDefault().plusMonths(1)));

    // Time chips
    root.findViewById(R.id.chip_next_hour).setOnClickListener(v -> {
      LocalDateTime nextHour = DateTimeHelper.getCurrentLocalDateTime().plusHours(1).withSecond(0).withNano(0);
      mLastTime = nextHour.toLocalTime();
      mEditText.setText(formatInputValue(nextHour.toLocalDate(), mLastTime));
      updatePreview();
    });
    root.findViewById(R.id.chip_morning).setOnClickListener(v -> applyTime(LocalTime.of(9, 0)));
    root.findViewById(R.id.chip_afternoon).setOnClickListener(v -> applyTime(LocalTime.of(13, 0)));
    root.findViewById(R.id.chip_evening).setOnClickListener(v -> applyTime(LocalTime.of(17, 0)));
    root.findViewById(R.id.chip_night).setOnClickListener(v -> applyTime(LocalTime.of(21, 0)));

    mRepeatChipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
      if (checkedIds.contains(R.id.chip_repeat_daily)) {
        mRecurrence = "+1d";
      } else if (checkedIds.contains(R.id.chip_repeat_weekly)) {
        mRecurrence = "+1w";
      } else if (checkedIds.contains(R.id.chip_repeat_monthly)) {
        mRecurrence = "+1M";
      } else if (checkedIds.contains(R.id.chip_repeat_yearly)) {
        mRecurrence = "+1y";
      } else {
        // Preserve custom recurrence if user had one and hasn't explicitly picked None.
        if (checkedIds.contains(R.id.chip_repeat_none)) {
          mRecurrence = null;
        }
      }
      updatePreview();
    });

    mEditText.addTextChangedListener(new TextWatcher() {
      @Override
      public void beforeTextChanged(CharSequence s, int start, int count, int after) {
      }

      @Override
      public void onTextChanged(CharSequence s, int start, int before, int count) {
        mInputLayout.setError(null);
        updatePreview();
      }

      @Override
      public void afterTextChanged(Editable s) {
      }
    });

    AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
        .setTitle(R.string.picker_title)
        .setView(root)
        .setPositiveButton(R.string.action_submit, null)
        .setNegativeButton(R.string.action_cancel, (d, which) -> dismiss())
        .create();

    dialog.setOnShowListener(dialogInterface -> {
      if (mEditText.getText() != null) {
        mEditText.setSelection(mEditText.getText().length());
      }
      Button positiveButton = ((AlertDialog) dialogInterface).getButton(DialogInterface.BUTTON_POSITIVE);
      positiveButton.setOnClickListener(v -> submit());
      mEditText.setOnEditorActionListener((v, actionId, event) -> {
        if (actionId == EditorInfo.IME_ACTION_DONE) {
          submit();
          return true;
        }
        return false;
      });
    });

    return dialog;
  }

  private void submit() {
    String raw = getInputText();
    if (mAllDay) {
      LocalDate date = ScheduledEventParser.parseStrictDate(raw);
      if (date == null) {
        mInputLayout.setError(getString(R.string.picker_error_invalid_date));
        return;
      }
      String header = EventTextFormatter.formatScheduledHeader(
          DateTimeHelper.formatDate(date), null, mRecurrence);
      mSubmitted = true;
      mListener.onDateTimeDialogInsertClick(header);
      dismiss();
    } else {
      LocalDateTime dateTime = DateTimeHelper.parseDateTimeOrDate(raw);
      if (dateTime == null || raw.length() < 16) {
        mInputLayout.setError(getString(R.string.picker_error_invalid_datetime));
        return;
      }
      String header = EventTextFormatter.formatScheduledHeader(
          DateTimeHelper.formatDate(dateTime.toLocalDate()),
          DateTimeHelper.formatTime(dateTime.toLocalTime()),
          mRecurrence);
      mSubmitted = true;
      mListener.onDateTimeDialogInsertClick(header);
      dismiss();
    }
  }

  private void setRepeatChipFromValue(@Nullable String recurrence) {
    if (recurrence == null) {
      mRepeatChipGroup.check(R.id.chip_repeat_none);
      return;
    }
    RecurrenceRule rule = RecurrenceRule.parse(recurrence);
    if (rule == null) {
      mRepeatChipGroup.check(R.id.chip_repeat_none);
      return;
    }
    switch (rule.toNormalizedString()) {
      case "+1d" -> mRepeatChipGroup.check(R.id.chip_repeat_daily);
      case "+1w" -> mRepeatChipGroup.check(R.id.chip_repeat_weekly);
      case "+1M" -> mRepeatChipGroup.check(R.id.chip_repeat_monthly);
      case "+1y" -> mRepeatChipGroup.check(R.id.chip_repeat_yearly);
      default -> mRepeatChipGroup.clearCheck();
    }
  }

  private void applyAllDayUi() {
    mInputLayout.setHint(getString(mAllDay ? R.string.picker_hint_date : R.string.picker_hint_datetime));
    mTimeButton.setEnabled(!mAllDay);
    mTimeChipGroup.setVisibility(mAllDay ? View.GONE : View.VISIBLE);
  }

  private void applyDate(@NonNull LocalDate date) {
    mEditText.setText(formatInputValue(date, readTimeOrDefault()));
    updatePreview();
  }

  private void applyTime(@NonNull LocalTime time) {
    mLastTime = time;
    mEditText.setText(formatInputValue(readDateOrDefault(), time));
    updatePreview();
  }

  private String formatInputValue(@NonNull LocalDate date, @NonNull LocalTime time) {
    if (mAllDay) {
      return DateTimeHelper.formatDate(date);
    }
    return DateTimeHelper.formatDate(date) + " " + DateTimeHelper.formatTime(time);
  }

  private void updatePreview() {
    String raw = getInputText();
    if (mAllDay) {
      LocalDate date = ScheduledEventParser.parseStrictDate(raw);
      if (date != null) {
        mPreviewView.setText(EventTextFormatter.formatScheduledHeader(DateTimeHelper.formatDate(date), null, mRecurrence));
      } else {
        mPreviewView.setText("");
      }
    } else {
      LocalDateTime dt = DateTimeHelper.parseDateTimeOrDate(raw);
      if (dt != null && raw.length() >= 16) {
        mPreviewView.setText(EventTextFormatter.formatScheduledHeader(
            DateTimeHelper.formatDate(dt.toLocalDate()),
            DateTimeHelper.formatTime(dt.toLocalTime()),
            mRecurrence));
      } else {
        mPreviewView.setText("");
      }
    }
  }

  @NonNull
  private String getInputText() {
    Editable editable = mEditText.getText();
    return editable != null ? editable.toString().trim() : "";
  }

  @NonNull
  private LocalDate readDateOrDefault() {
    LocalDateTime dt = DateTimeHelper.parseDateTimeOrDate(getInputText());
    return dt != null ? dt.toLocalDate() : LocalDate.now();
  }

  @NonNull
  private LocalTime readTimeOrDefault() {
    if (mAllDay) {
      return mLastTime;
    }
    String raw = getInputText();
    if (raw.length() >= 16) {
      LocalDateTime dt = DateTimeHelper.parseDateTimeOrDate(raw);
      if (dt != null) {
        return dt.toLocalTime();
      }
    }
    return mLastTime;
  }

  private void showDatePicker() {
    LocalDate date = readDateOrDefault();
    long selectionUtcMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
    MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
        .setTitleText(R.string.picker_date)
        .setSelection(selectionUtcMillis)
        .build();
    attachDatePickerListener(picker);
    picker.show(getChildFragmentManager(), TAG_DATE_PICKER);
  }

  private void showTimePicker() {
    LocalTime time = readTimeOrDefault();
    int timeFormat = DateFormat.is24HourFormat(requireContext()) ? TimeFormat.CLOCK_24H : TimeFormat.CLOCK_12H;
    MaterialTimePicker picker = new MaterialTimePicker.Builder()
        .setTitleText(R.string.picker_time)
        .setTimeFormat(timeFormat)
        .setHour(time.getHour())
        .setMinute(time.getMinute())
        .build();
    attachTimePickerListener(picker);
    picker.show(getChildFragmentManager(), TAG_TIME_PICKER);
  }

  @SuppressWarnings("unchecked")
  private void reattachPickerListeners() {
    if (getChildFragmentManager().findFragmentByTag(TAG_DATE_PICKER) instanceof MaterialDatePicker<?> datePicker) {
      attachDatePickerListener((MaterialDatePicker<Long>) datePicker);
    }
    if (getChildFragmentManager().findFragmentByTag(TAG_TIME_PICKER) instanceof MaterialTimePicker timePicker) {
      attachTimePickerListener(timePicker);
    }
  }

  private void attachDatePickerListener(@NonNull MaterialDatePicker<Long> picker) {
    picker.clearOnPositiveButtonClickListeners();
    picker.addOnPositiveButtonClickListener(selection -> {
      if (selection != null) {
        applyDate(Instant.ofEpochMilli(selection).atZone(ZoneOffset.UTC).toLocalDate());
      }
    });
  }

  private void attachTimePickerListener(@NonNull MaterialTimePicker picker) {
    picker.clearOnPositiveButtonClickListeners();
    picker.addOnPositiveButtonClickListener(
        v -> applyTime(LocalTime.of(picker.getHour(), picker.getMinute())));
  }

  public interface Listener {
    void onDateTimeDialogInsertClick(String formattedHeader);

    void onDateTimeDialogCancel();
  }
}
