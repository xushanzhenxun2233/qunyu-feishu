package com.qunyu.feishu.lite.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 通道类型元数据：每种通道的可配置字段（供界面动态渲染）与默认值。
 */
public final class ChannelSpec {
    /** 字段类型 */
    public static final int TEXT = 0;
    public static final int PASSWORD = 1;
    public static final int NUMBER = 2;
    public static final int MULTILINE = 3;
    public static final int CHOICE = 4;

    public static class Field {
        public final String key;
        public final String label;
        public final String hint;
        public final String def;
        public final int kind;
        public final String[] options; // CHOICE: 显示文案
        public final String[] values;  // CHOICE: 实际取值

        Field(String key, String label, String hint, String def, int kind, String[] options, String[] values) {
            this.key = key; this.label = label; this.hint = hint; this.def = def; this.kind = kind;
            this.options = options; this.values = values;
        }
    }

    public static final String[] TYPES = {"FEISHU", "DINGTALK", "WECOM", "EMAIL", "WEBHOOK", "BARK", "TELEGRAM", "SMS", "QYLINK"};

    private ChannelSpec() {}

    public static String label(String type) {
        if ("FEISHU".equals(type)) return "飞书机器人";
        if ("DINGTALK".equals(type)) return "钉钉机器人";
        if ("WECOM".equals(type)) return "企业微信机器人";
        if ("EMAIL".equals(type)) return "邮件 SMTP";
        if ("WEBHOOK".equals(type)) return "Webhook";
        if ("BARK".equals(type)) return "Bark";
        if ("TELEGRAM".equals(type)) return "Telegram";
        if ("SMS".equals(type)) return "短信转发";
        if ("QYLINK".equals(type)) return "设备互传";
        return type;
    }

    public static String shortLabel(String type) {
        if ("FEISHU".equals(type)) return "飞书";
        if ("DINGTALK".equals(type)) return "钉钉";
        if ("WECOM".equals(type)) return "企微";
        if ("EMAIL".equals(type)) return "邮件";
        if ("WEBHOOK".equals(type)) return "Webhook";
        if ("BARK".equals(type)) return "Bark";
        if ("TELEGRAM".equals(type)) return "TG";
        if ("SMS".equals(type)) return "短信";
        if ("QYLINK".equals(type)) return "互传";
        return type;
    }

    public static String icon(String type) {
        if ("EMAIL".equals(type)) return "mail";
        if ("FEISHU".equals(type) || "DINGTALK".equals(type) || "WECOM".equals(type)) return "forum";
        if ("WEBHOOK".equals(type)) return "webhook";
        if ("BARK".equals(type)) return "notifications";
        if ("TELEGRAM".equals(type)) return "send";
        if ("SMS".equals(type) || "QYLINK".equals(type)) return "sms";
        return "send";
    }

    public static String desc(String type) {
        if ("FEISHU".equals(type)) return "飞书群自定义机器人，支持签名校验与卡片消息";
        if ("DINGTALK".equals(type)) return "钉钉群自定义机器人，支持加签";
        if ("WECOM".equals(type)) return "企业微信群机器人 Webhook";
        if ("EMAIL".equals(type)) return "通过 SMTP 发送邮件（SSL / STARTTLS）";
        if ("WEBHOOK".equals(type)) return "自定义 HTTP 请求，适合对接自建服务";
        if ("BARK".equals(type)) return "推送到 iPhone 的 Bark 客户端";
        if ("TELEGRAM".equals(type)) return "Telegram Bot 发送消息";
        if ("SMS".equals(type)) return "用本机短信把内容发到另一个号码";
        if ("QYLINK".equals(type)) return "与另一台装了群玉飞书的手机双向互传短信 / 来电 / 通知（短信承载，无需网络长连接）";
        return "";
    }

    public static String defaultName(String type) {
        if ("FEISHU".equals(type)) return "飞书群机器人";
        if ("DINGTALK".equals(type)) return "钉钉群机器人";
        if ("WECOM".equals(type)) return "企业微信群机器人";
        if ("EMAIL".equals(type)) return "邮件";
        if ("WEBHOOK".equals(type)) return "Webhook";
        if ("BARK".equals(type)) return "Bark 推送";
        if ("TELEGRAM".equals(type)) return "Telegram Bot";
        if ("SMS".equals(type)) return "短信转发";
        if ("QYLINK".equals(type)) return "另一台手机";
        return label(type);
    }

    private static Field f(String key, String label, String hint, String def, int kind) {
        return new Field(key, label, hint, def, kind, null, null);
    }

    private static Field choice(String key, String label, String def, String[] options, String[] values) {
        return new Field(key, label, "", def, CHOICE, options, values);
    }

