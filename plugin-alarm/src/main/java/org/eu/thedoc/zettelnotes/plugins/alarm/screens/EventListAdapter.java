package org.eu.thedoc.zettelnotes.plugins.alarm.screens;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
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
 * Multi-view-type {@link ListAdapter} rendering section headers and event cards
 * with RTL-safe, properly mutated drawable tinting.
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
        return oldItem.section == newItem.section && oldItem.sectionCount == newItem.sectionCount;
      }
      return Objects.equals(oldItem.occurrence, newItem.occurrence);
    }
  };

  private final Listener mListener;
  private boolean mShowFullDate = false;

  public EventListAdapter(@NonNull Listener listener) {
    super(DIFF_CALLBACK);
    mListener = listener;
  }

  public void setShowFullDate(boolean showFullDate) {
    if (mShowFullDate != showFullDate) {
      mShowFullDate = showFullDate;
      notifyItemRangeChanged(0, getItemCount());
    }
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
      headerHolder.bind(item.section, item.sectionCount);
    } else if (holder instanceof EventViewHolder eventHolder && item.occurrence != null) {
      eventHolder.bind(item.occurrence, mShowFullDate, mListener);
    }
  }

  static final class HeaderViewHolder
      extends RecyclerView.ViewHolder {

    private final TextView mTitleView;
    private final TextView mCountView;
    private final int mColorError;
    private final int mColorPrimary;

    HeaderViewHolder(@NonNull View itemView) {
      super(itemView);
      mTitleView = itemView.findViewById(R.id.text_section_title);
      mCountView = itemView.findViewById(R.id.text_section_count);
      mColorError = MaterialColors.getColor(
          itemView, androidx.appcompat.R.attr.colorError, ContextCompat.getColor(itemView.getContext(), android.R.color.holo_red_dark));
      mColorPrimary = MaterialColors.getColor(
          itemView, androidx.appcompat.R.attr.colorPrimary, ContextCompat.getColor(itemView.getContext(), android.R.color.holo_blue_dark));
    }

    void bind(@NonNull Section section, int count) {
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
      mCountView.setText(String.valueOf(count));
    }
  }

  static final class EventViewHolder
      extends RecyclerView.ViewHolder {

    private final MaterialCardView mCardView;
    private final TextView mTimeView;
    private final TextView mRepeatView;
    private final TextView mTitleView;
    private final TextView mMetaView;
    private final AppCompatImageButton mCheckButton;
    private final AppCompatImageButton mDeleteButton;
    private final int mColorPrimary;
    private final int mColorError;
    private final int mColorOnSurface;
    private final int mColorOnSurfaceVariant;

    EventViewHolder(@NonNull View itemView) {
      super(itemView);
      mCardView = itemView.findViewById(R.id.card_view);
      mTimeView = itemView.findViewById(R.id.text_view_time);
      mRepeatView = itemView.findViewById(R.id.text_view_repeat);
      mTitleView = itemView.findViewById(R.id.text_view_text);
      mMetaView = itemView.findViewById(R.id.text_view_meta);
      mCheckButton = itemView.findViewById(R.id.buttonCheck);
      mDeleteButton = itemView.findViewById(R.id.buttonDelete);

      Context ctx = itemView.getContext();
      mColorPrimary = MaterialColors.getColor(
          itemView, androidx.appcompat.R.attr.colorPrimary, ContextCompat.getColor(ctx, android.R.color.holo_blue_dark));
      mColorError = MaterialColors.getColor(
          itemView, androidx.appcompat.R.attr.colorError, ContextCompat.getColor(ctx, android.R.color.holo_red_dark));
      mColorOnSurface = MaterialColors.getColor(
          itemView, com.google.android.material.R.attr.colorOnSurface, ContextCompat.getColor(ctx, android.R.color.black));
      mColorOnSurfaceVariant = MaterialColors.getColor(
          itemView, com.google.android.material.R.attr.colorOnSurfaceVariant, mColorOnSurface);
    }

    void bind(@NonNull EventOccurrence occurrence, boolean showFullDate, @NonNull Listener listener) {
      AlarmModel model = occurrence.model;
      String timeLabel = DateTimeHelper.formatDisplayTime(occurrence.minuteOfDay, occurrence.allDay);
      if (showFullDate) {
        timeLabel = DateTimeHelper.formatDisplayDate(occurrence.date) + " · " + timeLabel;
      }
      mTimeView.setText(timeLabel);

      int accentColor = occurrence.overdue ? mColorError : mColorPrimary;
      mTimeView.setTextColor(accentColor);
      tintStartDrawable(mTimeView, accentColor);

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

      mTitleView.setText(model.getEffectiveTitle());
      if (model.isChecked()) {
        mTitleView.setPaintFlags(mTitleView.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        mTitleView.setTextColor(mColorOnSurfaceVariant);
      } else {
        mTitleView.setPaintFlags(mTitleView.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
        mTitleView.setTextColor(mColorOnSurface);
      }

      String category = model.getCategory() != null ? model.getCategory().trim() : "";
      String fileTitle = model.getFileTitle() != null ? model.getFileTitle().trim() : "";
      if (!category.isEmpty() && !fileTitle.isEmpty()) {
        mMetaView.setText(category + " · " + fileTitle);
      } else if (!fileTitle.isEmpty()) {
        mMetaView.setText(fileTitle);
      } else {
        mMetaView.setText(category);
      }
      tintStartDrawable(mMetaView, mColorOnSurfaceVariant);

      mCheckButton.setVisibility(model.isTask() && !model.isChecked() ? View.VISIBLE : View.GONE);
      mCardView.setOnClickListener(v -> listener.onEventClick(model));
      mCheckButton.setOnClickListener(v -> listener.onCheckTaskClick(model));
      mDeleteButton.setOnClickListener(v -> listener.onDeleteClick(model));
    }

    private static void tintStartDrawable(@NonNull TextView view, int color) {
      Drawable[] drawables = TextViewCompat.getCompoundDrawablesRelative(view);
      Drawable start = drawables[0];
      if (start != null) {
        Drawable mutated = DrawableCompat.wrap(start.mutate());
        DrawableCompat.setTint(mutated, color);
        TextViewCompat.setCompoundDrawablesRelative(view, mutated, drawables[1], drawables[2], drawables[3]);
      }
    }
  }
}
