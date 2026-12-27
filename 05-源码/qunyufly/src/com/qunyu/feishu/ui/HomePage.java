package com.qunyu.feishu.ui;

import android.content.Intent;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qunyu.feishu.R;
import com.qunyu.feishu.core.Model;
import com.qunyu.feishu.core.Perms;
import com.qunyu.feishu.core.QyService;
import com.qunyu.feishu.core.Repo;
import com.qunyu.feishu.guard.GuardPrefs;

import java.util.List;

/** 首页：运行状态总览、三个转发开关、权限待办、最近转发。 */
class HomePage extends Page {
    private final Repo repo;
    private final GuardPrefs gp;

    private TextView tvHeroTitle, tvHeroSub, tvSms, tvCall, tvNotify, tvGuard;
    private LinearLayout permCard, recentBox, guideCard;
    private TextView tvGuideTitle, tvGuideDesc;
    private QySwitch swSms, swCall, swNotify;

    HomePage(MainActivity act) {
        super(act);
        repo = Repo.get(act);
        gp = new GuardPrefs(act);
    }

    @Override
    View build() {
        ScrollView sv = Qy.scroll(c);
        LinearLayout root = Qy.col(c);
        root.setPadding(Qy.dp(16), 0, Qy.dp(16), Qy.dp(104));
        sv.addView(root, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        // 标题
        LinearLayout head = Qy.col(c);
        head.setPadding(Qy.dp(4), Qy.dp(22), Qy.dp(4), Qy.dp(14));
        head.addView(Qy.tv(c, "群玉飞书", 26, QyTheme.onSurface, 1));
        TextView sub = Qy.tv(c, "短信 · 来电 · 应用通知，一处转发", 13, QyTheme.onSurfaceVariant, 0);
        LinearLayout.LayoutParams sp = Qy.match(4);
        head.addView(sub, sp);
        root.addView(head);

        // 状态主卡片
        LinearLayout hero = Qy.card(c, QyTheme.primaryContainer, 24, 20);
        LinearLayout heroRow = Qy.row(c);
        heroRow.addView(Qy.badge(c, R.drawable.ic_shield, QyTheme.primary, QyTheme.onPrimary, 44));
        LinearLayout heroCol = Qy.col(c);
        LinearLayout.LayoutParams hclp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        hclp.leftMargin = Qy.dp(14);
        heroRow.addView(heroCol, hclp);
        tvHeroTitle = Qy.tv(c, "转发服务运行中", 20, QyTheme.onPrimaryContainer, 1);
        heroCol.addView(tvHeroTitle);
        tvHeroSub = Qy.tv(c, "", 12, Qy.alpha(QyTheme.onPrimaryContainer, 0xCC), 0);
        LinearLayout.LayoutParams hs = Qy.match(4);
        heroCol.addView(tvHeroSub, hs);
        hero.addView(heroRow);

        // 三项统计
        LinearLayout stats = Qy.row(c);
        LinearLayout.LayoutParams stp = Qy.match(18);
        hero.addView(stats, stp);
        tvSms = addStat(stats, "今日短信");
        tvCall = addStat(stats, "今日来电");
        tvNotify = addStat(stats, "今日通知");

        // 保活远控状态行
        LinearLayout guardRow = Qy.row(c);
        guardRow.setPadding(0, Qy.dp(14), 0, 0);
        tvGuard = Qy.tv(c, "", 12, QyTheme.onPrimaryContainer, 1);
        guardRow.addView(tvGuard, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        View chev = Qy.iconView(c, R.drawable.ic_chevron_right, QyTheme.onPrimaryContainer, 20);
        guardRow.addView(chev, new LinearLayout.LayoutParams(Qy.dp(20), Qy.dp(20)));
        guardRow.setClickable(true);
        guardRow.setBackground(Qy.ripple(0x00000000, 12, Qy.alpha(QyTheme.onPrimaryContainer, 0x24)));
        guardRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.selectTab(3);
            }
        });
        hero.addView(guardRow);
        root.addView(hero);

