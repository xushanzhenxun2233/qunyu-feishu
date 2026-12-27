package com.qunyu.feishu.lite.ui;

import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qunyu.feishu.lite.R;
import com.qunyu.feishu.lite.core.Model;
import com.qunyu.feishu.lite.core.Perms;
import com.qunyu.feishu.lite.core.Repo;

import java.util.List;

/** 主力机轻量版首页：模式说明、今日统计、权限待办、三个转发开关、最近记录。 */
class HomePage extends Page {
    private final Repo repo;
    private QySwitch swSms, swCall, swNotify;
    private TextView tvSms, tvCall, tvNotify, tvSub;
    private LinearLayout permCard, recentBox;
    private String permSig = "";

    HomePage(MainActivity act) {
        super(act);
        repo = Repo.get(act);
    }

    @Override
    View build() {
        ScrollView sv = Qy.scroll(c);
        LinearLayout root = Qy.col(c);
        root.setPadding(Qy.dp(16), 0, Qy.dp(16), Qy.dp(96));
        sv.addView(root, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        LinearLayout head = Qy.col(c);
        head.setPadding(Qy.dp(4), Qy.dp(24), Qy.dp(4), Qy.dp(10));
        head.addView(Qy.tv(c, "群玉飞书", 26, QyTheme.onSurface, 1));
        head.addView(Qy.tv(c, "主力机 · 轻量转发", 13, QyTheme.onSurfaceVariant, 0), Qy.match(4));
        root.addView(head);

        // 主卡片
        LinearLayout hero = Qy.card(c, QyTheme.primaryContainer, 24, 20);
        LinearLayout hr = Qy.row(c);
        hr.addView(Qy.badge(c, R.drawable.ic_bolt, QyTheme.primary, QyTheme.onPrimary, 44));
        LinearLayout hc = Qy.col(c);
        LinearLayout.LayoutParams hclp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        hclp.leftMargin = Qy.dp(14);
        hr.addView(hc, hclp);
        hc.addView(Qy.tv(c, "轻量模式运行中", 18, QyTheme.onPrimaryContainer, 1));
        tvSub = Qy.tv(c, "", 12, Qy.alpha(QyTheme.onPrimaryContainer, 0xCC), 0);
        hc.addView(tvSub, Qy.match(4));
        hero.addView(hr);
        LinearLayout stats = Qy.row(c);
        stats.setPadding(0, Qy.dp(18), 0, Qy.dp(2));
        tvSms = addStat(stats, "短信");
        tvCall = addStat(stats, "来电");
        tvNotify = addStat(stats, "通知");
        hero.addView(stats);
        root.addView(hero, Qy.match(12));

        root.addView(Qy.tv(c, "静态广播接收 + Root 后台白名单保活 · 无常驻服务 / 前台服务 / LSP，收到消息时才被唤醒", 12, QyTheme.onSurfaceVariant, 0), Qy.match(12));

        // 权限待办
        permCard = Qy.card(c, QyTheme.errorContainer, 20, 16);
        permCard.setVisibility(View.GONE);
        root.addView(permCard, Qy.match(12));

        root.addView(Qy.section(c, "转发开关"));
        LinearLayout card = Qy.card(c);
        swSms = addToggle(card, R.drawable.ic_sms, "短信转发", "收到短信时按规则转发", Model.SMS);
        card.addView(Qy.divider(c));
        swCall = addToggle(card, R.drawable.ic_call, "来电转发", "来电响铃时转发号码与联系人", Model.CALL);
        card.addView(Qy.divider(c));
        swNotify = addToggle(card, R.drawable.ic_notifications, "应用通知转发", "按规则转发其它 App 的通知", Model.NOTIFY);
        root.addView(card);

        LinearLayout recentHead = Qy.row(c);
        recentHead.setPadding(Qy.dp(4), Qy.dp(20), Qy.dp(4), Qy.dp(8));
        TextView t = Qy.tv(c, "最近转发", 16, QyTheme.onSurface, 1);
        recentHead.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView all = Qy.textBtn(c, "查看全部", QyTheme.primary);
        all.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { act.selectTab(2); }
        });
        recentHead.addView(all);
        root.addView(recentHead);

