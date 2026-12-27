package com.qunyu.feishu.core;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.qunyu.feishu.R;
import com.qunyu.feishu.ui.MainActivity;

import java.net.URLDecoder;
import java.net.URLEncoder;

/**
 * 双机互传协议：把一条待转发消息封装成普通短信文本发给对端。
 *
 * 格式 QYF1:&lt;type&gt;|&lt;from&gt;|&lt;title&gt;|&lt;content&gt;|&lt;time&gt;，各字段 URLEncode。
 * 用短信而不是长连接 / 轮询：主力机只需静态广播接收，无需常驻服务，最省电。
 * 接收端还原后交给 Forwarder（会跳过互传通道防环路）与验证码填充助手。
 */
public final class Link {
    public static final String PREFIX = "QYF1:";
    private static final int NOTI_ID = 9100;
    public static final String CH_LINK = "qy_link";

    private Link() {}

    public static boolean isLink(String body) {
        return body != null && body.trim().startsWith(PREFIX);
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s == null ? "" : s, "UTF-8"); }
        catch (Exception e) { return ""; }
    }

    private static String dec(String s) {
        try { return URLDecoder.decode(s == null ? "" : s, "UTF-8"); }
        catch (Exception e) { return s == null ? "" : s; }
    }

    public static String pack(String type, String from, String title, String content, long time) {
        return PREFIX + enc(type) + "|" + enc(from) + "|" + enc(title) + "|"
                + enc(content) + "|" + time;
    }

    /** 还原互传消息；格式不合法时返回 null */
    public static Model.Msg unpack(String body) {
        if (!isLink(body)) return null;
        String[] p = body.trim().substring(PREFIX.length()).split("\\|", -1);
        if (p.length < 5) return null;
        Model.Msg m = new Model.Msg();
        m.type = dec(p[0]);
        m.from = dec(p[1]);
        m.title = dec(p[2]);
        m.content = dec(p[3]);
        try { m.time = Long.parseLong(p[4]); } catch (Exception e) { m.time = System.currentTimeMillis(); }
        if (m.type == null || m.type.isEmpty()) m.type = Model.SMS;
        m.fromLink = true;
        return m;
    }

    /** 号码归一化后比对，容忍 +86 / 空格 / 短横线 */
    private static boolean sameNumber(String a, String b) {
        String x = digits(a), y = digits(b);
        if (x.length() < 7 || y.length() < 7) return false;
        if (x.equals(y)) return true;
        int n = Math.min(x.length(), y.length());
        return x.endsWith(y.substring(y.length() - n)) || y.endsWith(x.substring(x.length() - n));
    }

    private static String digits(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) if (c >= '0' && c <= '9') sb.append(c);
        return sb.toString();
    }

    /** 发件人是否是已配置的互传对端，防止任意号码伪造互传内容 */
    public static boolean peerMatch(Context ctx, String sender) {
        if (sender == null || sender.isEmpty()) return false;
        Repo repo = Repo.get(ctx);
        for (Model.Channel c : repo.channels()) {
            if (!"QYLINK".equals(c.type) || !c.enabled) continue;
            for (String one : c.opt("peer", "").split("[,，;；\\s]+")) {
                if (sameNumber(sender, one)) return true;
            }
        }
        return false;
    }

    /** 收到互传短信后的落地处理（在 SmsReceiver 的异步线程里调用） */
    public static void receive(Context ctx, String body, String sender) {
        final Context app = ctx.getApplicationContext();
        if (!peerMatch(app, sender)) return;
        final Model.Msg m = unpack(body);
        if (m == null) return;

        // 互传指令（主力机 App「远程控制」页通过互传通道下发）：执行并回执到指令回执通道
        if ("CMD".equalsIgnoreCase(m.type) || com.qunyu.feishu.guard.GuardEngine.isCommandText(m.content)) {
            String cmd = m.content == null ? "" : m.content.trim();
            String reply = "";
            try { reply = QyService.runCommand(app, cmd); } catch (Throwable t) { reply = "指令执行失败: " + t; }
            try {
                Model.Record rec = new Model.Record();
                rec.time = System.currentTimeMillis();
                rec.type = Model.SMS;
                rec.from = m.from;
                rec.title = "互传远控指令";
                rec.content = "指令：" + cmd + "\n回执：" + reply;
                rec.rule = "远程指令（互传）";
                rec.channel = "设备互传";
                rec.ok = true;
                rec.detail = "来自对端设备 " + (sender == null ? "" : sender);
                Repo.get(app).addRecord(rec);
            } catch (Throwable ignored) {}
            return;
        }

        boolean shown = false;
        try { shown = CodeFill.onIncoming(app, m); } catch (Throwable ignored) {}
        if (!shown) notifyIncoming(app, m);

        Model.Record rec = new Model.Record();
        rec.time = System.currentTimeMillis();
        rec.type = m.type;
        rec.from = m.from;
        rec.title = m.title;
        rec.content = m.content;
        rec.rule = "双机互传（收到）";
        rec.channel = "设备互传";
        rec.ok = true;
        rec.detail = "来自对端设备 " + (sender == null ? "" : sender);
        Repo.get(app).addRecord(rec);
        Forwarder.dispatch(app, m);
    }

    private static void notifyIncoming(Context app, Model.Msg m) {
        try {
            NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            String title = "来自另一台设备 · " + Model.sourceLabel(m.type);
            String text = (m.title == null || m.title.isEmpty() ? "" : m.title + "\n")
                    + (m.content == null ? "" : m.content);
            if (text.trim().isEmpty()) text = m.from;
            Intent i = new Intent(app, MainActivity.class);
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(app, 0, i, flags);
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(app, CH_LINK);
            else b = new Notification.Builder(app);
            b.setSmallIcon(R.drawable.ic_stat_qy)
                    .setContentTitle(title)
                    .setContentText(text.replace('\n', ' '))
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .setContentIntent(pi);
            nm.notify(NOTI_ID, b.build());
        } catch (Throwable ignored) {}
    }
}
