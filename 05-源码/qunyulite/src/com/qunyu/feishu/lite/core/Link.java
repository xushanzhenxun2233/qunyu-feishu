package com.qunyu.feishu.lite.core;

import android.content.Context;

import java.net.URLDecoder;
import java.net.URLEncoder;

/**
 * 双机互传协议（与备用机全功能版一致）：把消息封装成普通短信文本发给对端。
 * 主力机轻量版用静态广播收发，无常驻服务、无网络长连接。
 * 格式 QYF1:&lt;type&gt;|&lt;from&gt;|&lt;title&gt;|&lt;content&gt;|&lt;time&gt;，各字段 URLEncode。
 */
public final class Link {
    public static final String PREFIX = "QYF1:";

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

    private static String digits(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) if (c >= '0' && c <= '9') sb.append(c);
        return sb.toString();
    }

    private static boolean sameNumber(String a, String b) {
        String x = digits(a), y = digits(b);
        if (x.length() < 7 || y.length() < 7) return false;
        if (x.equals(y)) return true;
        int n = Math.min(x.length(), y.length());
        return x.endsWith(y.substring(y.length() - n)) || y.endsWith(x.substring(x.length() - n));
    }

    /** 只接受已配置的对端号码发来的互传短信 */
    public static boolean peerMatch(Context ctx, String sender) {
        if (sender == null || sender.isEmpty()) return false;
        for (Model.Channel c : Repo.get(ctx).channels()) {
            if (!"QYLINK".equals(c.type) || !c.enabled) continue;
            for (String one : c.opt("peer", "").split("[,，;；\\s]+")) {
                if (sameNumber(sender, one)) return true;
            }
        }
        return false;
    }

    /** 收到互传短信：记录后交给转发内核（内核会跳过互传通道防环路） */
    public static void receive(Context ctx, String body, String sender) {
        final Context app = ctx.getApplicationContext();
        if (!peerMatch(app, sender)) return;
        final Model.Msg m = unpack(body);
        if (m == null) return;
        Model.Record rec = new Model.Record();
        rec.time = System.currentTimeMillis();
        rec.type = m.type;
        rec.from = m.from;
        rec.title = m.title;
        rec.content = m.content;
        rec.rule = "双机互传（收到）";
        rec.channel = "设备互传";
        rec.ok = true;
        rec.detail = "来自对端设备 " + sender;
        Repo.get(app).addRecord(rec);
        // 验证码助手：另一台手机互传来的验证码，也能在新手机上一键填充
        try { CodeFill.onIncoming(app, m); } catch (Throwable ignored) {}
        Forwarder.dispatch(app, m);
    }
}
