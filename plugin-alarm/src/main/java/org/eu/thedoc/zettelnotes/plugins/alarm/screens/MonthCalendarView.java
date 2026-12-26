package org.eu.thedoc.zettelnotes.plugins.alarm.screens;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Paint.Align;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import com.google.android.material.color.MaterialColors;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.time.temporal.WeekFields;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import org.eu.thedoc.zettelnotes.plugins.alarm.screens.EventOccurrenceBuilder.DayMarker;

/**
 * Lightweight, allocation-free Material 3 month calendar grid with event/overdue dot indicators
 * and locale-aware first day of week.
 */
public class MonthCalendarView
    extends View {

  public interface OnDateSelectedListener {
    void onDateSelected(@NonNull LocalDate date);
  }

  private static final int DAYS_IN_WEEK = 7;

  private final Paint mHeaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint mDayTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint mSelectedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint mTodayStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint mDotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

  private final int mColorOnSurface;
  private final int mColorOnSurfaceVariant;
  private final int mColorPrimary;
  private final int mColorOnPrimary;
  private final int mColorError;

  private final float mHeaderHeight;
  private final float mRowHeight;
  private final float mDayCircleRadius;
  private final float mDotRadius;
  private final float mDotSpacing;
  private final float mDotOffsetY;
  private final DayOfWeek mFirstDayOfWeek;
  private final String[] mDayLabels = new String[DAYS_IN_WEEK];

  private YearMonth mDisplayedMonth = YearMonth.now();
  private LocalDate mSelectedDate = LocalDate.now();
  private LocalDate mToday = LocalDate.now();
  private Map<LocalDate, DayMarker> mMarkers = Collections.emptyMap();
  private int mNumRows = 6;
  private int mStartOffset = 0;

  @Nullable
  private OnDateSelectedListener mListener;

  public MonthCalendarView(Context context) {
    this(context, null);
  }

  public MonthCalendarView(Context context, @Nullable AttributeSet attrs) {
    this(context, attrs, 0);
  }

  public MonthCalendarView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
    super(context, attrs, defStyleAttr);

    mColorOnSurface = MaterialColors.getColor(
        this, com.google.android.material.R.attr.colorOnSurface, ContextCompat.getColor(context, android.R.color.black));
    mColorOnSurfaceVariant = MaterialColors.getColor(
        this, com.google.android.material.R.attr.colorOnSurfaceVariant, mColorOnSurface);
    mColorPrimary = MaterialColors.getColor(
        this, com.google.android.material.R.attr.colorPrimary, ContextCompat.getColor(context, android.R.color.holo_blue_dark));
    mColorOnPrimary = MaterialColors.getColor(
        this, com.google.android.material.R.attr.colorOnPrimary, ContextCompat.getColor(context, android.R.color.white));
    mColorError = MaterialColors.getColor(
        this, com.google.android.material.R.attr.colorError, ContextCompat.getColor(context, android.R.color.holo_red_dark));

    mHeaderHeight = dp(28);
    mRowHeight = dp(48);
    mDayCircleRadius = dp(17);
    mDotRadius = dp(2.4f);
    mDotSpacing = dp(6.5f);
    mDotOffsetY = dp(12.5f);

    mHeaderPaint.setTextAlign(Align.CENTER);
    mHeaderPaint.setTextSize(sp(12));
    mHeaderPaint.setTypeface(Typeface.DEFAULT_BOLD);
    mHeaderPaint.setColor(mColorOnSurfaceVariant);

    mDayTextPaint.setTextAlign(Align.CENTER);
    mDayTextPaint.setTextSize(sp(14));

    mSelectedPaint.setStyle(Paint.Style.FILL);
    mSelectedPaint.setColor(mColorPrimary);

    mTodayStrokePaint.setStyle(Paint.Style.STROKE);
    mTodayStrokePaint.setStrokeWidth(dp(1.5f));
    mTodayStrokePaint.setColor(mColorPrimary);

    mDotPaint.setStyle(Paint.Style.FILL);

    Locale locale = Locale.getDefault();
    mFirstDayOfWeek = WeekFields.of(locale).getFirstDayOfWeek();
    for (int i = 0; i < DAYS_IN_WEEK; i++) {
      DayOfWeek day = mFirstDayOfWeek.plus(i);
      mDayLabels[i] = day.getDisplayName(TextStyle.NARROW, locale);
    }

    recomputeGrid();
  }

  public void setOnDateSelectedListener(@Nullable OnDateSelectedListener listener) {
    mListener = listener;
  }

  public void setState(
      @NonNull YearMonth month,
      @NonNull LocalDate selectedDate,
      @NonNull LocalDate today,
      @NonNull Map<LocalDate, DayMarker> markers) {
    boolean monthChanged = !mDisplayedMonth.equals(month);
    mDisplayedMonth = month;
    mSelectedDate = selectedDate;
    mToday = today;
    mMarkers = markers;
    if (monthChanged) {
      recomputeGrid();
      requestLayout();
    }
    invalidate();
  }

  private void recomputeGrid() {
    LocalDate firstOfMonth = mDisplayedMonth.atDay(1);
    int firstDow = firstOfMonth.getDayOfWeek().getValue();
    int startDow = mFirstDayOfWeek.getValue();
    mStartOffset = (firstDow - startDow + DAYS_IN_WEEK) % DAYS_IN_WEEK;
    int daysInMonth = mDisplayedMonth.lengthOfMonth();
    mNumRows = (mStartOffset + daysInMonth + DAYS_IN_WEEK - 1) / DAYS_IN_WEEK;
  }

  @Override
  protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
    int width = MeasureSpec.getSize(widthMeasureSpec);
    int height = (int) Math.ceil(mHeaderHeight + mNumRows * mRowHeight + getPaddingTop() + getPaddingBottom());
    setMeasuredDimension(width, height);
  }

  @Override
  protected void onDraw(@NonNull Canvas canvas) {
    super.onDraw(canvas);

    float padLeft = getPaddingLeft();
    float padTop = getPaddingTop();
    float contentWidth = getWidth() - padLeft - getPaddingRight();
    if (contentWidth <= 0f) {
      return;
    }
    float cellWidth = contentWidth / DAYS_IN_WEEK;

    // Weekday headers
    float headerBaseline = padTop + mHeaderHeight * 0.65f;
    for (int col = 0; col < DAYS_IN_WEEK; col++) {
      float cx = padLeft + (col + 0.5f) * cellWidth;
      canvas.drawText(mDayLabels[col], cx, headerBaseline, mHeaderPaint);
    }

    // Days
    int daysInMonth = mDisplayedMonth.lengthOfMonth();
    Paint.FontMetrics fm = mDayTextPaint.getFontMetrics();
    float textOffsetY = -(fm.ascent + fm.descent) / 2f;

    for (int day = 1; day <= daysInMonth; day++) {
      int cellIndex = mStartOffset + (day - 1);
      int row = cellIndex / DAYS_IN_WEEK;
      int col = cellIndex % DAYS_IN_WEEK;
      if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) {
        col = DAYS_IN_WEEK - 1 - col;
      }

      float cx = padLeft + (col + 0.5f) * cellWidth;
      float cy = padTop + mHeaderHeight + (row + 0.5f) * mRowHeight - dp(2);

      LocalDate date = mDisplayedMonth.atDay(day);
      boolean isSelected = date.equals(mSelectedDate);
      boolean isToday = date.equals(mToday);

      if (isSelected) {
        canvas.drawCircle(cx, cy, mDayCircleRadius, mSelectedPaint);
        mDayTextPaint.setColor(mColorOnPrimary);
        mDayTextPaint.setTypeface(Typeface.DEFAULT_BOLD);
      } else if (isToday) {
        canvas.drawCircle(cx, cy, mDayCircleRadius, mTodayStrokePaint);
        mDayTextPaint.setColor(mColorPrimary);
        mDayTextPaint.setTypeface(Typeface.DEFAULT_BOLD);
      } else {
        mDayTextPaint.setColor(mColorOnSurface);
        mDayTextPaint.setTypeface(Typeface.DEFAULT);
      }

      canvas.drawText(String.valueOf(day), cx, cy + textOffsetY, mDayTextPaint);

      DayMarker marker = mMarkers.get(date);
      if (marker != null && marker.count > 0) {
        int dots = Math.min(3, marker.count);
        float startX = cx - ((dots - 1) * mDotSpacing) / 2f;
        float dotY = cy + mDotOffsetY;
        if (isSelected) {
          mDotPaint.setColor(mColorOnPrimary);
        } else if (marker.hasOverdue) {
          mDotPaint.setColor(mColorError);
        } else {
          mDotPaint.setColor(mColorPrimary);
        }
        for (int i = 0; i < dots; i++) {
          canvas.drawCircle(startX + i * mDotSpacing, dotY, mDotRadius, mDotPaint);
        }
      }
    }
  }

  @Override
  public boolean onTouchEvent(MotionEvent event) {
    if (event.getAction() == MotionEvent.ACTION_UP) {
      LocalDate date = dateAt(event.getX(), event.getY());
      if (date != null) {
        performClick();
        if (mListener != null) {
          mListener.onDateSelected(date);
        }
        return true;
      }
    } else if (event.getAction() == MotionEvent.ACTION_DOWN) {
      return true;
    }
    return super.onTouchEvent(event);
  }

  @Override
  public boolean performClick() {
    return super.performClick();
  }

  @Nullable
  private LocalDate dateAt(float x, float y) {
    float padLeft = getPaddingLeft();
    float padTop = getPaddingTop();
    float contentWidth = getWidth() - padLeft - getPaddingRight();
    if (contentWidth <= 0f || x < padLeft || x > getWidth() - getPaddingRight()) {
      return null;
    }
    float localY = y - padTop - mHeaderHeight;
    if (localY < 0f) {
      return null;
    }
    int row = (int) (localY / mRowHeight);
    if (row < 0 || row >= mNumRows) {
      return null;
    }
    int col = (int) ((x - padLeft) / (contentWidth / DAYS_IN_WEEK));
    if (col < 0 || col >= DAYS_IN_WEEK) {
      return null;
    }
    if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) {
      col = DAYS_IN_WEEK - 1 - col;
    }
    int day = row * DAYS_IN_WEEK + col - mStartOffset + 1;
    if (day < 1 || day > mDisplayedMonth.lengthOfMonth()) {
      return null;
    }
    return mDisplayedMonth.atDay(day);
  }

  private float dp(float value) {
    return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
  }

  private float sp(float value) {
    return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, getResources().getDisplayMetrics());
  }
}
