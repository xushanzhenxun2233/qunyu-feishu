package com.qunyu.feishu.ui;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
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
import com.qunyu.feishu.core.Tpl;
import com.qunyu.feishu.guard.Guard;
import com.qunyu.feishu.guard.GuardEngine;
import com.qunyu.feishu.guard.GuardPrefs;
import com.qunyu.feishu.guard.Repair;

import java.util.List;

/** 设置页：转发通道、保活与远控（集成魈守护）、权限与系统、外观与设备、关于。 */
class SettingsPage extends Page {
    private final Repo repo;
    private final GuardPrefs gp;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private ScrollView sv;
    private LinearLayout channelBox;
    private LinearLayout guardCard;

    private QyTextField fEmail, fCode, fAllow, fInterval, fPin, fSimPin, fCmdFrom, fHttpPort, fHttpToken;
    private QySwitch swAuto, swAlert, swReply, swIdle, swOverlay, swHttp, swSimAuto, swSavePhoto;
    private String replyChannelId = "";
    private LinearLayout replyChipsRow;
    private TextView tvReplyChHint, tvHttpInfo;
    private TextView tvGuardTitle, tvGuardSub, tvLastCheck, tvLastMail, btnToggle;

    private LinearLayout permBox;
    private boolean rootBusy = false;

    private QyTextField fDevice;
    private TextView[] themeChips = new TextView[3];

    SettingsPage(MainActivity act) {
        super(act);
        repo = Repo.get(act);
        gp = new GuardPrefs(act);
    }

