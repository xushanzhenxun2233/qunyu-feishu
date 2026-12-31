package com.qunyu.feishu.lite.ui;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qunyu.feishu.lite.R;
import com.qunyu.feishu.lite.core.ChannelSpec;
import com.qunyu.feishu.lite.core.Model;
import com.qunyu.feishu.lite.core.Perms;
import com.qunyu.feishu.lite.core.Repo;

/** 主力机轻量版设置：转发通道、通道教程、权限（含 Root 后台保活）、外观、关于。无前台服务 / LSP / 远控。 */
class SettingsPage extends Page {
    private final Repo repo;
    private LinearLayout channelBox, permBox;
    private TextView tvRootFix;
    private QyTextField fDevice;
    private TextView[] themeChips = new TextView[3];

    SettingsPage(MainActivity act) {
        super(act);
        repo = Repo.get(act);
    }

    @Override
    View build() {
        ScrollView sv = Qy.scroll(c);
        LinearLayout root = Qy.col(c);
        root.setPadding(Qy.dp(16), 0, Qy.dp(16), Qy.dp(56));
        sv.addView(root, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        LinearLayout head = Qy.col(c);
        head.setPadding(Qy.dp(4), Qy.dp(22), Qy.dp(4), Qy.dp(6));
        head.addView(Qy.tv(c, "设置", 26, QyTheme.onSurface, 1));
        head.addView(Qy.tv(c, "通道 · 权限 · 外观", 13, QyTheme.onSurfaceVariant, 0), Qy.match(4));
        root.addView(head);

        // ---------------- 转发通道 ----------------
        root.addView(Qy.section(c, "转发通道"));
        LinearLayout chCard = Qy.card(c);
        channelBox = Qy.col(c);
        chCard.addView(channelBox);
        chCard.addView(Qy.divider(c));
        chCard.addView(clickRow(R.drawable.ic_add, "添加转发通道", "飞书 / 钉钉 / 企微 / 邮件 / Webhook / Bark / Telegram / 短信 / 设备互传",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        act.startActivity(new Intent(c, ChannelEditActivity.class));
                    }
                }));
        chCard.addView(Qy.divider(c));
        chCard.addView(clickRow(R.drawable.ic_info, "各通道配置教程", "去哪找 Webhook 地址、签名密钥、Token、SMTP 授权码",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        act.startActivity(new Intent(c, ChannelGuideActivity.class));
                    }
                }));
        root.addView(chCard);

        // ---------------- 远程控制与验证码助手 ----------------
        root.addView(Qy.section(c, "远程控制与验证码助手"));
        LinearLayout rcCard = Qy.card(c);
        rcCard.addView(clickRow(R.drawable.ic_send, "远程控制旧手机", "用短信让旧手机执行指令，或用旧手机的手机号远程发送短信",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        act.startActivity(new Intent(c, RemoteCmdActivity.class));
                    }
                }));
        rcCard.addView(Qy.divider(c));
        final QySwitch swCode = new QySwitch(c);
        swCode.setChecked(repo.codeFill(), false);
        swCode.setListener(new QySwitch.Listener() {
            @Override
            public void onChanged(boolean checked) { repo.setCodeFill(checked); }
        });
        rcCard.addView(switchRow("验证码助手（一键填充）", "企业微信等任意应用的通知、互传短信里的验证码，自动复制到剪贴板并弹出可点的填充通知与悬浮气泡；点「一键填充」用 Root 直接输入当前输入框", swCode));
        rcCard.addView(Qy.divider(c));
        TextView btnTry = Qy.tonal(c, "模拟一条验证码（测试用）", R.drawable.ic_bolt);
        btnTry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Model.Msg m = new Model.Msg();
                m.type = Model.NOTIFY;
                m.from = "企业微信";
                m.title = "测试通知";
                m.content = "【群玉飞书】您的验证码是 314159，5 分钟内有效，请勿泄露。";
                boolean ok = com.qunyu.feishu.lite.core.CodeFill.onIncoming(c, m);
                Qy.snack(act, ok ? "已识别验证码 314159，看通知 / 悬浮气泡" : "验证码助手未开启");
            }
        });
        LinearLayout.LayoutParams tryLp = Qy.match(4);
        tryLp.bottomMargin = Qy.dp(4);
        rcCard.addView(btnTry, tryLp);
        root.addView(rcCard);

        // ---------------- 权限与系统 ----------------
        root.addView(Qy.section(c, "权限与系统"));
        LinearLayout permCard = Qy.card(c);
        permCard.addView(Qy.tv(c, "轻量版不用 Root 也能正常转发（静态广播 + 通知监听）。Root 是可选项：只有点下方按钮时才会申请授权，把本应用加入后台运行 / 电池 / 免冻结白名单，减少被系统清理的概率；不点则永远不会弹 Root 提示。", 12, QyTheme.onSurfaceVariant, 0));
        LinearLayout pb = Qy.row(c);
        TextView btnReq = Qy.tonal(c, "一键申请运行时权限", 0);
        btnReq.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { Perms.requestRuntime(act, 201); }
        });
        pb.addView(btnReq);
        TextView btnListener = Qy.tonal(c, "通知使用权设置", 0);
        btnListener.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { Perms.openListenerSettings(c); }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = Qy.dp(8);
        pb.addView(btnListener, blp);
        TextView btnOverlay = Qy.tonal(c, "悬浮窗权限", 0);
        btnOverlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { Perms.openOverlaySettings(c); }
        });
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        olp.leftMargin = Qy.dp(8);
        pb.addView(btnOverlay, olp);
        TextView btnBattery = Qy.tonal(c, "电池优化白名单", 0);
        btnBattery.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { Perms.requestIgnoreBattery(c); }
        });
        LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp2.leftMargin = Qy.dp(8);
        pb.addView(btnBattery, blp2);
        permCard.addView(pb, Qy.match(12));
        final TextView btnRoot = Qy.filled(c, "Root 增强（可选）：写入后台白名单", R.drawable.ic_bolt);
        btnRoot.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                btnRoot.setEnabled(false);
                Qy.snack(act, "正在申请 Root 授权（仅本次手动触发）…");
                com.qunyu.feishu.lite.core.RootKeep.fixAsync(c, new Runnable() {
                    @Override
                    public void run() {
                        btnRoot.setEnabled(true);
                        refreshPermRows();
                        Qy.snack(act, com.qunyu.feishu.lite.core.RootKeep.cachedRoot()
                                ? "已写入后台白名单（Root 增强生效）" : "未获得 Root 授权，已跳过（不影响普通使用）");
                    }
                });
            }
        });
        permCard.addView(btnRoot, Qy.match(10));
        tvRootFix = Qy.tv(c, "", 12, QyTheme.onSurfaceVariant, 0);
        permCard.addView(tvRootFix, Qy.match(6));
        permCard.addView(Qy.divider(c));
        permBox = Qy.col(c);
        permCard.addView(permBox);
        root.addView(permCard);

        // ---------------- 外观与设备 ----------------
        root.addView(Qy.section(c, "外观与设备"));
        LinearLayout lookCard = Qy.card(c);
        fDevice = new QyTextField(c, "设备名称（转发内容里的 {device}）", repo.deviceName(), android.text.InputType.TYPE_CLASS_TEXT, false);
        lookCard.addView(fDevice, Qy.match());
        TextView saveDev = Qy.tonal(c, "保存设备名称", 0);
        saveDev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                repo.setDeviceName(fDevice.getText());
                Qy.snack(act, "设备名称已保存");
            }
        });
        lookCard.addView(saveDev, Qy.match(10));
        lookCard.addView(Qy.divider(c));
        lookCard.addView(Qy.tv(c, "主题", 14, QyTheme.onSurface, 1));
        LinearLayout themeRow = Qy.row(c);
        lookCard.addView(themeRow, Qy.match(8));
        String[] labels = {"跟随系统", "浅色", "深色"};
        for (int i = 0; i < 3; i++) {
            final int mode = i;
            themeChips[i] = Qy.chip(c, labels[i], false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = Qy.dp(8);
            themeChips[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    repo.setThemeMode(mode);
                    QyTheme.init(c);
                    act.recreate();
                }
            });
            themeRow.addView(themeChips[i], lp);
        }
        root.addView(lookCard);

        // ---------------- 关于 ----------------
        root.addView(Qy.section(c, "关于"));
        LinearLayout about = Qy.card(c);
        about.addView(Qy.tv(c, "群玉飞书 · 主力机", 18, QyTheme.onSurface, 1));
        about.addView(Qy.tv(c, "版本 1.0.1 (2)", 12, QyTheme.onSurfaceVariant, 0), Qy.match(4));
        about.addView(Qy.divider(c));
        about.addView(linkRow("Powered by", "椰子味", "https://github.com/xushanzhenxun2233"));
        about.addView(linkRow("转发内核来自", "SmsForwarder", "https://github.com/pppscn/SmsForwarder"));
        TextView lic = Qy.textBtn(c, "开源许可", QyTheme.primary);
        lic.setGravity(Gravity.START);
        lic.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { Qy.alert(act, "开源许可", licenseText()); }
        });
        about.addView(lic, Qy.match(4));
        root.addView(about);
        return sv;
    }

    private LinearLayout clickRow(int icon, String title, String desc, View.OnClickListener l) {
        LinearLayout row = Qy.row(c);
        row.setPadding(0, Qy.dp(6), 0, Qy.dp(6));
        row.addView(Qy.badge(c, icon, QyTheme.tertiaryContainer, QyTheme.onTertiaryContainer, 40));
        LinearLayout col = Qy.col(c);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Qy.dp(14);
        row.addView(col, clp);
        col.addView(Qy.tv(c, title, 15, QyTheme.onSurface, 1));
        col.addView(Qy.tv(c, desc, 12, QyTheme.onSurfaceVariant, 0));
        row.addView(Qy.iconView(c, R.drawable.ic_chevron_right, QyTheme.onSurfaceVariant, 24));
        row.setClickable(true);
        row.setBackground(Qy.ripple(QyTheme.scLow, 12, Qy.alpha(QyTheme.onSurface, 0x14)));
        row.setOnClickListener(l);
        return row;
    }

    private LinearLayout switchRow(String title, String desc, final QySwitch sw) {
        LinearLayout row = Qy.row(c);
        row.setPadding(0, Qy.dp(8), 0, Qy.dp(8));
        LinearLayout col = Qy.col(c);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = Qy.dp(10);
        row.addView(col, clp);
        col.addView(Qy.tv(c, title, 15, QyTheme.onSurface, 1));
        col.addView(Qy.tv(c, desc, 12, QyTheme.onSurfaceVariant, 0), Qy.match(2));
        row.addView(sw, new LinearLayout.LayoutParams(Qy.dp(52), Qy.dp(32)));
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { sw.performClick(); }
        });
        return row;
    }

    private void addPermRow(LinearLayout parent, String name, String desc, boolean ok) {
        LinearLayout row = Qy.row(c);
        row.setPadding(0, Qy.dp(7), 0, Qy.dp(7));
        LinearLayout col = Qy.col(c);
        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(Qy.tv(c, name, 14, QyTheme.onSurface, 1));
        col.addView(Qy.tv(c, desc, 12, QyTheme.onSurfaceVariant, 0));
        TextView tag = Qy.tag(c, ok ? "已就绪" : "去授权",
                ok ? QyTheme.tertiaryContainer : QyTheme.errorContainer,
                ok ? QyTheme.onTertiaryContainer : QyTheme.onErrorContainer);
        row.addView(tag);
        parent.addView(row);
    }

    private LinearLayout linkRow(String key, String link, String url) {
        LinearLayout row = Qy.row(c);
        row.setPadding(0, Qy.dp(7), 0, Qy.dp(7));
        row.setGravity(Gravity.TOP);
        row.addView(Qy.tv(c, key, 14, QyTheme.onSurface, 1), new LinearLayout.LayoutParams(Qy.dp(112), LinearLayout.LayoutParams.WRAP_CONTENT));
        SpannableString ss = new SpannableString(link);
        final String u = url;
        ss.setSpan(new ClickableSpan() {
            @Override
            public void onClick(View widget) {
                try { act.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); }
                catch (Throwable t) { Qy.snack(act, "无法打开浏览器：" + u); }
            }
            @Override
            public void updateDrawState(TextPaint ds) {
                super.updateDrawState(ds);
                ds.setColor(QyTheme.primary);
                ds.setUnderlineText(true);
            }
        }, 0, ss.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView tv = Qy.tv(c, "", 13, QyTheme.onSurfaceVariant, 0);
        tv.setText(ss);
        tv.setMovementMethod(LinkMovementMethod.getInstance());
        tv.setHighlightColor(Color.TRANSPARENT);
        row.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private String licenseText() {
        return "群玉飞书 · 主力机 1.0.1\n\n"
                + "1. 转发内核参考并精简自开源项目 SmsForwarder：\n"
                + "   https://github.com/pppscn/SmsForwarder\n"
                + "   Copyright (c) pppscn，BSD 2-Clause 许可。本应用为独立实现的轻量版本。\n\n"
                + "2. 界面与图标：Material Design 3、Google Material Symbols（Apache License 2.0）。\n\n"
                + "3. 本应用仅供个人自用，请遵守当地法律法规。";
    }

    // ---------------- 通道列表 ----------------

    @Override
    void onShow() {
        refreshChannels();
        refreshPermRows();
    }

    private void refreshPermRows() {
        if (permBox == null) return;
        permBox.removeAllViews();
        addPermRow(permBox, "短信权限", "接收短信", Perms.sms(c));
        addPermRow(permBox, "电话与通话记录", "来电号码转发", Perms.phone(c) && Perms.callLog(c));
        addPermRow(permBox, "联系人", "来电显示联系人姓名", Perms.contacts(c));
        addPermRow(permBox, "发送短信", "短信通道 / 设备互传发送", Perms.sendSms(c));
        addPermRow(permBox, "通知权限", "Android 13+ 通知", Perms.notifications(c));
        addPermRow(permBox, "通知使用权", "读取应用通知（验证码助手 / 通知转发）", Perms.listener(c));
        addPermRow(permBox, "悬浮窗权限", "验证码顶部悬浮气泡", Perms.overlay(c));
        addPermRow(permBox, "电池优化白名单", "避免熄屏后被系统限制后台", Perms.ignoringBattery(c));
        addPermRow(permBox, "Root 权限（可选）", "后台运行 / 电池 / 免冻结白名单，点上方按钮才申请", Perms.rootCached());
        if (tvRootFix != null) tvRootFix.setText(com.qunyu.feishu.lite.core.RootKeep.statusText(c));
    }

    private void refreshChannels() {
        channelBox.removeAllViews();
        java.util.List<Model.Channel> list = repo.channels();
        if (list.isEmpty()) {
            channelBox.addView(Qy.tv(c, "还没有通道：先添加一个，再去「规则」里绑定", 13, QyTheme.onSurfaceVariant, 0), Qy.match(6));
        }
        for (final Model.Channel ch : list) {
            LinearLayout row = Qy.row(c);
            row.setPadding(0, Qy.dp(8), 0, Qy.dp(8));
            row.addView(Qy.badge(c, iconOf(ChannelSpec.icon(ch.type)), QyTheme.secondaryContainer, QyTheme.onSecondaryContainer, 40));
            LinearLayout col = Qy.col(c);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            clp.leftMargin = Qy.dp(14);
            clp.rightMargin = Qy.dp(8);
            row.addView(col, clp);
            String name = ch.name == null || ch.name.isEmpty() ? ChannelSpec.defaultName(ch.type) : ch.name;
            col.addView(Qy.tv(c, name, 15, QyTheme.onSurface, 1));
            String sum = ChannelSpec.summary(ch);
            col.addView(Qy.tv(c, ChannelSpec.label(ch.type) + (sum.isEmpty() ? "" : " · " + sum), 12, QyTheme.onSurfaceVariant, 0));
            final QySwitch sw = new QySwitch(c);
            sw.setChecked(ch.enabled, false);
            sw.setListener(new QySwitch.Listener() {
                @Override
                public void onChanged(boolean checked) {
                    ch.enabled = checked;
                    repo.upsertChannel(ch);
                }
            });
            row.addView(sw, new LinearLayout.LayoutParams(Qy.dp(52), Qy.dp(32)));
            row.setClickable(true);
            row.setBackground(Qy.ripple(QyTheme.scLow, 12, Qy.alpha(QyTheme.onSurface, 0x14)));
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    act.startActivity(new Intent(c, ChannelEditActivity.class)
                            .putExtra(ChannelEditActivity.EXTRA_ID, ch.id));
                }
            });
            channelBox.addView(row, Qy.match());
        }
    }

    private static int iconOf(String name) {
        if ("mail".equals(name)) return R.drawable.ic_mail;
        if ("forum".equals(name)) return R.drawable.ic_forum;
        if ("webhook".equals(name)) return R.drawable.ic_webhook;
        if ("notifications".equals(name)) return R.drawable.ic_notifications;
        if ("sms".equals(name)) return R.drawable.ic_sms;
        return R.drawable.ic_send;
    }
}
