package com.qunyu.feishu.lite.ui;

import com.qunyu.feishu.lite.R;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Material 3 风格描边输入框：小标签 + 圆角描边容器，聚焦时描边加粗为主题色，支持密码显隐切换。 */
public class QyTextField extends LinearLayout {
    private final TextView label;
    private final TextView helper;
    private final LinearLayout box;
    private final EditText edit;
    private final ImageView eye;
    private final GradientDrawable boxBg;
    private boolean focused = false;
    private boolean error = false;
    private boolean password = false;

    public QyTextField(Context c, String labelText, String hint, int inputType, boolean multiline) {
        super(c);
        setOrientation(VERTICAL);

        label = new TextView(c);
        label.setText(labelText == null ? "" : labelText);
        label.setTextSize(12);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setTextColor(QyTheme.onSurfaceVariant);
        LayoutParams llp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        llp.leftMargin = Qy.dp(4);
        llp.bottomMargin = Qy.dp(6);
        addView(label, llp);

        box = new LinearLayout(c);
        box.setOrientation(HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        boxBg = Qy.round(QyTheme.surface, 12);
        boxBg.setStroke(Math.max(1, Qy.dp(1)), QyTheme.outlineVariant);
        box.setBackground(boxBg);

        edit = new EditText(c);
        edit.setBackground(null);
        edit.setTextSize(16);
        edit.setTextColor(QyTheme.onSurface);
        edit.setHintTextColor(QyTheme.outline);
        edit.setHint(hint == null ? "" : hint);
        edit.setPadding(Qy.dp(14), Qy.dp(14), Qy.dp(8), Qy.dp(14));
        edit.setInputType(inputType);
        password = (inputType & InputType.TYPE_TEXT_VARIATION_PASSWORD) != 0
                || (inputType & InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD) != 0
                || (inputType & InputType.TYPE_NUMBER_VARIATION_PASSWORD) != 0;
        if (password) {
            edit.setTransformationMethod(PasswordTransformationMethod.getInstance());
        }
        if (multiline) {
            edit.setSingleLine(false);
            edit.setMinLines(3);
            edit.setGravity(Gravity.TOP | Gravity.START);
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            edit.setHorizontallyScrolling(false);
        } else {
            edit.setSingleLine(true);
            edit.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        }
        edit.setOnFocusChangeListener(new OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                focused = hasFocus;
                refreshBox();
            }
        });
        box.addView(edit, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        eye = new ImageView(c);
        eye.setImageResource(R.drawable.ic_visibility_off);
        eye.setColorFilter(QyTheme.onSurfaceVariant);
        eye.setPadding(Qy.dp(8), Qy.dp(8), Qy.dp(8), Qy.dp(8));
        eye.setVisibility(password ? VISIBLE : GONE);
        eye.setClickable(true);
        eye.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePassword();
            }
        });
        LayoutParams elp = new LayoutParams(Qy.dp(40), Qy.dp(40));
        elp.rightMargin = Qy.dp(2);
        box.addView(eye, elp);

        addView(box, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        helper = new TextView(c);
        helper.setTextSize(12);
        helper.setTextColor(QyTheme.onSurfaceVariant);
        helper.setVisibility(GONE);
        LayoutParams hlp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        hlp.leftMargin = Qy.dp(4);
        hlp.topMargin = Qy.dp(4);
        addView(helper, hlp);
    }

    /** 关闭密码明文显示切换（锁屏密码 / SIM PIN 等敏感值只允许掩码显示） */
    public void setRevealEnabled(boolean enabled) {
        if (!password || enabled) return;
        eye.setVisibility(GONE);
        eye.setOnClickListener(null);
        eye.setClickable(false);
        edit.setTransformationMethod(PasswordTransformationMethod.getInstance());
    }


    /** 敏感字段默认掩码显示（邮箱、授权码、Webhook 地址、号码等），点右侧眼睛才临时显示明文 */
    public void setSecret(boolean secret) {
        if (!secret) return;
        password = true;
        edit.setTransformationMethod(PasswordTransformationMethod.getInstance());
        eye.setImageResource(R.drawable.ic_visibility_off);
        eye.setVisibility(VISIBLE);
        eye.setClickable(true);
        eye.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePassword();
            }
        });
    }

    private void togglePassword() {
        if (edit.getTransformationMethod() instanceof PasswordTransformationMethod) {
            edit.setTransformationMethod(null);
            eye.setImageResource(R.drawable.ic_visibility);
        } else {
            edit.setTransformationMethod(PasswordTransformationMethod.getInstance());
            eye.setImageResource(R.drawable.ic_visibility_off);
        }
        edit.setSelection(edit.getText().length());
    }

    private void refreshBox() {
        int strokeColor = error ? QyTheme.error : (focused ? QyTheme.primary : QyTheme.outlineVariant);
        int strokeW = focused || error ? Qy.dp(2) : Math.max(1, Qy.dp(1));
        boxBg.setStroke(strokeW, strokeColor);
        label.setTextColor(error ? QyTheme.error : (focused ? QyTheme.primary : QyTheme.onSurfaceVariant));
    }

    public void setText(String s) {
        edit.setText(s == null ? "" : s);
    }

    public String getText() {
        return edit.getText() == null ? "" : edit.getText().toString().trim();
    }

    public String getRawText() {
        return edit.getText() == null ? "" : edit.getText().toString();
    }

    public EditText edit() {
        return edit;
    }

    private String helperText = "";

    private void applyHelper() {
        if (helperText == null || helperText.isEmpty()) {
            helper.setVisibility(GONE);
        } else {
            helper.setVisibility(VISIBLE);
            helper.setText(helperText);
            helper.setTextColor(QyTheme.onSurfaceVariant);
        }
    }

    public void setHelper(String text) {
        helperText = text == null ? "" : text;
        if (!error) applyHelper();
    }

    public void setError(String text) {
        error = text != null && !text.isEmpty();
        refreshBox();
        if (error) {
            helper.setVisibility(VISIBLE);
            helper.setText(text);
            helper.setTextColor(QyTheme.error);
        } else {
            applyHelper();
        }
    }

    public void setEnabledField(boolean enabled) {
        edit.setEnabled(enabled);
        edit.setAlpha(enabled ? 1f : 0.55f);
    }
}