    public static List<Field> fields(String type) {
        List<Field> l = new ArrayList<Field>();
        if ("FEISHU".equals(type)) {
            l.add(f("url", "Webhook 地址", "https://open.feishu.cn/open-apis/bot/v2/hook/…", "", TEXT));
            l.add(f("secret", "签名校验密钥（可选）", "机器人安全设置里的签名密钥，未开启签名可留空", "", PASSWORD));
            l.add(choice("msgType", "消息格式", "card", new String[]{"卡片", "纯文本"}, new String[]{"card", "text"}));
        } else if ("DINGTALK".equals(type)) {
            l.add(f("url", "Webhook 地址 / access_token", "https://oapi.dingtalk.com/robot/send?access_token=… 或只填 token", "", TEXT));
            l.add(f("secret", "加签密钥（可选）", "SEC 开头的加签密钥，未开启加签可留空", "", PASSWORD));
            l.add(choice("msgType", "消息格式", "markdown", new String[]{"Markdown", "纯文本"}, new String[]{"markdown", "text"}));
        } else if ("WECOM".equals(type)) {
            l.add(f("url", "Webhook 地址", "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=…", "", TEXT));
            l.add(choice("msgType", "消息格式", "text", new String[]{"纯文本", "Markdown"}, new String[]{"text", "markdown"}));
        } else if ("EMAIL".equals(type)) {
            l.add(f("host", "SMTP 服务器", "如 smtp.qq.com / smtp.163.com", "smtp.qq.com", TEXT));
            l.add(f("port", "端口", "SSL 一般 465，STARTTLS 一般 587", "465", NUMBER));
            l.add(choice("security", "加密方式", "SSL", new String[]{"SSL", "STARTTLS", "不加密"}, new String[]{"SSL", "STARTTLS", "NONE"}));
            l.add(f("user", "发件账号", "完整邮箱地址", "", TEXT));
            l.add(f("pass", "密码 / 授权码", "邮箱的 SMTP 授权码，不是登录密码", "", PASSWORD));
            l.add(f("from", "发件人地址（可选）", "留空则与发件账号相同", "", TEXT));
            l.add(f("to", "收件人", "多个收件人用逗号分隔", "", TEXT));
            l.add(f("subject", "邮件主题模板（可选）", "留空则使用转发标题，如 [群玉飞书] {title}", "", TEXT));
        } else if ("WEBHOOK".equals(type)) {
            l.add(f("url", "请求地址", "https://example.com/hook", "", TEXT));
            l.add(choice("method", "请求方法", "POST", new String[]{"POST", "GET"}, new String[]{"POST", "GET"}));
            l.add(f("headers", "请求头", "每行一个，如 Content-Type: application/json", "Content-Type: application/json", MULTILINE));
            l.add(f("body", "请求体模板（POST）", "可用 {title} {content} {title_json} {content_json} {from} {time}",
                    "{\"title\":\"{title_json}\",\"content\":\"{content_json}\",\"from\":\"{from_json}\",\"time\":\"{time}\"}", MULTILINE));
        } else if ("BARK".equals(type)) {
            l.add(f("server", "服务器地址", "默认 https://api.day.app，可填自建地址", "https://api.day.app", TEXT));
            l.add(f("key", "设备 Key", "Bark App 首页的推送地址里最后一段", "", TEXT));
            l.add(f("group", "分组（可选）", "通知分组名称", "群玉飞书", TEXT));
        } else if ("TELEGRAM".equals(type)) {
            l.add(f("token", "Bot Token / 完整地址", "如 123456:ABC-DEF…，也可填以 http 开头的完整 sendMessage 地址", "", PASSWORD));
            l.add(f("chatId", "Chat ID", "接收消息的用户或群组 ID", "", TEXT));
            l.add(f("apiBase", "API 地址（可选）", "默认 https://api.telegram.org，可填反代地址", "https://api.telegram.org", TEXT));
        } else if ("SMS".equals(type)) {
            l.add(f("mobiles", "目标号码", "多个用逗号分隔，可用 {from} 代表来源号码", "", TEXT));
            l.add(choice("simSlot", "发送卡槽", "0", new String[]{"自动", "卡槽 1", "卡槽 2"}, new String[]{"0", "1", "2"}));
        } else if ("QYLINK".equals(type)) {
            l.add(f("peer", "对端手机号", "另一台装了群玉飞书的手机的号码", "", TEXT));
            l.add(choice("scope", "互传内容", "sms", new String[]{"仅短信", "短信 + 来电", "全部（含通知）"}, new String[]{"sms", "call", "all"}));
            l.add(choice("simSlot", "发送卡槽", "0", new String[]{"自动", "卡槽 1", "卡槽 2"}, new String[]{"0", "1", "2"}));
        }
        return l;
    }

    /** 初始化某类型通道的默认配置 */
    public static Map<String, String> defaults(String type) {
        Map<String, String> m = new LinkedHashMap<String, String>();
        for (Field fd : fields(type)) m.put(fd.key, fd.def);
        return m;
    }

    /** 列表里的一行摘要 */
    public static String summary(Model.Channel c) {
        String t = c.type;
        if ("FEISHU".equals(t) || "DINGTALK".equals(t) || "WECOM".equals(t)) return hostOf(c.opt("url", ""));
        if ("EMAIL".equals(t)) return c.opt("user", "") + " → " + c.opt("to", "");
        if ("WEBHOOK".equals(t)) return hostOf(c.opt("url", ""));
        if ("BARK".equals(t)) return hostOf(c.opt("server", ""));
        if ("TELEGRAM".equals(t)) return "chat " + c.opt("chatId", "");
        if ("SMS".equals(t)) return c.opt("mobiles", "");
        if ("QYLINK".equals(t)) return "→ " + c.opt("peer", "未填写对端号码");
        return "";
    }

    private static String hostOf(String url) {
        if (url == null || url.isEmpty()) return "未填写地址";
        try {
            java.net.URL u = new java.net.URL(url);
            String h = u.getHost();
            return h == null || h.isEmpty() ? url : h;
        } catch (Exception e) {
            return url;
        }
    }
}
