package com.qunyu.feishu.lite.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 通用 UI 工具：按 Material 3 规范构造卡片、按钮、图标、对话框、Snackbar 等。 */
public final class Qy {
    private Qy() {}

    public static int dp(float v) {
        return Math.round(v * QyTheme.density);
    }

    public static GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    public static GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    public static RippleDrawable ripple(int contentColor, float radiusDp, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), round(contentColor, radiusDp), null);
    }

    public static int alpha(int color, int a) {
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }

    public static TextView tv(String text, float sizeSp, int color, int weight) {
        TextView t = new TextView(QyAppHolder.ctx());
        t.setText(text == null ? "" : text);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        if (weight == 1) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        else if (weight == 2) t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        else t.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        t.setLineSpacing(0, 1.12f);
        return t;
    }

    public static TextView tv(Context c, String text, float sizeSp, int color, int weight) {
        TextView t = tv(text, sizeSp, color, weight);
        return t;
    }

    /** 持有 Application Context，供无参工具方法创建视图时使用 */
    public static class QyAppHolder {
        static Context app;
        static Context ctx() {
            return app;
        }
    }

    public static void initApp(Context c) {
        QyAppHolder.app = c.getApplicationContext();
    }

    private static void setIcon(TextView t, int iconRes, int tint, int sizeDp) {
        if (iconRes == 0) return;
        Drawable d = t.getContext().getDrawable(iconRes);
        if (d != null) {
            d = d.mutate();
            d.setTint(tint);
            int s = dp(sizeDp);
            d.setBounds(0, 0, s, s);
            t.setCompoundDrawables(d, null, null, null);
            t.setCompoundDrawablePadding(dp(8));
        }
    }

    /** 填充按钮（Filled / Tonal / Outlined 由背景色决定） */
    public static TextView btn(Context c, String text, int bg, int fg, int iconRes, boolean outlined) {
        TextView t = tv(text, 14, fg, 1);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setMinHeight(dp(40));
        t.setPadding(dp(20), dp(10), dp(20), dp(10));
        int ripple = alpha(fg, 0x2E);
        if (outlined) {
            GradientDrawable g = round(Color.TRANSPARENT, 20);
            g.setStroke(Math.max(1, dp(1)), QyTheme.outline);
            t.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), g, null));
        } else {
            t.setBackground(ripple(bg, 20, ripple));
        }
        setIcon(t, iconRes, fg, 18);
        t.setClickable(true);
        return t;
    }

    public static TextView filled(Context c, String text, int iconRes) {
        return btn(c, text, QyTheme.primary, QyTheme.onPrimary, iconRes, false);
    }

    public static TextView tonal(Context c, String text, int iconRes) {
        return btn(c, text, QyTheme.secondaryContainer, QyTheme.onSecondaryContainer, iconRes, false);
    }

    public static TextView outlined(Context c, String text, int iconRes) {
        return btn(c, text, Color.TRANSPARENT, QyTheme.primary, iconRes, true);
    }

    public static TextView textBtn(Context c, String text, int fg) {
        TextView t = tv(text, 14, fg, 1);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setMinHeight(dp(40));
        t.setPadding(dp(12), dp(10), dp(12), dp(10));
        t.setBackground(ripple(Color.TRANSPARENT, 20, alpha(fg, 0x2E)));
        t.setClickable(true);
        return t;
    }

    public static ImageView iconView(Context c, int iconRes, int tint, int sizeDp) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(iconRes);
        iv.setColorFilter(tint);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int pad = dp(Math.max(0f, (sizeDp - 24) / 2f));
        iv.setPadding(pad, pad, pad, pad);
        iv.setLayoutParams(new ViewGroup.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return iv;
    }

    /** 可点击的图标按钮（40dp 触摸目标，圆形水波） */
    public static ImageView iconBtn(Context c, int iconRes, int tint, int bg, View.OnClickListener l) {
        ImageView iv = iconView(c, iconRes, tint, 40);
        iv.setBackground(ripple(bg, 20, alpha(tint, 0x2E)));
        iv.setClickable(true);
        iv.setOnClickListener(l);
        return iv;
    }

    /** 圆形图标徽章（如来源类型、通道图标） */
    public static FrameLayout badge(Context c, int iconRes, int bg, int tint, int sizeDp) {
        FrameLayout f = new FrameLayout(c);
        f.setBackground(oval(bg));
        ImageView iv = new ImageView(c);
        iv.setImageResource(iconRes);
        iv.setColorFilter(tint);
        int s = Math.round(sizeDp * 0.52f);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(s), dp(s), Gravity.CENTER);
        f.addView(iv, lp);
        f.setLayoutParams(new ViewGroup.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return f;
    }

    /** 圆角卡片（filled tonal 风格） */
    public static LinearLayout card(Context c) {
        return card(c, QyTheme.scLow, 16, 16);
    }

    public static LinearLayout card(Context c, int bg, float radiusDp, int paddingDp) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(bg, radiusDp));
        int p = dp(paddingDp);
        l.setPadding(p, p, p, p);
        return l;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(QyTheme.outlineVariant);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(8);
        v.setLayoutParams(lp);
        return v;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    public static LinearLayout.LayoutParams match() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams match(int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(topDp);
        return p;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static ScrollView scroll(Context c) {
        ScrollView sv = new ScrollView(c);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setBackgroundColor(QyTheme.surface);
        return sv;
    }

    /** 页面标题区：大标题 + 可选副标题 */
    public static LinearLayout header(Context c, String title, String subtitle) {
        LinearLayout l = col(c);
        l.setPadding(dp(20), dp(20), dp(20), dp(4));
        TextView t = tv(title, 26, QyTheme.onSurface, 1);
        l.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = tv(subtitle, 13, QyTheme.onSurfaceVariant, 0);
            LinearLayout.LayoutParams sp = match(4);
            l.addView(s, sp);
        }
        return l;
    }

    /** Material 3 筛选芯片（Filter Chip）：选中为 secondaryContainer，未选中为描边 */
    public static TextView chip(Context c, String text, boolean selected) {
        TextView t = tv(c, text, 13, selected ? QyTheme.onSecondaryContainer : QyTheme.onSurfaceVariant, 1);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setMinHeight(dp(32));
        t.setPadding(dp(14), dp(6), dp(14), dp(6));
        int ripple = alpha(selected ? QyTheme.onSecondaryContainer : QyTheme.onSurface, 0x24);
        if (selected) {
            t.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), round(QyTheme.secondaryContainer, 8), null));
        } else {
            GradientDrawable g = round(Color.TRANSPARENT, 8);
            g.setStroke(Math.max(1, dp(1)), QyTheme.outline);
            t.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), g, null));
        }
        t.setClickable(true);
        return t;
    }

    /** 小标签（卡片内展示通道名等） */
    public static TextView tag(Context c, String text, int bg, int fg) {
        TextView t = tv(c, text, 11, fg, 1);
        t.setPadding(dp(8), dp(3), dp(8), dp(3));
        t.setBackground(round(bg, 6));
        t.setSingleLine(true);
        return t;
    }

    /** 水平可滚动的按钮行（窄屏下不换行、不挤压） */
    public static android.widget.HorizontalScrollView btnRow(Context c, View... views) {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < views.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = dp(8);
            row.addView(views[i], lp);
        }
        hs.addView(row, new android.widget.HorizontalScrollView.LayoutParams(android.widget.HorizontalScrollView.LayoutParams.WRAP_CONTENT, android.widget.HorizontalScrollView.LayoutParams.WRAP_CONTENT));
        return hs;
    }

    /** 区块小标题 */
    public static TextView section(Context c, String text) {
        TextView t = tv(text, 14, QyTheme.onSurface, 1);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.leftMargin = dp(4);
        p.topMargin = dp(22);
        p.bottomMargin = dp(10);
        t.setLayoutParams(p);
        return t;
    }

    /** 等宽字体文本（日志） */
    public static TextView mono(Context c, String text, float sizeSp, int color) {
        TextView t = new TextView(c);
        t.setText(text == null ? "" : text);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        t.setTypeface(Typeface.MONOSPACE);
        t.setLineSpacing(0, 1.25f);
        t.setTextIsSelectable(true);
        return t;
    }

    // ---------------- 窗口与系统栏 ----------------

    @SuppressWarnings("deprecation")
    public static void fullScreen(Activity a) {
        Window w = a.getWindow();
        w.setStatusBarColor(QyTheme.surface);
        w.setNavigationBarColor(QyTheme.scLow);
        w.setBackgroundDrawable(new ColorDrawable(QyTheme.surface));
        View decor = w.getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (!QyTheme.dark) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(flags);
    }

    // ---------------- Snackbar ----------------

    public static void snack(Activity a, String msg) {
        if (a == null || a.isFinishing()) return;
        ViewGroup content = a.findViewById(android.R.id.content);
        if (content == null) return;
        final TextView t = tv(msg, 14, QyTheme.inverseOnSurface, 0);
        t.setBackground(round(QyTheme.inverseSurface, 12));
        t.setPadding(dp(16), dp(14), dp(16), dp(14));
        t.setElevation(dp(6));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM;
        lp.setMargins(dp(16), 0, dp(16), dp(96));
        content.addView(t, lp);
        t.setAlpha(0f);
        t.animate().alpha(1f).setDuration(160).start();
        t.postDelayed(new Runnable() {
            @Override
            public void run() {
                t.animate().alpha(0f).setDuration(220).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        try { content.removeView(t); } catch (Exception ignored) {}
                    }
                }).start();
            }
        }, 2800);
    }

    // ---------------- 对话框 ----------------

    private static Dialog buildDialog(Activity a, String title, String msg, String[] btnTexts, final Runnable[] actions) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(24);
        box.setPadding(p, p, p, dp(12));
        box.setBackground(round(QyTheme.scHigh, 28));
        if (title != null && !title.isEmpty()) {
            box.addView(tv(title, 20, QyTheme.onSurface, 0));
        }
        if (msg != null && !msg.isEmpty()) {
            TextView m = tv(a, msg, 14, QyTheme.onSurfaceVariant, 0);
            m.setLineSpacing(dp(2), 1.15f);
            int topMargin = title != null && !title.isEmpty() ? 12 : 0;
            // 竖屏下约 200 字就会把底部按钮挤出屏幕，长文案一律放进受限高度的滚动容器
            if (msg.length() > 200) {
                ScrollView sv = new ScrollView(a);
                sv.setVerticalScrollBarEnabled(false);
                sv.addView(m);
                LinearLayout.LayoutParams sp = match(topMargin);
                sp.height = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.5f);
                box.addView(sv, sp);
            } else {
                box.addView(m, match(topMargin));
            }
        }
        LinearLayout row = row(a);
        row.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rp = match(18);
        box.addView(row, rp);
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(box);
        for (int i = 0; i < btnTexts.length; i++) {
            final int idx = i;
            int color = i == btnTexts.length - 1 ? QyTheme.primary : QyTheme.onSurfaceVariant;
            TextView b = textBtn(a, btnTexts[i], color);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    d.dismiss();
                    if (actions[idx] != null) actions[idx].run();
                }
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.leftMargin = dp(4);
            row.addView(b, blp);
        }
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.42f;
            w.setAttributes(lp);
        }
        d.show();
        Window w2 = d.getWindow();
        if (w2 != null) {
            int width = a.getResources().getDisplayMetrics().widthPixels;
            w2.setLayout(Math.min(width - dp(48), dp(360)), ViewGroup.LayoutParams.WRAP_CONTENT);
            w2.setGravity(Gravity.CENTER);
        }
        return d;
    }

    public static void alert(Activity a, String title, String msg) {
        buildDialog(a, title, msg, new String[]{"知道了"}, new Runnable[]{null});
    }

    public static void confirm(Activity a, String title, String msg, String okText, Runnable onOk) {
        buildDialog(a, title, msg, new String[]{"取消", okText}, new Runnable[]{null, onOk});
    }

    public static void confirmDanger(Activity a, String title, String msg, String okText, Runnable onOk) {
        buildDialog(a, title, msg, new String[]{"取消", okText}, new Runnable[]{null, onOk});
    }

    /** 不可取消的二选一对话框（如首次启动的用户协议）：返回键 / 点击外部均不会关闭 */
    public static void choose(Activity a, String title, String msg, String cancelText, String okText, Runnable onCancel, Runnable onOk) {
        Dialog d = buildDialog(a, title, msg, new String[]{cancelText, okText}, new Runnable[]{onCancel, onOk});
        d.setCancelable(false);
        d.setCanceledOnTouchOutside(false);
    }
}