    @Override
    View build() {
        sv = Qy.scroll(c);
        LinearLayout root = Qy.col(c);
        root.setPadding(Qy.dp(16), 0, Qy.dp(16), Qy.dp(56));
        sv.addView(root, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        LinearLayout head = Qy.col(c);
        head.setPadding(Qy.dp(4), Qy.dp(22), Qy.dp(4), Qy.dp(6));
        head.addView(Qy.tv(c, "设置", 26, QyTheme.onSurface, 1));
        head.addView(Qy.tv(c, "通道 · 保活远控 · 权限 · 外观", 13, QyTheme.onSurfaceVariant, 0), Qy.match(4));
        root.addView(head);

        // 配置引导入口
        LinearLayout guideCard = Qy.card(c, QyTheme.secondaryContainer, 16, 16);
        LinearLayout guideRow = Qy.row(c);
        guideRow.addView(Qy.badge(c, R.drawable.ic_rule, QyTheme.secondary, QyTheme.onSecondary, 40));
        LinearLayout guideCol = Qy.col(c);
        LinearLayout.LayoutParams gclp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        gclp.leftMargin = Qy.dp(14);
        guideRow.addView(guideCol, gclp);
        guideCol.addView(Qy.tv(c, "配置引导", 15, QyTheme.onSecondaryContainer, 1));
        guideCol.addView(Qy.tv(c, "不知道从哪开始？按「权限 → 通道 → 规则 → 远控」4 步完成配置", 12, Qy.alpha(QyTheme.onSecondaryContainer, 0xCC), 0), Qy.match(2));
        guideRow.addView(Qy.iconView(c, R.drawable.ic_chevron_right, QyTheme.onSecondaryContainer, 24));
        guideRow.setClickable(true);
        guideRow.setBackground(Qy.ripple(0x00000000, 12, Qy.alpha(QyTheme.onSecondaryContainer, 0x24)));
        guideRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.startActivity(new Intent(c, GuideActivity.class));
            }
        });
        guideCard.addView(guideRow);
        LinearLayout.LayoutParams gcp = Qy.match(12);
        gcp.topMargin = Qy.dp(12);
        root.addView(guideCard, gcp);

        // ---------------- 转发通道 ----------------
        root.addView(Qy.section(c, "转发通道"));
        LinearLayout chCard = Qy.card(c);
        channelBox = Qy.col(c);
        chCard.addView(channelBox);
        chCard.addView(Qy.divider(c));
        LinearLayout addRow = Qy.row(c);
        addRow.setPadding(0, Qy.dp(6), 0, Qy.dp(6));
        addRow.addView(Qy.badge(c, R.drawable.ic_add, QyTheme.tertiaryContainer, QyTheme.onTertiaryContainer, 40));
        LinearLayout addCol = Qy.col(c);
        LinearLayout.LayoutParams aclp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        aclp.leftMargin = Qy.dp(14);
        addRow.addView(addCol, aclp);
        addCol.addView(Qy.tv(c, "添加转发通道", 15, QyTheme.onSurface, 1));
        addCol.addView(Qy.tv(c, "飞书 / 钉钉 / 企业微信机器人、邮件、Webhook、Bark、Telegram、短信", 12, QyTheme.onSurfaceVariant, 0));
        addRow.addView(Qy.iconView(c, R.drawable.ic_chevron_right, QyTheme.onSurfaceVariant, 24));
        addRow.setClickable(true);
        addRow.setBackground(Qy.ripple(QyTheme.scLow, 12, Qy.alpha(QyTheme.onSurface, 0x14)));
        addRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.startActivity(new Intent(c, ChannelEditActivity.class));
            }
        });
        chCard.addView(addRow);
        chCard.addView(Qy.divider(c));
        LinearLayout tutRow = Qy.row(c);
        tutRow.setPadding(0, Qy.dp(6), 0, Qy.dp(6));
        tutRow.addView(Qy.badge(c, R.drawable.ic_info, QyTheme.tertiaryContainer, QyTheme.onTertiaryContainer, 40));
        LinearLayout tutCol = Qy.col(c);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tclp.leftMargin = Qy.dp(14);
        tutRow.addView(tutCol, tclp);
        tutCol.addView(Qy.tv(c, "各通道配置教程", 15, QyTheme.onSurface, 1));
        tutCol.addView(Qy.tv(c, "去哪找 Webhook 地址、签名密钥、Token、SMTP 授权码", 12, QyTheme.onSurfaceVariant, 0));
        tutRow.addView(Qy.iconView(c, R.drawable.ic_chevron_right, QyTheme.onSurfaceVariant, 24));
        tutRow.setClickable(true);
        tutRow.setBackground(Qy.ripple(QyTheme.scLow, 12, Qy.alpha(QyTheme.onSurface, 0x14)));
        tutRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.startActivity(new Intent(c, ChannelGuideActivity.class));
            }
        });
        chCard.addView(tutRow);
        root.addView(chCard);

        // ---------------- 验证码助手 ----------------
        root.addView(Qy.section(c, "验证码一键填充（需 Root）"));
        LinearLayout codeCard = Qy.card(c);
        codeCard.addView(Qy.tv(c, "识别到验证码短信（含另一台手机互传来的）后自动复制到剪贴板，并弹出可点的填充通知与悬浮气泡；点「一键填充」通过 root 直接注入当前输入框（需要 Root 权限，未授权时请先在首页完成 Root 授权；无 root 时仍可长按输入框粘贴）。", 12, QyTheme.onSurfaceVariant, 0));
        final QySwitch swCode = new QySwitch(c);
        swCode.setChecked(repo.codeFill(), false);
        swCode.setListener(new QySwitch.Listener() {
            @Override
            public void onChanged(boolean checked) { repo.setCodeFill(checked); }
        });
        codeCard.addView(switchRow("启用识别与一键填充", "无 root 时仍可长按输入框粘贴", swCode));
        TextView btnTry = Qy.tonal(c, "模拟一条验证码短信（测试用）", R.drawable.ic_bolt);
        btnTry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Model.Msg m = new Model.Msg();
                m.type = Model.SMS;
                m.from = "10086";
                m.title = "测试短信";
                m.content = "【群玉飞书】您的验证码是 314159，5 分钟内有效，请勿泄露。";
                boolean ok = com.qunyu.feishu.core.CodeFill.onIncoming(c, m);
                Qy.snack(act, ok ? "已识别验证码 314159，看通知 / 悬浮气泡" : "验证码助手未开启");
            }
        });
        codeCard.addView(btnTry, Qy.match(10));
        root.addView(codeCard);

        // ---------------- 保活与远控 ----------------
        root.addView(Qy.section(c, "保活与远控（需 Root）"));
        guardCard = Qy.card(c, QyTheme.scLow, 20, 18);
        buildGuardCard(guardCard);
        root.addView(guardCard);

        // ---------------- 权限与系统 ----------------
        root.addView(Qy.section(c, "权限与系统"));
        LinearLayout permCard = Qy.card(c);
        permCard.addView(Qy.tv(c, "群玉飞书依赖以下权限稳定转发与保活；Root 权限用于自修复、远程解锁 / 重启 / 截图 / 拍照 / 充电控制等远控能力。", 12, QyTheme.onSurfaceVariant, 0));
        LinearLayout permBtns = Qy.row(c);
        LinearLayout.LayoutParams pblp = Qy.match(12);
        permCard.addView(permBtns, pblp);
        TextView btnReq = Qy.tonal(c, "一键申请运行时权限", 0);
        btnReq.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Perms.requestRuntime(act, 201);
            }
        });
        permBtns.addView(btnReq);
        TextView btnRootFix = Qy.outlined(c, "Root 一键授权并修复", 0);
        LinearLayout.LayoutParams rflp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rflp.leftMargin = Qy.dp(8);
        permBtns.addView(btnRootFix, rflp);
        btnRootFix.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (rootBusy) return;
                rootBusy = true;
                Qy.snack(act, "正在通过 Root 重新授权并修复…");
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        boolean ok = Perms.checkRoot();
                        if (ok) {
                            repo.setRootGranted(true);
                            Repair.fullRepair();
                            QyService.startAction(c, Guard.ACTION_RELOAD);
                        }
                        final boolean success = ok;
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                rootBusy = false;
                                rebuildPerms();
                                Qy.snack(act, success ? "已通过 Root 重新授权并修复，缺失项会自动补齐" : "未获取到 Root 权限，请先在 Root 管理器中允许本应用");
                            }
                        });
                    }
                }).start();
            }
        });
        permCard.addView(Qy.divider(c));
        permBox = Qy.col(c);
        permCard.addView(permBox);
        root.addView(permCard);

        // ---------------- 外观与设备 ----------------
        root.addView(Qy.section(c, "外观与设备"));
        LinearLayout lookCard = Qy.card(c);
        fDevice = new QyTextField(c, "设备名称", "用于转发模板中的 {device} 变量，留空使用机型名称", InputType.TYPE_CLASS_TEXT, false);
        lookCard.addView(fDevice, Qy.match());
        TextView saveDev = Qy.tonal(c, "保存设备名称", 0);
        LinearLayout.LayoutParams sdlp = Qy.match(12);
        sdlp.gravity = Gravity.START;
        lookCard.addView(saveDev, sdlp);
        saveDev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                repo.setDeviceName(fDevice.getText());
                Qy.snack(act, "设备名称已保存");
            }
        });
        lookCard.addView(Qy.divider(c));
        TextView themeLabel = Qy.tv(c, "主题", 14, QyTheme.onSurface, 1);
        lookCard.addView(themeLabel);
        LinearLayout themeRow = Qy.row(c);
        LinearLayout.LayoutParams trlp = Qy.match(8);
        lookCard.addView(themeRow, trlp);
        String[] themeLabels = {"跟随系统", "浅色", "深色"};
        for (int i = 0; i < 3; i++) {
            final int mode = i;
            themeChips[i] = Qy.chip(c, themeLabels[i], false);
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
        about.addView(Qy.tv(c, "群玉飞书", 18, QyTheme.onSurface, 1));
        about.addView(Qy.tv(c, "版本 1.0.0 (1)", 12, QyTheme.onSurfaceVariant, 0), Qy.match(4));
        about.addView(Qy.divider(c));
        about.addView(aboutRow("Powered by", aboutLink("", "椰子味", "https://github.com/xushanzhenxun2233")));
        about.addView(aboutRow("转发内核来自", aboutLink("", "SmsForwarder", "https://github.com/pppscn/SmsForwarder")));
        about.addView(aboutRow("保活与远控", aboutLink("by ", "椰子味", "https://github.com/xushanzhenxun2233/charge-limit")));
        TextView lic = Qy.textBtn(c, "开源许可", QyTheme.primary);
        lic.setGravity(Gravity.START);
        lic.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Qy.alert(act, "开源许可", licenseText());
            }
        });
        about.addView(lic, Qy.match(4));
        root.addView(about);
        return sv;
    }

    /** 可点击高亮链接文本（点击跳转外部浏览器） */
    private TextView aboutLink(String prefix, String linkText, final String url) {
        SpannableString ss = new SpannableString(prefix + linkText);
        int start = prefix.length();
        ss.setSpan(new ClickableSpan() {
            @Override
            public void onClick(View widget) {
                try {
                    act.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Throwable t) {
                    Qy.snack(act, "无法打开浏览器：" + url);
                }
            }

            @Override
            public void updateDrawState(TextPaint ds) {
                super.updateDrawState(ds);
                ds.setColor(QyTheme.primary);
                ds.setUnderlineText(true);
            }
        }, start, ss.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView tv = Qy.tv(c, "", 13, QyTheme.onSurfaceVariant, 0);
        tv.setText(ss);
        tv.setMovementMethod(LinkMovementMethod.getInstance());
        tv.setHighlightColor(Color.TRANSPARENT);
        return tv;
    }

    /** 滚动到「保活与远控」卡片（供配置引导跳转使用） */
    void scrollToGuard() {
        if (sv == null || guardCard == null) return;
        sv.post(new Runnable() {
            @Override
            public void run() {
                try {
                    int y = Math.max(0, guardCard.getTop() - Qy.dp(8));
                    sv.smoothScrollTo(0, y);
                } catch (Throwable ignored) {}
            }
        });
    }

    private LinearLayout aboutRow(String k, String v) {
        LinearLayout row = Qy.row(c);
        row.setPadding(0, Qy.dp(7), 0, Qy.dp(7));
        row.setGravity(Gravity.TOP);
        TextView kk = Qy.tv(c, k, 14, QyTheme.onSurface, 1);
        row.addView(kk, new LinearLayout.LayoutParams(Qy.dp(96), LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView vv = Qy.tv(c, v, 13, QyTheme.onSurfaceVariant, 0);
        row.addView(vv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private LinearLayout aboutRow(String k, View v) {
        LinearLayout row = Qy.row(c);
        row.setPadding(0, Qy.dp(7), 0, Qy.dp(7));
        row.setGravity(Gravity.TOP);
        TextView kk = Qy.tv(c, k, 14, QyTheme.onSurface, 1);
        row.addView(kk, new LinearLayout.LayoutParams(Qy.dp(96), LinearLayout.LayoutParams.WRAP_CONTENT));
        row.addView(v, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private String licenseText() {
        return "群玉飞书 1.0.0\n\n" +
                "1. 转发内核（短信 / 来电 / 应用通知的捕获、规则匹配、通道协议格式）参考并精简自开源项目 SmsForwarder：\n" +
                "   https://github.com/pppscn/SmsForwarder\n" +
                "   Copyright (c) pppscn，采用 BSD 2-Clause 许可。本应用为独立实现的精简版本，仅保留短信、来电、应用通知三种转发来源，界面为全新 Material 3 设计。\n\n" +
                "2. 保活与远控模块（健康体检、自动修复、邮箱指令、远程解锁 / 重启 / 截图 / 前置拍照 / 充电控制、悬浮窗提醒）移植自作者自研的「魈守护」。\n\n" +
                "3. 界面图标来自 Google Material Symbols（Apache License 2.0）。\n\n" +
                "4. 本应用仅供个人自用，请遵守当地法律法规。";
    }

    // ======================= 保活与远控卡片 =======================

    private void buildGuardCard(LinearLayout card) {
        LinearLayout head = Qy.row(c);
        head.addView(Qy.badge(c, R.drawable.ic_shield, QyTheme.tertiaryContainer, QyTheme.onTertiaryContainer, 42));
        LinearLayout hc = Qy.col(c);
        LinearLayout.LayoutParams hclp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        hclp.leftMargin = Qy.dp(14);
        head.addView(hc, hclp);
        tvGuardTitle = Qy.tv(c, "守护服务 · 未启动", 16, QyTheme.onSurface, 1);
        hc.addView(tvGuardTitle);
        tvGuardSub = Qy.tv(c, "", 12, QyTheme.onSurfaceVariant, 0);
        hc.addView(tvGuardSub, Qy.match(3));
        card.addView(head);

        tvLastCheck = Qy.tv(c, "", 12, QyTheme.onSurfaceVariant, 0);
        card.addView(tvLastCheck, Qy.match(12));
        tvLastMail = Qy.tv(c, "", 12, QyTheme.onSurfaceVariant, 0);
        card.addView(tvLastMail, Qy.match(4));

        btnToggle = Qy.tonal(c, "启动守护", 0);
        btnToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (gp.running()) {
                    gp.setRunning(false);
                    QyService.startAction(c, Guard.ACTION_STOP_GUARD);
                    refreshGuard();
                    Qy.snack(act, "守护已停止（转发服务仍在运行）");
                } else {
                    if (!saveGuardFields(false)) return;
                    gp.setRunning(true);
                    QyService.startAction(c, Guard.ACTION_START);
                    refreshGuard();
                    Qy.snack(act, "守护已启动：正在监听平台通道指令" + (gp.email().isEmpty() ? "" : "与邮箱指令"));
                }
            }
        });
        TextView btnCheck = Qy.outlined(c, "立即体检", 0);
        btnCheck.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!ensureGuardForAction()) return;
                QyService.startAction(c, Guard.ACTION_CHECK);
                Qy.snack(act, "已发起体检，稍后查看状态");
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        refreshGuard();
                    }
                }, 1500);
            }
        });
        TextView btnMail = Qy.outlined(c, "立即检查邮箱", 0);
        btnMail.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!ensureGuardForAction()) return;
                QyService.startAction(c, Guard.ACTION_CHECK_MAIL);
                Qy.snack(act, "已触发邮箱检查");
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        refreshGuard();
                    }
                }, 1500);
            }
        });
        card.addView(Qy.btnRow(c, btnToggle, btnCheck, btnMail), Qy.match(14));

        TextView btnTest = Qy.outlined(c, "测试发信", 0);
        btnTest.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!saveGuardFields(true)) return;
                if (!ensureGuardForAction()) return;
                QyService.startAction(c, Guard.ACTION_TEST_MAIL);
                Qy.snack(act, "测试邮件已排队发送，请查看「查看日志」");
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        refreshGuard();
                    }
                }, 2500);
            }
        });
        TextView btnLog = Qy.outlined(c, "查看日志", 0);
        btnLog.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.startActivity(new Intent(c, GuardLogActivity.class));
            }
        });
        TextView btnHelp = Qy.outlined(c, "指令说明", 0);
        btnHelp.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Qy.alert(act, "远程指令说明", GuardEngine.helpText());
            }
        });
        card.addView(Qy.btnRow(c, btnTest, btnLog, btnHelp), Qy.match(8));

        card.addView(Qy.divider(c));
        card.addView(Qy.tv(c, "远控通道（与短信转发共用，推荐）", 13, QyTheme.onSurface, 1), Qy.match(2));
        card.addView(Qy.tv(c,
                "两条通道分开用：\n" +
                "① 接收指令（新机 → 旧机）：新机在「远程控制旧手机」里选企业微信 / 飞书 / 钉钉通道下发「群玉飞书 QYCMD:指令」；" +
                "旧机登录同一个 App 并在同一个群，且「设置 → 转发通道」里启用同类型通道即可执行，不用配置邮箱。\n" +
                "② 回执与短信转发（旧机 → 新机）：在下面选旧机用来发消息的通道（建议与短信转发规则选同一个，例如「6t」企业微信机器人），" +
                "指令回执和转发的短信都走它，新机在这个群/平台收消息。两条通道不要填成同一个，避免指令和回执混在一起。",
                12, QyTheme.onSurfaceVariant, 0), Qy.match(4));

        TextView btnGuide = Qy.outlined(c, "查看双通道配置指引", 0);
        btnGuide.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { Qy.alert(act, "新机 / 旧机双通道配置指引", twoChannelGuide()); }
        });
        card.addView(btnGuide, Qy.match(10));

        card.addView(Qy.tv(c, "旧机 → 新机：指令回执 & 短信转发通道", 13, QyTheme.onSurface, 1), Qy.match(8));
        replyChipsRow = Qy.row(c);
        card.addView(replyChipsRow, Qy.match(8));
        tvReplyChHint = Qy.tv(c, "", 12, QyTheme.onSurfaceVariant, 0);
        card.addView(tvReplyChHint, Qy.match(4));
        TextView btnSync = Qy.outlined(c, "同步短信转发规则所用通道", 0);
        btnSync.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { syncReplyFromSmsRule(); }
        });
        card.addView(btnSync, Qy.match(10));

        card.addView(Qy.divider(c));
        card.addView(Qy.tv(c, "邮箱远控配置（可选，仅用邮件下发指令时才需要）", 13, QyTheme.onSurface, 1), Qy.match(2));
        card.addView(Qy.tv(c, "使用企业微信 / 飞书 / 钉钉下发指令时，下面四项可全部留空；只有要用邮件下发指令时才填 QQ 邮箱与授权码。", 12, QyTheme.onSurfaceVariant, 0), Qy.match(4));

        fEmail = new QyTextField(c, "远程指令邮箱（可选）", "如 123456@qq.com", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, false);
        card.addView(fEmail, Qy.match(14));
        fCode = new QyTextField(c, "IMAP / SMTP 授权码（可选）", "QQ 邮箱设置 → 账户 → 生成授权码", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, false);
        card.addView(fCode, Qy.match(14));
        fAllow = new QyTextField(c, "允许发指令的邮箱（可选）", "多个用逗号分隔，留空则只允许上面的邮箱自己", InputType.TYPE_CLASS_TEXT, false);
        card.addView(fAllow, Qy.match(14));
        fCmdFrom = new QyTextField(c, "短信指令授权号码（可选，兼容旧方式）", "多个用逗号分隔；留空则只信任「设备互传」对端号码", InputType.TYPE_CLASS_TEXT, false);
        card.addView(fCmdFrom, Qy.match(14));
        // 敏感字段默认掩码显示，点右侧眼睛才临时显示明文
        fEmail.setSecret(true);
        fCode.setSecret(true);
        fAllow.setSecret(true);
        fCmdFrom.setSecret(true);
        card.addView(Qy.divider(c));
        card.addView(Qy.tv(c, "网络远控（局域网 HTTP，零费用，推荐）", 13, QyTheme.onSurface, 1), Qy.match(2));
        card.addView(Qy.tv(c, "主力机轻量版在同一 Wi-Fi / 热点下直接发指令给本机，不用短信也不经邮箱；仅局域网可达，且每次请求都要校验令牌。", 12, QyTheme.onSurfaceVariant, 0), Qy.match(4));
        swHttp = new QySwitch(c);
        card.addView(switchRow("开启网络远控服务", "随守护服务启动，在「网络远控端口」监听 HTTP 指令", swHttp));
        fHttpPort = new QyTextField(c, "网络远控端口", "默认 18876", InputType.TYPE_CLASS_NUMBER, false);
        card.addView(fHttpPort, Qy.match(14));
        fHttpToken = new QyTextField(c, "网络远控令牌", "主力机「远程控制旧手机」里填同样的令牌", InputType.TYPE_CLASS_TEXT, false);
        fHttpToken.setSecret(true);
        card.addView(fHttpToken, Qy.match(14));
        tvHttpInfo = Qy.tv(c, "", 12, QyTheme.onSurfaceVariant, 0);
        card.addView(tvHttpInfo, Qy.match(6));
        fInterval = new QyTextField(c, "兜底轮询间隔（分钟）", "默认 3 分钟", InputType.TYPE_CLASS_NUMBER, false);
        fInterval.setHelper("已开启 IMAP IDLE 实时推送：收到指令邮件立即执行；此处仅作为推送不可用时的兜底轮询间隔");
        card.addView(fInterval, Qy.match(14));
        fPin = new QyTextField(c, "锁屏密码（远程重启后自动解锁用，仅数字）", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD, false);
        fPin.setRevealEnabled(false);
        card.addView(fPin, Qy.match(14));
        fSimPin = new QyTextField(c, "SIM 卡 PIN 码（开机自动解锁 SIM 用，仅数字）", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD, false);
        fSimPin.setHelper("由 LSP 模块在 SIM 解锁界面自动输入；留空不修改");
        fSimPin.setRevealEnabled(false);
        card.addView(fSimPin, Qy.match(14));
        swSimAuto = new QySwitch(c);
        card.addView(switchRow("SIM PIN 自动解锁（本地开机 / 重启 / 远程）", "开启后 LSP 模块自动输入并清除 PIN 界面；关闭后任何重启都不再自动输入，避免误锁卡", swSimAuto));

        swAuto = new QySwitch(c);
        card.addView(switchRow("异常时自动修复并重新加载", "体检发现进程 / 前台服务 / 权限异常时自动用 Root 修复", swAuto));
        swAlert = new QySwitch(c);
        card.addView(switchRow("自动修复后发邮件通知我", "修复完成后发送告警 / 结果邮件", swAlert));
        swReply = new QySwitch(c);
        card.addView(switchRow("收到指令后回执邮件", "每条指令的执行结果回复到发件邮箱", swReply));
        swIdle = new QySwitch(c);
        card.addView(switchRow("IMAP IDLE 实时收取", "长连接推送，收到远控指令邮件立即执行（推荐开启）", swIdle));
        swOverlay = new QySwitch(c);
        card.addView(switchRow("执行前轻提示（可选）", "默认关闭，不弹窗、不拉主程序前台；开启后仅在屏幕顶部显示原生悬浮提示并延时 1 秒执行", swOverlay));
        swSavePhoto = new QySwitch(c);
        card.addView(switchRow("远程拍照本机留存（默认关闭）", "默认照片只经企业微信回执通道发回，手机本地不存、不进相册；开启后额外存到应用私有 qy_photos 目录", swSavePhoto));
        TextView delPhotos = Qy.outlined(c, "删除本机拍照留存", 0);
        delPhotos.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Qy.snack(act, com.qunyu.feishu.guard.GuardEngine.deleteLocalPhotos(c, gp));
            }
        });
        card.addView(delPhotos, Qy.match(10));

        TextView save = Qy.filled(c, "保存配置", 0);
        LinearLayout.LayoutParams slp = Qy.match(16);
        slp.gravity = Gravity.START;
        card.addView(save, slp);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveGuardFields(true);
            }
        });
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
            public void onClick(View v) {
                sw.performClick();
            }
        });
        return row;
    }

    private boolean ensureGuardForAction() {
        if (!gp.running() || !QyService.alive) {
            Qy.snack(act, "请先启动守护服务");
            return false;
        }
        return true;
    }

    private void loadGuardFields() {
        fEmail.setText(gp.email());
        fCode.setText(gp.code());
        fAllow.setText(gp.allowFrom());
        fCmdFrom.setText(gp.cmdFrom());
        replyChannelId = gp.replyChannel();
        rebuildReplyChips();
        swHttp.setChecked(gp.httpEnabled(), false);
        fHttpPort.setText(String.valueOf(gp.httpPort()));
        fHttpToken.setText(gp.httpToken());
        fInterval.setText(String.valueOf(gp.intervalMin()));
        fPin.setText("");
        String pin = gp.pin();
        fPin.edit().setHint("已设置（" + pin.length() + " 位），留空不修改");
        fSimPin.setText("");
        fSimPin.edit().setHint("已设置（" + gp.simPin().length() + " 位），留空不修改");
        swAuto.setChecked(gp.autoRepair(), false);
        swAlert.setChecked(gp.alertMail(), false);
        swReply.setChecked(gp.replyMail(), false);
        swIdle.setChecked(gp.idle(), false);
        swOverlay.setChecked(gp.overlay(), false);
        swSimAuto.setChecked(gp.simAutoUnlock(), false);
        swSavePhoto.setChecked(gp.savePhotoLocal(), false);
    }

    private boolean saveGuardFields(boolean snack) {
        String email = fEmail.getText();
        String code = fCode.getText();
        String allow = fAllow.getText();
        String iv = fInterval.getText();
        int interval = 3;
        if (!iv.isEmpty()) {
            try {
                interval = Integer.parseInt(iv);
            } catch (Exception e) {
                fInterval.setError("请输入 1–60 的整数");
                return false;
            }
            if (interval < 1 || interval > 60) {
                fInterval.setError("请输入 1–60 的整数");
                return false;
            }
        }
        String pin = fPin.getText();
        if (!pin.isEmpty() && !pin.matches("[0-9]{4,12}")) {
            fPin.setError("锁屏密码为 4–12 位数字");
            return false;
        }
        String simPin = fSimPin.getText();
        if (!simPin.isEmpty() && !simPin.matches("[0-9]{4,8}")) {
            fSimPin.setError("SIM PIN 为 4–8 位数字");
            return false;
        }
        gp.setEmail(email);
        gp.setCode(code);
        gp.setAllowFrom(allow);
        gp.setCmdFrom(fCmdFrom.getText());
        gp.setReplyChannel(replyChannelId);
        String hp = fHttpPort.getText();
        int hport = 18876;
        if (!hp.isEmpty()) {
            try { hport = Integer.parseInt(hp); } catch (Exception e) { hport = -1; }
            if (hport < 1024 || hport > 65535) {
                fHttpPort.setError("端口需为 1024–65535");
                return false;
            }
        }
        String htok = fHttpToken.getText();
        if (htok.length() < 4) {
            fHttpToken.setError("令牌至少 4 位");
            return false;
        }
        gp.setHttpEnabled(swHttp.isChecked());
        gp.setHttpPort(hport);
        gp.setHttpToken(htok);
        try { com.qunyu.feishu.guard.RemoteHttp.start(c, gp); } catch (Throwable ignored) {}
        gp.setIntervalMin(interval);
        if (!pin.isEmpty()) gp.setPin(pin);
        if (!simPin.isEmpty()) gp.setSimPin(simPin);
        gp.setAutoRepair(swAuto.isChecked());
        gp.setAlertMail(swAlert.isChecked());
        gp.setReplyMail(swReply.isChecked());
        gp.setIdle(swIdle.isChecked());
        gp.setOverlay(swOverlay.isChecked());
        gp.setSimAutoUnlock(swSimAuto.isChecked());
        gp.setSavePhotoLocal(swSavePhoto.isChecked());
        fPin.setText("");
        String p = gp.pin();
        fPin.edit().setHint("已设置（" + p.length() + " 位），留空不修改");
        fSimPin.setText("");
        fSimPin.edit().setHint("已设置（" + gp.simPin().length() + " 位），留空不修改");
        if (snack) Qy.snack(act, "配置已保存");
        refreshGuard();
        return true;
    }

    /** 列出已启用通道供点选作为「旧机 → 新机」的回执/转发通道 */
    private void rebuildReplyChips() {
        if (replyChipsRow == null) return;
        replyChipsRow.removeAllViews();
        List<Model.Channel> list = repo.channels();
        boolean found = false;
        for (Model.Channel ch : list) if (ch.enabled && ch.id.equals(replyChannelId)) found = true;
        if (!found) replyChannelId = "";
        for (final Model.Channel ch : list) {
            if (!ch.enabled) continue;
            String name = ch.name == null || ch.name.isEmpty() ? ChannelSpec.defaultName(ch.type) : ch.name;
            TextView chip = Qy.chip(c, name, ch.id.equals(replyChannelId));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Qy.dp(8);
            lp.bottomMargin = Qy.dp(6);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    replyChannelId = ch.id;
                    gp.setReplyChannel(ch.id);
                    rebuildReplyChips();
                }
            });
            replyChipsRow.addView(chip, lp);
        }
        Model.Channel sel = repo.findChannel(replyChannelId);
        if (sel == null) {
            tvReplyChHint.setText("未选择：指令执行结果不会发到任何通道（也不会有企业微信回执）。请点选一条旧机用来发消息的通道。");
        } else {
            String sname = sel.name == null || sel.name.isEmpty() ? ChannelSpec.defaultName(sel.type) : sel.name;
            tvReplyChHint.setText("已选「" + sname + "」：指令回执与转发 SMS 建议都绑定到这条通道；新机需能收到它的消息。");
        }
    }

    /** 一键把「回执通道」设为短信转发规则正在使用的通道，保证回执与短信走同一条出口 */
    private void syncReplyFromSmsRule() {
        String cid = "";
        for (Model.Rule r : repo.rules()) {
            if (!r.enabled || !Model.SMS.equals(r.source)) continue;
            for (String id : r.channels) {
                Model.Channel ch = repo.findChannel(id);
                if (ch != null && ch.enabled && !"QYLINK".equals(ch.type)) { cid = id; break; }
            }
            if (!cid.isEmpty()) break;
        }
        if (cid.isEmpty()) {
            Qy.snack(act, "还没有启用中的短信转发规则或通道，先去「转发规则」配置");
            return;
        }
        replyChannelId = cid;
        gp.setReplyChannel(cid);
        rebuildReplyChips();
        Model.Channel ch = repo.findChannel(cid);
        Qy.snack(act, "已同步为短信转发通道：" + (ch == null ? cid : ch.name));
    }

    private static String twoChannelGuide() {
        return "【两条通道分开填，别填同一个】\n\n" +
                "① 下发指令通道（新手机 → 旧手机）\n" +
                "· 新手机：轻量版「远程控制旧手机」→ 转发通道 → 选【控制旧机的群机器人】（例如企业微信「指令群」机器人 A）。\n" +
                "· 旧手机：登录同一个企业微信并在该群；「设置 → 转发通道」里启用同类型（企业微信）通道即可校验并执行，不需要配置邮箱。\n\n" +
                "② 回执与短信转发通道（旧手机 → 新手机）\n" +
                "· 旧手机：本页「指令回执 & 短信转发通道」选【发往新手机的群机器人】（例如企业微信「6t」机器人 B），" +
                "点「同步短信转发规则所用通道」可让转发的短信也走 B。\n" +
                "· 新手机：加入 B 所在群，就能看到旧手机发来的指令回执和转发短信；如需自动转发到别处，在新手机「转发规则」里监听这条通道的通知。\n\n" +
                "③ 局域网直连（可选）：同一 Wi-Fi 下新手机切到「局域网直连」，填旧手机本机地址和令牌，可实时看到回执。\n\n" +
                "说明：邮件下发指令仍作为可选兼容方式保留，配置邮箱后 IMAP IDLE 也可执行「群玉飞书 QYCMD:指令」；" +
                "短信指令为兼容旧方式，会产生短信费，日常不建议开启。";
    }

    private static String conclusion(String status) {
        if (status == null) return "尚未体检";
        for (String line : status.split("\n")) {
            if (line.startsWith("结论:")) return line.substring(3).trim();
        }
        return status.trim().isEmpty() ? "尚未体检" : status.trim();
    }

    private void refreshGuard() {
        if (tvGuardTitle == null) return;
        boolean running = gp.running() && QyService.alive;
        tvGuardTitle.setText(running ? "守护服务 · 运行中" : (gp.running() ? "守护服务 · 正在启动" : "守护服务 · 未启动"));
        if (running) {
            String rc = gp.replyChannel();
            Model.Channel ch = repo.findChannel(rc);
            String rcName = ch == null ? "未配置回执通道" :
                    (ch.name == null || ch.name.isEmpty() ? ChannelSpec.defaultName(ch.type) : ch.name);
            tvGuardSub.setText("企业微信 / 飞书 / 钉钉通知监听 + 邮箱(可选)"
                    + " · 回执通道：" + rcName
                    + " · 执行前" + (gp.overlay() ? "root 静默亮屏 + 顶部轻提示" : "root 静默亮屏，不弹窗、不拉前台"));
        } else {
            tvGuardSub.setText("启动后：自动体检修复 + 平台通道远控（企业微信 / 飞书 / 钉钉） + 邮箱可选");
        }
        tvLastCheck.setText("最近体检：" + (gp.lastCheck() > 0 ? Tpl.fmtShort(gp.lastCheck()) + " · " + conclusion(gp.lastStatus()) : "尚未体检"));
        tvLastMail.setText("最近邮箱检查：" + (gp.lastMailCheck() > 0 ? Tpl.fmtShort(gp.lastMailCheck()) + " · " + gp.lastMailResult() : "尚未检查"));
        if (tvHttpInfo != null) {
            java.util.List<String> ips = com.qunyu.feishu.guard.RemoteHttp.localIps();
            StringBuilder sb = new StringBuilder("网络远控：");
            if (!gp.httpEnabled()) sb.append("已关闭");
            else {
                sb.append(com.qunyu.feishu.guard.RemoteHttp.isRunning() ? "运行中" : "未启动");
                sb.append(" · 端口 ").append(gp.httpPort()).append(" · 本机地址 ");
                if (ips.isEmpty()) sb.append("未连接 Wi-Fi / 热点");
                else {
                    for (int i = 0; i < ips.size(); i++) {
                        if (i > 0) sb.append(" / ");
                        sb.append(ips.get(i)).append(":").append(gp.httpPort());
                    }
                }
            }
            tvHttpInfo.setText(sb.toString());
        }

        btnToggle.setText(running ? "停止守护" : "启动守护");
        int bg = running ? QyTheme.secondaryContainer : QyTheme.primary;
        int fg = running ? QyTheme.onSecondaryContainer : QyTheme.onPrimary;
        btnToggle.setTextColor(fg);
        btnToggle.setBackground(Qy.ripple(bg, 20, Qy.alpha(fg, 0x2E)));
    }

    // ======================= 通道列表 =======================

    private void refreshChannels() {
        channelBox.removeAllViews();
        List<Model.Channel> list = repo.channels();
        if (list.isEmpty()) {
            TextView hint = Qy.tv(c, "还没有转发通道。先添加一个飞书机器人或邮箱，再新建规则绑定它。", 13, QyTheme.onSurfaceVariant, 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Qy.dp(4);
            lp.bottomMargin = Qy.dp(8);
            channelBox.addView(hint, lp);
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            final Model.Channel ch = list.get(i);
            if (i > 0) channelBox.addView(Qy.divider(c));
            LinearLayout row = Qy.row(c);
            row.setPadding(0, Qy.dp(6), 0, Qy.dp(6));
            row.addView(Qy.badge(c, iconOf(ChannelSpec.icon(ch.type)), QyTheme.secondaryContainer, QyTheme.onSecondaryContainer, 40));
            LinearLayout col = Qy.col(c);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            clp.leftMargin = Qy.dp(14);
            clp.rightMargin = Qy.dp(8);
            row.addView(col, clp);
            String name = ch.name == null || ch.name.isEmpty() ? ChannelSpec.defaultName(ch.type) : ch.name;
            TextView tvName = Qy.tv(c, name, 15, QyTheme.onSurface, 1);
            tvName.setSingleLine(true);
            tvName.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(tvName);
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
                    Intent i = new Intent(c, ChannelEditActivity.class);
                    i.putExtra(ChannelEditActivity.EXTRA_ID, ch.id);
                    act.startActivity(i);
                }
            });
            channelBox.addView(row);
        }
    }

    private static int iconOf(String name) {
        if ("mail".equals(name)) return R.drawable.ic_mail;
        if ("forum".equals(name)) return R.drawable.ic_forum;
        if ("webhook".equals(name)) return R.drawable.ic_webhook;
        if ("notifications".equals(name)) return R.drawable.ic_notifications;
        if ("send".equals(name)) return R.drawable.ic_send;
        if ("sms".equals(name)) return R.drawable.ic_sms;
        return R.drawable.ic_send;
    }

    // ======================= 权限列表 =======================

    private void rebuildPerms() {
        if (permBox == null) return;
        permBox.removeAllViews();
        addPermRow("短信权限", "接收并读取短信，用于短信转发", Perms.sms(c), new Runnable() {
            @Override
            public void run() { Perms.requestRuntime(act, 201); }
        });
        addPermRow("电话状态与通话记录", "读取来电状态与来电号码", Perms.phone(c) && Perms.callLog(c), new Runnable() {
            @Override
            public void run() { Perms.requestRuntime(act, 201); }
        });
        addPermRow("联系人", "来电时显示联系人姓名", Perms.contacts(c), new Runnable() {
            @Override
            public void run() { Perms.requestRuntime(act, 201); }
        });
        addPermRow("发送短信", "「短信转发」通道使用本机短信发送", Perms.sendSms(c), new Runnable() {
            @Override
            public void run() { Perms.requestRuntime(act, 201); }
        });
        addPermRow("相机", "远程前置拍照指令使用", Perms.camera(c), new Runnable() {
            @Override
            public void run() { Perms.requestRuntime(act, 201); }
        });
        addPermRow("通知权限", "显示常驻通知与远程指令提醒", Perms.notifications(c), new Runnable() {
            @Override
            public void run() { Perms.requestRuntime(act, 201); }
        });
        addPermRow("通知使用权", "监听应用通知，用于应用通知转发", Perms.listener(c), new Runnable() {
            @Override
            public void run() { Perms.openListenerSettings(c); }
        });
        addPermRow("悬浮窗权限", "远控指令执行前弹出悬浮窗提醒", Perms.overlay(c), new Runnable() {
            @Override
            public void run() { Perms.openOverlaySettings(c); }
        });
        addPermRow("电池优化白名单", "避免系统休眠时清理后台", Perms.ignoringBattery(c), new Runnable() {
            @Override
            public void run() { Perms.requestIgnoreBattery(c); }
        });
        addPermRow("Root 权限", "自修复、远程解锁 / 重启 / 截图 / 拍照 / 充电控制", Perms.rootCached(), new Runnable() {
            @Override
            public void run() {
                if (rootBusy) return;
                rootBusy = true;
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final boolean ok = Perms.checkRoot();
                        if (ok) repo.setRootGranted(true);
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                rootBusy = false;
                                rebuildPerms();
                                Qy.snack(act, ok ? "Root 权限正常" : "未获取到 Root 权限，请检查 Root 管理器授权");
                            }
                        });
                    }
                }).start();
            }
        });
    }

    private void addPermRow(String name, String desc, boolean ok, final Runnable action) {
        if (permBox.getChildCount() > 0) permBox.addView(Qy.divider(c));
        LinearLayout row = Qy.row(c);
        row.setPadding(0, Qy.dp(7), 0, Qy.dp(7));
        LinearLayout col = Qy.col(c);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(col, clp);
        col.addView(Qy.tv(c, name, 15, QyTheme.onSurface, 1));
        TextView st = Qy.tv(c, desc + (ok ? "" : ""), 12, QyTheme.onSurfaceVariant, 0);
        col.addView(st, Qy.match(2));
        if (ok) {
            row.addView(Qy.tv(c, "已就绪", 12, QyTheme.primary, 1));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Qy.dp(20), Qy.dp(20));
            ilp.leftMargin = Qy.dp(6);
            row.addView(Qy.iconView(c, R.drawable.ic_check_circle, QyTheme.primary, 20), ilp);
        } else {
            TextView go = Qy.textBtn(c, "去授权", QyTheme.primary);
            go.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    action.run();
                }
            });
            row.addView(go);
        }
        permBox.addView(row);
    }

    // ======================= 生命周期 =======================

    @Override
    void onShow() {
        refreshChannels();
        loadGuardFields();
        refreshGuard();
        rebuildPerms();
        fDevice.setText(repo.deviceName());
        refreshThemeChips();
        if (!Perms.rootCached() && !rootBusy) {
            rootBusy = true;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    final boolean ok = Perms.checkRoot();
                    if (ok) repo.setRootGranted(true);
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            rootBusy = false;
                            rebuildPerms();
                            if (ok) Qy.snack(act, "Root 权限正常");
                        }
                    });
                }
            }).start();
        }
    }

    @Override
    void onTick() {
        refreshGuard();
    }

    private void refreshThemeChips() {
        int mode = repo.themeMode();
        for (int i = 0; i < 3; i++) {
            TextView chip = themeChips[i];
            if (chip == null) continue;
            boolean sel = i == mode;
            chip.setTextColor(sel ? QyTheme.onSecondaryContainer : QyTheme.onSurfaceVariant);
            if (sel) {
                chip.setBackground(Qy.ripple(QyTheme.secondaryContainer, 8, Qy.alpha(QyTheme.onSecondaryContainer, 0x24)));
            } else {
                android.graphics.drawable.GradientDrawable g = Qy.round(Color.TRANSPARENT, 8);
                g.setStroke(Math.max(1, Qy.dp(1)), QyTheme.outline);
                chip.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(Qy.alpha(QyTheme.onSurface, 0x24)), g, null));
            }
        }
    }
}