        // 配置引导（基础配置未完成时显示）
        guideCard = Qy.card(c, QyTheme.secondaryContainer, 16, 16);
        LinearLayout gRow = Qy.row(c);
        gRow.addView(Qy.badge(c, R.drawable.ic_rule, QyTheme.secondary, QyTheme.onSecondary, 40));
        LinearLayout gCol = Qy.col(c);
        LinearLayout.LayoutParams gclp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        gclp.leftMargin = Qy.dp(14);
        gRow.addView(gCol, gclp);
        tvGuideTitle = Qy.tv(c, "配置引导", 15, QyTheme.onSecondaryContainer, 1);
        gCol.addView(tvGuideTitle);
        tvGuideDesc = Qy.tv(c, "", 12, Qy.alpha(QyTheme.onSecondaryContainer, 0xCC), 0);
        gCol.addView(tvGuideDesc, Qy.match(2));
        gRow.addView(Qy.iconView(c, R.drawable.ic_chevron_right, QyTheme.onSecondaryContainer, 24));
        gRow.setClickable(true);
        gRow.setBackground(Qy.ripple(0x00000000, 12, Qy.alpha(QyTheme.onSecondaryContainer, 0x24)));
        gRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.startActivity(new Intent(c, GuideActivity.class));
            }
        });
        guideCard.addView(gRow);
        guideCard.setVisibility(View.GONE);
        root.addView(guideCard, Qy.match(12));

        // 权限待办（按需显示）
        permCard = Qy.card(c, QyTheme.errorContainer, 16, 16);
        permCard.setVisibility(View.GONE);
        LinearLayout.LayoutParams pclp = Qy.match(12);
        root.addView(permCard, pclp);

        // 转发开关
        root.addView(Qy.section(c, "转发开关"));
        LinearLayout swCard = Qy.card(c);
        swSms = addToggle(swCard, R.drawable.ic_sms, "短信转发", "收到短信时按规则转发", Model.SMS, true);
        swCard.addView(Qy.divider(c));
        swCall = addToggle(swCard, R.drawable.ic_call, "来电转发", "来电与未接来电按规则提醒", Model.CALL, false);
        swCard.addView(Qy.divider(c));
        swNotify = addToggle(swCard, R.drawable.ic_notifications, "应用通知转发", "监听通知栏，按应用与关键词转发", Model.NOTIFY, true);
        root.addView(swCard);

        // 最近转发
        LinearLayout recentHead = Qy.row(c);
        recentHead.setPadding(0, Qy.dp(22), 0, Qy.dp(10));
        recentHead.addView(Qy.section(c, "最近转发"), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView all = Qy.textBtn(c, "全部记录", QyTheme.primary);
        all.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.selectTab(2);
            }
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

    private QySwitch addToggle(LinearLayout card, int icon, String title, String desc, final String type, boolean dividerAfter) {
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
            public void onClick(View v) {
                sw.performClick();
            }
        });
        sw.setListener(new QySwitch.Listener() {
            @Override
            public void onChanged(boolean checked) {
                repo.setSourceOn(type, checked);
                if (checked) {
                    if (Model.SMS.equals(type) && !Perms.sms(c)) Qy.snack(act, "已开启，请到「设置 → 权限与系统」授予短信权限");
                    else if (Model.CALL.equals(type) && (!Perms.phone(c) || !Perms.callLog(c))) Qy.snack(act, "已开启，请授予电话与通话记录权限以获取来电号码");
                    else if (Model.NOTIFY.equals(type) && !Perms.listener(c)) Qy.snack(act, "已开启，请在「设置 → 权限与系统」开启通知使用权");
                }
            }
        });
        card.addView(row, Qy.match());
        return sw;
    }

    @Override
    void onShow() {
        refresh();
    }

    private String permSig = "";

    @Override
    void onTick() {
        refreshHero();
        refreshGuide();
        // 权限可能在系统设置里被授予 / 收回：状态变化时自动刷新权限待办卡片
        try {
            String sig = Perms.missingKeyItems(c).toString();
            if (!sig.equals(permSig)) refreshPerm();
        } catch (Throwable ignored) {
        }
    }

    private void refresh() {
        swSms.setChecked(repo.sourceOn(Model.SMS), false);
        swCall.setChecked(repo.sourceOn(Model.CALL), false);
        swNotify.setChecked(repo.sourceOn(Model.NOTIFY), false);
        refreshHero();
        refreshGuide();
        refreshPerm();
        refreshRecent();
    }

    /** 基础配置（权限 + 通道 + 规则）未完成时，在首页显示配置引导入口 */
    private void refreshGuide() {
        if (guideCard == null) return;
        try {
            boolean core = GuideActivity.coreDone(c);
            guideCard.setVisibility(core ? View.GONE : View.VISIBLE);
            if (!core) {
                tvGuideTitle.setText("配置引导 · 已完成 " + GuideActivity.doneCount(c) + "/4 步");
                tvGuideDesc.setText(GuideActivity.nextHint(c));
            }
        } catch (Throwable ignored) {
        }
    }

    private void refreshHero() {
        boolean alive = QyService.alive;
        tvHeroTitle.setText(alive ? "转发服务运行中" : "转发服务未运行");
        int today = repo.todayCount(null);
        if (alive) {
            long d = QyService.startedAt > 0 ? System.currentTimeMillis() - QyService.startedAt : 0;
            tvHeroSub.setText("已守护 " + duration(d) + " · 今日转发 " + today + " 条");
        } else {
            tvHeroSub.setText("前台服务未运行，点此重新启动");
        }
        tvSms.setText(String.valueOf(repo.todayCount(Model.SMS)));
        tvCall.setText(String.valueOf(repo.todayCount(Model.CALL)));
        tvNotify.setText(String.valueOf(repo.todayCount(Model.NOTIFY)));
        boolean guardOn = gp.running() && alive;
        String st = gp.lastStatus();
        String first = st == null ? "" : st.split("\n")[0];
        if (guardOn) {
            tvGuard.setText("保活远控运行中 · " + (first.isEmpty() ? "守护已启动" : first));
        } else {
            tvGuard.setText("保活远控未开启 · 点击去设置里启动");
        }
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
        TextView list = Qy.tv(c, sb.toString(), 12, Qy.alpha(QyTheme.onErrorContainer, 0xDD), 0);
        LinearLayout.LayoutParams lp = Qy.match(4);
        col.addView(list, lp);
        permCard.addView(row);
        TextView go = Qy.btn(c, "去授权", QyTheme.error, QyTheme.onError, 0, false);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        glp.topMargin = Qy.dp(12);
        permCard.addView(go, glp);
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Perms.missingRuntime(c).length > 0) {
                    Perms.requestRuntime(act, 201);
                } else if (!Perms.listener(c)) {
                    Perms.openListenerSettings(c);
                } else if (!Perms.ignoringBattery(c)) {
                    Perms.requestIgnoreBattery(c);
                } else if (!Perms.overlay(c)) {
                    Perms.openOverlaySettings(c);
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
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(Qy.dp(52), Qy.dp(52));
            bp.gravity = Gravity.CENTER_HORIZONTAL;
            empty.addView(Qy.badge(c, R.drawable.ic_history, QyTheme.scHighest, QyTheme.onSurfaceVariant, 52), bp);
            TextView t = Qy.tv(c, "还没有转发记录", 15, QyTheme.onSurface, 1);
            LinearLayout.LayoutParams tp = Qy.match(12);
            tp.gravity = Gravity.CENTER_HORIZONTAL;
            empty.addView(t, tp);
            TextView d = Qy.tv(c, "添加转发通道并创建规则后，收到的短信、来电和应用通知会自动转发到这里", 12, QyTheme.onSurfaceVariant, 0);
            d.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams dp = Qy.match(6);
            dp.gravity = Gravity.CENTER_HORIZONTAL;
            empty.addView(d, dp);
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

    private static String duration(long ms) {
        long s = Math.max(0, ms / 1000);
        if (s < 60) return s + " 秒";
        long m = s / 60;
        if (m < 60) return m + " 分钟";
        long h = m / 60;
        if (h < 24) return h + " 小时 " + (m % 60) + " 分钟";
        return (h / 24) + " 天 " + (h % 24) + " 小时";
    }
}
