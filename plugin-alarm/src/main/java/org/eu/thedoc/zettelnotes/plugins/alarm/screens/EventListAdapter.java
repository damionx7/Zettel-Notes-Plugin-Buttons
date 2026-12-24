package org.eu.thedoc.zettelnotes.plugins.alarm.screens;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.ViewCompat;
import androidx.core.widget.TextViewCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import java.util.Objects;
import org.eu.thedoc.zettelnotes.plugins.alarm.R;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.AlarmModel;
import org.eu.thedoc.zettelnotes.plugins.alarm.parser.RecurrenceRule;
import org.eu.thedoc.zettelnotes.plugins.alarm.screens.EventOccurrenceBuilder.ListItem;
import org.eu.thedoc.zettelnotes.plugins.alarm.screens.EventOccurrenceBuilder.Section;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.DateTimeHelper;

/**
 * Multi-view-type {@link ListAdapter} rendering polished section headers and compact event cards
 * with left accent strips, time/All-day pills, dynamic 14dp icons, and italic untitled fallbacks.
 */
public class EventListAdapter
    extends ListAdapter<ListItem, RecyclerView.ViewHolder> {

  public interface Listener {
    void onEventClick(@NonNull AlarmModel model);

    void onDeleteClick(@NonNull AlarmModel model);

    void onCheckTaskClick(@NonNull AlarmModel model);
  }

  private static final DiffUtil.ItemCallback<ListItem> DIFF_CALLBACK = new DiffUtil.ItemCallback<>() {
    @Override
    public boolean areItemsTheSame(@NonNull ListItem oldItem, @NonNull ListItem newItem) {
      if (oldItem.type != newItem.type) {
        return false;
      }
      if (oldItem.type == ListItem.TYPE_HEADER) {
        return oldItem.section == newItem.section;
      }
      return oldItem.occurrence != null && newItem.occurrence != null
          && oldItem.occurrence.getStableKey().equals(newItem.occurrence.getStableKey());
    }

    @Override
    public boolean areContentsTheSame(@NonNull ListItem oldItem, @NonNull ListItem newItem) {
      if (oldItem.type == ListItem.TYPE_HEADER) {
        return oldItem.section == newItem.section
            && oldItem.sectionCount == newItem.sectionCount
            && Objects.equals(oldItem.sectionSubtitle, newItem.sectionSubtitle);
      }
      return oldItem.showDate == newItem.showDate && Objects.equals(oldItem.occurrence, newItem.occurrence);
    }
  };

  private final Listener mListener;

  public EventListAdapter(@NonNull Listener listener) {
    super(DIFF_CALLBACK);
    mListener = listener;
  }

  @Override
  public int getItemViewType(int position) {
    return getItem(position).type;
  }

  @NonNull
  @Override
  public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    LayoutInflater inflater = LayoutInflater.from(parent.getContext());
    if (viewType == ListItem.TYPE_HEADER) {
      return new HeaderViewHolder(inflater.inflate(R.layout.item_section_header, parent, false));
    }
    return new EventViewHolder(inflater.inflate(R.layout.item_view, parent, false));
  }

  @Override
  public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
    ListItem item = getItem(position);
    if (holder instanceof HeaderViewHolder headerHolder && item.section != null) {
      headerHolder.bind(item.section, item.sectionSubtitle, item.sectionCount);
    } else if (holder instanceof EventViewHolder eventHolder && item.occurrence != null) {
      eventHolder.bind(item.occurrence, item.showDate, mListener);
    }
  }

  static final class HeaderViewHolder
      extends RecyclerView.ViewHolder {

    private final TextView mTitleView;
    private final TextView mSubtitleView;
    private final TextView mCountView;
    private final int mColorError;
    private final int mColorPrimary;

    HeaderViewHolder(@NonNull View itemView) {
      super(itemView);
      mTitleView = itemView.findViewById(R.id.text_section_title);
      mSubtitleView = itemView.findViewById(R.id.text_section_subtitle);
      mCountView = itemView.findViewById(R.id.text_section_count);
      Context ctx = itemView.getContext();
      mColorError = MaterialColors.getColor(
          itemView, androidx.appcompat.R.attr.colorError, ContextCompat.getColor(ctx, android.R.color.holo_red_dark));
      mColorPrimary = MaterialColors.getColor(
          itemView, androidx.appcompat.R.attr.colorPrimary, ContextCompat.getColor(ctx, android.R.color.holo_blue_dark));
    }

    void bind(@NonNull Section section, String subtitle, int count) {
      Context ctx = itemView.getContext();
      int titleRes = switch (section) {
        case OVERDUE -> R.string.section_overdue;
        case TODAY -> R.string.section_today;
        case TOMORROW -> R.string.section_tomorrow;
        case THIS_WEEK -> R.string.section_this_week;
        case LATER -> R.string.section_later;
      };
      mTitleView.setText(ctx.getString(titleRes));
      mTitleView.setTextColor(section == Section.OVERDUE ? mColorError : mColorPrimary);
      if (subtitle != null && !subtitle.isEmpty()) {
        mSubtitleView.setText(subtitle);
        mSubtitleView.setVisibility(View.VISIBLE);
      } else {
        mSubtitleView.setText("");
        mSubtitleView.setVisibility(View.GONE);
      }
      mCountView.setText(String.valueOf(count));
    }
  }

  static final class EventViewHolder
      extends RecyclerView.ViewHolder {

    private final MaterialCardView mCardView;
    private final View mAccentBar;
    private final TextView mTimeView;
    private final TextView mRepeatView;
    private final TextView mTitleView;
    private final TextView mMetaView;
    private final AppCompatImageButton mCheckButton;
    private final AppCompatImageButton mDeleteButton;
    private final int mIconSizePx;

    private final int mColorPrimary;
    private final int mColorPrimaryContainer;
    private final int mColorOnPrimaryContainer;
    private final int mColorTertiary;
    private final int mColorError;
    private final int mColorErrorContainer;
    private final int mColorOnErrorContainer;
    private final int mColorOnSurface;
    private final int mColorOnSurfaceVariant;

    EventViewHolder(@NonNull View itemView) {
      super(itemView);
      mCardView = itemView.findViewById(R.id.card_view);
      mAccentBar = itemView.findViewById(R.id.view_accent_bar);
      mTimeView = itemView.findViewById(R.id.text_view_time);
      mRepeatView = itemView.findViewById(R.id.text_view_repeat);
      mTitleView = itemView.findViewById(R.id.text_view_text);
      mMetaView = itemView.findViewById(R.id.text_view_meta);
      mCheckButton = itemView.findViewById(R.id.buttonCheck);
      mDeleteButton = itemView.findViewById(R.id.buttonDelete);

      mIconSizePx = Math.round(TypedValue.applyDimension(
          TypedValue.COMPLEX_UNIT_DIP, 14f, itemView.getResources().getDisplayMetrics()));

      Context ctx = itemView.getContext();
      mColorPrimary = MaterialColors.getColor(
          itemView, androidx.appcompat.R.attr.colorPrimary, ContextCompat.getColor(ctx, android.R.color.holo_blue_dark));
      mColorPrimaryContainer = MaterialColors.getColor(
          itemView, com.google.android.material.R.attr.colorPrimaryContainer, mColorPrimary);
      mColorOnPrimaryContainer = MaterialColors.getColor(
          itemView, com.google.android.material.R.attr.colorOnPrimaryContainer, mColorPrimary);
      mColorTertiary = MaterialColors.getColor(
          itemView, com.google.android.material.R.attr.colorTertiary, mColorPrimary);
      mColorError = MaterialColors.getColor(
          itemView, androidx.appcompat.R.attr.colorError, ContextCompat.getColor(ctx, android.R.color.holo_red_dark));
      mColorErrorContainer = MaterialColors.getColor(
          itemView, com.google.android.material.R.attr.colorErrorContainer, mColorError);
      mColorOnErrorContainer = MaterialColors.getColor(
          itemView, com.google.android.material.R.attr.colorOnErrorContainer, mColorError);
      mColorOnSurface = MaterialColors.getColor(
          itemView, com.google.android.material.R.attr.colorOnSurface, ContextCompat.getColor(ctx, android.R.color.black));
      mColorOnSurfaceVariant = MaterialColors.getColor(
          itemView, com.google.android.material.R.attr.colorOnSurfaceVariant, mColorOnSurface);
    }

    void bind(@NonNull EventOccurrence occurrence, boolean showDate, @NonNull Listener listener) {
      Context ctx = itemView.getContext();
      AlarmModel model = occurrence.model;

      // Left accent bar: overdue -> error, task -> tertiary, event -> primary.
      int accentColor = occurrence.overdue
          ? mColorError
          : (model.isTask() ? mColorTertiary : mColorPrimary);
      mAccentBar.setBackgroundColor(accentColor);

      // Time / All day pill + dynamic icon (calendar for all-day, clock for timed).
      String timeLabel = DateTimeHelper.formatDisplayTime(occurrence.minuteOfDay, occurrence.allDay);
      if (showDate) {
        timeLabel = DateTimeHelper.formatDisplayDate(occurrence.date) + " · " + timeLabel;
      }
      mTimeView.setText(timeLabel);
      int pillBg = occurrence.overdue ? mColorErrorContainer : mColorPrimaryContainer;
      int pillFg = occurrence.overdue ? mColorOnErrorContainer : mColorOnPrimaryContainer;
      mTimeView.setTextColor(pillFg);
      ViewCompat.setBackgroundTintList(mTimeView, ColorStateList.valueOf(pillBg));
      setStartIcon(mTimeView, occurrence.allDay ? R.drawable.ic_calendar : R.drawable.ic_time, pillFg);

      // Recurrence badge.
      if (model.isRecurring()) {
        RecurrenceRule rule = RecurrenceRule.parse(model.getRecurrence());
        if (rule != null) {
          mRepeatView.setText("↻ " + rule.toDisplayLabel());
          mRepeatView.setVisibility(View.VISIBLE);
        } else {
          mRepeatView.setVisibility(View.GONE);
        }
      } else {
        mRepeatView.setVisibility(View.GONE);
      }

      // Title (never raw [scheduled]: syntax; italic muted placeholder if untitled).
      if (model.hasCustomTitle()) {
        mTitleView.setText(model.getEffectiveTitle());
        mTitleView.setTypeface(null, Typeface.NORMAL);
        mTitleView.setTextColor(model.isChecked() ? mColorOnSurfaceVariant : mColorOnSurface);
      } else {
        mTitleView.setText(ctx.getString(R.string.label_untitled_alarm));
        mTitleView.setTypeface(null, Typeface.ITALIC);
        mTitleView.setTextColor(mColorOnSurfaceVariant);
      }

      if (model.isChecked()) {
        mTitleView.setPaintFlags(mTitleView.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
      } else {
        mTitleView.setPaintFlags(mTitleView.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
      }

      // Meta (Repo · Note) with compact softened file icon.
      String category = model.getCategory() != null ? model.getCategory().trim() : "";
      String fileTitle = model.getFileTitle() != null ? model.getFileTitle().trim() : "";
      if (!category.isEmpty() && !fileTitle.isEmpty()) {
        mMetaView.setText(category + " · " + fileTitle);
      } else if (!fileTitle.isEmpty()) {
        mMetaView.setText(fileTitle);
      } else {
        mMetaView.setText(category);
      }
      setStartIcon(mMetaView, R.drawable.ic_file, mColorOnSurfaceVariant);

      mCheckButton.setVisibility(model.isTask() && !model.isChecked() ? View.VISIBLE : View.GONE);
      mCardView.setOnClickListener(v -> listener.onEventClick(model));
      mCheckButton.setOnClickListener(v -> listener.onCheckTaskClick(model));
      mDeleteButton.setOnClickListener(v -> listener.onDeleteClick(model));
    }

    private void setStartIcon(@NonNull TextView view, @DrawableRes int iconRes, int tintColor) {
      Drawable drawable = ContextCompat.getDrawable(view.getContext(), iconRes);
      if (drawable == null) {
        return;
      }
      Drawable mutated = DrawableCompat.wrap(drawable.mutate());
      DrawableCompat.setTint(mutated, tintColor);
      mutated.setBounds(0, 0, mIconSizePx, mIconSizePx);
      TextViewCompat.setCompoundDrawablesRelative(view, mutated, null, null, null);
    }
  }
}
