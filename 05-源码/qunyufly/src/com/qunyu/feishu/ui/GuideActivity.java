package com.qunyu.feishu.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qunyu.feishu.R;
import com.qunyu.feishu.core.ChannelSpec;
import com.qunyu.feishu.core.Model;
import com.qunyu.feishu.core.Perms;
import com.qunyu.feishu.core.QyService;
import com.qunyu.feishu.core.Repo;
import com.qunyu.feishu.guard.GuardPrefs;
import com.qunyu.feishu.guard.Repair;

import java.util.List;

/**
 * 配置引导：把「权限 → 转发通道 → 转发规则 → 远程控制（可选）」串成 4 步向导，
 * 每一步只做一件事并实时显示完成状态，避免用户在设置页里迷路。
 */
public class GuideActivity extends Activity {
    private static final int STEP_PERM = 0;
    private static final int STEP_CHANNEL = 1;
    private static final int STEP_RULE = 2;
    private static final int STEP_REMOTE = 3;
    private static final int STEP_DONE = 4;
    private static final String[] STEP_LABELS = {"权限", "通道", "规则", "远控"};

    private int step = STEP_PERM;
    private LinearLayout indicatorBox, contentBox;
    private TextView btnPrev, btnNext;

    private Repo repo;
    private GuardPrefs gp;

    /* ---------------- 进度计算（供首页卡片复用） ---------------- */

