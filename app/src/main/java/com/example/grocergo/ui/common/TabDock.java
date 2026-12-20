package com.example.grocergo.ui.common;

import static com.example.grocergo.ui.common.MarketViews.get;

import android.content.Context;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.grocergo.R;

// hiển thị bốn tab và chuyển nền chọn phía sau biểu tượng
public final class TabDock extends FrameLayout {
  private LinearLayout tabs;
  private View indicator;
  private View selectedTab;
  private float startX = Float.NaN;

  public TabDock(Context context, AttributeSet attrs) {
    super(context, attrs);
  }

  @Override
  protected void onFinishInflate() {
    super.onFinishInflate();
    tabs = get(this, R.id.dock_tabs);
    indicator = get(this, R.id.tab_indicator);
  }

  public View addTab(String title, int icon, boolean selected, Runnable action) {
    View tab = LayoutInflater.from(getContext()).inflate(R.layout.view_tab, tabs, false);
    int color = getContext().getColor(selected ? R.color.paper : R.color.muted);
    TextView label = get(tab, R.id.label);
    label.setText(title);
    label.setTextColor(color);
    if (selected) label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    ImageView image = get(tab, R.id.glyph);
    image.setImageResource(icon);
    image.setColorFilter(color);
    tab.setSelected(selected);
    tab.setContentDescription(title);
    tab.setOnClickListener(view -> action.run());
    if (selected) selectedTab = tab;
    tabs.addView(tab);
    return tab;
  }

  public void setBadge(View tab, int count) {
    TextView badge = get(tab, R.id.tab_badge);
    badge.setVisibility(count > 0 ? VISIBLE : GONE);
    badge.setText(count > 99 ? "99+" : Integer.toString(count));
    String label = MarketViews.<TextView>get(tab, R.id.label).getText().toString();
    tab.setContentDescription(count > 0 ? label + ", " + count + " món" : label);
  }

  public void slideFrom(TabDock previous) {
    if (previous != null && previous.indicator.getWidth() > 0) startX = previous.indicator.getX();
  }

  @Override
  protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
    super.onLayout(changed, left, top, right, bottom);
    if (selectedTab == null) return;
    int insetX = Math.round(4 * getResources().getDisplayMetrics().density);
    int insetY = Math.round(2 * getResources().getDisplayMetrics().density);
    int x = tabs.getLeft() + selectedTab.getLeft() + insetX;
    int y = tabs.getTop() + selectedTab.getTop() + insetY;
    indicator.layout(
        x, y, tabs.getLeft() + selectedTab.getRight() - insetX, tabs.getTop() + selectedTab.getBottom() - insetY);
    if (!Float.isNaN(startX)) {
      float offset = startX - x;
      startX = Float.NaN;
      if (offset != 0f) {
        indicator.setTranslationX(offset);
        indicator
            .animate()
            .translationX(0f)
            .setDuration(200L)
            .setInterpolator(new DecelerateInterpolator())
            .start();
      }
    }
  }

  @Override
  protected void onDetachedFromWindow() {
    indicator.animate().cancel();
    super.onDetachedFromWindow();
  }
}
