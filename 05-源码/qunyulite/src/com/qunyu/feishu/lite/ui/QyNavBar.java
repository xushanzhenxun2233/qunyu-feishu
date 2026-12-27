package com.qunyu.feishu.lite.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Material 3 底部导航栏：图标 + 药丸形选中指示器 + 文字标签。 */
public class QyNavBar extends LinearLayout {
    public interface Listener {
        void onTab(int index);
    }

    private static class Item {
        FrameLayout indicator;
        ImageView icon;
        TextView label;
    }

    private final Item[] items;
    private int selected = -1;
    private final Listener listener;

    public QyNavBar(Context c, int[] icons, String[] labels, Listener l) {
        super(c);
        this.listener = l;
        setOrientation(HORIZONTAL);
        setBackgroundColor(QyTheme.surface);
        setElevation(Qy.dp(2));
        int h = Qy.dp(76);
        items = new Item[icons.length];
        for (int i = 0; i < icons.length; i++) {
            final int idx = i;
            Item it = new Item();
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setPadding(0, Qy.dp(10), 0, Qy.dp(8));
            col.setBackgroundColor(0x00000000);

            it.indicator = new FrameLayout(c);
            it.icon = new ImageView(c);
            it.icon.setImageResource(icons[i]);
            int is = Qy.dp(24);
            it.indicator.addView(it.icon, new FrameLayout.LayoutParams(is, is, Gravity.CENTER));
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Qy.dp(64), Qy.dp(32));
            col.addView(it.indicator, ip);

            it.label = Qy.tv(c, labels[i], 12, QyTheme.onSurfaceVariant, 1);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Qy.dp(4);
            col.addView(it.label, lp);

            col.setClickable(true);
            col.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (listener != null) listener.onTab(idx);
                }
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, h, 1f);
            addView(col, cp);
            items[i] = it;
        }
        select(0);
    }

    public void select(int index) {
        if (index == selected) return;
        selected = index;
        for (int i = 0; i < items.length; i++) {
            boolean on = i == index;
            Item it = items[i];
            if (on) {
                it.indicator.setBackground(Qy.round(QyTheme.secondaryContainer, 16));
                it.icon.setColorFilter(QyTheme.onSecondaryContainer);
                it.label.setTextColor(QyTheme.onSurface);
            } else {
                it.indicator.setBackground(null);
                it.icon.setColorFilter(QyTheme.onSurfaceVariant);
                it.label.setTextColor(QyTheme.onSurfaceVariant);
            }
        }
    }

    public int getSelected() {
        return selected;
    }
}
