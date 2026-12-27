package com.qunyu.feishu.lite.ui;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qunyu.feishu.lite.R;
import com.qunyu.feishu.lite.core.ChannelSender;
import com.qunyu.feishu.lite.core.ChannelSpec;
import com.qunyu.feishu.lite.core.Http;
import com.qunyu.feishu.lite.core.Model;
import com.qunyu.feishu.lite.core.Repo;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 主力机「远程控制旧手机」：统一通过「你选择的远程控制平台」下发指令，本机不发短信（不花短信费）。
 *  - 转发通道（默认）：选旧手机也能收到消息的平台（企业微信 / 飞书 / 钉钉群机器人，或邮件通道），
 *    本机用该通道把「群玉飞书 QYCMD:指令」发出去；旧手机登录对应 App 收到消息通知（或 IMAP 收邮件）后执行并回执；
 *  - 局域网直连：同一 Wi-Fi / 热点下 HTTP 直连旧手机「网络远控服务」，零中转、实时返回回执。
 * 只有指令是「发短信 号码 内容」时，旧手机才会用它的 SIM 卡发出那条短信。
 */
public class RemoteCmdActivity extends Activity {
    private Repo repo;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private QyTextField fHost, fToken, fTo, fBody, fCustom;
    private TextView tvResult;
    private LinearLayout channelPanel, httpPanel, channelChipsRow, channelHint;
    private TextView[] modeChips = new TextView[2];
    private String mode = "channel";
    private String channelId = "";
    private boolean busy = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        QyTheme.init(this);
        repo = Repo.get(this);
        mode = "http".equals(repo.remoteMode()) ? "http" : "channel";
        channelId = repo.emailChannelId();
        setContentView(buildUi());
        Qy.fullScreen(this);
        refreshMode();
    }

    private View buildUi() {
        LinearLayout root = Qy.col(this);
        root.setBackgroundColor(QyTheme.surface);

        LinearLayout bar = Qy.row(this);
        bar.setPadding(Qy.dp(8), Qy.dp(10), Qy.dp(12), Qy.dp(4));
        bar.addView(Qy.iconBtn(this, R.drawable.ic_arrow_back, QyTheme.onSurface, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) { finish(); }
        }));
        bar.addView(Qy.tv(this, "远程控制旧手机", 20, QyTheme.onSurface, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(bar);

        ScrollView sv = Qy.scroll(this);
        LinearLayout col = Qy.col(this);
        col.setPadding(Qy.dp(16), Qy.dp(8), Qy.dp(16), Qy.dp(48));
        sv.addView(col, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout intro = Qy.card(this, QyTheme.primaryContainer, 20, 18);
        intro.addView(Qy.tv(this, "选一个远程控制平台，全程网络下发", 17, QyTheme.onPrimaryContainer, 1));
        TextView d = Qy.tv(this, "两条通道分开用（不要填同一个）：\n" +
                "① 下发指令（新机 → 旧机）：用下面选的通道把「群玉飞书 QYCMD:指令」发到旧手机；旧手机先亮屏、弹悬浮窗提醒，1 秒后执行。\n" +
                "② 接收回执与转发短信（旧机 → 新机）：旧手机「设置 → 保活与远控 → 指令回执 & 短信转发通道」要选新机能收到消息的另一条通道（如「6t」企业微信机器人），并点「同步短信转发规则所用通道」。\n" +
                "只有指令是「发短信 号码 内容」时，旧手机才用它的 SIM 卡发出那条短信。",
                13, Qy.alpha(QyTheme.onPrimaryContainer, 0xDD), 0);
        d.setLineSpacing(Qy.dp(2), 1.15f);
        intro.addView(d, Qy.match(8));
        TextView btnGuide = Qy.outlined(this, "查看新机 / 旧机双通道指引", 0);
        btnGuide.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { Qy.alert(RemoteCmdActivity.this, "双通道配置指引", guideText()); }
        });
        intro.addView(btnGuide, Qy.match(10));
        col.addView(intro, Qy.match(12));

        // ---------------- 平台选择 ----------------
        col.addView(Qy.section(this, "远程控制平台"));
        LinearLayout modeCard = Qy.card(this);
        LinearLayout modeRow = Qy.row(this);
        modeCard.addView(modeRow);
        String[] mNames = {"转发通道（企业微信 / 飞书 / 钉钉 / 邮件）", "局域网直连（推荐同 Wi-Fi）"};
        for (int i = 0; i < 2; i++) {
            final String m = i == 0 ? "channel" : "http";
            modeChips[i] = Qy.chip(this, mNames[i], false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = Qy.dp(8);
            modeChips[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    mode = m;
                    repo.setRemoteMode(m);
                    refreshMode();
                }
            });
            modeRow.addView(modeChips[i], lp);
        }
        col.addView(modeCard, Qy.match(8));

        // ---------------- 转发通道 ----------------
        channelPanel = Qy.col(this);
        channelPanel.addView(Qy.section(this, "① 下发指令通道（新机 → 旧机）"));
        LinearLayout chCard = Qy.card(this);
        chCard.addView(Qy.tv(this, "选旧手机能收到消息的那个群机器人（「指令群」，不是回执群），例如企业微信 / 飞书 / 钉钉群机器人；旧手机登录同一个 App 并在该群、且启用同类型通道即可执行。邮件通道：收件人填旧手机指令邮箱，旧手机 IMAP 实时收信。", 12, QyTheme.onSurfaceVariant, 0));
        chCard.addView(Qy.tv(this, "已配置的通道（点选下发指令用）", 13, QyTheme.onSurfaceVariant, 0), Qy.match(12));
        channelChipsRow = Qy.row(this);
        chCard.addView(channelChipsRow, Qy.match(6));
        channelHint = Qy.col(this);
        chCard.addView(channelHint, Qy.match(4));
        channelPanel.addView(chCard, Qy.match(8));
        LinearLayout recvCard = Qy.card(this);
        recvCard.addView(Qy.tv(this, "② 接收回执与转发短信（旧机 → 新机）", 13, QyTheme.onSurface, 1), Qy.match(4));
        recvCard.addView(Qy.tv(this, "旧手机端「设置 → 保活与远控 → 旧机 → 新机：指令回执 & 短信转发通道」里选一条新机能收到消息的通道（例如「6t」企业微信机器人），再点「同步短信转发规则所用通道」，这样指令回执和转发短信都从这条通道发出。本机的转发规则监听这条通道的消息即可。", 12, QyTheme.onSurfaceVariant, 0), Qy.match(4));
        channelPanel.addView(recvCard, Qy.match(8));
        col.addView(channelPanel);

        // ---------------- 局域网直连 ----------------
        httpPanel = Qy.col(this);
        httpPanel.addView(Qy.section(this, "旧手机网络地址"));
        LinearLayout httpCard = Qy.card(this);
        httpCard.addView(Qy.tv(this, "两台手机连同一个 Wi-Fi 或热点。旧手机在「设置 → 保活与远控」里能看到「本机地址」和「网络远控令牌」。", 12, QyTheme.onSurfaceVariant, 0));
        fHost = new QyTextField(this, "旧手机地址", "如 192.168.1.5 或 192.168.1.5:18876", InputType.TYPE_CLASS_TEXT, false);
        fHost.setText(repo.remoteHost());
        httpCard.addView(fHost, Qy.match(12));
        fToken = new QyTextField(this, "网络远控令牌", "旧手机「保活与远控 → 网络远控令牌」", InputType.TYPE_CLASS_TEXT, false);
        fToken.setSecret(true);
        fToken.setText(repo.remoteToken());
        httpCard.addView(fToken, Qy.match(12));
        TextView btnPing = Qy.tonal(this, "测试连接", R.drawable.ic_bolt);
        btnPing.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { ping(); }
        });
        httpCard.addView(btnPing, Qy.match(10));
        httpPanel.addView(httpCard, Qy.match(8));
        col.addView(httpPanel);

        // ---------------- 回执 ----------------
        col.addView(Qy.section(this, "执行结果"));
        LinearLayout resCard = Qy.card(this);
        tvResult = Qy.tv(this, "还没有发送指令", 13, QyTheme.onSurfaceVariant, 0);
        tvResult.setLineSpacing(Qy.dp(2), 1.15f);
        resCard.addView(tvResult);
        col.addView(resCard, Qy.match(8));

        // ---------------- 快捷指令 ----------------
        col.addView(Qy.section(this, "快捷指令"));
        LinearLayout quick = Qy.card(this);
        String[] names = {"解锁回桌面", "截图", "前置拍照", "手机电量", "状态体检", "屏幕常亮", "恢复锁屏", "重启手机", "帮助"};
        String[] cmds = {"解锁", "截图", "拍照", "电量", "状态", "屏幕常亮", "恢复锁屏 15", "重启手机", "帮助"};
        LinearLayout row = null;
        for (int i = 0; i < names.length; i++) {
            if (i % 3 == 0) {
                row = Qy.row(this);
                quick.addView(row, Qy.match(i == 0 ? 0 : 8));
            }
            final String cmd = cmds[i];
            TextView chip = Qy.chip(this, names[i], false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i % 3 != 0) lp.leftMargin = Qy.dp(8);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { send(cmd); }
            });
            row.addView(chip, lp);
        }
        col.addView(quick, Qy.match(8));

        // ---------------- 远程发短信（由旧手机发） ----------------
        col.addView(Qy.section(this, "让旧手机发短信（旧手机才用 SIM 卡）"));
        LinearLayout smsCard = Qy.card(this);
        smsCard.addView(Qy.tv(this, "收件人号码和短信内容都可以随时修改；本机只通过网络平台发指令，短信由旧手机发出（会产生旧手机 SIM 卡的短信费）。", 12, QyTheme.onSurfaceVariant, 0));
        fTo = new QyTextField(this, "收件人手机号", "多个用逗号分隔", InputType.TYPE_CLASS_PHONE, false);
        smsCard.addView(fTo, Qy.match(12));
        fBody = new QyTextField(this, "短信内容", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, false);
        smsCard.addView(fBody, Qy.match(12));
        TextView btnSms = Qy.filled(this, "让旧手机发送这条短信", R.drawable.ic_send);
        btnSms.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String to = fTo.getText().trim();
                String body = fBody.getText().trim();
                if (!to.matches("[0-9+\\-,\\s]{5,60}")) { fTo.setError("请输入正确的手机号，多个用逗号分隔"); return; }
                if (body.isEmpty()) { fBody.setError("请输入短信内容"); return; }
                send("发短信 " + to + " " + body);
            }
        });
        smsCard.addView(btnSms, Qy.match(12));
        col.addView(smsCard, Qy.match(8));

        // ---------------- 自定义指令 ----------------
        col.addView(Qy.section(this, "自定义指令"));
        LinearLayout custom = Qy.card(this);
        fCustom = new QyTextField(this, "指令内容", "", InputType.TYPE_CLASS_TEXT, false);
        fCustom.setHelper("例如：限制充电 30W / 充电上限 80 / 发短信 13800138000 验证码 123456 / 帮助");
        custom.addView(fCustom, Qy.match());
        TextView btnCustom = Qy.outlined(this, "发送指令", 0);
        btnCustom.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String cmd = fCustom.getText().trim();
                if (cmd.isEmpty()) { fCustom.setError("请输入指令内容"); return; }
                send(cmd);
            }
        });
        custom.addView(btnCustom, Qy.match(10));
        col.addView(custom, Qy.match(8));

        return root;
    }

    private void refreshMode() {
        boolean http = "http".equals(mode);
        paintChip(modeChips[0], !http);
        paintChip(modeChips[1], http);
        channelPanel.setVisibility(http ? View.GONE : View.VISIBLE);
        httpPanel.setVisibility(http ? View.VISIBLE : View.GONE);
        if (!http) rebuildChannelChips();
    }

    /** 可选平台：除「设备互传 / 短信转发」外的已启用通道（企业微信 / 飞书 / 钉钉 / 邮件 / Webhook / Bark / Telegram） */
    private void rebuildChannelChips() {
        channelChipsRow.removeAllViews();
        channelHint.removeAllViews();
        List<Model.Channel> list = new ArrayList<Model.Channel>();
        for (Model.Channel ch : repo.channels()) {
            if (!ch.enabled) continue;
            if ("QYLINK".equals(ch.type) || "SMS".equals(ch.type)) continue;
            list.add(ch);
        }
        if (list.isEmpty()) {
            channelChipsRow.addView(Qy.tv(this, "还没有可用通道：请先到 设置 → 转发通道 添加企业微信 / 飞书 / 钉钉 / 邮件通道", 12, QyTheme.error, 0));
            return;
        }
        boolean found = false;
        for (Model.Channel ch : list) if (ch.id.equals(channelId)) found = true;
        if (!found) channelId = list.get(0).id;
        for (final Model.Channel ch : list) {
            String name = ch.name == null || ch.name.isEmpty() ? ChannelSpec.defaultName(ch.type) : ch.name;
            TextView chip = Qy.chip(this, name, ch.id.equals(channelId));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Qy.dp(8);
            lp.bottomMargin = Qy.dp(6);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    channelId = ch.id;
                    repo.setEmailChannelId(ch.id);
                    rebuildChannelChips();
                }
            });
            channelChipsRow.addView(chip, lp);
        }
        Model.Channel sel = null;
        for (Model.Channel ch : list) if (ch.id.equals(channelId)) sel = ch;
        if (sel == null) return;
        String tip;
        if ("EMAIL".equals(sel.type)) {
            tip = "邮件通道：把该通道的「收件人」填成旧手机的指令邮箱；旧手机「允许发指令的邮箱」要包含本机发件账号，或两台手机用同一个邮箱发给自己。";
        } else if ("WECOM".equals(sel.type) || "FEISHU".equals(sel.type) || "DINGTALK".equals(sel.type)) {
            tip = "群机器人通道：指令会以「群玉飞书 QYCMD:指令」发到群里；旧手机需登录同一个 App 并在该群，收到群消息通知后执行。";
        } else {
            tip = "该通道会收到「群玉飞书 QYCMD:指令」；旧手机需能从对应平台的通知里收到这条消息（如企业微信 / 飞书 / 钉钉 / 邮件）。";
        }
        TextView t = Qy.tv(this, tip, 12, QyTheme.primary, 0);
        t.setLineSpacing(Qy.dp(2), 1.1f);
        channelHint.addView(t, Qy.match(4));
    }

    private void paintChip(TextView chip, boolean selected) {
        chip.setBackground(Qy.round(selected ? QyTheme.secondaryContainer : QyTheme.surfaceVariant, 18));
        chip.setTextColor(selected ? QyTheme.onSecondaryContainer : QyTheme.onSurfaceVariant);
    }

    private String baseUrl() {
        String h = fHost.getText().trim();
        if (h.isEmpty()) return "";
        if (!h.startsWith("http://") && !h.startsWith("https://")) h = "http://" + h;
        int scheme = h.indexOf("://") + 3;
        int slash = h.indexOf('/', scheme);
        String hostPart = slash > 0 ? h.substring(scheme, slash) : h.substring(scheme);
        if (hostPart.indexOf(':') < 0) h = h + ":18876" + (slash > 0 ? h.substring(slash) : "");
        return h.endsWith("/") ? h.substring(0, h.length() - 1) : h;
    }

    private void ping() {
        final String base = baseUrl();
        final String token = fToken.getText().trim();
        if (base.isEmpty()) { fHost.setError("请填写旧手机地址"); return; }
        if (token.isEmpty()) { fToken.setError("请填写网络远控令牌"); return; }
        repo.setRemoteHost(fHost.getText().trim());
        repo.setRemoteToken(token);
        if (busy) return;
        busy = true;
        setResult("正在连接 " + base + " …", QyTheme.onSurfaceVariant);
        new Thread(new Runnable() {
            @Override
            public void run() {
                Http.Req req = new Http.Req();
                req.url = base + "/ping?token=" + enc(token);
                req.method = "GET";
                final Http.Resp r = Http.send(req, 8000);
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        busy = false;
                        if (r.code == -1) setResult("连接失败：" + r.body + "\n请确认两台手机在同一 Wi-Fi / 热点，旧手机守护服务已启动且地址端口正确。", QyTheme.error);
                        else {
                            String reply = parseReply(r.body);
                            if (r.ok() && !reply.isEmpty()) setResult("连接成功：" + reply, QyTheme.primary);
                            else setResult("旧手机返回：" + (reply.isEmpty() ? r.brief() : reply), QyTheme.error);
                        }
                    }
                });
            }
        }, "qy-ping").start();
    }

    private void send(final String cmd) {
        if (busy) { Qy.snack(this, "上一条指令还在执行，请稍候"); return; }
        if (!"http".equals(mode)) { sendByChannel(cmd); return; }
        final String base = baseUrl();
        final String token = fToken.getText().trim();
        if (base.isEmpty()) { fHost.setError("请先填写旧手机地址"); Qy.snack(this, "请先填写旧手机地址"); return; }
        if (token.isEmpty()) { fToken.setError("请先填写网络远控令牌"); Qy.snack(this, "请先填写网络远控令牌"); return; }
        repo.setRemoteHost(fHost.getText().trim());
        repo.setRemoteToken(token);
        busy = true;
        setResult("已发送（局域网直连）：" + cmd + "\n等待旧手机执行…", QyTheme.onSurfaceVariant);
        new Thread(new Runnable() {
            @Override
            public void run() {
                Http.Req req = new Http.Req();
                req.url = base + "/cmd?token=" + enc(token);
                req.method = "POST";
                req.headers.put("Content-Type", "text/plain; charset=utf-8");
                req.body = cmd;
                final Http.Resp r = Http.send(req, 90000);
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        busy = false;
                        if (r.code == -1) {
                            setResult("发送失败：" + r.body + "\n请检查旧手机是否在线、两台手机是否在同一 Wi-Fi / 热点、地址与端口是否正确。", QyTheme.error);
                            return;
                        }
                        String reply = parseReply(r.body);
                        if (r.ok()) setResult("指令：" + cmd + "\n\n" + (reply.isEmpty() ? "旧手机已执行（无回执内容）" : reply), QyTheme.onSurface);
                        else setResult("旧手机拒绝执行：" + (reply.isEmpty() ? r.brief() : reply), QyTheme.error);
                    }
                });
            }
        }, "qy-cmd").start();
    }

    private void sendByChannel(final String cmd) {
        Model.Channel sel = null;
        for (Model.Channel c : repo.channels()) {
            if (c.id.equals(channelId)) { sel = c; break; }
        }
        if (sel == null) {
            for (Model.Channel c : repo.channels()) {
                if (c.enabled && !"QYLINK".equals(c.type) && !"SMS".equals(c.type)) { sel = c; break; }
            }
        }
        if (sel == null) {
            Qy.snack(this, "还没有可用通道，请先到 设置 → 转发通道 添加");
            return;
        }
        final Model.Channel ch = sel;
        final String cname = ch.name == null || ch.name.isEmpty() ? ChannelSpec.defaultName(ch.type) : ch.name;
        repo.setEmailChannelId(ch.id);
        busy = true;
        setResult("已通过「" + cname + "」发送指令：" + cmd + "\n等待旧手机收到平台消息后执行…", QyTheme.onSurfaceVariant);
        new Thread(new Runnable() {
            @Override
            public void run() {
                String err = "";
                try {
                    // 标题与正文首行都带「群玉飞书 QYCMD:」：企业微信/飞书/钉钉的通知摘要通常只显示首行
                    String payload = "群玉飞书 QYCMD:" + cmd;
                    ChannelSender.Result r = ChannelSender.send(RemoteCmdActivity.this, ch,
                            payload, payload, "远程控制", System.currentTimeMillis(), Model.NOTIFY);
                    if (r != null && !r.ok) err = r.detail == null ? "发送失败" : r.detail;
                } catch (Throwable t) {
                    err = String.valueOf(t.getMessage() == null ? t : t.getMessage());
                }
                final String e = err;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        busy = false;
                        if (e.isEmpty()) {
                            setResult("已通过「" + cname + "」发送指令：" + cmd + "\n\n旧手机亮屏弹悬浮窗提醒后执行；执行结果会发到旧手机「指令回执 & 短信转发通道」里选定的通道（新机在该群/平台查看）。", QyTheme.onSurface);
                        } else {
                            setResult("通过「" + cname + "」发送失败：" + e, QyTheme.error);
                        }
                    }
                });
            }
        }, "qy-cmd-ch").start();
    }

    private static String guideText() {
        return "【两条通道分开配，不要填同一个】\n\n" +
                "① 下发指令通道（新手机 → 旧手机）\n" +
                "· 新手机：本页「① 下发指令通道」里选【指令群】的群机器人（例如企业微信群机器人 A）。\n" +
                "· 旧手机：登录同一个企业微信并在该群；「设置 → 转发通道」里启用同类型（企业微信）通道。" +
                "旧手机会自动识别含「群玉飞书 QYCMD:」的群消息通知并执行，不需要配置邮箱。\n\n" +
                "② 回执与短信转发通道（旧手机 → 新手机）\n" +
                "· 旧手机：「设置 → 保活与远控 → 旧机 → 新机：指令回执 & 短信转发通道」选【新手机能收到消息的群机器人 B】（例如「6t」），" +
                "再点「同步短信转发规则所用通道」，让转发的短信也走 B；每条指令的执行结果（电量、状态、解锁、拍照、发短信等）都会发到 B。\n" +
                "· 新手机：加入 B 所在群即可看到回执与转发短信；如需再转发到别处，在本机「转发规则」里监听 B 的通知。\n\n" +
                "③ 局域网直连（可选）：两台手机同一 Wi-Fi 时切到「局域网直连」，填旧手机本机地址与令牌，可实时拿到回执文本。\n\n" +
                "提示：邮件下发与短信指令作为兼容方式保留；用企业微信下发时不会产生短信费，只有「发短信 号码 内容」才让旧手机用 SIM 卡发短信。";
    }

    private void setResult(String text, int color) {
        if (tvResult == null) return;
        tvResult.setText(text);
        tvResult.setTextColor(color);
    }

    private static String enc(String s) {
        try { return java.net.URLEncoder.encode(s == null ? "" : s, "UTF-8"); }
        catch (Exception e) { return ""; }
    }

    private static String parseReply(String body) {
        if (body == null) return "";
        try {
            JSONObject o = new JSONObject(body);
            return o.optString("reply", "");
        } catch (Exception e) {
            return "";
        }
    }
}
