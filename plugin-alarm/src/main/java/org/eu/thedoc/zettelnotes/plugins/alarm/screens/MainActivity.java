package org.eu.thedoc.zettelnotes.plugins.alarm.screens;

import android.Manifest.permission;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build.VERSION;
import android.os.Build.VERSION_CODES;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.eu.thedoc.zettelnotes.plugins.alarm.R;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.AlarmModel;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.DatabaseRepository;
import org.eu.thedoc.zettelnotes.plugins.alarm.screens.EventOccurrenceBuilder.DayMarker;
import org.eu.thedoc.zettelnotes.plugins.alarm.screens.EventOccurrenceBuilder.Filter;
import org.eu.thedoc.zettelnotes.plugins.alarm.screens.EventOccurrenceBuilder.ListItem;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.AlarmHelper;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.DateTimeHelper;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.ZettelIntentHelper;
import org.eu.thedoc.zettelnotes.plugins.base.BaseActivity;
import org.eu.thedoc.zettelnotes.plugins.base.utils.ToastsHelper;

public class MainActivity
    extends BaseActivity
    implements EventListAdapter.Listener {

  private static final String TAG = "MainActivity";
  private static final int TAB_UPCOMING = 0;
  private static final int TAB_CALENDAR = 1;
  private static final int TAB_ALL = 2;

  private static final int REQ_CODE_PERMISSION_POST_NOTIFICATION = 1;
  private static final int REQ_CODE_PERMISSION_ZETTEL_BROADCAST = 2;

  private static final String STATE_TAB = "state_tab";
  private static final String STATE_MONTH = "state_month";
  private static final String STATE_SELECTED_DATE = "state_selected_date";

  private DatabaseRepository mRepository;
  private AlarmHelper mAlarmHelper;
  private EventListAdapter mAdapter;

  private MaterialCardView mPermissionBanner;
  private TextView mPermissionMessage;
  private MaterialButton mPermissionAllowButton;

  private TabLayout mTabLayout;
  private ChipGroup mFilterChipGroup;
  private View mCalendarContainer;
  private TextView mMonthTitle;
  private MonthCalendarView mMonthCalendarView;
  private TextView mSelectedDayHeader;
  private TextInputLayout mSearchLayout;
  private TextInputEditText mSearchEditText;
  private TextView mEmptyStateView;

  private List<AlarmModel> mAllModels = Collections.emptyList();
  private int mCurrentTab = TAB_UPCOMING;
  private Filter mCurrentFilter = Filter.ALL;
  private YearMonth mDisplayedMonth = YearMonth.now();
  private LocalDate mSelectedDate = LocalDate.now();
  private String mSearchQuery = "";

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);
    setTitle(R.string.title_events_calendar);

    if (savedInstanceState != null) {
      mCurrentTab = savedInstanceState.getInt(STATE_TAB, TAB_UPCOMING);
      String monthStr = savedInstanceState.getString(STATE_MONTH);
      if (monthStr != null) {
        try {
          mDisplayedMonth = YearMonth.parse(monthStr);
        } catch (Exception ignored) {
        }
      }
      String dateStr = savedInstanceState.getString(STATE_SELECTED_DATE);
      if (dateStr != null) {
        try {
          mSelectedDate = LocalDate.parse(dateStr);
        } catch (Exception ignored) {
        }
      }
    }

    mRepository = new DatabaseRepository(this);
    mAlarmHelper = new AlarmHelper(this);

    bindViews();
    setupTabs();
    setupFilters();
    setupCalendar();
    setupSearch();

    mAdapter = new EventListAdapter(this);
    RecyclerView recyclerView = findViewById(R.id.recycler_view);
    recyclerView.setLayoutManager(new LinearLayoutManager(this));
    recyclerView.setAdapter(mAdapter);

    mRepository.observeAll().observe(this, models -> {
      mAllModels = models != null ? models : Collections.emptyList();
      renderCurrentTab();
    });

    updateTabVisibility();
    updatePermissionBanner();
  }

  @Override
  protected void onResume() {
    super.onResume();
    updatePermissionBanner();
    // Refresh relative labels and overdue indicators whenever the user returns.
    renderCurrentTab();
  }

  @Override
  protected void onSaveInstanceState(@NonNull Bundle outState) {
    super.onSaveInstanceState(outState);
    outState.putInt(STATE_TAB, mCurrentTab);
    outState.putString(STATE_MONTH, mDisplayedMonth.toString());
    outState.putString(STATE_SELECTED_DATE, mSelectedDate.toString());
  }

  private void bindViews() {
    mPermissionBanner = findViewById(R.id.card_permission_banner);
    mPermissionMessage = findViewById(R.id.text_permission_message);
    mPermissionAllowButton = findViewById(R.id.button_permission_allow);
    mTabLayout = findViewById(R.id.tab_layout);
    mFilterChipGroup = findViewById(R.id.chip_group_filter);
    mCalendarContainer = findViewById(R.id.layout_calendar_container);
    mMonthTitle = findViewById(R.id.text_month_title);
    mMonthCalendarView = findViewById(R.id.month_calendar_view);
    mSelectedDayHeader = findViewById(R.id.text_selected_day_header);
    mSearchLayout = findViewById(R.id.layout_search);
    mSearchEditText = findViewById(R.id.edit_search);
    mEmptyStateView = findViewById(R.id.text_empty_state);
  }

  private void setupTabs() {
    TabLayout.Tab initialTab = mTabLayout.getTabAt(mCurrentTab);
    if (initialTab != null) {
      initialTab.select();
    }
    mTabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
      @Override
      public void onTabSelected(TabLayout.Tab tab) {
        mCurrentTab = tab.getPosition();
        updateTabVisibility();
        renderCurrentTab();
      }

      @Override
      public void onTabUnselected(TabLayout.Tab tab) {
      }

      @Override
      public void onTabReselected(TabLayout.Tab tab) {
      }
    });
  }

  private void setupFilters() {
    mFilterChipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
      if (checkedIds.contains(R.id.chip_filter_events)) {
        mCurrentFilter = Filter.EVENTS;
      } else if (checkedIds.contains(R.id.chip_filter_tasks)) {
        mCurrentFilter = Filter.TASKS;
      } else {
        mCurrentFilter = Filter.ALL;
      }
      renderCurrentTab();
    });
  }

  private void setupCalendar() {
    findViewById(R.id.button_prev_month).setOnClickListener(v -> {
      mDisplayedMonth = mDisplayedMonth.minusMonths(1);
      renderCurrentTab();
    });
    findViewById(R.id.button_next_month).setOnClickListener(v -> {
      mDisplayedMonth = mDisplayedMonth.plusMonths(1);
      renderCurrentTab();
    });
    findViewById(R.id.button_today).setOnClickListener(v -> {
      LocalDate today = LocalDate.now();
      mSelectedDate = today;
      mDisplayedMonth = YearMonth.from(today);
      renderCurrentTab();
    });
    mMonthCalendarView.setOnDateSelectedListener(date -> {
      mSelectedDate = date;
      renderCurrentTab();
    });
  }

  private void setupSearch() {
    mSearchEditText.addTextChangedListener(new TextWatcher() {
      @Override
      public void beforeTextChanged(CharSequence s, int start, int count, int after) {
      }

      @Override
      public void onTextChanged(CharSequence s, int start, int before, int count) {
        mSearchQuery = s != null ? s.toString() : "";
        if (mCurrentTab == TAB_ALL) {
          renderCurrentTab();
        }
      }

      @Override
      public void afterTextChanged(Editable s) {
      }
    });
  }

  private void updateTabVisibility() {
    mFilterChipGroup.setVisibility(mCurrentTab == TAB_UPCOMING ? View.VISIBLE : View.GONE);
    mCalendarContainer.setVisibility(mCurrentTab == TAB_CALENDAR ? View.VISIBLE : View.GONE);
    mSearchLayout.setVisibility(mCurrentTab == TAB_ALL ? View.VISIBLE : View.GONE);
  }

  private void renderCurrentTab() {
    LocalDateTime now = DateTimeHelper.getCurrentLocalDateTime();
    List<ListItem> items;
    String emptyMessage;

    if (mCurrentTab == TAB_CALENDAR) {
      LocalDate today = now.toLocalDate();
      LocalDate monthStart = mDisplayedMonth.atDay(1);
      LocalDate monthEnd = mDisplayedMonth.atEndOfMonth();
      Map<LocalDate, DayMarker> markers = EventOccurrenceBuilder.buildMonthMarkers(mAllModels, monthStart, monthEnd, now);
      mMonthTitle.setText(DateTimeHelper.formatMonthYear(monthStart));
      mMonthCalendarView.setState(mDisplayedMonth, mSelectedDate, today, markers);
      mSelectedDayHeader.setText(DateTimeHelper.formatDisplayDate(mSelectedDate));

      items = EventOccurrenceBuilder.buildForDay(mAllModels, mSelectedDate, now);
      mAdapter.setShowFullDate(false);
      emptyMessage = getString(R.string.empty_day_events, DateTimeHelper.formatDisplayDate(mSelectedDate));
    } else if (mCurrentTab == TAB_ALL) {
      items = EventOccurrenceBuilder.buildAll(mAllModels, now, mSearchQuery);
      mAdapter.setShowFullDate(true);
      emptyMessage = getString(R.string.empty_all);
    } else {
      items = EventOccurrenceBuilder.buildUpcoming(mAllModels, now, mCurrentFilter);
      mAdapter.setShowFullDate(true);
      emptyMessage = getString(R.string.empty_upcoming);
    }

    mAdapter.submitList(items);
    if (items.isEmpty()) {
      mEmptyStateView.setText(emptyMessage);
      mEmptyStateView.setVisibility(View.VISIBLE);
    } else {
      mEmptyStateView.setVisibility(View.GONE);
    }
  }

  @Override
  public void onEventClick(@NonNull AlarmModel model) {
    safeStartActivity(ZettelIntentHelper.buildOpenIntent(this, model));
  }

  @Override
  public void onDeleteClick(@NonNull AlarmModel model) {
    new AlertDialog.Builder(this)
        .setTitle(R.string.confirm_delete_title)
        .setMessage(R.string.confirm_delete_message)
        .setPositiveButton(R.string.action_delete, (dialog, which) -> {
          String replacement = model.transformCommented();
          mRepository.delete(model);
          safeStartActivity(ZettelIntentHelper.buildReplaceIntent(this, model, replacement));
        })
        .setNegativeButton(R.string.action_cancel, null)
        .show();
  }

  @Override
  public void onCheckTaskClick(@NonNull AlarmModel model) {
    String replacement = model.transformChecked();
    mRepository.delete(model);
    safeStartActivity(ZettelIntentHelper.buildReplaceIntent(this, model, replacement));
  }

  private void safeStartActivity(@NonNull Intent intent) {
    try {
      startActivity(intent);
    } catch (SecurityException e) {
      Log.e(TAG, "Missing permission to open Zettel Notes", e);
      updatePermissionBanner();
      ToastsHelper.showToast(this, e.getMessage() != null ? e.getMessage() : e.toString());
    } catch (Exception e) {
      Log.e(TAG, "Failed launching intent", e);
      ToastsHelper.showToast(this, e.getMessage() != null ? e.getMessage() : e.toString());
    }
  }

  private void updatePermissionBanner() {
    String broadcastPermission = ZettelIntentHelper.getBroadcastPermission(this);
    if (broadcastPermission != null && permissionNotGranted(broadcastPermission)) {
      showPermissionBanner(
          getString(R.string.perm_broadcast_message),
          v -> ActivityCompat.requestPermissions(this, new String[]{broadcastPermission}, REQ_CODE_PERMISSION_ZETTEL_BROADCAST));
      return;
    }

    if (VERSION.SDK_INT >= VERSION_CODES.TIRAMISU && permissionNotGranted(permission.POST_NOTIFICATIONS)) {
      showPermissionBanner(
          getString(R.string.perm_notifications_message),
          v -> ActivityCompat.requestPermissions(
              this, new String[]{permission.POST_NOTIFICATIONS}, REQ_CODE_PERMISSION_POST_NOTIFICATION));
      return;
    }

    if (VERSION.SDK_INT >= VERSION_CODES.S && !mAlarmHelper.canScheduleAlarms()) {
      Intent settingsIntent = new Intent(
          Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
          android.net.Uri.parse("package:" + getPackageName()));
      showPermissionBanner(
          getString(R.string.perm_exact_alarm_message),
          v -> safeStartActivity(settingsIntent));
      return;
    }

    mPermissionBanner.setVisibility(View.GONE);
  }

  private void showPermissionBanner(@NonNull String message, @NonNull View.OnClickListener action) {
    mPermissionMessage.setText(message);
    mPermissionAllowButton.setOnClickListener(action);
    mPermissionBanner.setVisibility(View.VISIBLE);
  }

  private boolean permissionNotGranted(@NonNull String perm) {
    return ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED;
  }

  @Override
  public void onRequestPermissionsResult(
      int requestCode,
      @NonNull String[] permissions,
      @NonNull int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    updatePermissionBanner();
  }
}