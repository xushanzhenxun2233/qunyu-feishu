package com.qunyu.feishu.lite.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qunyu.feishu.lite.R;
import com.qunyu.feishu.lite.core.ChannelSender;
import com.qunyu.feishu.lite.core.ChannelSpec;
import com.qunyu.feishu.lite.core.Model;
import com.qunyu.feishu.lite.core.Repo;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 通道编辑页：按通道类型动态渲染配置字段，支持保存与发送测试消息。 */
public class ChannelEditActivity extends Activity {
    public static final String EXTRA_ID = "channel_id";
    public static final String EXTRA_TYPE = "channel_type";

    private Repo repo;
    private Model.Channel editing;
    private boolean isNew;
    private String type;

    private QyTextField etName;
    private TextView tvDesc, tvTutorial;
    private LinearLayout typeBox, dynamicBox;
    private QySwitch swEnabled;
    private final Map<String, QyTextField> fieldViews = new LinkedHashMap<String, QyTextField>();
    private final Map<String, String> choiceValues = new LinkedHashMap<String, String>();
    private final Map<String, LinearLayout> choiceRows = new LinkedHashMap<String, LinearLayout>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        QyTheme.init(this);
        repo = Repo.get(this);
        String id = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_ID);
        Model.Channel found = id == null ? null : repo.findChannel(id);
        if (found != null) {
            editing = found.copy();
            isNew = false;
            type = editing.type;
        } else {
            editing = new Model.Channel();
            isNew = true;
            type = "FEISHU";
            String preset = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_TYPE);
            if (preset != null) {
                for (String t : ChannelSpec.TYPES) if (t.equals(preset)) { type = t; break; }
            }
        }
        setContentView(buildUi());
        Qy.fullScreen(this);
        loadForType();
    }

    private View buildUi() {
        LinearLayout root = Qy.col(this);
        root.setBackgroundColor(QyTheme.surface);

        LinearLayout bar = Qy.row(this);
        bar.setPadding(Qy.dp(8), Qy.dp(10), Qy.dp(16), Qy.dp(6));
        bar.addView(Qy.iconBtn(this, R.drawable.ic_arrow_back, QyTheme.onSurface, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        }));
        bar.addView(Qy.tv(this, isNew ? "添加通道" : "编辑通道", 22, QyTheme.onSurface, 1), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(bar);

        ScrollView sv = Qy.scroll(this);
        LinearLayout col = Qy.col(this);
        col.setPadding(Qy.dp(20), Qy.dp(8), Qy.dp(20), Qy.dp(48));
        sv.addView(col, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        typeBox = Qy.col(this);
        if (isNew) {
            typeBox.addView(label("通道类型"));
            LinearLayout row = null;
            for (int i = 0; i < ChannelSpec.TYPES.length; i++) {
                final String t = ChannelSpec.TYPES[i];
                if (i % 2 == 0) {
                    row = Qy.row(this);
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    rlp.topMargin = i == 0 ? 0 : Qy.dp(8);
                    typeBox.addView(row, rlp);
                }
                TextView chip = Qy.chip(this, ChannelSpec.label(t), t.equals(type));
                chip.setTag(t);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                if (i % 2 == 1) lp.leftMargin = Qy.dp(8);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (t.equals(type)) return;
                        type = t;
                        refreshTypeChips();
                        loadForType();
                    }
                });
                row.addView(chip, lp);
            }
            col.addView(typeBox, Qy.match(4));
        }

        tvDesc = Qy.tv(this, "", 12, QyTheme.onSurfaceVariant, 0);
        LinearLayout.LayoutParams dlp = Qy.match(isNew ? 10 : 0);
        dlp.leftMargin = Qy.dp(4);
        col.addView(tvDesc, dlp);

        // 当前通道的配置教程入口（去哪找地址 / 密钥 / Token）
        LinearLayout tut = Qy.row(this);
        tut.setPadding(Qy.dp(12), Qy.dp(12), Qy.dp(12), Qy.dp(12));
        tut.setBackground(Qy.ripple(QyTheme.secondaryContainer, 12, Qy.alpha(QyTheme.onSecondaryContainer, 0x24)));
        tut.addView(Qy.iconView(this, R.drawable.ic_info, QyTheme.onSecondaryContainer, 22));
        tvTutorial = Qy.tv(this, "", 13, QyTheme.onSecondaryContainer, 1);
        tut.addView(tvTutorial, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tut.addView(Qy.iconView(this, R.drawable.ic_chevron_right, QyTheme.onSecondaryContainer, 20));
        tut.setClickable(true);
        tut.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(ChannelEditActivity.this, ChannelGuideActivity.class)
                        .putExtra(ChannelGuideActivity.EXTRA_TYPE, type));
            }
        });
        col.addView(tut, Qy.match(12));

        etName = new QyTextField(this, "通道名称", "留空使用类型默认名称", InputType.TYPE_CLASS_TEXT, false);
        col.addView(etName, Qy.match(16));

        dynamicBox = Qy.col(this);
        col.addView(dynamicBox, Qy.match());

        LinearLayout enRow = Qy.row(this);
        enRow.setPadding(0, Qy.dp(20), 0, Qy.dp(8));
        enRow.addView(Qy.tv(this, "启用这个通道", 15, QyTheme.onSurface, 1), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        swEnabled = new QySwitch(this);
        enRow.addView(swEnabled, new LinearLayout.LayoutParams(Qy.dp(52), Qy.dp(32)));
        enRow.setClickable(true);
        enRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                swEnabled.performClick();
            }
        });
        col.addView(enRow);

        TextView test = Qy.tonal(this, "保存并发送测试", R.drawable.ic_send);
        LinearLayout.LayoutParams tlp = Qy.match(12);
        tlp.gravity = Gravity.START;
        col.addView(test, tlp);
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!collectAndSave()) return;
                Qy.snack(ChannelEditActivity.this, "正在发送测试消息…");
                final Model.Channel snapshot = editing.copy();
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final ChannelSender.Result r = ChannelSender.test(getApplicationContext(), snapshot);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (r.ok) Qy.snack(ChannelEditActivity.this, "测试成功：" + r.detail);
                                else Qy.snack(ChannelEditActivity.this, "测试失败：" + r.detail);
                            }
                        });
                    }
                }).start();
            }
        });

        TextView save = Qy.filled(this, isNew ? "添加通道" : "保存修改", R.drawable.ic_check);
        LinearLayout.LayoutParams slp = Qy.match(10);
        slp.gravity = Gravity.START;
        col.addView(save, slp);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (collectAndSave()) finish();
            }
        });

        if (!isNew) {
            TextView del = Qy.btn(this, "删除这个通道", QyTheme.errorContainer, QyTheme.onErrorContainer, R.drawable.ic_delete, false);
            LinearLayout.LayoutParams dlp2 = Qy.match(10);
            dlp2.gravity = Gravity.START;
            col.addView(del, dlp2);
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Qy.confirmDanger(ChannelEditActivity.this, "删除通道", "删除后，绑定了该通道的规则将不再向它转发。确定删除吗？", "删除", new Runnable() {
                        @Override
                        public void run() {
                            repo.removeChannel(editing.id);
                            finish();
                        }
                    });
                }
            });
        }
        return root;
    }

    private TextView label(String text) {
        TextView t = Qy.tv(this, text, 14, QyTheme.onSurface, 1);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Qy.dp(8);
        lp.leftMargin = Qy.dp(4);
        lp.bottomMargin = Qy.dp(4);
        t.setLayoutParams(lp);
        return t;
    }

    private void refreshTypeChips() {
        for (int i = 0; i < typeBox.getChildCount(); i++) {
            View child = typeBox.getChildAt(i);
            if (!(child instanceof LinearLayout)) continue;
            LinearLayout row = (LinearLayout) child;
            for (int j = 0; j < row.getChildCount(); j++) {
                TextView chip = (TextView) row.getChildAt(j);
                String t = String.valueOf(chip.getTag());
                boolean sel = t.equals(type);
                chip.setTextColor(sel ? QyTheme.onSecondaryContainer : QyTheme.onSurfaceVariant);
                if (sel) {
                    chip.setBackground(Qy.ripple(QyTheme.secondaryContainer, 8, Qy.alpha(QyTheme.onSecondaryContainer, 0x24)));
                } else {
                    android.graphics.drawable.GradientDrawable g = Qy.round(0x00000000, 8);
                    g.setStroke(Math.max(1, Qy.dp(1)), QyTheme.outline);
                    chip.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(Qy.alpha(QyTheme.onSurface, 0x24)), g, null));
                }
            }
        }
    }

    private void loadForType() {
        tvDesc.setText(ChannelSpec.desc(type));
        tvTutorial.setText("配置教程：去哪找" + ChannelSpec.label(type) + "的地址 / 密钥 / Token");
        etName.edit().setHint(ChannelSpec.defaultName(type));
        etName.setText(editing.name);
        swEnabled.setChecked(editing.enabled, false);

        fieldViews.clear();
        choiceValues.clear();
        choiceRows.clear();
        dynamicBox.removeAllViews();

        boolean fresh = isNew && (editing.cfg == null || editing.cfg.length() == 0);
        List<ChannelSpec.Field> fields = ChannelSpec.fields(type);
        for (ChannelSpec.Field fd : fields) {
            String cur = editing.cfg == null ? null : editing.cfg.optString(fd.key, null);
            if (cur == null) cur = fd.def;
            if (fd.kind == ChannelSpec.CHOICE) {
                final String key = fd.key;
                final ChannelSpec.Field spec = fd;
                choiceValues.put(key, cur);
                LinearLayout block = Qy.col(this);
                TextView lab = Qy.tv(this, fd.label, 14, QyTheme.onSurface, 1);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                llp.topMargin = Qy.dp(18);
                llp.leftMargin = Qy.dp(4);
                llp.bottomMargin = Qy.dp(4);
                block.addView(lab, llp);
                HorizontalScrollView hs = new HorizontalScrollView(this);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout row = Qy.row(this);
                hs.addView(row);
                block.addView(hs, Qy.match(4));
                choiceRows.put(key, row);
                dynamicBox.addView(block, Qy.match());
                rebuildChoiceRow(key);
            } else {
                int inputType = InputType.TYPE_CLASS_TEXT;
                if (fd.kind == ChannelSpec.PASSWORD) inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
                else if (fd.kind == ChannelSpec.NUMBER) inputType = InputType.TYPE_CLASS_NUMBER;
                else if (fd.kind == ChannelSpec.MULTILINE) inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE;
                QyTextField tf = new QyTextField(this, fd.label, fd.hint, inputType, fd.kind == ChannelSpec.MULTILINE);
                if (fd.kind == ChannelSpec.PASSWORD || sensitiveKey(fd.key)) tf.setSecret(true);
                tf.setText(fresh ? fd.def : cur);
                dynamicBox.addView(tf, Qy.match(16));
                fieldViews.put(fd.key, tf);
            }
        }
    }

    /** 敏感配置项（地址 / 密钥 / Token / 账号 / 号码）默认掩码显示，避免旁人一眼看到明文 */
    private static boolean sensitiveKey(String key) {
        if (key == null) return false;
        return "url".equals(key) || "secret".equals(key) || "pass".equals(key) || "token".equals(key)
                || "key".equals(key) || "user".equals(key) || "from".equals(key) || "to".equals(key)
                || "peer".equals(key) || "mobiles".equals(key) || "chatId".equals(key) || "headers".equals(key);
    }

    private void rebuildChoiceRow(final String key) {
        LinearLayout row = choiceRows.get(key);
        if (row == null) return;
        row.removeAllViews();
        ChannelSpec.Field spec = null;
        for (ChannelSpec.Field fd : ChannelSpec.fields(type)) {
            if (fd.key.equals(key)) { spec = fd; break; }
        }
        if (spec == null || spec.options == null) return;
        String cur = choiceValues.get(key);
        for (int i = 0; i < spec.options.length; i++) {
            final String val = spec.values[i];
            TextView chip = Qy.chip(this, spec.options[i], val.equals(cur));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = Qy.dp(8);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    choiceValues.put(key, val);
                    rebuildChoiceRow(key);
                }
            });
            row.addView(chip, lp);
        }
    }

    private boolean collectAndSave() {
        String name = etName.getText();
        if (name.isEmpty()) name = ChannelSpec.defaultName(type);
        JSONObject cfg = new JSONObject();
        boolean ok = true;
        for (ChannelSpec.Field fd : ChannelSpec.fields(type)) {
            String val;
            if (fd.kind == ChannelSpec.CHOICE) {
                val = choiceValues.containsKey(fd.key) ? choiceValues.get(fd.key) : fd.def;
            } else {
                QyTextField tf = fieldViews.get(fd.key);
                val = tf == null ? "" : tf.getText();
                if (fd.kind == ChannelSpec.MULTILINE && tf != null) val = tf.getRawText().trim();
            }
            try { cfg.put(fd.key, val); } catch (Exception ignored) {}
            // 必填校验
            String req = requiredError(type, fd.key, val);
            if (req != null) {
                QyTextField tf = fieldViews.get(fd.key);
                if (tf != null) {
                    tf.setError(req);
                    if (ok) tf.edit().requestFocus();
                }
                ok = false;
            } else {
                QyTextField tf = fieldViews.get(fd.key);
                if (tf != null) tf.setError("");
            }
        }
        if (!ok) {
            Qy.snack(this, "请先补全必填项");
            return false;
        }
        editing.type = type;
        editing.name = name;
        editing.enabled = swEnabled.isChecked();
        editing.cfg = cfg;
        repo.upsertChannel(editing);
        etName.setText(name);
        return true;
    }

    private static String requiredError(String type, String key, String val) {
        if (val == null || val.trim().isEmpty()) {
            if (("FEISHU".equals(type) || "DINGTALK".equals(type) || "WECOM".equals(type) || "WEBHOOK".equals(type)) && "url".equals(key)) return "请填写地址";
            if ("EMAIL".equals(type) && ("user".equals(key) || "pass".equals(key) || "to".equals(key))) return "此项必填";
            if ("TELEGRAM".equals(type) && ("token".equals(key) || "chatId".equals(key))) return "此项必填";
            if ("SMS".equals(type) && "mobiles".equals(key)) return "请填写目标号码";
            if ("QYLINK".equals(type) && "peer".equals(key)) return "请填写对端手机号";
        }
        if (("FEISHU".equals(type) || "DINGTALK".equals(type) || "WECOM".equals(type) || "WEBHOOK".equals(type)) && "url".equals(key)) {
            if (!val.startsWith("http") && !"DINGTALK".equals(type)) return "地址需以 http:// 或 https:// 开头";
        }
        if ("EMAIL".equals(type) && "port".equals(key)) {
            try { Integer.parseInt(val.trim()); } catch (Exception e) { return "端口需为数字"; }
        }
        return null;
    }
}
