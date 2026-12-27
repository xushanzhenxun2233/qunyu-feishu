package com.qunyu.feishu.core;

import android.content.Context;

/** 通道发送统一入口：网络类走 Payloads + Http，邮件走 Smtp，短信走 SmsSender。 */
public final class ChannelSender {
    public static class Result {
        public boolean ok;
        public String detail;

        public Result(boolean ok, String detail) {
            this.ok = ok;
            this.detail = detail == null ? "" : detail;
        }
    }

    private ChannelSender() {}

    public static Result send(Context ctx, Model.Channel ch, String title, String content, String from, long timeMs) {
        return send(ctx, ch, title, content, from, timeMs, Model.SMS);
    }

    public static Result send(Context ctx, Model.Channel ch, String title, String content, String from, long timeMs, String srcType) {
        try {
            String type = ch.type == null ? "" : ch.type;
            if ("EMAIL".equals(type)) return sendEmail(ch, title, content, from);
            if ("SMS".equals(type)) return sendSms(ctx, ch, content, from);
            if ("QYLINK".equals(type)) return sendLink(ctx, ch, title, content, from, timeMs, srcType);
            Http.Req req = Payloads.build(ch, title, content, from, timeMs);
            if (req == null) return new Result(false, "不支持的通道类型: " + type);
            Http.Resp resp = Http.send(req, 15000);
            boolean ok = resp.ok() && Payloads.bodyOk(type, resp.body);
            return new Result(ok, resp.brief());
        } catch (Exception e) {
            String msg = e.getMessage();
            if (msg == null || msg.isEmpty()) msg = e.getClass().getSimpleName();
            return new Result(false, msg);
        }
    }

    public static Result test(Context ctx, Model.Channel ch) {
        return send(ctx, ch, "群玉飞书 · 测试消息", "这是一条来自群玉飞书的测试消息，收到说明通道配置正确。", "test", System.currentTimeMillis());
    }

    /** 通过回执通道直接发送图片（当前支持企业微信机器人 webhook 的 image 消息） */
    public static Result sendImage(Model.Channel ch, byte[] jpeg) {
        try {
            String type = ch.type == null ? "" : ch.type;
            if (!"WECOM".equals(type)) return new Result(false, "该通道不支持直接发图（" + type + "）");
            Http.Req req = Payloads.wecomImage(ch, jpeg);
            Http.Resp resp = Http.send(req, 25000);
            boolean ok = resp.ok() && Payloads.bodyOk(type, resp.body);
            return new Result(ok, resp.brief());
        } catch (Exception e) {
            String msg = e.getMessage();
            if (msg == null || msg.isEmpty()) msg = e.getClass().getSimpleName();
            return new Result(false, msg);
        }
    }

    private static Result sendEmail(Model.Channel ch, String title, String content, String from) throws Exception {
        String host = ch.opt("host", "smtp.qq.com").trim();
        if (host.isEmpty()) host = "smtp.qq.com";
        int port;
        try { port = Integer.parseInt(ch.opt("port", "465").trim()); } catch (Exception e) { port = 465; }
        String sec = ch.opt("security", "SSL");
        String user = ch.opt("user", "").trim();
        String pass = ch.opt("pass", "");
        if (user.isEmpty() || pass.isEmpty()) return new Result(false, "未配置发件账号或授权码");
        String fromAddr = ch.opt("from", "").trim();
        if (fromAddr.isEmpty()) fromAddr = user;
        String to = ch.opt("to", "").trim();
        if (to.isEmpty()) return new Result(false, "未配置收件人");
        String subject = ch.opt("subject", "").trim();
        if (subject.isEmpty()) subject = title;
        else subject = subject.replace("{title}", title).replace("{from}", from == null ? "" : from).replace("{content}", content);
        Smtp.send(host, port, sec, user, pass, fromAddr, to, subject, content);
        return new Result(true, "邮件已发送至 " + to);
    }

    /** 设备互传：把消息封装成带标记的短信发给对端号码 */
    private static Result sendLink(Context ctx, Model.Channel ch, String title, String content, String from, long timeMs, String srcType) {
        String peer = ch.opt("peer", "").trim();
        if (peer.isEmpty()) return new Result(false, "未配置对端手机号");
        String scope = ch.opt("scope", "sms").trim();
        if (Model.CALL.equals(srcType) && "sms".equals(scope)) return new Result(true, "互传设置为仅短信，已跳过来电");
        if (Model.NOTIFY.equals(srcType) && !"all".equals(scope)) return new Result(true, "互传设置未包含应用通知，已跳过");
        int slot;
        try { slot = Integer.parseInt(ch.opt("simSlot", "0").trim()); } catch (Exception e) { slot = 0; }
        try {
            SmsSender.send(ctx, peer, Link.pack(srcType, from, title, content, timeMs), slot);
            return new Result(true, "互传短信已发至 " + peer);
        } catch (Exception e) {
            return new Result(false, "互传发送失败: " + e.getMessage());
        }
    }

    private static Result sendSms(Context ctx, Model.Channel ch, String content, String from) {
        String mobiles = ch.opt("mobiles", "").replace("{from}", from == null ? "" : from).trim();
        if (mobiles.isEmpty()) return new Result(false, "未配置目标号码");
        int slot;
        try { slot = Integer.parseInt(ch.opt("simSlot", "0").trim()); } catch (Exception e) { slot = 0; }
        try {
            SmsSender.send(ctx, mobiles, content, slot);
            return new Result(true, "短信已发送至 " + mobiles);
        } catch (Exception e) {
            return new Result(false, "短信发送失败: " + e.getMessage());
        }
    }
}