        recentBox = Qy.col(c);
        root.addView(recentBox);
        return sv;
    }

    private TextView addStat(LinearLayout parent, String label) {
        LinearLayout col = Qy.col(c);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView num = Qy.tv(c, "0", 24, QyTheme.onPrimaryContainer, 1);
        num.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        col.addView(num);
        col.addView(Qy.tv(c, label, 12, Qy.alpha(QyTheme.onPrimaryContainer, 0xCC), 0));
        parent.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return num;
    }

    private QySwitch addToggle(LinearLayout card, int icon, String title, String desc, final String type) {
        LinearLayout row = Qy.row(c);
        row.setPadding(0, Qy.dp(4), 0, Qy.dp(4));
        row.addView(Qy.badge(c, icon, QyTheme.secondaryContainer, QyTheme.onSecondaryContainer, 40));
        LinearLayout col = Qy.col(c);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Qy.dp(14);
        clp.rightMargin = Qy.dp(8);
        row.addView(col, clp);
        col.addView(Qy.tv(c, title, 16, QyTheme.onSurface, 1));
        col.addView(Qy.tv(c, desc, 12, QyTheme.onSurfaceVariant, 0));
        final QySwitch sw = new QySwitch(c);
        row.addView(sw, new LinearLayout.LayoutParams(Qy.dp(52), Qy.dp(32)));
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { sw.performClick(); }
        });
        sw.setListener(new QySwitch.Listener() {
            @Override
            public void onChanged(boolean checked) {
                repo.setSourceOn(type, checked);
                if (checked && Model.NOTIFY.equals(type) && !Perms.listener(c)) {
                    Qy.snack(act, "已开启，请在「设置 → 权限与系统」开启通知使用权");
                }
            }
        });
        card.addView(row, Qy.match());
        return sw;
    }

    @Override
    void onShow() { refresh(); }

    @Override
    void onTick() {
        refreshHero();
        try {
            String sig = Perms.missingKeyItems(c).toString();
            if (!sig.equals(permSig)) refreshPerm();
        } catch (Throwable ignored) {}
    }

    private void refresh() {
        swSms.setChecked(repo.sourceOn(Model.SMS), false);
        swCall.setChecked(repo.sourceOn(Model.CALL), false);
        swNotify.setChecked(repo.sourceOn(Model.NOTIFY), false);
        refreshHero();
        refreshPerm();
        refreshRecent();
    }

    private void refreshHero() {
        tvSub.setText("今日转发 " + repo.todayCount(null) + " 条 · 最近 " + Repo.agoText(repo.lastRecordTime()));
        tvSms.setText(String.valueOf(repo.todayCount(Model.SMS)));
        tvCall.setText(String.valueOf(repo.todayCount(Model.CALL)));
        tvNotify.setText(String.valueOf(repo.todayCount(Model.NOTIFY)));
    }

    private void refreshPerm() {
        final List<String> miss = Perms.missingKeyItems(c);
        permSig = miss.toString();
        permCard.removeAllViews();
        if (miss.isEmpty()) {
            permCard.setVisibility(View.GONE);
            return;
        }
        permCard.setVisibility(View.VISIBLE);
        LinearLayout row = Qy.row(c);
        row.setGravity(Gravity.TOP);
        row.addView(Qy.iconView(c, R.drawable.ic_warning, QyTheme.onErrorContainer, 24));
        LinearLayout col = Qy.col(c);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Qy.dp(10);
        row.addView(col, clp);
        col.addView(Qy.tv(c, "还有 " + miss.size() + " 项权限未就绪", 15, QyTheme.onErrorContainer, 1));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < miss.size(); i++) {
            if (i > 0) sb.append("、");
            sb.append(miss.get(i));
        }
        col.addView(Qy.tv(c, sb.toString(), 12, Qy.alpha(QyTheme.onErrorContainer, 0xDD), 0), Qy.match(4));
        permCard.addView(row);
        TextView go = Qy.btn(c, "去授权", QyTheme.error, QyTheme.onError, 0, false);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        glp.topMargin = Qy.dp(12);
        permCard.addView(go, glp);
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Perms.missingRuntime(c).length > 0) Perms.requestRuntime(act, 201);
                else if (!Perms.listener(c)) Perms.openListenerSettings(c);
                else if (!Perms.rootCached()) {
                    Qy.snack(act, "正在申请 Root 并修复后台白名单…");
                    com.qunyu.feishu.lite.core.RootKeep.fixAsync(c, null);
                }
            }
        });
    }

    private void refreshRecent() {
        recentBox.removeAllViews();
        List<Model.Record> all = repo.records();
        LinearLayout card = Qy.card(c);
        if (all.isEmpty()) {
            LinearLayout empty = Qy.col(c);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(0, Qy.dp(16), 0, Qy.dp(16));
            empty.addView(Qy.tv(c, "还没有转发记录", 15, QyTheme.onSurface, 1));
            TextView d = Qy.tv(c, "添加通道并创建规则后，收到的短信 / 来电 / 通知会自动转发", 12, QyTheme.onSurfaceVariant, 0);
            d.setGravity(Gravity.CENTER);
            empty.addView(d, Qy.match(6));
            card.addView(empty);
        } else {
            int n = Math.min(3, all.size());
            for (int i = 0; i < n; i++) {
                if (i > 0) card.addView(Qy.divider(c));
                card.addView(RecordViews.row(c, all.get(i), true));
            }
        }
        recentBox.addView(card, Qy.match());
    }
}
