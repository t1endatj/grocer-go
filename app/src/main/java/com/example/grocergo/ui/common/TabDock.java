package com.example.grocergo.ui.common;

import android.content.Context;
import android.content.res.ColorStateList;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.grocergo.R;

import static com.example.grocergo.ui.common.MarketViews.get;

// dựng thanh điều hướng dưới và chạy hiệu ứng chuyển tab đang chọn
public final class TabDock extends FrameLayout {
    private LinearLayout tabs;
    private View indicator;
    private View selectedTab;
    private float startX = Float.NaN;

    public TabDock(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override protected void onFinishInflate() {
        super.onFinishInflate();
        tabs = get(this, R.id.dock_tabs);
        indicator = get(this, R.id.tab_indicator);
    }

    public void addTab(String title, int icon, boolean selected, Runnable action) {
        View tab = LayoutInflater.from(getContext()).inflate(R.layout.view_tab, tabs, false);
        ColorStateList tint = getContext().getColorStateList(R.color.dock_tab_content);
        TextView label = get(tab, R.id.label);
        label.setText(title);
        label.setTextColor(tint);
        ImageView image = get(tab, R.id.glyph);
        image.setImageResource(icon);
        image.setImageTintList(tint);
        tab.setSelected(selected);
        if (selected) selectedTab = tab;
        tab.setOnClickListener(view -> action.run());
        tabs.addView(tab);
    }

    public void slideFrom(TabDock previous) {
        if (previous != null && getTag().equals(previous.getTag())
                && previous.indicator.getWidth() > 0) {
            startX = previous.indicator.getX();
        }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, heightSpec);
        if (selectedTab != null) {
            indicator.measure(MeasureSpec.makeMeasureSpec(selectedTab.getMeasuredWidth(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(selectedTab.getMeasuredHeight(), MeasureSpec.EXACTLY));
        }
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (selectedTab == null) return;
        int x = tabs.getLeft() + selectedTab.getLeft();
        int y = tabs.getTop() + selectedTab.getTop();
        indicator.layout(x, y, x + selectedTab.getWidth(), y + selectedTab.getHeight());

        if (!Float.isNaN(startX)) {
            float offset = startX - x;
            startX = Float.NaN;
            if (offset != 0f) {
                indicator.setTranslationX(offset);
                indicator.animate().translationX(0f).setDuration(220L)
                    .setInterpolator(new DecelerateInterpolator())
                    .setUpdateListener(animation -> updateTabColors()).start();
            }
        }
        updateTabColors();
    }

    private void updateTabColors() {
        float start = indicator.getX();
        float end = start + indicator.getWidth();
        for (int i = 0; i < tabs.getChildCount(); i++) {
            View tab = tabs.getChildAt(i);
            float center = tabs.getLeft() + tab.getLeft() + tab.getWidth() / 2f;
            tab.setActivated(center >= start && center < end);
        }
    }

    @Override protected void onDetachedFromWindow() {
        indicator.animate().cancel();
        super.onDetachedFromWindow();
    }
}
