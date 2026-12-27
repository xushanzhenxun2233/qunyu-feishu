package com.qunyu.feishu.lite.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qunyu.feishu.lite.R;
import com.qunyu.feishu.lite.core.ChannelSpec;
import com.qunyu.feishu.lite.core.Model;
import com.qunyu.feishu.lite.core.Repo;
import com.qunyu.feishu.lite.core.Tpl;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

/** 规则编辑页（新建 / 修改）。 */
public class RuleEditActivity extends Activity {
    public static final String EXTRA_ID = "rule_id";
    private static final int REQ_APPS = 1001;

    private Repo repo;
    private Model.Rule editing;
    private boolean isNew;

    private String source = Model.SMS;
    private String field = "all";
    private String mode = "contains";
    private ArrayList<String> apps = new ArrayList<String>();
    private final LinkedHashSet<String> channels = new LinkedHashSet<String>();

    private QyTextField etName, etPattern, etTitle, etContent;
    private QySwitch swEnabled;
    private LinearLayout sourceRow, fieldRow, modeRow, modeBlock, appsBlock, channelBox, contentCol;
    private TextView tvApps, tvChannelsEmpty;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        QyTheme.init(this);
        repo = Repo.get(this);
        String id = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_ID);
        Model.Rule found = id == null ? null : repo.findRule(id);
        if (found != null) {
            editing = Model.Rule.fromJson(found.toJson());
            isNew = false;
        } else {
            editing = new Model.Rule();
            editing.enabled = true;
            isNew = true;
        }
        source = editing.source == null ? Model.SMS : editing.source;
        field = editing.field == null ? "all" : editing.field;
        mode = editing.mode == null || "all".equals(editing.mode) ? "contains" : editing.mode;
        apps = new ArrayList<String>(editing.apps);
        channels.addAll(editing.channels);

        setContentView(buildUi());
        Qy.fullScreen(this);
        loadValues();
        refreshDynamic();
        rebuildChannelChips();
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
        bar.addView(Qy.tv(this, isNew ? "新建规则" : "编辑规则", 22, QyTheme.onSurface, 1), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(bar);

        ScrollView sv = Qy.scroll(this);
        contentCol = Qy.col(this);
        contentCol.setPadding(Qy.dp(20), Qy.dp(8), Qy.dp(20), Qy.dp(48));
        sv.addView(contentCol, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        etName = new QyTextField(this, "规则名称", "如 验证码转发 / 老板来电 / 微信消息", InputType.TYPE_CLASS_TEXT, false);
        contentCol.addView(etName, Qy.match());

        // 来源
        contentCol.addView(label("来源类型"));
        sourceRow = Qy.row(this);
        contentCol.addView(sourceRow, Qy.match(6));

        // 匹配字段
        contentCol.addView(label("匹配字段"));
        fieldRow = Qy.row(this);
        contentCol.addView(fieldRow, Qy.match(6));

        // 匹配方式 + 关键词
        modeBlock = Qy.col(this);
        modeBlock.addView(label("匹配方式"));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        modeRow = Qy.row(this);
        hs.addView(modeRow);
        modeBlock.addView(hs, Qy.match(6));
        etPattern = new QyTextField(this, "匹配关键词", "输入关键词", InputType.TYPE_CLASS_TEXT, false);
        modeBlock.addView(etPattern, Qy.match(14));
        contentCol.addView(modeBlock, Qy.match());

        // 应用范围（仅通知）
        appsBlock = Qy.col(this);
        appsBlock.addView(label("应用范围"));
        LinearLayout appRow = Qy.row(this);
        TextView pick = Qy.tonal(this, "选择应用", R.drawable.ic_apps);
        pick.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(RuleEditActivity.this, AppPickerActivity.class);
                i.putStringArrayListExtra(AppPickerActivity.EXTRA_SELECTED, new ArrayList<String>(apps));
                startActivityForResult(i, REQ_APPS);
            }
        });
        appRow.addView(pick);
        tvApps = Qy.tv(this, "全部应用", 13, QyTheme.onSurfaceVariant, 0);
        LinearLayout.LayoutParams atlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        atlp.leftMargin = Qy.dp(12);
        appRow.addView(tvApps, atlp);
        appsBlock.addView(appRow, Qy.match(6));
        contentCol.addView(appsBlock, Qy.match(4));

        // 转发通道
        contentCol.addView(label("转发通道（可多选）"));
        channelBox = Qy.col(this);
        contentCol.addView(channelBox, Qy.match(6));
        tvChannelsEmpty = Qy.tv(this, "", 12, QyTheme.onSurfaceVariant, 0);
        contentCol.addView(tvChannelsEmpty, Qy.match(4));

        // 模板
        contentCol.addView(label("消息模板（可选）"));
        etTitle = new QyTextField(this, "标题模板", "", InputType.TYPE_CLASS_TEXT, false);
        contentCol.addView(etTitle, Qy.match(10));
        etContent = new QyTextField(this, "内容模板", "", InputType.TYPE_CLASS_TEXT, true);
        contentCol.addView(etContent, Qy.match(14));
        contentCol.addView(Qy.tv(this, "留空使用默认模板。可用变量：{from} 来源号码 · {content} 内容 · {title} 通知标题 · {app} 应用名 · {contact} 联系人 · {callType} 来电类型 · {time} 时间 · {device} 设备名 · {rule} 规则名 · {type} 来源类型", 12, QyTheme.onSurfaceVariant, 0), Qy.match(8));

        // 启用
        LinearLayout enRow = Qy.row(this);
        enRow.setPadding(0, Qy.dp(18), 0, Qy.dp(8));
        enRow.addView(Qy.tv(this, "启用这条规则", 15, QyTheme.onSurface, 1), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        swEnabled = new QySwitch(this);
        enRow.addView(swEnabled, new LinearLayout.LayoutParams(Qy.dp(52), Qy.dp(32)));
        contentCol.addView(enRow);

        TextView save = Qy.filled(this, isNew ? "创建规则" : "保存修改", R.drawable.ic_check);
        LinearLayout.LayoutParams slp = Qy.match(10);
        contentCol.addView(save, slp);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveRule();
            }
        });
        if (!isNew) {
            TextView del = Qy.btn(this, "删除这条规则", QyTheme.errorContainer, QyTheme.onErrorContainer, R.drawable.ic_delete, false);
            LinearLayout.LayoutParams dlp = Qy.match(10);
            dlp.gravity = Gravity.CENTER_HORIZONTAL;
            contentCol.addView(del, dlp);
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Qy.confirmDanger(RuleEditActivity.this, "删除规则", "删除后无法恢复，确定删除吗？", "删除", new Runnable() {
                        @Override
                        public void run() {
                            repo.removeRule(editing.id);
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
        lp.topMargin = Qy.dp(22);
        lp.leftMargin = Qy.dp(4);
        lp.bottomMargin = Qy.dp(4);
        t.setLayoutParams(lp);
        return t;
    }

    private void loadValues() {
        etName.setText(editing.name);
        etTitle.setText(editing.titleTpl);
        etContent.setText(editing.contentTpl);
        etPattern.setText(editing.pattern);
        swEnabled.setChecked(editing.enabled, false);
    }

    private void rebuildSourceChips() {
        sourceRow.removeAllViews();
        String[] labels = {"短信", "来电", "应用通知"};
        String[] vals = {Model.SMS, Model.CALL, Model.NOTIFY};
        int[] icons = {R.drawable.ic_sms, R.drawable.ic_call, R.drawable.ic_notifications};
        for (int i = 0; i < vals.length; i++) {
            final String v = vals[i];
            TextView chip = Qy.chip(this, labels[i], v.equals(source));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = Qy.dp(8);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    if (v.equals(source)) return;
                    source = v;
                    field = "all";
                    refreshDynamic();
                }
            });
            sourceRow.addView(chip, lp);
        }
    }

    private void rebuildFieldChips() {
        fieldRow.removeAllViews();
        final String[] vals;
        final String[] labels;
        if (Model.NOTIFY.equals(source)) {
            vals = new String[]{"all", "app", "title", "content"};
            labels = new String[]{"全部通知", "应用名称", "通知标题", "通知内容"};
        } else if (Model.CALL.equals(source)) {
            vals = new String[]{"all", "sender"};
            labels = new String[]{"全部来电", "来电号码"};
        } else {
            vals = new String[]{"all", "sender", "content"};
            labels = new String[]{"全部短信", "发送号码", "短信内容"};
        }
        if (!java.util.Arrays.asList(vals).contains(field)) field = "all";
        for (int i = 0; i < vals.length; i++) {
            final String v = vals[i];
            TextView chip = Qy.chip(this, labels[i], v.equals(field));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = Qy.dp(8);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    field = v;
                    rebuildFieldChips();
                    updateModeVisibility();
                }
            });
            fieldRow.addView(chip, lp);
        }
    }

    private void rebuildModeChips() {
        modeRow.removeAllViews();
        final String[] vals = {"contains", "equals", "prefix", "regex", "notContains"};
        String[] labels = {"包含", "完全等于", "开头是", "正则", "不包含"};
        for (int i = 0; i < vals.length; i++) {
            final String v = vals[i];
            TextView chip = Qy.chip(this, labels[i], v.equals(mode));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = Qy.dp(8);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    mode = v;
                    rebuildModeChips();
                    updatePatternHelper();
                }
            });
            modeRow.addView(chip, lp);
        }
    }

    private void updatePatternHelper() {
        if ("regex".equals(mode)) {
            etPattern.setHelper("支持正则表达式，如 ^\\d{4}$ 或 (验证码|校验码)，不区分大小写");
        } else if ("equals".equals(mode)) {
            etPattern.setHelper("与关键词完全一致时转发（忽略首尾空格与大小写）");
        } else if ("prefix".equals(mode)) {
            etPattern.setHelper("以关键词开头时转发");
        } else if ("notContains".equals(mode)) {
            etPattern.setHelper("不包含该关键词时转发");
        } else {
            etPattern.setHelper("内容中包含该关键词时转发（不区分大小写）");
        }
    }

    private void refreshDynamic() {
        rebuildSourceChips();
        rebuildFieldChips();
        rebuildModeChips();
        updatePatternHelper();
        updateModeVisibility();
        tvApps.setText(apps.isEmpty() ? "全部应用" : "已选 " + apps.size() + " 个应用");
        String defTitle = Tpl.defaultTitle(source);
        etTitle.edit().setHint(defTitle);
        etTitle.setHelper("留空使用默认标题：" + defTitle);
        String defContent = Tpl.defaultContent(source).replace("\n", " / ");
        etContent.edit().setHint(defContent);
        etContent.setHelper("留空使用默认内容：" + defContent);
    }

    private void updateModeVisibility() {
        boolean limited = !"all".equals(field);
        modeBlock.setVisibility(limited ? View.VISIBLE : View.GONE);
        appsBlock.setVisibility(Model.NOTIFY.equals(source) ? View.VISIBLE : View.GONE);
    }

    private void rebuildChannelChips() {
        channelBox.removeAllViews();
        List<Model.Channel> list = repo.channels();
        if (list.isEmpty()) {
            tvChannelsEmpty.setText("还没有转发通道，请先到「设置 → 转发通道」添加。");
            return;
        }
        tvChannelsEmpty.setText("已选 " + channels.size() + " 个通道");
        // 每行最多两个芯片，自动换行
        LinearLayout row = null;
        for (int i = 0; i < list.size(); i++) {
            final Model.Channel ch = list.get(i);
            if (i % 2 == 0) {
                row = Qy.row(this);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rlp.topMargin = i == 0 ? 0 : Qy.dp(8);
                channelBox.addView(row, rlp);
            }
            String name = ch.name == null || ch.name.isEmpty() ? ChannelSpec.defaultName(ch.type) : ch.name;
            TextView chip = Qy.chip(this, name + " · " + ChannelSpec.shortLabel(ch.type), channels.contains(ch.id));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i % 2 == 1) lp.leftMargin = Qy.dp(8);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (channels.contains(ch.id)) channels.remove(ch.id);
                    else channels.add(ch.id);
                    rebuildChannelChips();
                }
            });
            row.addView(chip, lp);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_APPS && resultCode == RESULT_OK && data != null) {
            ArrayList<String> sel = data.getStringArrayListExtra(AppPickerActivity.EXTRA_SELECTED);
            apps = sel == null ? new ArrayList<String>() : sel;
            tvApps.setText(apps.isEmpty() ? "全部应用" : "已选 " + apps.size() + " 个应用");
        }
    }

    private void saveRule() {
        String name = etName.getText();
        if (name.isEmpty()) {
            etName.setError("请填写规则名称");
            return;
        }
        etName.setError("");
        String pattern = etPattern.getText();
        if (!"all".equals(field)) {
            if (pattern.isEmpty()) {
                etPattern.setError("请填写匹配关键词");
                return;
            }
            if ("regex".equals(mode)) {
                try {
                    Pattern.compile(pattern);
                } catch (Exception e) {
                    etPattern.setError("正则表达式无效：" + e.getMessage());
                    return;
                }
            }
            etPattern.setError("");
        }
        if (channels.isEmpty()) {
            Qy.snack(this, "请至少选择一个转发通道");
            return;
        }
        editing.name = name;
        editing.source = source;
        editing.field = field;
        editing.mode = "all".equals(field) ? "all" : mode;
        editing.pattern = "all".equals(field) ? "" : pattern;
        editing.apps = new ArrayList<String>(Model.NOTIFY.equals(source) ? apps : new ArrayList<String>());
        editing.channels = new ArrayList<String>(channels);
        editing.titleTpl = etTitle.getText();
        editing.contentTpl = etContent.getRawText().trim();
        editing.enabled = swEnabled.isChecked();
        repo.upsertRule(editing);
        finish();
    }
}