    public static boolean permOk(Context c) {
        try {
            return Perms.missingKeyItems(c).isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    public static int doneCount(Context c) {
        int n = 0;
        if (permOk(c)) n++;
        Repo r = Repo.get(c);
        if (r.channels().size() > 0) n++;
        if (r.rules().size() > 0) n++;
        if (new GuardPrefs(c).running()) n++;
        return n;
    }

    /** 基础配置（权限 + 通道 + 规则）是否已完成；远控为可选项，不计入 */
    public static boolean coreDone(Context c) {
        Repo r = Repo.get(c);
        return permOk(c) && r.channels().size() > 0 && r.rules().size() > 0;
    }

    /** 下一步该做什么的简短提示 */
    public static String nextHint(Context c) {
        Repo r = Repo.get(c);
        if (!permOk(c)) {
            List<String> miss = Perms.missingKeyItems(c);
            return "还缺 " + miss.size() + " 项权限：" + join(miss) + "，点这里按步骤授予";
        }
        if (r.channels().size() == 0) return "下一步：添加一个转发通道（飞书机器人 / 邮箱 / Webhook 等）";
        if (r.rules().size() == 0) return "下一步：新建一条转发规则，把消息发到刚配置的通道";
        return "基础配置已完成，可继续配置远程控制（可选）";
    }

    private static String join(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            if (i > 0) sb.append("、");
            sb.append(l.get(i));
        }
        return sb.toString();
    }

    /* ---------------- 生命周期 ---------------- */

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        QyTheme.init(this);
        repo = Repo.get(this);
        gp = new GuardPrefs(this);
        setContentView(buildUi());
        Qy.fullScreen(this);
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private View buildUi() {
        LinearLayout root = Qy.col(this);
        root.setBackgroundColor(QyTheme.surface);

        LinearLayout bar = Qy.row(this);
        bar.setPadding(Qy.dp(8), Qy.dp(10), Qy.dp(12), Qy.dp(4));
        bar.addView(Qy.iconBtn(this, R.drawable.ic_arrow_back, QyTheme.onSurface, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        }));
        bar.addView(Qy.tv(this, "配置引导", 22, QyTheme.onSurface, 1), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView skip = Qy.textBtn(this, "跳过", QyTheme.onSurfaceVariant);
        skip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        bar.addView(skip);
        root.addView(bar);

        indicatorBox = Qy.row(this);
        indicatorBox.setPadding(Qy.dp(20), Qy.dp(8), Qy.dp(20), Qy.dp(10));
        root.addView(indicatorBox, Qy.match());

        ScrollView sv = Qy.scroll(this);
        contentBox = Qy.col(this);
        contentBox.setPadding(Qy.dp(16), Qy.dp(4), Qy.dp(16), Qy.dp(24));
        sv.addView(contentBox, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bottom = Qy.row(this);
        bottom.setPadding(Qy.dp(16), Qy.dp(10), Qy.dp(16), Qy.dp(16));
        bottom.setBackgroundColor(QyTheme.surface);
        btnPrev = Qy.outlined(this, "上一步", 0);
        btnPrev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (step > STEP_PERM) {
                    step--;
                    render();
                }
            }
        });
        btnNext = Qy.filled(this, "下一步", 0);
        btnNext.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (step == STEP_PERM && !Perms.rootCached()) {
                    Qy.snack(GuideActivity.this, "请先完成 Root 授权：验证码一键填充与保活远控都依赖 Root");
                    return;
                }
                if (step >= STEP_REMOTE) {
                    finish();
                } else {
                    step++;
                    render();
                }
            }
        });
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        p1.rightMargin = Qy.dp(6);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        p2.leftMargin = Qy.dp(6);
        bottom.addView(btnPrev, p1);
        bottom.addView(btnNext, p2);
        root.addView(bottom);
        return root;
    }

    private void render() {
        renderIndicator();
        contentBox.removeAllViews();
        if (step == STEP_PERM) renderPerm();
        else if (step == STEP_CHANNEL) renderChannel();
        else if (step == STEP_RULE) renderRule();
        else if (step == STEP_REMOTE) renderRemote();
        else renderDone();

        btnPrev.setVisibility(step == STEP_PERM ? View.INVISIBLE : View.VISIBLE);
        btnNext.setText(step >= STEP_REMOTE ? "完成" : "下一步");
    }

    private void renderIndicator() {
        indicatorBox.removeAllViews();
        for (int i = 0; i < 4; i++) {
            LinearLayout col = Qy.col(this);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            boolean active = i == step;
            boolean done = step == STEP_DONE || i < step;
            TextView circle = Qy.tv(this, done ? "✓" : String.valueOf(i + 1), 13, active ? QyTheme.onPrimary : (done ? QyTheme.onTertiaryContainer : QyTheme.onSurfaceVariant), 1);
            circle.setGravity(Gravity.CENTER);
            GradientDrawable bg;
            if (active) bg = Qy.oval(QyTheme.primary);
            else if (done) bg = Qy.oval(QyTheme.tertiaryContainer);
            else {
                bg = Qy.oval(Color.TRANSPARENT);
                bg.setStroke(Math.max(1, Qy.dp(1)), QyTheme.outline);
            }
            circle.setBackground(bg);
            col.addView(circle, new LinearLayout.LayoutParams(Qy.dp(30), Qy.dp(30)));
            TextView label = Qy.tv(this, STEP_LABELS[i], 11, active ? QyTheme.primary : QyTheme.onSurfaceVariant, active ? 1 : 0);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            llp.topMargin = Qy.dp(4);
            col.addView(label, llp);
            indicatorBox.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    /* ---------------- 各步骤内容 ---------------- */

    private void addStepHeader(String title, String desc) {
        LinearLayout card = Qy.card(this, QyTheme.primaryContainer, 20, 18);
        card.addView(Qy.tv(this, title, 19, QyTheme.onPrimaryContainer, 1));
        TextView d = Qy.tv(this, desc, 13, Qy.alpha(QyTheme.onPrimaryContainer, 0xDD), 0);
        d.setLineSpacing(Qy.dp(2), 1.15f);
        card.addView(d, Qy.match(8));
        contentBox.addView(card, Qy.match(12));
    }

    private LinearLayout statusCard() {
        LinearLayout card = Qy.card(this);
        contentBox.addView(card, Qy.match(12));
        return card;
    }

    /** 一条状态行：图标 + 标题 + 状态 + 可选操作按钮 */
    private void addCheckRow(LinearLayout parent, boolean ok, String title, String sub, String actionText, View.OnClickListener action, boolean last) {
        LinearLayout row = Qy.row(this);
        row.setPadding(0, Qy.dp(10), 0, Qy.dp(10));
        row.addView(Qy.iconView(this, ok ? R.drawable.ic_check_circle : R.drawable.ic_error, ok ? QyTheme.tertiary : QyTheme.outline, 24));
        LinearLayout col = Qy.col(this);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Qy.dp(10);
        clp.rightMargin = Qy.dp(8);
        row.addView(col, clp);
        col.addView(Qy.tv(this, title, 15, QyTheme.onSurface, 1));
        if (sub != null && !sub.isEmpty()) col.addView(Qy.tv(this, sub, 12, QyTheme.onSurfaceVariant, 0), Qy.match(2));
        if (actionText != null) {
            TextView b = ok ? Qy.textBtn(this, "已就绪", QyTheme.tertiary) : Qy.tonal(this, actionText, 0);
            if (ok) b.setEnabled(true);
            if (!ok && action != null) b.setOnClickListener(action);
            row.addView(b);
        }
        parent.addView(row);
        if (!last) parent.addView(Qy.divider(this));
    }

    private void renderPerm() {
        addStepHeader("第 1 步 · Root 授权与权限准备",
                "群玉飞书有两个模块必须依赖 Root 权限：① 验证码一键填充（root 注入输入框）；② 保活与远控（自动修复、解锁 / 重启 / 截图 / 前置拍照 / 充电限制）。先点「授权并修复」完成 Root 授权，再补齐其余权限；未完成 Root 授权无法进入下一步。");
        LinearLayout card = statusCard();
        addCheckRow(card, Perms.rootCached(), "Root 权限（必需）",
                Perms.rootCached() ? "已授权，两个依赖模块可用" : "验证码一键填充 + 保活与远控依赖 Root",
                Perms.rootCached() ? null : "授权并修复", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Qy.snack(GuideActivity.this, "正在请求 Root 权限，请在弹窗中点「允许」…");
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                final boolean ok = Perms.checkRoot();
                                if (ok) {
                                    com.qunyu.feishu.core.Repo.get(GuideActivity.this).setRootGranted(true);
                                    try { Repair.fullRepair(); } catch (Throwable ignored) {}
                                    QyService.startAction(GuideActivity.this, com.qunyu.feishu.guard.Guard.ACTION_RELOAD);
                                }
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        Qy.snack(GuideActivity.this, ok ? "Root 已授权并完成修复" : "未获取到 Root：请到 Magisk / KernelSU 的「超级用户」里允许本应用后重试");
                                        render();
                                    }
                                });
                            }
                        }).start();
                    }
                }, false);
        final boolean runtimeOk = Perms.missingRuntime(this).length == 0;
        addCheckRow(card, runtimeOk, "运行时权限（短信 / 电话 / 联系人 / 相机 / 通知）",
                runtimeOk ? "已全部授予" : "还缺 " + Perms.missingRuntime(this).length + " 项",
                "去授权", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Perms.requestRuntime(GuideActivity.this, 301);
                    }
                }, false);
        addCheckRow(card, Perms.listener(this), "通知使用权", "用于读取应用通知并转发", "去开启", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Perms.openListenerSettings(GuideActivity.this);
            }
        }, false);
        addCheckRow(card, Perms.overlay(this), "悬浮窗权限", "远程指令执行前弹出提醒卡片", "去开启", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Perms.openOverlaySettings(GuideActivity.this);
            }
        }, false);
        addCheckRow(card, Perms.ignoringBattery(this), "电池优化白名单", "避免后台被系统省电策略清理", "去开启", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Perms.requestIgnoreBattery(GuideActivity.this);
            }
        }, true);
        TextView tip = Qy.tv(this, "Root 授权成功后，其余权限即使暂未授完也可以继续；缺失项会一直显示在首页待办卡片里。", 12, QyTheme.onSurfaceVariant, 0);
        tip.setPadding(Qy.dp(4), Qy.dp(4), Qy.dp(4), 0);
        contentBox.addView(tip, Qy.match(8));
    }

    private void renderChannel() {
        addStepHeader("第 2 步 · 添加转发通道", "通道决定消息发到哪里：企业微信 / 飞书 / 钉钉机器人、邮箱、Webhook、Bark、Telegram 或短信。以企业微信为例：在企业微信内部群添加群机器人 → 复制 Webhook 地址 → 回到本应用粘贴并发送测试 → 群里收到测试消息即成功。");
        LinearLayout card = statusCard();
        List<Model.Channel> list = repo.channels();
        if (list.isEmpty()) {
            card.addView(Qy.tv(this, "还没有转发通道", 15, QyTheme.onSurface, 1));
            card.addView(Qy.tv(this, "推荐企业微信群机器人：在企业微信内部群里添加「群机器人」，复制 Webhook 地址（https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=…），粘贴到「企业微信机器人」通道里即可，保存时可以顺便发一条测试消息。", 12, QyTheme.onSurfaceVariant, 0), Qy.match(4));
        } else {
            card.addView(Qy.tv(this, "已配置 " + list.size() + " 个通道", 15, QyTheme.onSurface, 1));
            for (Model.Channel ch : list) {
                LinearLayout row = Qy.row(this);
                row.setPadding(0, Qy.dp(8), 0, Qy.dp(2));
                row.addView(Qy.iconView(this, R.drawable.ic_check_circle, QyTheme.tertiary, 20));
                String name = ch.name == null || ch.name.isEmpty() ? ChannelSpec.defaultName(ch.type) : ch.name;
                row.addView(Qy.tv(this, name + " · " + ChannelSpec.shortLabel(ch.type), 13, QyTheme.onSurfaceVariant, 0), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                card.addView(row, Qy.match());
            }
        }
        TextView add = Qy.filled(this, list.isEmpty() ? "添加转发通道" : "再添加一个通道", R.drawable.ic_add);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(GuideActivity.this, ChannelEditActivity.class));
            }
        });
        contentBox.addView(add, Qy.match(14));
        TextView wecom = Qy.tonal(this, "企业微信机器人 · 完整配置教程", R.drawable.ic_info);
        wecom.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(GuideActivity.this, ChannelGuideActivity.class)
                        .putExtra(ChannelGuideActivity.EXTRA_TYPE, "WECOM"));
            }
        });
        contentBox.addView(wecom, Qy.match(8));
        TextView howto = Qy.tonal(this, "不知道去哪找地址 / 密钥？看全部通道教程", R.drawable.ic_info);
        howto.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(GuideActivity.this, ChannelGuideActivity.class));
            }
        });
        contentBox.addView(howto, Qy.match(8));
        if (!list.isEmpty()) {
            TextView tip = Qy.tv(this, "通道已就绪，点右下角「下一步」继续创建转发规则。", 12, QyTheme.onSurfaceVariant, 0);
            tip.setPadding(Qy.dp(4), Qy.dp(8), Qy.dp(4), 0);
            contentBox.addView(tip, Qy.match());
        }
    }

    private void renderRule() {
        addStepHeader("第 3 步 · 新建转发规则", "规则决定「什么消息 → 发到哪个通道」。例如：所有短信 → 飞书；含「验证码」的应用通知 → 邮箱；指定号码来电 → 钉钉。");
        LinearLayout card = statusCard();
        List<Model.Rule> list = repo.rules();
        if (list.isEmpty()) {
            card.addView(Qy.tv(this, "还没有转发规则", 15, QyTheme.onSurface, 1));
            card.addView(Qy.tv(this, "新建规则时：选来源（短信 / 来电 / 应用通知）→ 选匹配方式（如包含关键词）→ 勾选第 2 步配置的通道 → 保存即可。", 12, QyTheme.onSurfaceVariant, 0), Qy.match(4));
        } else {
            card.addView(Qy.tv(this, "已配置 " + list.size() + " 条规则", 15, QyTheme.onSurface, 1));
            for (Model.Rule r : list) {
                LinearLayout row = Qy.row(this);
                row.setPadding(0, Qy.dp(8), 0, Qy.dp(2));
                row.addView(Qy.iconView(this, R.drawable.ic_check_circle, QyTheme.tertiary, 20));
                String name = r.name == null || r.name.isEmpty() ? "未命名规则" : r.name;
                row.addView(Qy.tv(this, name + " · " + Model.sourceLabel(r.source), 13, QyTheme.onSurfaceVariant, 0), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                card.addView(row, Qy.match());
            }
        }
        TextView add = Qy.filled(this, list.isEmpty() ? "新建规则" : "再新建一条规则", R.drawable.ic_add);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (repo.channels().isEmpty()) {
                    Qy.snack(GuideActivity.this, "请先回到上一步添加一个转发通道");
                    return;
                }
                startActivity(new Intent(GuideActivity.this, RuleEditActivity.class));
            }
        });
        contentBox.addView(add, Qy.match(14));
        TextView tip = Qy.tv(this, "规则随时可以在底部「规则」页修改、停用或删除。", 12, QyTheme.onSurfaceVariant, 0);
        tip.setPadding(Qy.dp(4), Qy.dp(8), Qy.dp(4), 0);
        contentBox.addView(tip, Qy.match());
    }

    private void renderRemote() {
        addStepHeader("第 4 步 · 远程控制（可选）", "如果不需要用邮件远程控制手机，直接点右下角「完成」跳过即可，不影响短信 / 来电 / 通知转发。\n如需使用：准备一个 QQ 邮箱，开启 IMAP / SMTP 并生成授权码，然后在「保活与远控」里填写邮箱、授权码并启动守护。");
        LinearLayout card = statusCard();
        final boolean mailOk = !gp.email().isEmpty() && !gp.code().isEmpty();
        final boolean guardOn = gp.running() && QyService.alive;
        addCheckRow(card, mailOk, "远程指令邮箱", mailOk ? gp.email() : "未填写邮箱或授权码", null, null, false);
        addCheckRow(card, guardOn, "守护服务", guardOn ? "运行中，实时监听指令邮件" : "未启动（启动后才会收邮件指令）", null, null, false);
        addCheckRow(card, Perms.rootCached(), "Root 权限", "解锁 / 截图 / 重启 / 自动修复需要（第 1 步已强制授权）", null, null, false);
        addCheckRow(card, true, "锁屏密码与 SIM PIN", "请在「保活与远控」中按本机实际情况填写，用于远程重启后自动解锁与开机解锁 SIM", null, null, true);

        TextView go = Qy.filled(this, "去设置保活与远控", R.drawable.ic_shield);
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openGuardSettings();
            }
        });
        contentBox.addView(go, Qy.match(14));
        TextView tip = Qy.tv(this, "远控指令通过邮件触发（如「群玉飞书 截图」），执行前手机会弹出悬浮窗提醒，1 秒后执行。完整指令见「设置 → 保活与远控 → 指令说明」。", 12, QyTheme.onSurfaceVariant, 0);
        tip.setPadding(Qy.dp(4), Qy.dp(8), Qy.dp(4), 0);
        contentBox.addView(tip, Qy.match());
    }

    private void renderDone() {
        LinearLayout card = Qy.card(this, QyTheme.tertiaryContainer, 24, 22);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(Qy.badge(this, R.drawable.ic_check_circle, QyTheme.tertiary, QyTheme.onTertiary, 56));
        card.addView(Qy.tv(this, "配置完成", 21, QyTheme.onTertiaryContainer, 1), Qy.match(12));
        card.addView(Qy.tv(this, "群玉飞书已按你的设置开始守护，下面可以随时在「设置」里调整。", 13, Qy.alpha(QyTheme.onTertiaryContainer, 0xDD), 0), Qy.match(6));
        contentBox.addView(card, Qy.match(12));

        LinearLayout sum = statusCard();
        addCheckRow(sum, permOk(this), "权限", permOk(this) ? "关键权限已就绪" : "仍有 " + Perms.missingKeyItems(this).size() + " 项缺失，可稍后在首页待办补全", null, null, false);
        addCheckRow(sum, repo.channels().size() > 0, "转发通道", "已配置 " + repo.channels().size() + " 个", null, null, false);
        addCheckRow(sum, repo.rules().size() > 0, "转发规则", "已配置 " + repo.rules().size() + " 条", null, null, false);
        addCheckRow(sum, gp.running(), "远程控制（可选）", gp.running() ? "守护已启动" : "未开启，不影响转发", null, null, true);

        TextView again = Qy.tonal(this, "再看一遍引导", 0);
        again.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                step = STEP_PERM;
                render();
            }
        });
        contentBox.addView(again, Qy.match(14));

        TextView start = Qy.filled(this, "开始使用", 0);
        start.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        contentBox.addView(start, Qy.match(10));
    }

    private void openGuardSettings() {
        Intent i = new Intent(this, MainActivity.class);
        i.putExtra(MainActivity.EXTRA_TAB, 3);
        i.putExtra(MainActivity.EXTRA_SCROLL_GUARD, true);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
        finish();
    }

    @Override
    public void onBackPressed() {
        if (step > STEP_PERM) {
            step--;
            render();
        } else {
            super.onBackPressed();
        }
    }
}
