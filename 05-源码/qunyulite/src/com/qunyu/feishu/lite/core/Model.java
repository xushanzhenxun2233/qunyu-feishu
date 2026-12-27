package com.qunyu.feishu.lite.core;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 数据模型：转发通道、转发规则、转发记录、待转发消息。
 * 纯 Java + org.json，不依赖 Android，便于在桌面上做单元验证。
 */
public final class Model {
    public static final String SMS = "sms";
    public static final String CALL = "call";
    public static final String NOTIFY = "notify";

    private Model() {}

    public static String sourceLabel(String type) {
        if (SMS.equals(type)) return "短信";
        if (CALL.equals(type)) return "来电";
        if (NOTIFY.equals(type)) return "应用通知";
        return type;
    }

    /** 转发通道 */
    public static class Channel {
        public String id = "";
        public String type = "FEISHU";
        public String name = "";
        public boolean enabled = true;
        public JSONObject cfg = new JSONObject();

        public String opt(String key, String def) {
            if (cfg == null) return def;
            String v = cfg.optString(key, def);
            return v == null ? def : v;
        }

        public Channel copy() {
            Channel c = new Channel();
            c.id = id;
            c.type = type;
            c.name = name;
            c.enabled = enabled;
            try { c.cfg = new JSONObject(cfg.toString()); } catch (Exception e) { c.cfg = new JSONObject(); }
            return c;
        }

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("type", type);
                o.put("name", name);
                o.put("enabled", enabled);
                o.put("cfg", cfg == null ? new JSONObject() : cfg);
            } catch (Exception ignored) {}
            return o;
        }

        public static Channel fromJson(JSONObject o) {
            Channel c = new Channel();
            c.id = o.optString("id", "");
            c.type = o.optString("type", "FEISHU");
            c.name = o.optString("name", "");
            c.enabled = o.optBoolean("enabled", true);
            c.cfg = o.optJSONObject("cfg");
            if (c.cfg == null) c.cfg = new JSONObject();
            return c;
        }
    }

    /** 转发规则 */
    public static class Rule {
        public String id = "";
        public String name = "";
        public boolean enabled = true;
        public String source = SMS;
        /** all / sender / content / title / app */
        public String field = "all";
        /** all / contains / equals / prefix / regex / notContains */
        public String mode = "all";
        public String pattern = "";
        /** 仅应用通知：限定包名，空 = 全部应用 */
        public List<String> apps = new ArrayList<String>();
        public List<String> channels = new ArrayList<String>();
        public String titleTpl = "";
        public String contentTpl = "";

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("name", name);
                o.put("enabled", enabled);
                o.put("source", source);
                o.put("field", field);
                o.put("mode", mode);
                o.put("pattern", pattern);
                o.put("apps", new JSONArray(apps));
                o.put("channels", new JSONArray(channels));
                o.put("titleTpl", titleTpl);
                o.put("contentTpl", contentTpl);
            } catch (Exception ignored) {}
            return o;
        }

        public static Rule fromJson(JSONObject o) {
            Rule r = new Rule();
            r.id = o.optString("id", "");
            r.name = o.optString("name", "");
            r.enabled = o.optBoolean("enabled", true);
            r.source = o.optString("source", SMS);
            r.field = o.optString("field", "all");
            r.mode = o.optString("mode", "all");
            r.pattern = o.optString("pattern", "");
            r.titleTpl = o.optString("titleTpl", "");
            r.contentTpl = o.optString("contentTpl", "");
            JSONArray a = o.optJSONArray("apps");
            if (a != null) for (int i = 0; i < a.length(); i++) r.apps.add(a.optString(i));
            JSONArray c = o.optJSONArray("channels");
            if (c != null) for (int i = 0; i < c.length(); i++) r.channels.add(c.optString(i));
            return r;
        }

        public String fieldLabel() {
            if ("sender".equals(field)) return CALL.equals(source) ? "来电号码" : "发送号码";
            if ("content".equals(field)) return "内容";
            if ("title".equals(field)) return "通知标题";
            if ("app".equals(field)) return "应用名称";
            return "全部";
        }

        public String modeLabel() {
            if ("contains".equals(mode)) return "包含";
            if ("equals".equals(mode)) return "完全等于";
            if ("prefix".equals(mode)) return "开头是";
            if ("regex".equals(mode)) return "正则匹配";
            if ("notContains".equals(mode)) return "不包含";
            return "不限制";
        }
    }

    /** 转发记录 */
    public static class Record {
        public long time;
        public String type = SMS;
        public String from = "";
        public String title = "";
        public String content = "";
        public String rule = "";
        public String channel = "";
        public boolean ok = true;
        public String detail = "";

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("t", time);
                o.put("type", type);
                o.put("from", from);
                o.put("title", title);
                o.put("content", content);
                o.put("rule", rule);
                o.put("channel", channel);
                o.put("ok", ok);
                o.put("detail", detail);
            } catch (Exception ignored) {}
            return o;
        }

        public static Record fromJson(JSONObject o) {
            Record r = new Record();
            r.time = o.optLong("t", 0);
            r.type = o.optString("type", SMS);
            r.from = o.optString("from", "");
            r.title = o.optString("title", "");
            r.content = o.optString("content", "");
            r.rule = o.optString("rule", "");
            r.channel = o.optString("channel", "");
            r.ok = o.optBoolean("ok", true);
            r.detail = o.optString("detail", "");
            return r;
        }
    }

    /** 待转发消息（短信 / 来电 / 应用通知） */
    public static class Msg {
        public String type = SMS;
        public String from = "";
        public String content = "";
        public String title = "";
        public String appName = "";
        public String pkg = "";
        public String callType = "";
        public String contact = "";
        public String sim = "";
        public int simSlot = -1;
        public long time = System.currentTimeMillis();
        /** 来自另一台手机的互传消息：禁止再走互传通道，避免两台设备互相踢皮球 */
        public boolean fromLink = false;
    }
}
