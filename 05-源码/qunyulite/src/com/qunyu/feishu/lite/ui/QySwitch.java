package com.qunyu.feishu.lite.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Material 3 开关（52×32dp 轨道 + 16/24dp 滑块，带状态过渡动画）。 */
public class QySwitch extends View {
    public interface Listener {
        void onChanged(boolean checked);
    }

    private boolean checked = false;
    private float anim = 0f;
    private ValueAnimator va;
    private Listener listener;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public QySwitch(Context c) {
        super(c);
        setClickable(true);
        setFocusable(true);
    }

    public boolean isChecked() {
        return checked;
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    public void setChecked(boolean v) {
        setChecked(v, false);
    }

    public void setChecked(boolean v, boolean animate) {
        if (checked == v) {
            anim = v ? 1f : 0f;
            invalidate();
            return;
        }
        checked = v;
        if (va != null) va.cancel();
        if (!animate) {
            anim = v ? 1f : 0f;
            invalidate();
            return;
        }
        va = ValueAnimator.ofFloat(anim, v ? 1f : 0f);
        va.setDuration(180);
        va.setInterpolator(new DecelerateInterpolator());
        va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                anim = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        va.start();
    }

    @Override
    public boolean performClick() {
        toggle();
        return super.performClick();
    }

    private void toggle() {
        setChecked(!checked, true);
        if (listener != null) listener.onChanged(checked);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(Math.round(Qy.dp(52)), Math.round(Qy.dp(32)));
    }

    private static int blend(int from, int to, float f) {
        return Color.argb(
                Math.round(Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * f),
                Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * f),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * f),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * f));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float r = h / 2f;
        // 轨道
        int track = blend(QyTheme.scHighest, QyTheme.primary, anim);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(track);
        rect.set(0, 0, w, h);
        canvas.drawRoundRect(rect, r, r, paint);
        // 未选中时的描边
        float border = (1f - anim) * Qy.dp(2);
        if (border > 0.3f) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(border);
            paint.setColor(blend(QyTheme.outline, QyTheme.primary, anim));
            float inset = border / 2f;
            rect.set(inset, inset, w - inset, h - inset);
            canvas.drawRoundRect(rect, r - inset, r - inset, paint);
        }
        // 滑块
        float thumbR = Qy.dp(8) + (Qy.dp(12) - Qy.dp(8)) * anim;
        float cx = Qy.dp(16) + (w - Qy.dp(32)) * anim;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(blend(QyTheme.outline, QyTheme.onPrimary, anim));
        canvas.drawCircle(cx, h / 2f, thumbR, paint);
    }
}
