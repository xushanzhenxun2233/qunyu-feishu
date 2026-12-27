package com.qunyu.feishu.lite.ui;

import android.content.Intent;
import android.text.TextUtils;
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

import java.util.ArrayList;
import java.util.List;

/** 规则列表页：按来源筛选、启用开关、点击编辑、长按删除。 */
class RulesPage extends Page {
    private final Repo repo;
    private int filter = 0; // 0 全部 1 短信 2 来电 3 通知
    private LinearLayout chipRow, listBox;
    private TextView subtitle;
    private static final String[] FILTER_LABELS = {"全部", "短信", "来电", "应用通知"};
    private static final String[] FILTER_TYPES = {null, Model.SMS, Model.CALL, Model.NOTIFY};

    RulesPage(MainActivity act) {
        super(act);
        repo = Repo.get(act);
    }

    @Override
    View build() {
        ScrollView sv = Qy.scroll(c);
        LinearLayout root = Qy.col(c);
        root.setPadding(Qy.dp(16), 0, Qy.dp(16), Qy.dp(104));
        sv.addView(root, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        LinearLayout head = Qy.col(c);
        head.setPadding(Qy.dp(4), Qy.dp(22), Qy.dp(4), Qy.dp(10));
        head.addView(Qy.tv(c, "转发规则", 26, QyTheme.onSurface, 1));
        subtitle = Qy.tv(c, "", 13, QyTheme.onSurfaceVariant, 0);
        head.addView(subtitle, Qy.match(4));
        root.addView(head);

        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        chipRow = Qy.row(c);
        hs.addView(chipRow);
        root.addView(hs, Qy.match());

        listBox = Qy.col(c);
        LinearLayout.LayoutParams llp = Qy.match(14);
        root.addView(listBox, llp);
        return sv;
    }

    @Override
    void onShow() {
        refresh();
    }

    private void refresh() {
        // 筛选芯片
        chipRow.removeAllViews();
        for (int i = 0; i < FILTER_LABELS.length; i++) {
            final int idx = i;
            TextView chip = Qy.chip(c, FILTER_LABELS[i], filter == i);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = Qy.dp(8);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    filter = idx;
                    refresh();
                }
            });
            chipRow.addView(chip, lp);
        }

        List<Model.Rule> all = repo.rules();
        int enabled = 0;
        for (Model.Rule r : all) if (r.enabled) enabled++;
        subtitle.setText("共 " + all.size() + " 条 · 已启用 " + enabled + " 条 · 长按规则可删除");

        listBox.removeAllViews();
        List<Model.Rule> show = new ArrayList<Model.Rule>();
        String type = FILTER_TYPES[filter];
        for (Model.Rule r : all) {
            if (type == null || type.equals(r.source)) show.add(r);
        }
        if (show.isEmpty()) {
            LinearLayout card = Qy.card(c);
            LinearLayout empty = Qy.col(c);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(0, Qy.dp(18), 0, Qy.dp(18));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(Qy.dp(52), Qy.dp(52));
            bp.gravity = Gravity.CENTER_HORIZONTAL;
            empty.addView(Qy.badge(c, R.drawable.ic_rule, QyTheme.scHighest, QyTheme.onSurfaceVariant, 52), bp);
            TextView t = Qy.tv(c, filter == 0 ? "还没有转发规则" : "没有" + FILTER_LABELS[filter] + "规则", 15, QyTheme.onSurface, 1);
            LinearLayout.LayoutParams tp = Qy.match(12);
            tp.gravity = Gravity.CENTER_HORIZONTAL;
            empty.addView(t, tp);
            TextView d = Qy.tv(c, "点击右下角「新建规则」，选择来源、匹配条件和要转发到的通道", 12, QyTheme.onSurfaceVariant, 0);
            d.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams dp = Qy.match(6);
            dp.gravity = Gravity.CENTER_HORIZONTAL;
            empty.addView(d, dp);
            card.addView(empty);
            listBox.addView(card, Qy.match());
            return;
        }
        for (int i = 0; i < show.size(); i++) {
            View card = ruleCard(show.get(i));
            LinearLayout.LayoutParams lp = Qy.match(i == 0 ? 0 : 12);
            listBox.addView(card, lp);
        }
    }

    private View ruleCard(final Model.Rule r) {
        LinearLayout card = Qy.card(c);
        card.setClickable(true);
        card.setBackground(Qy.ripple(QyTheme.scLow, 16, Qy.alpha(QyTheme.onSurface, 0x14)));

        LinearLayout row = Qy.row(c);
        row.addView(Qy.badge(c, RecordViews.sourceIcon(r.source), QyTheme.primaryContainer, QyTheme.onPrimaryContainer, 40));
        LinearLayout col = Qy.col(c);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Qy.dp(14);
        clp.rightMargin = Qy.dp(8);
        row.addView(col, clp);
        String name = r.name == null || r.name.isEmpty() ? "未命名规则" : r.name;
        TextView tvName = Qy.tv(c, name, 16, QyTheme.onSurface, 1);
        tvName.setSingleLine(true);
        tvName.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(tvName);
        col.addView(Qy.tv(c, summary(r), 12, QyTheme.onSurfaceVariant, 0));

        final QySwitch sw = new QySwitch(c);
        sw.setChecked(r.enabled, false);
        sw.setListener(new QySwitch.Listener() {
            @Override
            public void onChanged(boolean checked) {
                r.enabled = checked;
                repo.upsertRule(r);
                refresh();
            }
        });
        row.addView(sw, new LinearLayout.LayoutParams(Qy.dp(52), Qy.dp(32)));
        card.addView(row);

        // 通道标签
        LinearLayout tags = Qy.row(c);
        LinearLayout.LayoutParams tlp = Qy.match(12);
        tlp.leftMargin = Qy.dp(54);
        card.addView(tags, tlp);
        int count = 0;
        for (String cid : r.channels) {
            Model.Channel ch = repo.findChannel(cid);
            if (ch == null) continue;
            if (count >= 3) break;
            TextView tag = Qy.tag(c, ch.name == null || ch.name.isEmpty() ? ChannelSpec.label(ch.type) : ch.name,
                    QyTheme.secondaryContainer, QyTheme.onSecondaryContainer);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (count > 0) lp.leftMargin = Qy.dp(6);
            tags.addView(tag, lp);
            count++;
        }
        if (r.channels.size() > count) {
            TextView more = Qy.tag(c, "+" + (r.channels.size() - count), QyTheme.scHighest, QyTheme.onSurfaceVariant);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = Qy.dp(6);
            tags.addView(more, lp);
        }
        if (count == 0) {
            tags.addView(Qy.tag(c, "未绑定通道", QyTheme.errorContainer, QyTheme.onErrorContainer));
        }

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(c, RuleEditActivity.class);
                i.putExtra(RuleEditActivity.EXTRA_ID, r.id);
                act.startActivity(i);
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                Qy.confirmDanger(act, "删除规则", "确定删除「" + (r.name == null || r.name.isEmpty() ? "未命名规则" : r.name) + "」吗？", "删除", new Runnable() {
                    @Override
                    public void run() {
                        repo.removeRule(r.id);
                        refresh();
                        Qy.snack(act, "规则已删除");
                    }
                });
                return true;
            }
        });
        return card;
    }

    static String summary(Model.Rule r) {
        StringBuilder sb = new StringBuilder();
        if (Model.NOTIFY.equals(r.source)) {
            sb.append(r.apps == null || r.apps.isEmpty() ? "全部应用" : ("已选 " + r.apps.size() + " 个应用"));
            sb.append(" · ");
        }
        if ("all".equals(r.field)) {
            sb.append("不限条件");
        } else {
            sb.append(r.fieldLabel()).append(" ").append(r.modeLabel()).append("「").append(r.pattern == null ? "" : r.pattern).append("」");
        }
        return sb.toString();
    }
}
